package com.jihoon.dynamicisland

/**
 * v1.3.0: 앱/이벤트 카테고리별 고유 아일랜드 모양(모프 프로필) 정의.
 *
 * 참고 영상의 패턴처럼 카테고리마다 컴팩트 형태·확장 크기·모서리 반경·강조 색·글로우·링/체크 장식·
 * 스프링 강도가 다릅니다. 모든 그리기는 IslandMorphLayout.dispatchDraw(Canvas) 위에서
 * requestLayout 없이(invalidate 만) 처리됩니다.
 */
enum class IslandProfileType {
    IDLE,
    MUSIC,
    NAVIGATION,
    MESSAGING,
    AI_APP,
    TIMER,
    BATTERY,
    SYSTEM_EVENT,
    CALL,
    TRANSFER,
    RINGER_MODE,
    BLUETOOTH,
    ALARM_CALENDAR,
    POWER_SAVE
}

/**
 * 한 프로필의 모프 사양(dp 단위). -1f 는 "기본값 사용" 을 뜻합니다.
 */
data class IslandMorphSpec(
    val accent: Int,
    /** 0 이하 = 기본 컴팩트 너비(스케일 반영) 사용 */
    val compactWidthDp: Float = -1f,
    /** 0 이하 = 기본 컴팩트 두께(사용자 두께 슬라이더) 사용 */
    val compactHeightDp: Float = -1f,
    /** 0 미만 = 알약(높이/2) 사용 */
    val compactRadiusDp: Float = -1f,
    /** 0 이하 = 기본 확장 너비 사용 */
    val expandedWidthDp: Float = -1f,
    val expandedHeightDp: Float = 96f,
    val expandedRadiusDp: Float = 26f,
    /** 펼침 스프링(오버슈트) 강도 */
    val overshoot: Float = 0.85f,
    val expandDurationMs: Long = 380L,
    val collapseDurationMs: Long = 320L,
    /** 내부 테두리 글로우 표시 */
    val glow: Boolean = false,
    /** 숨쉬는 네온 글로우 펄스 */
    val glowPulse: Boolean = false,
    /** 진행률 링/아크 표시 */
    val ring: Boolean = false,
    /** 체크마크 드로잉(완료/인증) */
    val check: Boolean = false
)

object IslandMorphProfiles {

