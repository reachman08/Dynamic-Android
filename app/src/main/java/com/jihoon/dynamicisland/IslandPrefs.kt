package com.jihoon.dynamicisland

import android.content.Context
import android.content.SharedPreferences

/**
 * 다이나믹 아일랜드 알약의 위치·크기·숨김·자유 배치·영상 숨김 설정을 저장합니다.
 * 위치/크기 값의 단위는 dp, 자유 배치 위치는 화면 비율(0.0~1.0)입니다.
 */
class IslandPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 좌우 오프셋 (카메라 모드에서 화면 중앙 기준, 음수 = 왼쪽) */
    var offsetXDp: Int
        get() = prefs.getInt(KEY_OFFSET_X, DEFAULT_OFFSET_X).coerceIn(MIN_OFFSET_X, MAX_OFFSET_X)
        set(value) = prefs.edit().putInt(KEY_OFFSET_X, value.coerceIn(MIN_OFFSET_X, MAX_OFFSET_X)).apply()

    /** 위아래 오프셋 (카메라 모드에서 화면 맨 위 기준) */
    var offsetYDp: Int
        get() = prefs.getInt(KEY_OFFSET_Y, DEFAULT_OFFSET_Y).coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y)
        set(value) = prefs.edit().putInt(KEY_OFFSET_Y, value.coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y)).apply()

    /** 알약 기본 너비 (스케일 적용 전) */
    var pillWidthDp: Int
        get() = prefs.getInt(KEY_PILL_WIDTH, DEFAULT_PILL_WIDTH).coerceIn(MIN_PILL_WIDTH, MAX_PILL_WIDTH)
        set(value) = prefs.edit().putInt(KEY_PILL_WIDTH, value.coerceIn(MIN_PILL_WIDTH, MAX_PILL_WIDTH)).apply()

    /** 알약 두께(높이, v1.3.0 기본 27dp 로 슬림화) */
    var pillHeightDp: Int
        get() = prefs.getInt(KEY_PILL_HEIGHT, DEFAULT_PILL_HEIGHT).coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT)
        set(value) = prefs.edit().putInt(KEY_PILL_HEIGHT, value.coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT)).apply()

    /** 크기(너비) 스케일 % (70~150, 기본 100) */
    var pillScalePct: Int
        get() = prefs.getInt(KEY_PILL_SCALE, DEFAULT_PILL_SCALE).coerceIn(MIN_PILL_SCALE, MAX_PILL_SCALE)
        set(value) = prefs.edit().putInt(KEY_PILL_SCALE, value.coerceIn(MIN_PILL_SCALE, MAX_PILL_SCALE)).apply()

    /** 실제 컴팩트 알약 너비(dp) = 기본 너비 × 스케일 */
    val effectivePillWidthDp: Int
        get() = (pillWidthDp * pillScalePct / 100f).toInt().coerceIn(MIN_EFFECTIVE_PILL_WIDTH, MAX_EFFECTIVE_PILL_WIDTH)

    // ---------------------------------------------------------------- v1.3.0 자유 배치

    /** 배치 모드: 0 카메라(상단 펀치홀), 1 자유(FREE), 2 왼쪽 엣지, 3 오른쪽 엣지 */
    var placement: Int
        get() = prefs.getInt(KEY_PLACEMENT, PLACEMENT_CAMERA).coerceIn(PLACEMENT_CAMERA, PLACEMENT_EDGE_RIGHT)
        set(value) = prefs.edit().putInt(KEY_PLACEMENT, value.coerceIn(PLACEMENT_CAMERA, PLACEMENT_EDGE_RIGHT)).apply()

    /** 자유 배치 가로 중심 비율 0.0~1.0 */
    var posXRatio: Float
        get() = prefs.getFloat(KEY_POS_X, DEFAULT_POS_X).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_POS_X, value.coerceIn(0f, 1f)).apply()

    /** 자유 배치 세로 중심 비율 0.0~1.0 */
    var posYRatio: Float
        get() = prefs.getFloat(KEY_POS_Y, DEFAULT_POS_Y).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_POS_Y, value.coerceIn(0f, 1f)).apply()

    /** 길게 눌러 드래그 이동 (기본 ON) */
    var dragToMove: Boolean
        get() = prefs.getBoolean(KEY_DRAG_TO_MOVE, true)
        set(value) = prefs.edit().putBoolean(KEY_DRAG_TO_MOVE, value).apply()

    /** 손을 뗄 때 가장자리 가까우면 가장자리 세로 패널로 스냅 (기본 OFF) */
    var snapToEdge: Boolean
        get() = prefs.getBoolean(KEY_SNAP_TO_EDGE, false)
        set(value) = prefs.edit().putBoolean(KEY_SNAP_TO_EDGE, value).apply()

    /** 방향 모드: 0 자동, 1 가로 알약, 2 세로 엣지 패널 */
    var panelOrientation: Int
        get() = prefs.getInt(KEY_PANEL_ORIENTATION, ORIENT_AUTO).coerceIn(ORIENT_AUTO, ORIENT_VERTICAL)
        set(value) = prefs.edit().putInt(KEY_PANEL_ORIENTATION, value.coerceIn(ORIENT_AUTO, ORIENT_VERTICAL)).apply()

    /** 실제 세로 패널 모드인지 (자동이면 가장자리 배치일 때 세로) */
    val isVerticalOrientation: Boolean
        get() = when (panelOrientation) {
            ORIENT_VERTICAL -> true
            ORIENT_HORIZONTAL -> false
            else -> placement == PLACEMENT_EDGE_LEFT || placement == PLACEMENT_EDGE_RIGHT
        }

    // ---------------------------------------------------------------- v1.3.0 영상 자동 숨김

    /** 영상 재생 중 자동 숨김 (기본 ON) */
    var autoHideInVideo: Boolean
        get() = prefs.getBoolean(KEY_AUTO_HIDE_IN_VIDEO, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_HIDE_IN_VIDEO, value).apply()

    /** 가로 모드에서 자동 숨김 (기본 ON, 음악 전용 앱만 재생 중일 때는 예외) */
    var autoHideInLandscape: Boolean
        get() = prefs.getBoolean(KEY_AUTO_HIDE_LANDSCAPE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_HIDE_LANDSCAPE, value).apply()

    /** 영상 시청 중 알림도 함께 숨기기 (기본 ON) */
    var videoHideNotifications: Boolean
        get() = prefs.getBoolean(KEY_VIDEO_HIDE_NOTIFS, true)
        set(value) = prefs.edit().putBoolean(KEY_VIDEO_HIDE_NOTIFS, value).apply()

    /** 재생·알림·충전이 없을 때(대기 중) 알약을 숨길지 여부 */
    var hideWhenIdle: Boolean
        get() = prefs.getBoolean(KEY_HIDE_WHEN_IDLE, DEFAULT_HIDE_WHEN_IDLE)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_WHEN_IDLE, value).apply()

    /**
     * 스크린샷·화면 녹화에서 아일랜드를 가릴지 여부 (v1.1.1, 기본 OFF)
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
        private const val KEY_PILL_SCALE = "pill_scale_pct"
        private const val KEY_HIDE_WHEN_IDLE = "hide_when_idle"
        private const val KEY_NOTIF_APPS_ENABLED = "notif_apps_enabled"
        private const val KEY_EXCLUDED_NOTIF_PKGS = "excluded_notif_pkgs"
        const val KEY_HIDE_IN_CAPTURE = "hide_in_capture"
        private const val KEY_PLACEMENT = "placement"
        private const val KEY_POS_X = "pos_x_ratio"
        private const val KEY_POS_Y = "pos_y_ratio"
        private const val KEY_DRAG_TO_MOVE = "drag_to_move"
        private const val KEY_SNAP_TO_EDGE = "snap_to_edge"
        private const val KEY_PANEL_ORIENTATION = "panel_orientation"
        private const val KEY_AUTO_HIDE_IN_VIDEO = "auto_hide_in_video"
        private const val KEY_AUTO_HIDE_LANDSCAPE = "auto_hide_in_landscape"
        private const val KEY_VIDEO_HIDE_NOTIFS = "video_hide_notifications"
        const val KEY_AUTO_HIDE_IN_VIDEO_NAME = "auto_hide_in_video"

        const val PLACEMENT_CAMERA = 0
        const val PLACEMENT_FREE = 1
        const val PLACEMENT_EDGE_LEFT = 2
        const val PLACEMENT_EDGE_RIGHT = 3

        const val ORIENT_AUTO = 0
        const val ORIENT_HORIZONTAL = 1
        const val ORIENT_VERTICAL = 2

        const val DEFAULT_OFFSET_X = 0
        const val DEFAULT_OFFSET_Y = 8
        const val DEFAULT_PILL_WIDTH = 132
        // v1.3.0: 36dp → 27dp 로 슬림화 (요청 26~28dp)
        const val DEFAULT_PILL_HEIGHT = 27
        const val DEFAULT_PILL_SCALE = 100
        const val DEFAULT_POS_X = 0.5f
        const val DEFAULT_POS_Y = 0.62f
        const val DEFAULT_HIDE_WHEN_IDLE = false
        const val DEFAULT_HIDE_IN_CAPTURE = false

        const val MIN_OFFSET_X = -80
        const val MAX_OFFSET_X = 80
        const val MIN_OFFSET_Y = 0
        const val MAX_OFFSET_Y = 80
        const val MIN_PILL_WIDTH = 72
        const val MAX_PILL_WIDTH = 220
        const val MIN_PILL_HEIGHT = 20
        const val MAX_PILL_HEIGHT = 64
        const val MIN_PILL_SCALE = 70
        const val MAX_PILL_SCALE = 150
        const val MIN_EFFECTIVE_PILL_WIDTH = 48
        const val MAX_EFFECTIVE_PILL_WIDTH = 330
    }
}
