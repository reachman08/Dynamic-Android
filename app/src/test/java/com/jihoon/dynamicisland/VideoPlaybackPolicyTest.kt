package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.5: 영상 자동 숨김 정책(순수 Kotlin) JVM 단위 테스트.
 * - 음소거·세로 영상(세션 PLAYING) → HIDDEN
 * - XPlayer 등 로컬 플레이어 알림/포그라운드 → HIDDEN
 * - 음악 전용 앱만 재생(가로 포함) → VISIBLE
 * - 갤러리 사진(재생 신호 없음) → VISIBLE, 갤러리 동영상 재생 → HIDDEN
 */
class VideoPlaybackPolicyTest {

    private val labels = mapOf(
        "video.player.videoplayer" to "XPlayer",
        "com.mxtech.videoplayer.ad" to "MX Player",
        "org.videolan.vlc" to "VLC",
        "com.google.android.youtube" to "YouTube",
        "com.netflix.mediaclient" to "Netflix",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.sec.android.gallery3d" to "Gallery",
        "com.instagram.android" to "Instagram",
        "com.spotify.music" to "Spotify",
        "com.google.android.apps.youtube.music" to "YouTube Music",
        "com.samsung.android.music" to "Samsung Music",
        "com.maxmpz.audioplayer" to "Poweramp",
        "skplanet.musicmate" to "FLO",
        "com.example.videoplayer" to "Video Player"
    )

    private fun kindOf(pkg: String, o: VideoAppOverrides = VideoAppOverrides()): VideoAppKind =
        VideoAppClassifier.classify(pkg, labels[pkg], o)

    private fun hide(
        sessions: List<VideoSession> = emptyList(),
        notif: Set<String> = emptySet(),
        foregroundKind: VideoAppKind? = null,
        landscape: Boolean = false,
        autoHideInVideo: Boolean = true,
        autoHideInLandscape: Boolean = true,
        o: VideoAppOverrides = VideoAppOverrides()
    ): Boolean {
        val p = VideoPlaybackPolicy.computePresence(sessions, notif) { kindOf(it, o) }
        return VideoPlaybackPolicy.videoHideActive(
            autoHideInVideo = autoHideInVideo,
            autoHideInLandscape = autoHideInLandscape,
            landscape = landscape,
            videoPlaying = p.videoPlaying,
            musicOnlyPlaying = p.musicOnlyPlaying,
            foregroundKind = foregroundKind
        )
    }

    // ---------- 음소거 · 세로 영상 (사용자 스크린샷 상황) ----------

    @Test
    fun xplayer_mutedPortrait_playingSession_isHidden() {
        // 세로(landscape=false) + 음소거(세션 상태는 볼륨과 무관) → 세션만으로 HIDDEN
        val sessions = listOf(VideoSession("video.player.videoplayer", playing = true))
        val p = VideoPlaybackPolicy.computePresence(sessions, emptySet()) { kindOf(it) }
        assertTrue(p.videoPlaying)
        assertFalse(p.musicOnlyPlaying)
        assertTrue(hide(sessions = sessions, landscape = false))
    }

    @Test
    fun xplayer_notificationSignalWithoutSession_isHidden() {
        // MediaSession 없이 알림 재생 신호만 있어도 HIDDEN (세로·음소거 무관)
        assertTrue(hide(notif = setOf("video.player.videoplayer"), landscape = false))
    }

    @Test
    fun xplayer_foregroundOnly_isHidden() {
        // UsageStats 정밀 감지: 영상 전용 앱이 포그라운드이면 세로·무음·세션 없음도 HIDDEN
        assertTrue(hide(foregroundKind = kindOf("video.player.videoplayer"), landscape = false))
    }

    @Test
    fun localPlayers_mutedPortrait_areHidden() {
        for (pkg in listOf("com.mxtech.videoplayer.ad", "org.videolan.vlc", "com.example.videoplayer")) {
            assertTrue(pkg, hide(sessions = listOf(VideoSession(pkg, true)), landscape = false))
            assertTrue(pkg, hide(notif = setOf(pkg), landscape = false))
            assertTrue(pkg, hide(foregroundKind = kindOf(pkg), landscape = false))
        }
    }

    @Test
    fun streamingApps_playingPortrait_areHidden() {
        for (pkg in listOf(
            "com.google.android.youtube",
            "com.netflix.mediaclient",
            "com.zhiliaoapp.musically",
            "com.instagram.android"
        )) {
            assertTrue(pkg, hide(sessions = listOf(VideoSession(pkg, true)), landscape = false))
        }
    }

