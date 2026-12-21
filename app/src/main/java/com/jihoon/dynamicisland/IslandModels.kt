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
    val isLine: Boolean = false
)
