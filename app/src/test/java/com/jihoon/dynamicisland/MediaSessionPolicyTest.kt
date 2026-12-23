package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.11: 음악 미디어 세션 선택·아이콘·아트워크 캐시·전송 확인 정책 단위 테스트 (순수 Kotlin).
 */
class MediaSessionPolicyTest {

    private fun cand(
        token: String,
        title: String = "곡",
        pkg: String = "com.example.music",
        state: Int? = PlaybackStates.PAUSED,
        index: Int = 0,
        changedAt: Long = 0L,
        art: Boolean = false
    ) = MediaSessionCandidate(token, pkg, title, "가수", state, index, changedAt, art)

    // ---------- 상태 우선순위 ----------

    @Test
    fun statePriority_orderIsPlayingThenBufferingThenPausedThenRest() {
        assertTrue(MediaSessionPolicy.statePriority(PlaybackStates.PLAYING) >
            MediaSessionPolicy.statePriority(PlaybackStates.BUFFERING))
        assertTrue(MediaSessionPolicy.statePriority(PlaybackStates.BUFFERING) >
            MediaSessionPolicy.statePriority(PlaybackStates.PAUSED))
        assertTrue(MediaSessionPolicy.statePriority(PlaybackStates.PAUSED) >
            MediaSessionPolicy.statePriority(PlaybackStates.FAST_FORWARDING))
        assertTrue(MediaSessionPolicy.statePriority(PlaybackStates.FAST_FORWARDING) >
            MediaSessionPolicy.statePriority(PlaybackStates.CONNECTING))
        assertTrue(MediaSessionPolicy.statePriority(PlaybackStates.CONNECTING) >
            MediaSessionPolicy.statePriority(PlaybackStates.STOPPED))
        assertTrue(MediaSessionPolicy.statePriority(PlaybackStates.STOPPED) >
            MediaSessionPolicy.statePriority(PlaybackStates.NONE))
        assertEquals(0, MediaSessionPolicy.statePriority(PlaybackStates.ERROR))
        assertEquals(0, MediaSessionPolicy.statePriority(null))
    }

    @Test
    fun isPlayingState_onlyPlayingAndBuffering() {
        assertTrue(MediaSessionPolicy.isPlayingState(PlaybackStates.PLAYING))
        assertTrue(MediaSessionPolicy.isPlayingState(PlaybackStates.BUFFERING))
        assertFalse(MediaSessionPolicy.isPlayingState(PlaybackStates.PAUSED))
        assertFalse(MediaSessionPolicy.isPlayingState(PlaybackStates.STOPPED))
        assertFalse(MediaSessionPolicy.isPlayingState(PlaybackStates.NONE))
        assertFalse(MediaSessionPolicy.isPlayingState(null))
    }

    // ---------- 세션 선택 ----------

    @Test
    fun selectBest_playingBeatsNewerPaused() {
        val best = MediaSessionPolicy.selectBest(
            listOf(
                cand("paused", state = PlaybackStates.PAUSED, index = 0, changedAt = 900L),
                cand("playing", state = PlaybackStates.PLAYING, index = 1, changedAt = 100L)
            )
        )
        assertEquals("playing", best?.tokenKey)
    }

    @Test
    fun selectBest_mostRecentlyChangedPausedWins_overStaleSession() {
        // 실기기 버그: 오래된 일시정지 세션(천만장자)이 새로 일시정지된 곡을 이겼습니다.
        val best = MediaSessionPolicy.selectBest(
            listOf(
                cand("stale", title = "나의 현재 상황", index = 0, changedAt = 1_000L),
                cand("fresh", title = "우주 은행의 무한한 금고", index = 1, changedAt = 5_000L)
            )
        )
        assertEquals("fresh", best?.tokenKey)
    }

    @Test
    fun selectBest_equalChangeTime_usesActiveListOrder() {
        // getActiveSessions 는 최근 활성 세션이 앞(listIndex 0)
        val best = MediaSessionPolicy.selectBest(
            listOf(
                cand("first", index = 0, changedAt = 0L),
                cand("second", index = 1, changedAt = 0L)
            )
        )
        assertEquals("first", best?.tokenKey)
    }

    @Test
    fun selectBest_blankTitleIsIgnored() {
        val best = MediaSessionPolicy.selectBest(
            listOf(
                cand("unnamed", title = "   ", state = PlaybackStates.PLAYING, index = 0),
                cand("named", title = "노래", state = PlaybackStates.PAUSED, index = 1)
            )
        )
        assertEquals("named", best?.tokenKey)
    }

    @Test
    fun selectBest_emptyList_returnsNull() {
        assertNull(MediaSessionPolicy.selectBest(emptyList()))
        assertNull(MediaSessionPolicy.selectBest(listOf(cand("x", title = ""))))
    }

    @Test
    fun selectBest_nonPlayingStatesFallBackToPausedOverStopped() {
        val best = MediaSessionPolicy.selectBest(
            listOf(
                cand("stopped", state = PlaybackStates.STOPPED, index = 0, changedAt = 99L),
                cand("paused", state = PlaybackStates.PAUSED, index = 1, changedAt = 50L)
            )
        )
        assertEquals("paused", best?.tokenKey)
    }

