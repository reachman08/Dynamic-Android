package com.jihoon.dynamicisland

/**
 * v1.3.5: 영상 자동 숨김 판정을 위한 순수 Kotlin 분류기·정책.
 *
 * - Android API 를 전혀 쓰지 않는 순수 Kotlin 이라 JVM 단위 테스트로 그대로 검증합니다.
 * - 실제 감지 계층(MediaSession / 알림 / 선택적 UsageStats 포그라운드)은
 *   IslandNotificationListener · ForegroundAppMonitor · DynamicIslandService 가 담당하고,
 *   "무엇을 영상 앱으로 볼지"와 "지금 숨길지"는 모두 이 파일에서 결정합니다.
 */

/** 앱 분류 결과 */
enum class VideoAppKind {
    /** 영상 전용 앱 (YouTube·Netflix·XPlayer·MX Player·VLC·TikTok 등) — 재생 신호 또는 (선택) 포그라운드이면 숨김 */
    VIDEO_ONLY,
    /** 갤러리·사진 앱 — 동영상 재생 신호가 있을 때만 숨김 (사진 볼 때는 표시) */
    GALLERY,
    /** SNS 형 영상 앱 (Instagram·Facebook·Snapchat) — 재생 신호가 있을 때만 숨김 (피드 탐색 중에는 표시) */
    SOCIAL_VIDEO,
    /** 음악 전용 앱 — 어떤 조건에서도 영상 숨김을 발동하지 않음 */
    MUSIC_ONLY,
    /** 그 밖의 앱 */
    OTHER
}

/** 사용자가 직접 지정한 "항상 숨김" / "숨김 제외(항상 표시)" 패키지 */
data class VideoAppOverrides(
    val forceHide: Set<String> = emptySet(),
    val forceShow: Set<String> = emptySet()
)

/** 활성 MediaSession 하나의 재생 여부 요약 */
data class VideoSession(
    val packageName: String,
    val playing: Boolean
)

/** 리스너가 계산해 서비스에 전달하는 재생 존재 요약 */
data class PlaybackPresence(
    val videoPlaying: Boolean,
    val musicOnlyPlaying: Boolean
)

object VideoAppClassifier {

    /** 대표 영상 전용 앱 (v1.3.0 목록 + XPlayer·로컬 플레이어·갤러리 동영상 등) */
    val VIDEO_PACKAGES: Set<String> = setOf(
        // 글로벌 스트리밍·숏폼
        "com.google.android.youtube",
        "com.google.android.apps.youtube.kids",
        "com.google.android.youtube.tv",
        "com.google.android.youtube.tvkids",
        "com.google.android.youtube.tvunplugged",
        "com.google.android.videos",
        "com.netflix.mediaclient",
        "com.netflix.ninja",
        "com.disney.disneyplus",
        "com.amazon.avod.thirdpartyclient",
        "com.amazon.avod",
        "com.primevideo.android",
        "com.primevideo.android.ftv",
        "com.zhiliaoapp.musically",
        "com.zhiliaoapp.musically.go",
        "com.ss.android.ugc.trill",
        "com.ss.android.ugc.aweme",
        "tv.twitch.android.app",
        "tv.pluto.android",
        "com.plexapp.android",
        // 한국·일본
        "com.coupang.mobile.play",
        "kr.co.contentwavve.wavve",
        "com.tving.app",
        "com.frograms.watcha",
        "com.abema",
        "tv.abema",
        "com.abema.tv",
        "jp.co.unext.unext",
        // 로컬·파일 플레이어 (v1.3.5 추가: XPlayer video.player.videoplayer)
        "video.player.videoplayer",
        "org.videolan.vlc",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro",
        "com.kmplayer",
        "com.newin.nplayer.pro",
        "com.newin.nplayer",
        "is.xyz.mpv",
        "org.xbmc.kodi",
        "org.courville.nova",
        "com.mxtech.videoplayer",
        "com.miui.video",
        "com.miui.videoplayer",
        "com.samsung.android.video",
        "com.sec.android.app.videoplayer",
        "com.android.videoplayer",
        "com.coloros.video",
        "com.oplus.video",
        "com.vivo.video.player",
        "com.vivo.video",
        "com.huawei.himovie.pm",
        "com.huawei.himovie",
        "com.lge.videoplayer",
        "com.transsion.videoplayer",
        "com.mediacorp.videoplayer"
    )