    // ---------- 음악 전용 앱 오탐 방지 ----------

    @Test
    fun musicOnlyApps_neverHide() {
        for (pkg in listOf(
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "com.samsung.android.music",
            "com.maxmpz.audioplayer",
            "skplanet.musicmate"
        )) {
            val sessions = listOf(VideoSession(pkg, true))
            val p = VideoPlaybackPolicy.computePresence(sessions, emptySet()) { kindOf(it) }
            assertFalse(pkg, p.videoPlaying)
            assertTrue(pkg, p.musicOnlyPlaying)
            // 세로: 당연히 VISIBLE, 가로여도 음악만 재생 중이면 VISIBLE
            assertFalse(pkg, hide(sessions = sessions, landscape = false))
            assertFalse(pkg, hide(sessions = sessions, landscape = true))
            // 음악 앱은 알림/포그라운드로도 절대 숨기지 않음
            assertFalse(pkg, hide(notif = setOf(pkg), landscape = false))
            assertFalse(pkg, hide(foregroundKind = kindOf(pkg), landscape = false))
        }
    }

    @Test
    fun musicPlusVideoPlaying_isHidden() {
        val sessions = listOf(
            VideoSession("com.spotify.music", true),
            VideoSession("video.player.videoplayer", true)
        )
        val p = VideoPlaybackPolicy.computePresence(sessions, emptySet()) { kindOf(it) }
        assertTrue(p.videoPlaying)
        assertFalse(p.musicOnlyPlaying)
        assertTrue(hide(sessions = sessions, landscape = false))
    }

    // ---------- 갤러리(사진 vs 동영상) ----------

    @Test
    fun gallery_photoViewingIsVisible_videoPlaybackIsHidden() {
        val g = "com.sec.android.gallery3d"
        // 사진만 볼 때: 재생 신호 없음 + 포그라운드 갤러리 → VISIBLE (세로)
        assertFalse(hide(foregroundKind = kindOf(g), landscape = false))
        // 갤러리 동영상 재생(세션이 PLAYING) → HIDDEN (세로)
        assertTrue(hide(sessions = listOf(VideoSession(g, true)), landscape = false))
        // 갤러리 동영상 알림 재생 신호 → HIDDEN
        assertTrue(hide(notif = setOf(g), landscape = false))
    }

    @Test
    fun pausedVideo_isVisible() {
        // 세션이 PAUSED(playing=false), 알림 신호 없음 → VISIBLE
        val sessions = listOf(VideoSession("video.player.videoplayer", playing = false))
        val p = VideoPlaybackPolicy.computePresence(sessions, emptySet()) { kindOf(it) }
        assertFalse(p.videoPlaying)
        assertFalse(p.musicOnlyPlaying)
        assertFalse(hide(sessions = sessions, landscape = false))
    }

    // ---------- 가로 모드 규칙(기존 v1.3.0 유지) ----------

    @Test
    fun landscape_rule_preserved() {
        // 가로 + 아무 재생 없음 → HIDDEN (기존 동작)
        assertTrue(hide(landscape = true))
        // 가로 + 가로 자동 숨김 OFF → VISIBLE
        assertFalse(hide(landscape = true, autoHideInLandscape = false))
        // 세로 + 아무 것도 없음 → VISIBLE
        assertFalse(hide(landscape = false))
        // 영상 자동 숨김 마스터 OFF → 전부 VISIBLE
        assertFalse(hide(sessions = listOf(VideoSession("video.player.videoplayer", true)), landscape = true, autoHideInVideo = false))
    }

    @Test
    fun userOverrides_inPolicy() {
        val excludeYouTube = VideoAppOverrides(forceShow = setOf("com.google.android.youtube"))
        // 숨김 제외: YouTube 재생 세션이 있어도 세로에서는 VISIBLE
        assertFalse(hide(sessions = listOf(VideoSession("com.google.android.youtube", true)), o = excludeYouTube))
        val forceHideCustom = VideoAppOverrides(forceHide = setOf("com.example.customapp"))
        // 항상 숨김: 목록에 없던 앱도 세션 재생 → HIDDEN
        assertTrue(hide(sessions = listOf(VideoSession("com.example.customapp", true)), o = forceHideCustom))
    }
}
