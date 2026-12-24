package com.jihoon.dynamicisland

import android.app.PendingIntent
import android.graphics.Bitmap
import android.media.session.MediaController

/** 알림 배지·테두리에 쓰는 앱별 포인트 색 */
object IslandColors {
    const val LINE = 0xFF06C755.toInt()
    const val KAKAO = 0xFFFEE500.toInt()
    const val INSTAGRAM = 0xFFE1306C.toInt()
    const val EMAIL = 0xFFEA4335.toInt()
    const val DEFAULT = 0xFF4DA3FF.toInt()

    // v1.1.0: AI 비서 · 메신저 · SNS 브랜드 색
    const val PICKLE = 0xFF34C759.toInt()
    const val MUSE = 0xFF8B5CF6.toInt()
    const val GEMINI = 0xFF4285F4.toInt()
    const val CHATGPT = 0xFF10A37F.toInt()
    const val CLAUDE = 0xFFD97757.toInt()
    const val PERPLEXITY = 0xFF20B2AA.toInt()
    const val YOUTUBE = 0xFFFF0000.toInt()
    const val X = 0xFF1DA1F2.toInt()
    const val WHATSAPP = 0xFF25D366.toInt()
    const val TELEGRAM = 0xFF26A5E4.toInt()
    const val DISCORD = 0xFF5865F2.toInt()
    const val SLACK = 0xFF4A154B.toInt()
    const val LINE_WORKS = 0xFF00C73C.toInt()
}

/** v1.1.0 에서 추가한 브랜드별 배지 색과 표시 이름 문자열 리소스 */
enum class NotifBrand(val accent: Int, val labelRes: Int) {
    PICKLE(IslandColors.PICKLE, R.string.app_name_pickle),
    MUSE(IslandColors.MUSE, R.string.app_name_muse),
    GEMINI(IslandColors.GEMINI, R.string.app_name_gemini),
    CHATGPT(IslandColors.CHATGPT, R.string.app_name_chatgpt),
    CLAUDE(IslandColors.CLAUDE, R.string.app_name_claude),
    PERPLEXITY(IslandColors.PERPLEXITY, R.string.app_name_perplexity),
    YOUTUBE(IslandColors.YOUTUBE, R.string.app_name_youtube),
    X(IslandColors.X, R.string.app_name_x),
    WHATSAPP(IslandColors.WHATSAPP, R.string.app_name_whatsapp),
    TELEGRAM(IslandColors.TELEGRAM, R.string.app_name_telegram),
    DISCORD(IslandColors.DISCORD, R.string.app_name_discord),
    SLACK(IslandColors.SLACK, R.string.app_name_slack),
    LINE_WORKS(IslandColors.LINE_WORKS, R.string.app_name_lineworks)
}

/**
 * 알림을 보낸 앱의 패키지 이름과 표시 이름(라벨)으로 브랜드를 찾습니다.
 * - 정확한 패키지 이름을 먼저 보고,
 * - Pickle · Muse · Gemini 는 패키지/라벨에 이름이 들어 있으면(대소문자 무시) 찾습니다.
 */
object NotifBrands {
    fun match(pkg: String, label: String): NotifBrand? {
        val p = pkg.lowercase()
        val l = label.lowercase()

        // 1) 패키지 이름으로 정확히 아는 앱
        when {
            p == "com.google.android.apps.bard" -> return NotifBrand.GEMINI
            p == "com.openai.chatgpt" -> return NotifBrand.CHATGPT
            p == "com.anthropic.claude" -> return NotifBrand.CLAUDE
            p == "ai.perplexity.app.android" -> return NotifBrand.PERPLEXITY
            p == "com.google.android.youtube" -> return NotifBrand.YOUTUBE
            p == "com.twitter.android" -> return NotifBrand.X
            p == "com.whatsapp" || p.startsWith("com.whatsapp.") -> return NotifBrand.WHATSAPP
            p == "org.telegram.messenger" -> return NotifBrand.TELEGRAM
            p == "com.discord" -> return NotifBrand.DISCORD
            p == "com.slack" -> return NotifBrand.SLACK
            p.startsWith("com.worksmobile.") -> return NotifBrand.LINE_WORKS
        }

        // 2) 패키지/라벨에 브랜드 이름이 들어 있는 앱 (예: Pickle, Muse, Gemini)
        if (p.contains("pickle") || l.contains("pickle")) return NotifBrand.PICKLE
        if (p.contains("muse") || l.contains("muse")) return NotifBrand.MUSE
        if (p.contains("gemini") || l.contains("gemini")) return NotifBrand.GEMINI
        return null
    }
}

/** 현재 재생 중인 미디어 세션 정보 */
data class MediaInfo(
    val packageName: String,
    val appName: String,
    val title: String,
    val artist: String,
    val artwork: Bitmap?,
    val isPlaying: Boolean,
    val controller: MediaController?,
    val duration: Long
)

/** 다이나믹 아일랜드에 표시할 알림 정보 */
data class NotifInfo(
    val packageName: String,
    val appName: String,
    val headline: String,
    val body: String,
    val accentColor: Int?,
    val icon: Bitmap?,
    val pendingIntent: PendingIntent?,
    val postedAt: Long,
    val isKakao: Boolean = false,
    val isLine: Boolean = false,
    // v1.3.0: 카테고리별 모프 프로필 + 진행률 + 고정 알림(통화·타이머·내비·전송) + 알림 키
    val profile: IslandProfileType = IslandProfileType.MESSAGING,
    val progress: Int = -1,
    val sticky: Boolean = false,
    val key: String = "",
    // v1.3.14: MessagingStyle 의 보낸 사람 (LINE 단톡방 번역봇 판별용, 없으면 빈 문자열)
    val sender: String = ""
)