    fun spec(type: IslandProfileType, lowBattery: Boolean = false, charging: Boolean = false): IslandMorphSpec =
        when (type) {
            IslandProfileType.IDLE -> IslandMorphSpec(
                accent = 0xFF4DA3FF.toInt()
            )

            IslandProfileType.MUSIC -> IslandMorphSpec(
                accent = 0xFF7AA2FF.toInt(),
                expandedHeightDp = 148f,
                expandedRadiusDp = 26f,
                overshoot = 0.85f
            )

            IslandProfileType.NAVIGATION -> IslandMorphSpec(
                accent = 0xFF30D158.toInt(),
                compactWidthDp = 168f,
                compactHeightDp = 28f,
                compactRadiusDp = 14f,
                expandedHeightDp = 88f,
                expandedRadiusDp = 24f,
                overshoot = 0.55f,
                glow = true
            )

            IslandProfileType.MESSAGING -> IslandMorphSpec(
                accent = 0xFF4DA3FF.toInt(),
                expandedHeightDp = 112f,
                expandedRadiusDp = 28f,
                overshoot = 1.05f,
                glow = true
            )

            IslandProfileType.AI_APP -> IslandMorphSpec(
                accent = 0xFF34C759.toInt(),
                compactWidthDp = 46f,
                compactHeightDp = 46f,
                compactRadiusDp = 16f,
                expandedHeightDp = 112f,
                expandedRadiusDp = 28f,
                overshoot = 0.80f,
                glow = true,
                glowPulse = true
            )

            IslandProfileType.TIMER -> IslandMorphSpec(
                accent = 0xFFFF9F0A.toInt(),
                compactWidthDp = 64f,
                compactHeightDp = 64f,
                compactRadiusDp = 22f,
                expandedHeightDp = 96f,
                expandedRadiusDp = 26f,
                overshoot = 0.70f,
                glow = true,
                glowPulse = true,
                ring = true
            )

            IslandProfileType.BATTERY -> if (lowBattery) {
                IslandMorphSpec(
                    accent = 0xFFFF453A.toInt(),
                    compactWidthDp = 232f,
                    compactHeightDp = 30f,
                    compactRadiusDp = 15f,
                    overshoot = 0.60f,
                    glow = true,
                    ring = true
                )
            } else {
                IslandMorphSpec(
                    accent = 0xFF30D158.toInt(),
                    compactWidthDp = 98f,
                    compactHeightDp = 32f,
                    compactRadiusDp = 16f,
                    overshoot = 0.90f,
                    glow = true,
                    ring = true
                )
            }

            IslandProfileType.SYSTEM_EVENT -> IslandMorphSpec(
                accent = 0xFF30D158.toInt(),
                compactWidthDp = 56f,
                compactHeightDp = 56f,
                compactRadiusDp = 18f,
                expandedHeightDp = 96f,
                expandedRadiusDp = 26f,
                overshoot = 0.70f,
                glow = true,
                check = true
            )

            IslandProfileType.CALL -> IslandMorphSpec(
                accent = 0xFF34C759.toInt(),
                compactWidthDp = 132f,
                compactHeightDp = -1f,
                expandedHeightDp = 96f,
                expandedRadiusDp = 26f,
                overshoot = 0.90f,
                glow = true
            )

            IslandProfileType.TRANSFER -> IslandMorphSpec(
                accent = 0xFF30D158.toInt(),
                compactWidthDp = 60f,
                compactHeightDp = 60f,
                compactRadiusDp = 18f,
                expandedHeightDp = 96f,
                expandedRadiusDp = 24f,
                overshoot = 0.65f,
                glow = true,
                ring = true
            )

            IslandProfileType.RINGER_MODE -> IslandMorphSpec(
                accent = 0xFFFF9F0A.toInt(),
                compactWidthDp = 176f,
                compactHeightDp = 27f,
                compactRadiusDp = 13f,
                overshoot = 0.50f,
                glow = true
            )

            IslandProfileType.BLUETOOTH -> IslandMorphSpec(
                accent = 0xFF32ADE6.toInt(),
                compactWidthDp = 232f,
                compactHeightDp = 28f,
                compactRadiusDp = 14f,
                overshoot = 0.55f,
                glow = true,
                glowPulse = true
            )

            IslandProfileType.ALARM_CALENDAR -> IslandMorphSpec(
                accent = 0xFFFF9F0A.toInt(),
                compactWidthDp = 252f,
                compactHeightDp = 28f,
                compactRadiusDp = 14f,
                overshoot = 0.55f,
                glow = true
            )

            IslandProfileType.POWER_SAVE -> IslandMorphSpec(
                accent = 0xFFF5D90A.toInt(),
                compactWidthDp = 200f,
                compactHeightDp = 27f,
                compactRadiusDp = 13f,
                overshoot = 0.50f,
                glow = true
            )
        }

    fun iconRes(type: IslandProfileType): Int = when (type) {
        IslandProfileType.IDLE -> R.drawable.ic_music_note
        IslandProfileType.MUSIC -> R.drawable.ic_music_note
        IslandProfileType.NAVIGATION -> R.drawable.ic_navigation
        IslandProfileType.MESSAGING -> R.drawable.ic_chat
        IslandProfileType.AI_APP -> R.drawable.ic_chat
        IslandProfileType.TIMER -> R.drawable.ic_timer
        IslandProfileType.BATTERY -> R.drawable.ic_bolt
        IslandProfileType.SYSTEM_EVENT -> R.drawable.ic_check
        IslandProfileType.CALL -> R.drawable.ic_call
        IslandProfileType.TRANSFER -> R.drawable.ic_download
        IslandProfileType.RINGER_MODE -> R.drawable.ic_bell
        IslandProfileType.BLUETOOTH -> R.drawable.ic_bluetooth
        IslandProfileType.ALARM_CALENDAR -> R.drawable.ic_alarm
        IslandProfileType.POWER_SAVE -> R.drawable.ic_battery_alert
    }