    /** 갤러리·사진 앱 (동영상 재생 신호가 있을 때만 숨김) */
    val GALLERY_PACKAGES: Set<String> = setOf(
        "com.sec.android.gallery3d",
        "com.samsung.android.gallery3d",
        "com.google.android.apps.photos",
        "com.miui.gallery",
        "com.coloros.gallery3d",
        "com.oplus.gallery",
        "com.oneplus.gallery",
        "com.huawei.photos",
        "com.sonymobile.album",
        "com.motorola.gallery",
        "com.asus.gallery",
        "com.transsion.gallery",
        "com.android.gallery3d"
    )

    /** SNS 형 영상 앱 (재생 신호가 있을 때만 숨김) */
    val SOCIAL_VIDEO_PACKAGES: Set<String> = setOf(
        "com.instagram.android",
        "com.instagram.lite",
        "com.instagram.barcelona",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.snapchat.android"
    )

    /** 음악 전용 앱 — 절대 영상 숨김을 발동하지 않음 */
    val MUSIC_ONLY_PACKAGES: Set<String> = setOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.melon.app",
        "com.iloen.melon",
        "com.apple.android.music",
        "com.amazon.mp3",
        "com.samsung.android.music",
        "com.sec.android.app.music",
        "com.google.android.apps.music",
        "jp.co.awa",
        "jp.co.line.music",
        "com.pandora.android",
        "com.soundcloud.android",
        "com.aspiro.tidal",
        "com.deezer.android",
        "com.kt.musicgenie",
        "com.miui.player",
        "com.oppo.music",
        "com.coloros.music",
        "com.huawei.music",
        // v1.3.5 추가: Poweramp · AIMP · FLO · 팟캐스트
        "com.maxmpz.audioplayer",
        "com.aimp.player",
        "skplanet.musicmate",
        "com.bambuna.podcastaddict",
        "au.com.shiftyjelly.pocketcasts",
        "com.podcast.podcasts",
        "com.google.android.apps.podcasts"
    )

    /** 패키지명·앱 라벨에 있으면 영상 앱으로 보는 조각 (정규화 후 부분 일치) */
    private val VIDEO_KEYWORDS = listOf(
        "videoplayer", "video", "player", "movie", "cinema", "film", "vod", "tube",
        "동영상", "비디오", "영상", "動画", "映画", "ビデオ", "视频", "播放"
    )

    /** 갤러리·사진 조각 (재생 신호가 있을 때만 숨김) */
    private val GALLERY_KEYWORDS = listOf("gallery", "갤러리", "ギャラリー", "photos", "相册")

    /** 음악·오디오 조각 — 영상 키워드보다 우선해 음악 앱 오탐을 막음 */
    private val MUSIC_KEYWORDS = listOf(
        "music", "audio", "podcast", "radio", "sound", "mp3",
        "뮤직", "음악", "ミュージック", "音楽", "song"
    )

    /** 영상이 아닌 기능(회의·편집·녹화·변환 등)을 뜻하는 조각 */
    private val NON_VIDEO_KEYWORDS = listOf(
        "meeting", "zoom", "teams", "webex", "videocall", "videochat", "conference",
        "editor", "maker", "recorder", "converter", "compressor", "downloader",
        "cutter", "trimmer", "wallpaper", "filmora"
    )

    /** 소문자로 바꾸고 구분자(. _ - : 공백)를 지워 비교하기 쉽게 만듭니다. */
    fun normalize(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        val sb = StringBuilder(value.length)
        for (ch in value) {
            if (ch == '_' || ch == '-' || ch == ' ' || ch == '.' || ch == ':' || ch == '\n' || ch == '(' || ch == ')') continue
            sb.append(ch.lowercaseChar())
        }
        return sb.toString()
    }

    /**
     * 패키지명(+앱 라벨)으로 영상 앱 종류를 판정합니다.
     * 우선순위: 사용자 숨김 제외 → 사용자 항상 숨김 → 정적 목록 → 음악 키워드 → 비영상 키워드 → 갤러리 → 영상 키워드.
     */
    fun classify(
        pkg: String?,
        appLabel: String? = null,
        overrides: VideoAppOverrides = VideoAppOverrides()
    ): VideoAppKind {
        if (pkg.isNullOrBlank()) return VideoAppKind.OTHER
        val p = pkg.lowercase()
        if (p in overrides.forceShow) return VideoAppKind.OTHER
        if (p in overrides.forceHide) return VideoAppKind.VIDEO_ONLY

        if (p in MUSIC_ONLY_PACKAGES) return VideoAppKind.MUSIC_ONLY
        if (p in VIDEO_PACKAGES) return VideoAppKind.VIDEO_ONLY
        if (p in GALLERY_PACKAGES) return VideoAppKind.GALLERY
        if (p in SOCIAL_VIDEO_PACKAGES) return VideoAppKind.SOCIAL_VIDEO

        val np = normalize(p)
        val nl = normalize(appLabel)
        val hasMusic = MUSIC_KEYWORDS.any { np.contains(it) || nl.contains(it) }
        if (hasMusic) return VideoAppKind.MUSIC_ONLY
        val hasNonVideo = NON_VIDEO_KEYWORDS.any { np.contains(it) || nl.contains(it) }
        if (hasNonVideo) return VideoAppKind.OTHER
        if (GALLERY_KEYWORDS.any { np.contains(it) || nl.contains(it) }) return VideoAppKind.GALLERY
        if (VIDEO_KEYWORDS.any { np.contains(it) || nl.contains(it) }) return VideoAppKind.VIDEO_ONLY
        return VideoAppKind.OTHER
    }

    /** 재생 세션·알림 신호만으로 숨김을 발동할 수 있는 종류인지 (음악 전용·기타 제외) */
    fun isVideoEvidenceKind(kind: VideoAppKind): Boolean =
        kind == VideoAppKind.VIDEO_ONLY || kind == VideoAppKind.GALLERY || kind == VideoAppKind.SOCIAL_VIDEO

    /** 포그라운드라는 이유만으로 숨겨도 되는 "영상 전용" 앱인지 */
    fun isForegroundHideKind(kind: VideoAppKind): Boolean = kind == VideoAppKind.VIDEO_ONLY
}

