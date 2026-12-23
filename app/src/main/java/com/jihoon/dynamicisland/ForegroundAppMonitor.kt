package com.jihoon.dynamicisland

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock

/**
 * v1.3.5 / v1.3.6: 선택(opt-in) "사용 정보 접근"(PACKAGE_USAGE_STATS) 기반 포그라운드 앱 감시.
 *
 * - 사용자가 설정의 '사용 정보 접근'을 허용했고, '정밀 감지' 스위치가 켜져 있을 때만 동작합니다.
 * - 화면이 켜져 있는 동안 0.8초 간격으로 최근 포그라운드 전환 이벤트(ACTIVITY_RESUMED)를 읽어
 *   마지막으로 화면에 올라온 앱 패키지를 알려 줍니다.
 * - v1.3.6 보강:
 *   · lookback 30초 → 5분(300초)으로 확대.
 *   · com.android.systemui·키보드·스크린샷(smartcapture)·권한 컨트롤러·android 등
 *     일시 시스템 패키지는 무시해 이전 영상 앱을 덮어쓰지 않음.
 *   · 이벤트가 하나도 없으면 queryUsageStats(INTERVAL_DAILY, 최근 1시간)의
 *     lastTimeUsed 최대 패키지(무시 목록·자기 앱 제외)로 폴백.
 *   · hasUsageAccess(): AppOps가 MODE_ALLOWED가 아니어도(일부 OEM은 허용 후에도 MODE_DEFAULT)
 *     queryUsageStats가 실제로 비어 있지 않으면 허용으로 인정. 5초 캐시.
 * - 권한이 없으면 아무 것도 하지 않고 null 만 유지하므로 기존 감지(L1~L4 + 가로 모드)로 자연 폴백합니다.
 * - 꺼져 있거나 화면이 꺼져 있으면 2초 간격으로 느리게만 확인해 배터리 소모를 줄입니다.
 */
