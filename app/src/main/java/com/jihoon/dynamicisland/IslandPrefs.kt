package com.jihoon.dynamicisland

import android.content.Context
import android.content.SharedPreferences

/**
 * 다이나믹 아일랜드 알약의 위치·크기·숨김 설정을 저장합니다.
 * 모든 위치/크기 값의 단위는 dp 입니다.
 */
class IslandPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 좌우 오프셋 (화면 중앙 기준, 음수 = 왼쪽) */
    var offsetXDp: Int
        get() = prefs.getInt(KEY_OFFSET_X, DEFAULT_OFFSET_X).coerceIn(MIN_OFFSET_X, MAX_OFFSET_X)
        set(value) = prefs.edit().putInt(KEY_OFFSET_X, value.coerceIn(MIN_OFFSET_X, MAX_OFFSET_X)).apply()

    /** 위아래 오프셋 (화면 맨 위 기준) */
    var offsetYDp: Int
        get() = prefs.getInt(KEY_OFFSET_Y, DEFAULT_OFFSET_Y).coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y)
        set(value) = prefs.edit().putInt(KEY_OFFSET_Y, value.coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y)).apply()

    /** 알약 기본 너비 */
    var pillWidthDp: Int
        get() = prefs.getInt(KEY_PILL_WIDTH, DEFAULT_PILL_WIDTH).coerceIn(MIN_PILL_WIDTH, MAX_PILL_WIDTH)
        set(value) = prefs.edit().putInt(KEY_PILL_WIDTH, value.coerceIn(MIN_PILL_WIDTH, MAX_PILL_WIDTH)).apply()

    /** 알약 기본 높이 */
    var pillHeightDp: Int
        get() = prefs.getInt(KEY_PILL_HEIGHT, DEFAULT_PILL_HEIGHT).coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT)
        set(value) = prefs.edit().putInt(KEY_PILL_HEIGHT, value.coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT)).apply()

    /** 재생·알림·충전이 없을 때(대기 중) 알약을 숨길지 여부 */
    var hideWhenIdle: Boolean
        get() = prefs.getBoolean(KEY_HIDE_WHEN_IDLE, DEFAULT_HIDE_WHEN_IDLE)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_WHEN_IDLE, value).apply()

    /**
     * 스크린샷·화면 녹화에서 아일랜드를 가릴지 여부 (v1.1.1, 기본 OFF)
     * true 이면 오버레이 창에 FLAG_SECURE 를 붙여 캡처 화면에 알약이 찍히지 않게 합니다.
     * (폰/ROM 에 따라 캡처 영역이 검게 나오거나 캡처 자체가 막힐 수 있어 기본은 꺼 둡니다.)
     */
    var hideInCapture: Boolean
        get() = prefs.getBoolean(KEY_HIDE_IN_CAPTURE, DEFAULT_HIDE_IN_CAPTURE)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_IN_CAPTURE, value).apply()

    /** 모든 일반 앱 알림을 받을지 여부 (v1.1.0, 기본 ON) */
    var notifAppsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_APPS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_APPS_ENABLED, value).apply()

    /** 알림을 끈 앱 패키지 목록. 비어 있으면 모든 일반 앱 알림을 받습니다. */
    val excludedNotificationPackages: Set<String>
        get() = prefs.getStringSet(KEY_EXCLUDED_NOTIF_PKGS, emptySet())?.toSet() ?: emptySet()

    /** 이 패키지의 알림을 다이나믹 아일랜드에 보여 줄지 여부 */
    fun isNotificationAllowed(pkg: String): Boolean =
        notifAppsEnabled && pkg !in excludedNotificationPackages

    /** 앱 하나의 알림을 켜거나 끕니다. (excluded = true 이면 끔) */
    fun setNotificationExcluded(pkg: String, excluded: Boolean) {
        setNotificationExcludedPackages(listOf(pkg), excluded)
    }

    /** 여러 앱의 알림을 한 번에 켜거나 끕니다. (excluded = true 이면 모두 끔) */
    fun setNotificationExcludedPackages(pkgs: Collection<String>, excluded: Boolean) {
        val current = excludedNotificationPackages.toMutableSet()
        if (excluded) current.addAll(pkgs) else current.removeAll(pkgs.toSet())
        prefs.edit().putStringSet(KEY_EXCLUDED_NOTIF_PKGS, current).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "island_prefs"
        private const val KEY_OFFSET_X = "offset_x"
        private const val KEY_OFFSET_Y = "offset_y"
        private const val KEY_PILL_WIDTH = "pill_width"
        private const val KEY_PILL_HEIGHT = "pill_height"
        private const val KEY_HIDE_WHEN_IDLE = "hide_when_idle"
        private const val KEY_NOTIF_APPS_ENABLED = "notif_apps_enabled"
        private const val KEY_EXCLUDED_NOTIF_PKGS = "excluded_notif_pkgs"
        const val KEY_HIDE_IN_CAPTURE = "hide_in_capture"

        const val DEFAULT_OFFSET_X = 0
        const val DEFAULT_OFFSET_Y = 8
        const val DEFAULT_PILL_WIDTH = 132
        const val DEFAULT_PILL_HEIGHT = 36
        const val DEFAULT_HIDE_WHEN_IDLE = false
        const val DEFAULT_HIDE_IN_CAPTURE = false

        const val MIN_OFFSET_X = -80
        const val MAX_OFFSET_X = 80
        const val MIN_OFFSET_Y = 0
        const val MAX_OFFSET_Y = 80
        const val MIN_PILL_WIDTH = 72
        const val MAX_PILL_WIDTH = 220
        const val MIN_PILL_HEIGHT = 24
        const val MAX_PILL_HEIGHT = 64
    }
}