object VideoPlaybackPolicy {

    /**
     * 활성 MediaSession 목록 + 알림 재생 신호 → 서비스가 쓰는 재생 존재 요약.
     * - videoPlaying: 영상 검증 가능 앱(VIDEO_ONLY/GALLERY/SOCIAL_VIDEO)의 재생 세션 또는 알림 재생 신호가 하나라도 있음.
     *   MediaSession 의 PLAYING 상태는 볼륨(음소거)·화면 방향(세로)과 무관하므로 음소거 세로 영상도 잡힙니다.
     * - musicOnlyPlaying: 재생 중인 세션이 하나 이상 있고 전부 음악 전용 앱일 때만 true.
     */
    fun computePresence(
        sessions: List<VideoSession>,
        notificationPlayingPackages: Set<String>,
        kindOf: (String) -> VideoAppKind
    ): PlaybackPresence {
        fun kind(pkg: String): VideoAppKind = try {
            kindOf(pkg)
        } catch (_: Exception) {
            VideoAppKind.OTHER
        }
        var videoPlaying = false
        for (s in sessions) {
            if (s.playing && VideoAppClassifier.isVideoEvidenceKind(kind(s.packageName))) {
                videoPlaying = true
                break
            }
        }
        if (!videoPlaying) {
            for (pkg in notificationPlayingPackages) {
                if (VideoAppClassifier.isVideoEvidenceKind(kind(pkg))) {
                    videoPlaying = true
                    break
                }
            }
        }
        val playingSessions = sessions.filter { it.playing }
        val musicOnlyPlaying = playingSessions.isNotEmpty() && playingSessions.all { kind(it.packageName) == VideoAppKind.MUSIC_ONLY }
        return PlaybackPresence(videoPlaying, musicOnlyPlaying)
    }

    /**
     * 지금 아일랜드를 숨겨야 하는지 (영상 자동 숨김).
     * 1) 영상 재생 신호(세션/알림) → 숨김 (가로·세로, 음소거 무관)
     * 2) 선택적 UsageStats 정밀 감지에서 영상 "전용" 앱이 포그라운드 → 숨김
     * 3) 가로 모드 규칙 (기존 v1.3.0 동작 유지, 음악 전용만 재생 중이면 예외)
     */
    fun videoHideActive(
        autoHideInVideo: Boolean,
        autoHideInLandscape: Boolean,
        landscape: Boolean,
        videoPlaying: Boolean,
        musicOnlyPlaying: Boolean,
        foregroundKind: VideoAppKind?
    ): Boolean {
        if (!autoHideInVideo) return false
        if (videoPlaying) return true
        if (foregroundKind != null && VideoAppClassifier.isForegroundHideKind(foregroundKind)) return true
        if (!autoHideInLandscape || !landscape) return false
        if (musicOnlyPlaying && !videoPlaying) return false
        return true
    }
}