class ForegroundAppMonitor(
    private val context: Context,
    private val isEnabled: () -> Boolean,
    private val onForegroundChanged: (String?) -> Unit
) {

    companion object {
        const val POLL_MS = 800L
        const val IDLE_POLL_MS = 2000L
        /** v1.3.6: 30초 → 5분 */
        const val LOOKBACK_MS = 300_000L
        /** v1.3.6: queryUsageStats 폴백 조회 범위 (최근 1시간) */
        const val STATS_LOOKBACK_MS = 3_600_000L
        /** v1.3.6: 권한 보조 확인 결과 캐시 (5초) */
        const val ACCESS_CACHE_MS = 5_000L

        /**
         * '사용 정보 접근' 특수 권한이 실효적으로 허용되어 있는지.
         * 1) AppOpsManager.unsafeCheckOpNoThrow == MODE_ALLOWED → 즉시 true.
         * 2) 아니면(MODE_DEFAULT 포함) queryUsageStats(최근 1시간)가 비어 있지 않은지로 보조 검증.
         *    → 일부 OEM(HONOR·MIUI/HyperOS·일부 Samsung)은 사용자가 허용해도 MODE_DEFAULT 를 돌려주며,
         *      시스템 UsageStatsService 도 MODE_DEFAULT 면 권한을 따지므로 실제 조회 가능 여부가 가장 정확합니다.
         */
        fun hasUsageAccess(context: Context): Boolean {
            try {
                val appOps = context.getSystemService(AppOpsManager::class.java)
                if (appOps != null) {
                    val mode = appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName
                    )
                    if (mode == AppOpsManager.MODE_ALLOWED) return true
                }
            } catch (_: Exception) {
            }
            return try {
                val usm = context.getSystemService(UsageStatsManager::class.java) ?: return false
                val end = System.currentTimeMillis()
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - STATS_LOOKBACK_MS, end)
                !stats.isNullOrEmpty()
            } catch (_: Exception) {
                false
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var lastReported: String? = null
    private var hasReported = false
    private var lastKnownPackage: String? = null
    private var cachedAccess = false
    private var lastAccessCheckAt = Long.MIN_VALUE

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> kick()
                Intent.ACTION_SCREEN_OFF -> {
                    lastKnownPackage = null
                    report(null)
                }
            }
        }
    }

    private val poller = object : Runnable {
        override fun run() {
            if (!started) return
            val pm = context.getSystemService(PowerManager::class.java)
            if (pm != null && !pm.isInteractive) {
                report(null)
                handler.postDelayed(this, IDLE_POLL_MS)
                return
            }
            if (isEnabled() && accessGranted()) {
                report(currentForegroundPackage())
                handler.postDelayed(this, POLL_MS)
            } else {
                report(null)
                handler.postDelayed(this, IDLE_POLL_MS)
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        try {
            context.registerReceiver(
                screenReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                },
                Context.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Exception) {
        }
        handler.post(poller)
    }

    fun stop() {
        started = false
        handler.removeCallbacks(poller)
        try {
            context.unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
    }

    fun refreshNow() {
        lastAccessCheckAt = Long.MIN_VALUE
        if (started) kick()
    }

    private fun kick() {
        handler.removeCallbacks(poller)
        handler.post(poller)
    }

    private fun accessGranted(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (lastAccessCheckAt != Long.MIN_VALUE && now - lastAccessCheckAt < ACCESS_CACHE_MS) {
            return cachedAccess
        }
        cachedAccess = hasUsageAccess(context)
        lastAccessCheckAt = now
        return cachedAccess
    }

    private fun report(pkg: String?) {
        if (hasReported && lastReported == pkg) return
        hasReported = true
        lastReported = pkg
        try {
            onForegroundChanged(pkg)
        } catch (_: Exception) {
        }
    }

    /** '사용 정보 접근' 특수 권한이 허용되어 있는지 (인스턴스용, 5초 캐시) */
    fun hasUsageAccess(): Boolean = accessGranted()

    private fun currentForegroundPackage(): String? {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return lastKnownPackage
        val end = System.currentTimeMillis()

        // 1) 최근 5분 ACTIVITY_RESUMED 이벤트 중 마지막 유효(비무시) 패키지
        val events = try {
            usm.queryEvents(end - LOOKBACK_MS, end)
        } catch (_: Exception) {
            null
        }
        var candidate: String? = null
        if (events != null) {
            val e = UsageEvents.Event()
            try {
                while (events.hasNextEvent()) {
                    events.getNextEvent(e)
                    // ACTIVITY_RESUMED == MOVE_TO_FOREGROUND == 1
                    if (e.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
                    val name = e.packageName
                    if (name.isNullOrBlank()) continue
                    // 일시 시스템 오버레이(스크린샷·키보드·systemui·권한 컨트롤러 등)는 무시
                    if (VideoAppClassifier.isTransientSystemPackage(name)) continue
                    candidate = name
                }
            } catch (_: Exception) {
            }
        }
        if (candidate != null) {
            lastKnownPackage = candidate
            return candidate
        }

        // 2) 이벤트가 없으면 queryUsageStats 폴백 (최근 1시간, lastTimeUsed 최대, 무시 목록·자기 앱 제외)
        val fallback = statsFallback(usm, end)
        if (fallback != null) {
            lastKnownPackage = fallback
            return fallback
        }
        return lastKnownPackage
    }

    private fun statsFallback(usm: UsageStatsManager, end: Long): String? {
        return try {
            val stats: List<UsageStats>? = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                end - STATS_LOOKBACK_MS,
                end
            )
            if (stats.isNullOrEmpty()) return null
            val rows = ArrayList<Pair<Long, String>>(stats.size)
            for (s in stats) {
                val name = s.packageName ?: continue
                rows.add(s.lastTimeUsed to name)
            }
            ForegroundPackageResolver.pickFromUsageStats(rows, context.packageName)
        } catch (_: Exception) {
            null
        }
    }
}
