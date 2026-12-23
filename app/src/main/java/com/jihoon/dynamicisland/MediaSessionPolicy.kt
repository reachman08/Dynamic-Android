package com.jihoon.dynamicisland

/**
 * v1.3.11: 음악 미니플레이어 미디어 세션 정책 (순수 Kotlin — JVM 단위 테스트 대상, Android import 없음).
 *
 * 실기기 버그(실제 플레이어는 일시정지 ▶ + 새 곡·앨범아트인데 아일랜드는 이전 곡·회색 ♪·⏸ 로 고착,
 * 버튼 무반응)를 고치기 위한 순수 규칙:
 *  - 세션 선택: 상태 우선순위(PLAYING > BUFFERING > PAUSED > ... > STOPPED > NONE) →
 *              마지막 변경 시각(최신) → 활성 목록 순서(Android 는 최근 활성 세션이 앞) → 아트 유무.
 *    (이전 코드는 맵 순서에서 첫 PLAYING/BUFFERING, 없으면 첫 제목 세션을 골라 오래된 일시정지 세션이 이겼습니다.)
 *  - 재생/일시정지 아이콘: 재생 중(PLAYING/BUFFERING)이면 ⏸(PAUSE), 그 외에는 ▶(PLAY).
 *  - 토글 동작: 스냅샷이 아니라 라이브 상태 기준 — 재생 중이면 pause, 아니면 play.
 *  - 아트 캐시 키: 패키지·제목·아티스트·URI·인라인 비트맵 유무를 모두 포함.
 *  - 전송 명령 반영 확인: play/pause 는 재생 여부 변화, next/prev 는 제목·아티스트 변경이나 위치 되감김.
 */
enum class MediaControlIcon { PLAY, PAUSE }

enum class MediaPlayPauseAction { PLAY, PAUSE }

/** PlaybackState.STATE_* 값과 동일한 상수 (Android import 없이 쓰기 위해 값으로 맞춤) */
object PlaybackStates {
    const val NONE = 0
    const val STOPPED = 1
    const val PAUSED = 2
    const val PLAYING = 3
    const val FAST_FORWARDING = 4
    const val REWINDING = 5
    const val BUFFERING = 6
    const val ERROR = 7
    const val CONNECTING = 8
    const val SKIPPING_TO_PREVIOUS = 9
    const val SKIPPING_TO_NEXT = 10
    const val SKIPPING_TO_QUEUE_ITEM = 11
}

/** 후보 세션 하나를 정책에 넘기기 위한 요약 */
data class MediaSessionCandidate(
    val tokenKey: String,
    val packageName: String,
    val title: String,
    val artist: String,
    val state: Int?,
    val listIndex: Int,
    /** 이 세션의 상태/메타데이터가 마지막으로 바뀐 시각 (elapsedRealtime ms, 0 = 모름) */
    val lastChangedAtMs: Long = 0L,
    val hasArtwork: Boolean = false
)

/** 전송 명령 전/후 비교용 스냅샷 */
data class TransportSnapshot(
    val playing: Boolean,
    val title: String,
    val artist: String,
    val position: Long
)

object MediaSessionPolicy {

    fun isPlayingState(state: Int?): Boolean =
        state == PlaybackStates.PLAYING || state == PlaybackStates.BUFFERING

    /** 상태 우선순위 점수. 클수록 표시 대상으로 우선. */
    fun statePriority(state: Int?): Int = when (state) {
        PlaybackStates.PLAYING -> 60
        PlaybackStates.BUFFERING -> 50
        PlaybackStates.PAUSED -> 40
        PlaybackStates.FAST_FORWARDING,
        PlaybackStates.REWINDING,
        PlaybackStates.SKIPPING_TO_PREVIOUS,
        PlaybackStates.SKIPPING_TO_NEXT,
        PlaybackStates.SKIPPING_TO_QUEUE_ITEM -> 30
        PlaybackStates.CONNECTING -> 20
        PlaybackStates.STOPPED -> 10
        else -> 0 // NONE, ERROR, null
    }

    /** 표시할 세션 한 개 선택. 제목이 빈 세션은 제외. 후보가 없으면 null. */
    fun selectBest(candidates: List<MediaSessionCandidate>): MediaSessionCandidate? =
        candidates
            .filter { it.title.isNotBlank() }
            .sortedWith(
                compareByDescending<MediaSessionCandidate> { statePriority(it.state) }
                    .thenByDescending { it.lastChangedAtMs }
                    .thenBy { it.listIndex }
                    .thenByDescending { it.hasArtwork }
                    .thenBy { it.tokenKey }
            )
            .firstOrNull()

    /** 재생 중이면 일시정지 아이콘(⏸), 아니면 재생 아이콘(▶). */
    fun iconFor(isPlaying: Boolean): MediaControlIcon =
        if (isPlaying) MediaControlIcon.PAUSE else MediaControlIcon.PLAY

    /** 재생/일시정지 버튼을 눌렀을 때 할 동작 — 현재 재생 중이면 PAUSE, 아니면 PLAY. */
    fun actionForPlayPause(liveState: Int?, fallbackIsPlaying: Boolean): MediaPlayPauseAction {
        val playing = if (liveState != null) isPlayingState(liveState) else fallbackIsPlaying
        return if (playing) MediaPlayPauseAction.PAUSE else MediaPlayPauseAction.PLAY
    }

    /** 아트워크 캐시 키 — 패키지·곡 정보·URI·인라인 비트맵 유무를 모두 포함해 다른 앱/곡 캐시를 재사용하지 않습니다. */
    fun artKey(
        packageName: String,
        title: String,
        artist: String,
        albumArtUri: String?,
        artUri: String?,
        displayIconUri: String?,
        inlineBitmap: Boolean
    ): String = buildString {
        append(packageName).append('|')
        append(title).append('|')
        append(artist).append('|')
        append(albumArtUri ?: "").append('|')
        append(artUri ?: "").append('|')
        append(displayIconUri ?: "").append('|')
        append(if (inlineBitmap) '1' else '0')
    }

    /** 이전에 캐시한 아트를 다시 쓸 수 있는지 — 같은 키이고 실제 아트가 있을 때만 재사용(없던 아트는 다시 시도). */
    fun canReuseArtwork(cachedKey: String?, cachedArtKey: String, cachedArtPresent: Boolean): Boolean =
        cachedArtPresent && cachedKey == cachedArtKey

    /** play/pause 명령이 반영됐는지: 재생 여부가 바뀌었으면 성공. */
    fun playPauseTookEffect(before: TransportSnapshot, after: TransportSnapshot): Boolean =
        before.playing != after.playing

    /** next/prev 명령이 반영됐는지: 곡 정보가 바뀌었거나 재생 위치가 뒤로 되감겼으면 성공. */
    fun skipTookEffect(before: TransportSnapshot, after: TransportSnapshot): Boolean {
        if (before.title != after.title || before.artist != after.artist) return true
        return after.position + 1500L < before.position
    }
}
