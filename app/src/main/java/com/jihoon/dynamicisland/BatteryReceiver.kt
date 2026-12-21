package com.jihoon.dynamicisland

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/**
 * 충전기 연결/배터리 변화를 감지해 다이나믹 아일랜드에 충전 알약을 띄우도록 알려 줍니다.
 * onEvent(배터리 %, 충전 중 여부, 액션)
 */
class BatteryReceiver(
    private val onEvent: (level: Int, charging: Boolean, action: String?) -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        when (action) {
            Intent.ACTION_POWER_CONNECTED -> {
                onEvent(readBatteryPercent(context), true, action)
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                onEvent(readBatteryPercent(context), false, action)
            }
            Intent.ACTION_BATTERY_CHANGED -> {
                val level = fromBatteryIntent(intent)
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val charging = plugged && isChargingStatus(status)
                onEvent(level, charging, action)
            }
        }
    }

    companion object {
        fun isChargingStatus(status: Int): Boolean =
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        fun fromBatteryIntent(intent: Intent): Int {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                return ((level * 100f) / scale).toInt().coerceIn(0, 100)
            }
            return 0
        }

        /** 현재 배터리 잔량 % (0~100) */
        fun readBatteryPercent(context: Context): Int {
            return try {
                val bm = context.getSystemService(BatteryManager::class.java)
                val cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (cap in 0..100) {
                    cap
                } else {
                    val sticky = context.registerReceiver(
                        null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED
                    )
                    if (sticky != null) fromBatteryIntent(sticky) else 0
                }
            } catch (_: Exception) {
                0
            }
        }

        /** 지금 충전 중인지 여부 */
        fun isCurrentlyCharging(context: Context): Boolean {
            return try {
                val sticky = context.registerReceiver(
                    null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED
                ) ?: return false
                val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                plugged && isChargingStatus(status)
            } catch (_: Exception) {
                false
            }
        }
    }
}
