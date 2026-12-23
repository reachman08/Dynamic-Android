package com.jihoon.dynamicisland

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process

/**
 * v1.3.5: 선택(opt-in) "사용 정보 접근"(PACKAGE_USAGE_STATS) 기반 포그라운드 앱 감시.
 *
 * - 사용자가 설정의 '사용 정보 접근'을 허용했고, '정밀 감지' 스위치가 켜져 있을 때만 동작합니다.
 * - 화면이 켜져 있는 동안 0.8초 간격으로 최근 포그라운드 전환 이벤트(MOVE_TO_FOREGROUND)를 읽어
 *   마지막으로 화면에 올라온 앱 패키지를 알려 줍니다.
 * - 권한이 없으면 아무 것도 하지 않고 null 만 유지하므로 기존 감지(L1~L4 + 가로 모드)로 자연 폴백합니다.
 * - 켜져 있지 않을 때는 2초 간격으로 느리게만 확인해 배터리 소모를 줄입니다.
 */
class ForegroundAppMonitor(
    private val context: Context,
    private val isEnabled: () -> Boolean,
    private val onForegroundChanged: (String?) -> Unit
) {

    companion object {
        private const val POLL_MS = 800L
        private const val IDLE_POLL_MS = 2000L
        private const val LOOKBACK_MS = 30_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var lastReported: String? = null
    private var hasReported = false
    private var lastKnownPackage: String? = null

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
            if (isEnabled() && hasUsageAccess()) {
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
        if (started) kick()
    }

    private fun kick() {
        handler.removeCallbacks(poller)
        handler.post(poller)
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

    /** '사용 정보 접근' 특수 권한이 허용되어 있는지 */
    fun hasUsageAccess(): Boolean {
        return try {
            val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    private fun currentForegroundPackage(): String? {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return lastKnownPackage
        val end = System.currentTimeMillis()
        val events = try {
            usm.queryEvents(end - LOOKBACK_MS, end)
        } catch (_: Exception) {
            null
        } ?: return lastKnownPackage
        val e = UsageEvents.Event()
        var pkg: String? = null
        try {
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    pkg = e.packageName
                }
            }
        } catch (_: Exception) {
        }
        if (!pkg.isNullOrBlank()) lastKnownPackage = pkg
        return lastKnownPackage
    }
}