    @Test
    fun selectBest_artworkOnlyBreaksExactTie() {
        val best = MediaSessionPolicy.selectBest(
            listOf(
                cand("noart", index = 0, changedAt = 100L, art = false),
                cand("art", index = 1, changedAt = 100L, art = true)
            )
        )
        // 목록 순서(최근 활성)가 아트보다 우선
        assertEquals("noart", best?.tokenKey)
        val tie = MediaSessionPolicy.selectBest(
            listOf(
                cand("noart", index = 0, changedAt = 100L, art = false),
                cand("art", index = 0, changedAt = 100L, art = true)
            )
        )
        assertEquals("art", tie?.tokenKey)
    }

    // ---------- 재생/일시정지 아이콘 ----------

    @Test
    fun iconFor_playingShowsPause_pausedShowsPlay() {
        // 재생 중이면 ⏸(PAUSE), 일시정지면 ▶(PLAY)
        assertEquals(MediaControlIcon.PAUSE, MediaSessionPolicy.iconFor(true))
        assertEquals(MediaControlIcon.PLAY, MediaSessionPolicy.iconFor(false))
    }

    @Test
    fun actionForPlayPause_togglesFromLiveStateNotSnapshot() {
        // 라이브 상태가 PAUSED 인데 스냅샷이 playing=true 여도 라이브 기준으로 PLAY 를 보냅니다.
        assertEquals(
            MediaPlayPauseAction.PLAY,
            MediaSessionPolicy.actionForPlayPause(PlaybackStates.PAUSED, fallbackIsPlaying = true)
        )
        assertEquals(
            MediaPlayPauseAction.PAUSE,
            MediaSessionPolicy.actionForPlayPause(PlaybackStates.PLAYING, fallbackIsPlaying = false)
        )
        assertEquals(
            MediaPlayPauseAction.PAUSE,
            MediaSessionPolicy.actionForPlayPause(PlaybackStates.BUFFERING, fallbackIsPlaying = false)
        )
        // 라이브 상태를 못 읽으면 스냅샷으로 폴백
        assertEquals(
            MediaPlayPauseAction.PLAY,
            MediaSessionPolicy.actionForPlayPause(null, fallbackIsPlaying = false)
        )
    }

    // ---------- 아트워크 캐시 ----------

    @Test
    fun artKey_includesPackageTitleArtistUriAndInlineFlag() {
        val base = MediaSessionPolicy.artKey("com.a", "제목", "가수", "content://a", null, null, false)
        assertEquals(base, MediaSessionPolicy.artKey("com.a", "제목", "가수", "content://a", null, null, false))
        assertTrue(base != MediaSessionPolicy.artKey("com.b", "제목", "가수", "content://a", null, null, false))
        assertTrue(base != MediaSessionPolicy.artKey("com.a", "다른 곡", "가수", "content://a", null, null, false))
        assertTrue(base != MediaSessionPolicy.artKey("com.a", "제목", "다른 가수", "content://a", null, null, false))
        assertTrue(base != MediaSessionPolicy.artKey("com.a", "제목", "가수", "content://b", null, null, false))
        assertTrue(base != MediaSessionPolicy.artKey("com.a", "제목", "가수", "content://a", null, null, true))
    }

    @Test
    fun canReuseArtwork_onlyWhenPresentAndSameKey() {
        assertTrue(MediaSessionPolicy.canReuseArtwork("k1", "k1", true))
        assertFalse(MediaSessionPolicy.canReuseArtwork("k1", "k2", true))
        // 아트가 없던 결과(null)는 캐시하지 않고 다시 시도
        assertFalse(MediaSessionPolicy.canReuseArtwork("k1", "k1", false))
        assertFalse(MediaSessionPolicy.canReuseArtwork(null, "k1", false))
    }

    // ---------- 전송 명령 반영 확인 ----------

    @Test
    fun playPauseTookEffect_requiresPlayingFlagChange() {
        val before = TransportSnapshot(playing = true, title = "A", artist = "가수", position = 1000L)
        assertTrue(MediaSessionPolicy.playPauseTookEffect(before, before.copy(playing = false)))
        assertFalse(MediaSessionPolicy.playPauseTookEffect(before, before.copy(position = 1200L)))
    }

    @Test
    fun skipTookEffect_titleChangeOrPositionRewind() {
        val before = TransportSnapshot(playing = true, title = "A", artist = "가수", position = 120_000L)
        assertTrue(MediaSessionPolicy.skipTookEffect(before, before.copy(title = "B", position = 0L)))
        assertTrue(MediaSessionPolicy.skipTookEffect(before, before.copy(artist = "다른 가수")))
        assertTrue(MediaSessionPolicy.skipTookEffect(before, before.copy(position = 1_000L)))
        // 같은 곡 계속 재생(위치만 증가)이면 반영 안 된 것으로 봅니다.
        assertFalse(MediaSessionPolicy.skipTookEffect(before, before.copy(position = 121_500L)))
    }

    @Test
    fun candidateSelection_withMixedRealisticSessions_picksFreshPausedMusicOverStale() {
        val stale = cand(
            "stale", title = "나의 현재 상황", pkg = "com.other.podcast",
            state = PlaybackStates.PAUSED, index = 0, changedAt = 1_000L, art = false
        )
        val real = cand(
            "real", title = "우주 은행의 무한한 금고를 내 통장과 다이렉트", pkg = "com.music.player",
            state = PlaybackStates.PAUSED, index = 1, changedAt = 8_000L, art = true
        )
        val best = MediaSessionPolicy.selectBest(listOf(stale, real))
        assertNotNull(best)
        assertEquals("real", best?.tokenKey)
        assertEquals(MediaControlIcon.PLAY, MediaSessionPolicy.iconFor(MediaSessionPolicy.isPlayingState(best?.state)))
    }
}