    fun isTimerEnabled() = true
}

/**
 * v1.3.0 영상 자동 숨김·카테고리 판별에 쓰는 패키지 목록.
 */
object IslandProfiles {

    /** 주요 영상 앱 (재생 중이면 알약 숨김) */
    val VIDEO_PACKAGES: Set<String> = setOf(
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
        "com.instagram.android",
        "com.instagram.lite",
        "com.instagram.barcelona",
        "tv.twitch.android.app",
        "com.coupang.mobile.play",
        "kr.co.contentwavve.wavve",
        "com.tving.app",
        "com.frograms.watcha",
        "com.abema",
        "tv.abema",
        "com.abema.tv",
        "jp.co.unext.unext",
        "org.videolan.vlc",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro",
        "com.samsung.android.video",
        "com.android.videoplayer",
        "com.kmplayer",
        "com.miui.video",
        "tv.pluto.android",
        "com.plexapp.android",
        "com.huawei.himovie.pm"
    )

    /** 음악 전용 앱 (화면 위에서 숨기지 않음, 가로 모드에서도 예외) */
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
        "com.huawei.music"
    )

    /** 내비게이션/지도 앱 */
    val NAV_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.maps",
        "com.google.android.apps.mapslite",
        "net.daum.android.map",
        "com.skt.tmap.ku",
        "com.nhn.android.nmap",
        "com.nhn.android.nmap.lite",
        "com.waze",
        "com.sygic.aura",
        "com.navitime.increment",
        "jp.co.yahoo.android.apps.navi"
    )

    /** 캘린더 앱 */
    val CALENDAR_PACKAGES: Set<String> = setOf(
        "com.google.android.calendar",
        "com.samsung.android.calendar",
        "com.android.calendar",
        "com.appgenix.bizcal"
    )

    /** 시계/타이머 앱 */
    val TIMER_PACKAGES: Set<String> = setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.samsung.android.app.clockpack",
        "com.coloros.alarmclock",
        "com.oneplus.deskclock",
        "com.miui.clock",
        "com.huawei.deskclock"
    )

    /** 통화 알림을 올리는 앱 */
    val CALL_PACKAGES: Set<String> = setOf(
        "com.android.server.telecom",
        "com.samsung.android.dialer",
        "com.google.android.dialer",
        "com.android.dialer",
        "jp.naver.line.android",
        "com.kakao.talk",
        "com.whatsapp",
        "org.telegram.messenger",
        "com.skype.raider",
        "com.facebook.orca",
        "com.microsoft.teams",
        "us.zoom.videomeetings",
        "com.discord"
    )

    /** 시스템 확인/완료/보안 알림을 올리는 앱 */
    val SYSTEM_PACKAGES: Set<String> = setOf(
        "com.google.android.gms",
        "com.google.android.apps.authenticator2",
        "com.android.settings",
        "com.samsung.android.smartswitch",
        "com.google.android.apps.restore",
        "com.android.systemui"
    )

    val AI_BRANDS: Set<NotifBrand> = setOf(
        NotifBrand.PICKLE,
        NotifBrand.MUSE,
        NotifBrand.GEMINI,
        NotifBrand.CHATGPT,
        NotifBrand.CLAUDE,
        NotifBrand.PERPLEXITY
    )

    fun isVideoPackage(pkg: String?): Boolean = pkg != null && pkg in VIDEO_PACKAGES
    fun isMusicOnlyPackage(pkg: String?): Boolean = pkg != null && pkg in MUSIC_ONLY_PACKAGES
    fun isNavPackage(pkg: String?): Boolean = pkg != null && pkg in NAV_PACKAGES
    fun isCalendarPackage(pkg: String?): Boolean = pkg != null && pkg in CALENDAR_PACKAGES
    fun isTimerPackage(pkg: String?): Boolean = pkg != null && pkg in TIMER_PACKAGES
    fun isCallPackage(pkg: String?): Boolean = pkg != null && pkg in CALL_PACKAGES
    fun isSystemPackage(pkg: String?): Boolean = pkg != null && pkg in SYSTEM_PACKAGES
}
