package com.jihoon.dynamicisland

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.session.MediaController
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.text.format.DateFormat
import java.util.Date
import kotlin.math.max
import kotlin.math.min

/**
 * 화면 상단 카메라 펀치홀 주변에 다이나믹 아일랜드 알약을 띄우는 포그라운드 서비스입니다.
 *
 * - 컴팩트 알약(미니 앨범 아트 + 파형 / 충전 아이콘 + %)과 펼친 카드(미디어 컨트롤 / 알림)를
 *   IslandMorphLayout 위에서 requestLayout 없이 부드럽게 모프·교차 페이드합니다(v1.2.0).
 * - TYPE_APPLICATION_OVERLAY + LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES + FLAG_LAYOUT_IN_SCREEN 으로
 *   상태바·카메라 구멍 위까지 올라갑니다.
 * - 터치는 알약/카드가 실제로 그려진 영역에서만 받고, 나머지 화면 터치는 아래 앱으로 통과시킵니다.
 */
class DynamicIslandService : Service() {

    companion object {
        private const val TAG = "DynamicIslandService"

        const val ACTION_START = "com.jihoon.dynamicisland.action.START"
        const val ACTION_STOP = "com.jihoon.dynamicisland.action.STOP"
        const val ACTION_TEST_NOTIFICATION = "com.jihoon.dynamicisland.action.TEST_NOTIFICATION"
        const val ACTION_TEST_CHARGING = "com.jihoon.dynamicisland.action.TEST_CHARGING"
        const val ACTION_TEST_EXPAND = "com.jihoon.dynamicisland.action.TEST_EXPAND"
        const val EXTRA_TEST_TYPE = "test_type"
        const val TEST_TYPE_KAKAO = 0
        const val TEST_TYPE_LINE = 1
        const val TEST_TYPE_GENERIC = 2

        const val NOTIFICATION_CHANNEL_ID = "dynamic_island_service"
        const val FOREGROUND_NOTIFICATION_ID = 7101

        private const val NOTIFICATION_SHOW_MS = 4500L
        private const val CHARGING_SHOW_MS = 3400L
        private const val MEDIA_CARD_HEIGHT_DP = 148f
        private const val NOTIF_CARD_HEIGHT_DP = 112f
        private const val EXPANDED_RADIUS_DP = 26f
        private const val EXPANDED_MAX_WIDTH_DP = 400f
        private const val EXPANDED_SIDE_MARGIN_DP = 12f

        // v1.2.0 애니메이션: 펼침은 살짝 스프링, 접힘은 부드러운 감속 곡선
        private const val EXPAND_DURATION_MS = 380L
        private const val COLLAPSE_DURATION_MS = 320L
        private const val EXPAND_OVERSHOOT_TENSION = 0.85f
        // 전환 중에만 창을 최대 크기보다 약간 큰 "박스"로 키워 두고, 끝나면 정확한 크기로 줄입니다.
        private const val BOX_MARGIN_FACTOR = 1.08f
        private const val BOX_MARGIN_DP = 10f
        // 카메라 구멍 속으로 빨려 들어가는 숨김 / 구멍에서 나타나는 등장 애니메이션
        private const val HIDE_DURATION_MS = 280L
        private const val EMERGE_DURATION_MS = 340L
        private const val DOT_SIZE_DP = 24f

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var instance: DynamicIslandService? = null
            private set
    }

    private enum class Mode { HIDDEN, IDLE, MEDIA_COMPACT, MEDIA_EXPANDED, NOTIFICATION, CHARGING, DEMO_EXPANDED }
    private enum class Cat { NONE, COMPACT, MEDIA, NOTIF }

    private lateinit var prefs: IslandPrefs
    private lateinit var windowManager: WindowManager
    private lateinit var batteryReceiver: BatteryReceiver

    // 오버레이 뷰
    private var rootView: FrameLayout? = null
    private var morphView: IslandMorphLayout? = null
    private var compactContent: LinearLayout? = null
    private var compactArt: ImageView? = null
    private var compactWave: WaveformView? = null
    private var compactChargingGroup: LinearLayout? = null
    private var compactBolt: ImageView? = null
    private var compactPercent: TextView? = null
    private var mediaExpanded: LinearLayout? = null
    private var mediaArt: ImageView? = null
    private var mediaTitle: TextView? = null
    private var mediaArtist: TextView? = null
    private var mediaProgress: ProgressBar? = null
    private var btnPrev: ImageButton? = null
    private var btnPlay: ImageButton? = null
    private var btnNext: ImageButton? = null
    private var notifExpanded: LinearLayout? = null
    private var notifIcon: ImageView? = null
    private var notifBadge: TextView? = null
    private var notifTitle: TextView? = null
    private var notifBody: TextView? = null
    private var notifTime: TextView? = null

    // 현재 상태
    private var displayMode: Mode = Mode.HIDDEN
    private var currentCat: Cat = Cat.NONE
    private var currentExpanded: Boolean = false
    private var visible: Boolean = false
    private var currentW: Float = 0f
    private var currentH: Float = 0f
    private var currentRadius: Float = 0f
    private var currentTop: Float = 0f
    private var currentCenterX: Float = 0f
    private var currentStroke: Int? = null

    private var mediaInfo: MediaInfo? = null
    private var notification: NotifInfo? = null
    private var chargingLevel: Int? = null
    private var userExpanded: Boolean = false
    private var demoActive: Boolean = false
    private var lastCharging: Boolean = false
    private var lastCountedLevel: Int = Int.MIN_VALUE

    /** v1.1.1: 화면 녹화가 진행 중이면 알약을 완전히 숨김 */
    @Volatile
    private var screenRecordingActive: Boolean = IslandNotificationListener.isScreenRecordingActive

    // 애니메이터와 타이머
    private var sizeAnimator: ValueAnimator? = null
    private var hideAnimator: ValueAnimator? = null
    private var emergeAnimator: ValueAnimator? = null
    private var chargingPercentAnimator: ValueAnimator? = null
    private var boltAnimator: ValueAnimator? = null
    private var notificationTimeout: Runnable? = null
    private var chargingTimeout: Runnable? = null

    private val handler = Handler(Looper.getMainLooper())

    private val progressTicker = object : Runnable {
        override fun run() {
            if (!visible || displayMode != Mode.MEDIA_EXPANDED || mediaInfo == null) return
            updateMediaProgress()
            handler.postDelayed(this, 500L)
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (rootView != null) {
            if (key == null || key == IslandPrefs.KEY_HIDE_IN_CAPTURE) applyCapturePolicy()
            applyMode()
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate() {
        super.onCreate()
        instance = this
        isRunning = true
        prefs = IslandPrefs(this)
        windowManager = getSystemService(WindowManager::class.java)

        // v1.1.1: 서비스가 새로 시작될 때도 현재 화면 녹화 상태를 이어받습니다.
        screenRecordingActive = IslandNotificationListener.isScreenRecordingActive

        createNotificationChannel()
        startForeground(FOREGROUND_NOTIFICATION_ID, buildForegroundNotification())
        inflateOverlay()

        prefs.registerListener(prefListener)

        // 맨 처음 등록될 때 이미 충전 중이었다면 충전 애니메이션을 자동으로 띄우지 않습니다.
        lastCharging = BatteryReceiver.isCurrentlyCharging(this)
        batteryReceiver = BatteryReceiver { level, charging, action ->
            onBatteryEvent(level, charging, action)
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        try {
            registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } catch (e: Exception) {
            Log.w(TAG, "Battery receiver register failed", e)
        }

        handler.post { IslandNotificationListener.instance?.refreshNow() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (rootView == null) inflateOverlay()
        if (rootView == null) {
            Log.w(TAG, "Overlay permission not granted; stopping service")
            stopSelf()
            return START_NOT_STICKY
        }
        when (action) {
            ACTION_TEST_NOTIFICATION -> {
                val type = intent?.getIntExtra(EXTRA_TEST_TYPE, TEST_TYPE_KAKAO) ?: TEST_TYPE_KAKAO
                testNotification(type)
            }
            ACTION_TEST_CHARGING -> {
                showCharging(BatteryReceiver.readBatteryPercent(this))
            }
            ACTION_TEST_EXPAND -> {
                onTestExpand()
            }
            else -> {
                IslandNotificationListener.instance?.refreshNow()
                applyMode()
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (rootView != null) applyMode()
    }

    override fun onDestroy() {
        isRunning = false
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        notificationTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout?.let { handler.removeCallbacks(it) }
        try {
            prefs.unregisterListener(prefListener)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        cancelAnimators()
        rootView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        rootView = null
        morphView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ------------------------------------------------------------- overlay views

    private fun inflateOverlay() {
        if (rootView != null) return
        if (!Settings.canDrawOverlays(this)) return
        val v = LayoutInflater.from(this).inflate(R.layout.island_overlay, null) as? FrameLayout ?: return

        rootView = v
        morphView = v.findViewById<IslandMorphLayout>(R.id.islandHost)
        compactContent = v.findViewById(R.id.compactContent)
        compactArt = v.findViewById(R.id.compactArt)
        compactWave = v.findViewById(R.id.compactWave)
        compactChargingGroup = v.findViewById(R.id.compactChargingGroup)
        compactBolt = v.findViewById(R.id.compactBolt)
        compactPercent = v.findViewById(R.id.compactPercent)
        mediaExpanded = v.findViewById(R.id.mediaExpanded)
        mediaArt = v.findViewById(R.id.mediaArt)
        mediaTitle = v.findViewById(R.id.mediaTitle)
        mediaArtist = v.findViewById(R.id.mediaArtist)
        mediaProgress = v.findViewById(R.id.mediaProgress)
        btnPrev = v.findViewById(R.id.btnPrev)
        btnPlay = v.findViewById(R.id.btnPlay)
        btnNext = v.findViewById(R.id.btnNext)
        notifExpanded = v.findViewById(R.id.notifExpanded)
        notifIcon = v.findViewById(R.id.notifIcon)
        notifBadge = v.findViewById(R.id.notifBadge)
        notifTitle = v.findViewById(R.id.notifTitle)
        notifBody = v.findViewById(R.id.notifBody)
        notifTime = v.findViewById(R.id.notifTime)

        // 둥근 클리핑: 앨범 아트는 원형, 알림 아이콘은 둥근 사각형
        // (알약/카드 본체의 검은 채우기·테두리·클리핑은 IslandMorphLayout.dispatchDraw 가 직접 그립니다.)
        val ovalOutline = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        compactArt?.outlineProvider = ovalOutline
        compactArt?.clipToOutline = true
        mediaArt?.outlineProvider = ovalOutline
        mediaArt?.clipToOutline = true

        notifIcon?.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dpF(14f))
            }
        }
        notifIcon?.clipToOutline = true

        morphView?.setOnClickListener { onHostTapped() }
        btnPrev?.setOnClickListener { transport { it.skipToPrevious() } }
        btnPlay?.setOnClickListener { onPlayPauseTapped() }
        btnNext?.setOnClickListener { transport { it.skipToNext() } }

        // 창 크기를 알약/카드 크기와 똑같이 맞춰서, 그 바깥 화면 터치는 아래 앱으로 그대로 통과시킵니다.
        val initW = max(1, dp(prefs.pillWidthDp))
        val initH = max(1, dp(prefs.pillHeightDp))
        val initCenterX = screenWidthPx() / 2f + dpF(prefs.offsetXDp.toFloat())
        val lp = WindowManager.LayoutParams(
            initW,
            initH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            overlayWindowFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (initCenterX - initW / 2f).toInt()
            y = dp(prefs.offsetYDp)
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            fitInsetsTypes = 0
            title = "DynamicIslandOverlay"
        }

        v.visibility = View.INVISIBLE
        v.alpha = 0f
        try {
            windowManager.addView(v, lp)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to add overlay window", e)
            rootView = null
            morphView = null
        }
    }

    // -------------------------------------------------------------- public API

    /** v1.1.1: 오버레이 창 플래그. '캡처·녹화에서 가리기'가 켜져 있으면 FLAG_SECURE 를 더합니다. */
    private fun overlayWindowFlags(): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (prefs.hideInCapture) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        return flags
    }

    /** v1.1.1: '캡처·녹화에서 가리기' 스위치가 바뀌면 이미 떠 있는 창의 FLAG_SECURE 를 바로 갱신합니다. */
    private fun applyCapturePolicy() {
        val root = rootView ?: return
        val lp = root.layoutParams as? WindowManager.LayoutParams ?: return
        val want = prefs.hideInCapture
        val has = (lp.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (want == has) return
        lp.flags = if (want) {
            lp.flags or WindowManager.LayoutParams.FLAG_SECURE
        } else {
            lp.flags and WindowManager.LayoutParams.FLAG_SECURE.inv()
        }
        try {
            windowManager.updateViewLayout(root, lp)
        } catch (_: Exception) {
        }
    }

    /**
     * v1.1.1: 화면 녹화 시작/종료를 알려 줍니다.
     * true 이면 애니메이션 없이 바로 알약을 숨겨 녹화 화면에 찍히지 않게 하고,
     * false 이면 평소 상태로 돌아갑니다.
     */
    fun setScreenRecordingActive(active: Boolean) {
        if (screenRecordingActive == active) return
        screenRecordingActive = active
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (rootView != null) applyMode()
        } else {
            handler.post { if (rootView != null) applyMode() }
        }
    }

    /** IslandNotificationListener 에서 미디어 세션이 바뀔 때 호출 */
    fun onMediaChanged(info: MediaInfo?) {
        mediaInfo = info
        if (info == null) userExpanded = false
        if (notification == null && chargingLevel == null && !demoActive) {
            applyMode()
        }
    }

    /** IslandNotificationListener 에서 새 알림이 올 때 호출 */
    fun onNotificationReceived(info: NotifInfo) {
        notification = info
        demoActive = false
        chargingTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout = null
        if (chargingLevel != null) {
            chargingLevel = null
            stopBolt()
            chargingPercentAnimator?.cancel()
        }
        notificationTimeout?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            notificationTimeout = null
            notification = null
            applyMode()
        }
        notificationTimeout = r
        handler.postDelayed(r, NOTIFICATION_SHOW_MS)
        applyMode()
    }

    // ------------------------------------------------------------------ mode

    private fun computeMode(): Mode {
        // v1.1.1: 화면 녹화 중에는 어떤 알림·음악·충전보다도 우선해서 숨깁니다. (기능 자체를 막지는 않음)
        if (screenRecordingActive) return Mode.HIDDEN
        if (notification != null) return Mode.NOTIFICATION
        if (chargingLevel != null) return Mode.CHARGING
        if (demoActive) return Mode.DEMO_EXPANDED
        val m = mediaInfo
        if (m != null) {
            if (userExpanded) return Mode.MEDIA_EXPANDED
            if (m.isPlaying) return Mode.MEDIA_COMPACT
        }
        return if (prefs.hideWhenIdle) Mode.HIDDEN else Mode.IDLE
    }

    private fun categoryOf(mode: Mode): Cat = when (mode) {
        Mode.IDLE, Mode.MEDIA_COMPACT, Mode.CHARGING -> Cat.COMPACT
        Mode.MEDIA_EXPANDED, Mode.DEMO_EXPANDED -> Cat.MEDIA
        Mode.NOTIFICATION -> Cat.NOTIF
        Mode.HIDDEN -> Cat.NONE
    }

    private fun applyMode() {
        val root = rootView ?: return
        applyCapturePolicy()
        val mode = computeMode()
        displayMode = mode

        if (mode == Mode.HIDDEN) {
            handler.removeCallbacks(progressTicker)
            stopBolt()
            chargingPercentAnimator?.cancel()
            compactWave?.setPlaying(false)
            // 화면 녹화로 숨기는 경우에는 녹화 화면에 남지 않도록 애니메이션 없이 즉시 숨깁니다.
            hideOverlay(immediate = screenRecordingActive)
            return
        }

        val targetCat = categoryOf(mode)
        val toExpanded = targetCat != Cat.COMPACT
        val strokeAccent: Int? = if (mode == Mode.NOTIFICATION) {
            notification?.accentColor ?: IslandColors.DEFAULT
        } else {
            null
        }

        configureContent(mode)
        syncContentSizes()

        val targetW = if (toExpanded) expandedWidthPx() else dpF(prefs.pillWidthDp.toFloat())
        val targetH = when (mode) {
            Mode.NOTIFICATION -> dpF(NOTIF_CARD_HEIGHT_DP)
            Mode.MEDIA_EXPANDED, Mode.DEMO_EXPANDED -> dpF(MEDIA_CARD_HEIGHT_DP)
            else -> dpF(prefs.pillHeightDp.toFloat())
        }
        val targetRadius = if (toExpanded) dpF(EXPANDED_RADIUS_DP) else targetH / 2f

        if (!visible) {
            // 화면에 새로 나타날 때: 카메라 구멍 속 점에서 밀려 나오듯 시작합니다.
            currentCat = targetCat
            currentExpanded = toExpanded
            startEmergeFromHidden(targetCat, targetW, targetH, targetRadius, strokeAccent)
            updateTicker()
            return
        }

        if (targetCat == currentCat) {
            // 같은 종류끼리(컴팩트↔컴팩트, 카드↔카드)는 즉시 갱신
            sizeAnimator?.cancel()
            sizeAnimator = null
            emergeAnimator?.cancel()
            emergeAnimator = null
            hideAnimator?.cancel()
            hideAnimator = null
            showCategoryNow(targetCat)
            resetContentTransforms()
            setWindowRest(targetW, targetH)
            updateMorph(targetW, targetH, targetRadius, 0f, Float.NaN, strokeAccent, alpha = 1f)
            currentExpanded = toExpanded
            updateTicker()
            return
        }

        // 컴팩트 ↔ 펼침, 또는 미디어 카드 ↔ 알림 카드: 모프 + 교차 페이드
        val fromCat = currentCat
        sizeAnimator?.cancel()
        sizeAnimator = null
        emergeAnimator?.cancel()
        emergeAnimator = null
        hideAnimator?.cancel()
        hideAnimator = null
        currentCat = targetCat
        currentExpanded = toExpanded
        animateMorphTo(fromCat, targetCat, targetW, targetH, targetRadius, strokeAccent)
        updateTicker()
    }

    /**
     * v1.2.0: 자식 내용 뷰들을 각자의 "최종 목표 크기" 로 한 번만 고정합니다.
     * 애니메이션 중에는 크기를 바꾸지 않으므로 measure/layout 이 반복되지 않습니다.
     */
    private fun syncContentSizes() {
        val pillW = max(1, dp(prefs.pillWidthDp))
        val pillH = max(1, dp(prefs.pillHeightDp))
        val expW = max(1, expandedWidthPx().toInt())
        val mediaH = max(1, dpF(MEDIA_CARD_HEIGHT_DP).toInt())
        val notifH = max(1, dpF(NOTIF_CARD_HEIGHT_DP).toInt())
        applyContentSize(compactContent, pillW, pillH)
        applyContentSize(mediaExpanded, expW, mediaH)
        applyContentSize(notifExpanded, expW, notifH)
    }

    private fun applyContentSize(view: View?, w: Int, h: Int) {
        if (view == null) return
        val lp = view.layoutParams as? FrameLayout.LayoutParams ?: return
        val gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        if (lp.width == w && lp.height == h && lp.gravity == gravity) return
        lp.width = w
        lp.height = h
        lp.gravity = gravity
        view.layoutParams = lp
    }

    /** IslandMorphLayout 의 모프 상태만 갱신합니다. (invalidate 만 호출, requestLayout 없음) */
    private fun updateMorph(
        w: Float,
        h: Float,
        radius: Float,
        top: Float,
        cx: Float,
        stroke: Int?,
        alpha: Float = 1f
    ) {
        val mv = morphView ?: return
        currentStroke = stroke
        val strokeColor = stroke ?: IslandMorphLayout.DEFAULT_STROKE_COLOR
        val strokePx = if (stroke != null) dpF(2f) else dpF(1f)
        mv.setMorph(
            w = w,
            h = h,
            radius = radius,
            top = top,
            cx = cx,
            stroke = strokeColor,
            strokePx = strokePx,
            fill = Color.BLACK,
            alpha = alpha
        )
        currentW = w
        currentH = h
        currentRadius = max(0f, radius)
        currentTop = top
        currentCenterX = if (cx.isNaN()) windowWidth() / 2f else cx
    }

    /**
     * 카메라 펀치홀(렌즈)의 원을 오버레이 로컬 좌표로 계산합니다.
     * Android 13+ 에서 DisplayCutout 정보를 읽을 수 있으면 그 사각형의 중심·크기를 쓰고,
     * 없으면(에뮬레이터·회전 등) 알약 중앙 + 24dp 지름으로 안전하게 대체합니다.
     */
    private fun computeCameraCircle(): CameraCircle {
        val root = rootView
        val ww = windowWidth()
        val wh = windowHeight()
        val pillH = dpF(prefs.pillHeightDp.toFloat())
        val pillW = dpF(prefs.pillWidthDp.toFloat())
        val fallbackDot = dpF(DOT_SIZE_DP).coerceAtMost(minOf(pillH, pillW)).coerceAtLeast(dpF(8f))
        val fallbackCx = (ww / 2f).coerceIn(fallbackDot / 2f, max(fallbackDot / 2f, ww - fallbackDot / 2f))
        val fallbackCy = (pillH / 2f).coerceIn(fallbackDot / 2f, max(fallbackDot / 2f, wh - fallbackDot / 2f))

        try {
            val metrics = windowManager.currentWindowMetrics
            val rects = metrics.windowInsets.displayCutout?.boundingRects
            if (root != null && !rects.isNullOrEmpty()) {
                val lp = root.layoutParams as? WindowManager.LayoutParams
                val rootX = lp?.x ?: 0
                val rootY = lp?.y ?: 0
                val desiredScreenCx = screenWidthPx() / 2f + dpF(prefs.offsetXDp.toFloat())
                val pick = rects
                    .filter { it.width() > 0 && it.height() > 0 && it.top < dp(80) }
                    .minByOrNull { kotlin.math.abs(it.centerX() - desiredScreenCx) }
                if (pick != null) {
                    val localX = pick.centerX().toFloat() - rootX
                    val localY = pick.centerY().toFloat() - rootY
                    if (localX >= -dpF(40f) && localX <= ww + dpF(40f) &&
                        localY >= -dpF(40f) && localY <= wh + dpF(40f)
                    ) {
                        val rawD = max(pick.width(), pick.height()).toFloat()
                        val d = rawD.coerceIn(dpF(16f), dpF(28f))
                        return CameraCircle(localX, localY, d)
                    }
                }
            }
        } catch (_: Exception) {
            // DisplayCutout 을 읽을 수 없으면 기본값 사용
        }
        return CameraCircle(fallbackCx, fallbackCy, fallbackDot)
    }

    /** 숨어 있던 상태에서 카메라 구멍 크기의 점이 목표 알약/카드로 피어나는 애니메이션 */
    private fun startEmergeFromHidden(
        targetCat: Cat,
        toW: Float,
        toH: Float,
        toRadius: Float,
        stroke: Int?
    ) {
        val root = rootView ?: return
        val mv = morphView ?: return
        hideAnimator?.cancel()
        hideAnimator = null
        emergeAnimator?.cancel()
        emergeAnimator = null
        sizeAnimator?.cancel()
        sizeAnimator = null

        visible = true
        root.visibility = View.VISIBLE
        root.alpha = 1f
        mv.alpha = 1f

        showCategoryNow(targetCat)
        val targetView = viewFor(targetCat) ?: return
        targetView.alpha = 0f
        targetView.scaleX = 0.88f
        targetView.scaleY = 0.88f

        // 창은 1x1 이었으므로 전환을 감당할 "박스"로 딱 한 번만 키웁니다.
        setWindowBox(toW, toH, toW, toH)
        val cam = computeCameraCircle()
        val maxDot = max(1f, minOf(windowWidth(), windowHeight(), dpF(prefs.pillHeightDp.toFloat())))
        val dot = cam.diameter.coerceIn(dpF(8f), maxDot)
        val startTop = (cam.cy - dot / 2f).coerceIn(0f, max(0f, windowHeight() - dot))
        val startCx = cam.cx.coerceIn(dot / 2f, max(dot / 2f, windowWidth() - dot / 2f))
        val targetCx = windowWidth() / 2f

        updateMorph(dot, dot, dot / 2f, startTop, startCx, stroke, alpha = 1f)

        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = EMERGE_DURATION_MS
        anim.interpolator = PathInterpolator(0.2f, 0.9f, 0.25f, 1.0f)
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val f = va.animatedFraction
            val w = lerpF(dot, toW, t)
            val h = lerpF(dot, toH, t)
            val r = lerpF(dot / 2f, toRadius, t)
            val top = lerpF(startTop, 0f, t)
            val cx = lerpF(startCx, targetCx, t)
            updateMorph(w, h, r, top, cx, stroke, alpha = 1f)

            // 내용은 0.28~0.95 구간에서 살짝 커지며(0.88→1.0) 나타납니다.
            val fade = ((f - 0.28f) / (0.95f - 0.28f)).coerceIn(0f, 1f)
            val sc = lerpF(0.88f, 1f, fade)
            targetView.alpha = fade
            targetView.scaleX = sc
            targetView.scaleY = sc
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (emergeAnimator === animation) emergeAnimator = null
                if (cancelled) return
                targetView.alpha = 1f
                targetView.scaleX = 1f
                targetView.scaleY = 1f
                // 끝난 뒤 정확한 최종 크기로 한 번만 줄여 아래 앱 터치가 통과되게 합니다.
                setWindowRest(toW, toH)
                updateMorph(toW, toH, toRadius, 0f, Float.NaN, stroke, alpha = 1f)
            }
        })
        emergeAnimator = anim
        anim.start()
    }

    /**
     * 컴팩트 ↔ 펼침, 또는 카드 ↔ 카드 전환.
     * 창은 시작할 때 박스로 한 번만 키우고, 매 프레임은 IslandMorphLayout.setMorph() 로만
     * 크기·라운드를 바꿉니다. (requestLayout / updateViewLayout 0회)
     */
    private fun animateMorphTo(
        fromCat: Cat,
        toCat: Cat,
        toW: Float,
        toH: Float,
        toRadius: Float,
        stroke: Int?
    ) {
        val fromW = max(1f, currentW)
        val fromH = max(1f, currentH)
        val fromRadius = if (currentRadius > 0f) {
            currentRadius
        } else if (fromCat == Cat.COMPACT) {
            fromH / 2f
        } else {
            dpF(EXPANDED_RADIUS_DP)
        }
        val fromExpanded = fromCat != Cat.COMPACT
        val toExpanded = toCat != Cat.COMPACT
        val fromView = viewFor(fromCat)
        val toView = viewFor(toCat)

        // 1) 전환을 감당할 박스로 딱 한 번만 창 크기를 바꿉니다.
        setWindowBox(fromW, fromH, toW, toH)
        val boxCx = windowWidth() / 2f

        prepareTransition(fromCat, toCat)
        fromView?.let {
            it.alpha = 1f
            it.scaleX = 1f
            it.scaleY = 1f
        }
        toView?.let {
            it.alpha = 0f
            it.scaleX = 0.94f
            it.scaleY = 0.94f
        }

        updateMorph(fromW, fromH, fromRadius, 0f, boxCx, stroke, alpha = 1f)

        val expanding = toExpanded && !fromExpanded
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = if (expanding) EXPAND_DURATION_MS else COLLAPSE_DURATION_MS
        anim.interpolator = if (expanding) {
            OvershootInterpolator(EXPAND_OVERSHOOT_TENSION)
        } else {
            PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)
        }
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val f = va.animatedFraction
            val w = lerpF(fromW, toW, t)
            val h = lerpF(fromH, toH, t)
            val r = lerpF(fromRadius, toRadius, t.coerceIn(0f, 1f))
            updateMorph(w, h, r, 0f, boxCx, stroke, alpha = 1f)

            // 나가는 내용은 0~35%에서 사라지며 살짝 작아지고(1.0→0.94),
            // 들어오는 내용은 35~100%에서 나타나며 살짝 커집니다(0.94→1.0).
            val fromA = (1f - f / 0.35f).coerceIn(0f, 1f)
            fromView?.alpha = fromA
            val fromScale = lerpF(0.94f, 1f, fromA)
            fromView?.scaleX = fromScale
            fromView?.scaleY = fromScale

            val toA = ((f - 0.35f) / 0.65f).coerceIn(0f, 1f)
            toView?.alpha = toA
            val toScale = lerpF(0.94f, 1f, toA)
            toView?.scaleX = toScale
            toView?.scaleY = toScale
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (sizeAnimator === animation) sizeAnimator = null
                if (cancelled) return
                resetContentTransforms()
                finalizeTransition(toCat)
                // 3) 애니메이션이 끝나면 창을 정확한 최종 크기로 한 번만 줄입니다.
                setWindowRest(toW, toH)
                updateMorph(toW, toH, toRadius, 0f, Float.NaN, stroke, alpha = 1f)
            }
        })
        sizeAnimator = anim
        anim.start()
    }

    private fun resetContentTransforms() {
        for ((_, v) in categoryViews()) {
            v.alpha = 1f
            v.scaleX = 1f
            v.scaleY = 1f
        }
    }

    /**
     * 카메라 구멍 속으로 빨려 들어가는 숨김 애니메이션.
     * 검은 알약이 실제 원형 렌즈(지름 dot)로 수축해 카메라 구멍 중심으로 이동하고,
     * 마지막 20%에서만 사라져 실제 카메라 구멍에 삼켜진 것처럼 보입니다.
     */
    private fun hideOverlay(immediate: Boolean = false) {
        val v = rootView ?: return
        val mv = morphView ?: return
        if (!visible) {
            v.visibility = View.INVISIBLE
            v.alpha = 0f
            currentCat = Cat.NONE
            currentExpanded = false
            if (immediate) shrinkWindowToPoint(v)
            return
        }
        visible = false
        sizeAnimator?.cancel()
        sizeAnimator = null
        emergeAnimator?.cancel()
        emergeAnimator = null
        hideAnimator?.cancel()
        hideAnimator = null
        v.animate().cancel()

        if (immediate) {
            // v1.1.1: 화면 녹화가 막 시작된 경우에는 녹화 화면에 찍히지 않도록 애니메이션 없이 바로 숨깁니다.
            mv.alpha = 1f
            resetContentTransforms()
            v.visibility = View.INVISIBLE
            v.alpha = 0f
            currentCat = Cat.NONE
            currentExpanded = false
            shrinkWindowToPoint(v)
            return
        }

        val fromW = max(1f, currentW)
        val fromH = max(1f, currentH)
        val fromRadius = if (currentRadius > 0f) currentRadius else fromH / 2f
        val fromTop = currentTop
        val fromCx = if (currentCenterX > 0f) currentCenterX else windowWidth() / 2f
        val hideStroke = currentStroke

        val cam = computeCameraCircle()
        val maxDot = max(1f, minOf(fromW, fromH, windowWidth(), windowHeight()))
        val dot = cam.diameter.coerceIn(dpF(8f), maxDot)
        val targetTop = (cam.cy - dot / 2f).coerceIn(0f, max(0f, windowHeight() - dot))
        val targetCx = cam.cx.coerceIn(dot / 2f, max(dot / 2f, windowWidth() - dot / 2f))

        // 화면에 보이는 내용(전환 중이면 두 개일 수 있음)의 현재 alpha/scale 을 보관
        val contents = categoryViews().filter { it.second.visibility == View.VISIBLE }.map { it.second }
        val startAlpha = FloatArray(contents.size) { contents[it].alpha }
        val startScale = FloatArray(contents.size) { contents[it].scaleX }

        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = HIDE_DURATION_MS
        anim.interpolator = PathInterpolator(0.45f, 0.0f, 0.85f, 0.25f)
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val f = va.animatedFraction
            val w = lerpF(fromW, dot, t)
            val h = lerpF(fromH, dot, t)
            val r = lerpF(fromRadius, dot / 2f, t)
            val top = lerpF(fromTop, targetTop, t)
            val cx = lerpF(fromCx, targetCx, t)
            val pillAlpha = if (f < 0.80f) 1f else (1f - ((f - 0.80f) / 0.20f)).coerceIn(0f, 1f)
            updateMorph(w, h, r, top, cx, hideStroke, alpha = pillAlpha)

            // 내용은 0~30% 구간에서 안쪽으로 살짝 오므라들며 먼저 사라집니다.
            val k = (1f - (f / 0.30f)).coerceIn(0f, 1f)
            for (i in contents.indices) {
                val cv = contents[i]
                cv.alpha = startAlpha[i] * k
                val sc = startScale[i] * (0.72f + 0.28f * k)
                cv.scaleX = sc
                cv.scaleY = sc
            }
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (hideAnimator === animation) hideAnimator = null
                if (cancelled) return
                if (!visible) {
                    mv.alpha = 1f
                    resetContentTransforms()
                    v.visibility = View.INVISIBLE
                    v.alpha = 0f
                    currentCat = Cat.NONE
                    currentExpanded = false
                    // 숨는 동안 창은 그대로 두었다가, 다 끝난 지금 한 번만 1x1 로 줄입니다.
                    shrinkWindowToPoint(v)
                }
            }
        })
        hideAnimator = anim
        anim.start()
    }

    /** 숨김이 끝난 뒤 창을 1x1 px 로 한 번만 줄여 아래 앱 터치를 막지 않게 합니다. */
    private fun shrinkWindowToPoint(v: View) {
        val wlp = v.layoutParams as? WindowManager.LayoutParams ?: return
        if (wlp.width == 1 && wlp.height == 1 && wlp.x == 0 && wlp.y == 0) return
        wlp.width = 1
        wlp.height = 1
        wlp.x = 0
        wlp.y = 0
        try {
            windowManager.updateViewLayout(v, wlp)
        } catch (_: Exception) {
        }
    }

    private fun categoryViews(): List<Pair<Cat, View>> {
        val list = ArrayList<Pair<Cat, View>>(3)
        compactContent?.let { list.add(Cat.COMPACT to it) }
        mediaExpanded?.let { list.add(Cat.MEDIA to it) }
        notifExpanded?.let { list.add(Cat.NOTIF to it) }
        return list
    }

    private fun viewFor(cat: Cat): View? = when (cat) {
        Cat.COMPACT -> compactContent
        Cat.MEDIA -> mediaExpanded
        Cat.NOTIF -> notifExpanded
        Cat.NONE -> null
    }

    private fun showCategoryNow(cat: Cat) {
        for ((c, view) in categoryViews()) {
            if (c == cat) {
                view.visibility = View.VISIBLE
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
            } else {
                view.visibility = View.GONE
                view.alpha = 0f
            }
        }
        currentCat = cat
    }

    private fun prepareTransition(from: Cat, to: Cat) {
        for ((cat, view) in categoryViews()) {
            when {
                cat == from -> {
                    view.visibility = View.VISIBLE
                    view.alpha = 1f
                    view.scaleX = 1f
                    view.scaleY = 1f
                }
                cat == to -> {
                    view.visibility = View.VISIBLE
                    view.alpha = 0f
                }
                else -> {
                    view.visibility = View.GONE
                    view.alpha = 0f
                }
            }
        }
    }

    private fun finalizeTransition(toCat: Cat) {
        showCategoryNow(toCat)
    }

    /** 현재 창 LP 너비(px). 레이아웃 패스 전에도 박스 크기를 알 수 있습니다. */
    private fun windowWidth(): Float {
        val root = rootView
        val lp = root?.layoutParams as? WindowManager.LayoutParams
        val w = lp?.width ?: root?.width ?: 1
        return max(1, w).toFloat()
    }

    private fun windowHeight(): Float {
        val root = rootView
        val lp = root?.layoutParams as? WindowManager.LayoutParams
        val h = lp?.height ?: root?.height ?: 1
        return max(1, h).toFloat()
    }

    /** 창(rootView) 크기·위치를 한 번만 갱신합니다. (애니메이션 프레임에서는 호출하지 않습니다) */
    private fun setWindowLayout(widthPx: Int, heightPx: Int) {
        val root = rootView ?: return
        val lp = root.layoutParams as? WindowManager.LayoutParams ?: return
        val newW = max(1, widthPx)
        val newH = max(1, heightPx)
        val centerX = screenWidthPx() / 2f + dpF(prefs.offsetXDp.toFloat())
        val newX = (centerX - newW / 2f).toInt()
        val newY = dp(prefs.offsetYDp)
        if (lp.width == newW && lp.height == newH && lp.x == newX && lp.y == newY) return
        lp.width = newW
        lp.height = newH
        lp.x = newX
        lp.y = newY
        try {
            windowManager.updateViewLayout(root, lp)
        } catch (_: Exception) {
        }
    }

    /** 평상시(대기) 창을 알약/카드의 정확한 최종 크기로 맞춥니다. */
    private fun setWindowRest(w: Float, h: Float) {
        setWindowLayout(max(1, w.toInt()), max(1, h.toInt()))
    }

    /** 전환 중에만 쓰는 여유 있는 "박스" 창 크기 (오버슈트/여유분 포함). */
    private fun setWindowBox(fromW: Float, fromH: Float, toW: Float, toH: Float) {
        val maxW = max(fromW, toW)
        val maxH = max(fromH, toH)
        val margin = dpF(BOX_MARGIN_DP).toInt()
        val boxW = (maxW * BOX_MARGIN_FACTOR).toInt() + margin
        val boxH = (maxH * BOX_MARGIN_FACTOR).toInt() + margin
        setWindowLayout(boxW, boxH)
    }

    private fun screenWidthPx(): Int {
        return try {
            windowManager.currentWindowMetrics.bounds.width()
        } catch (_: Exception) {
            resources.displayMetrics.widthPixels
        }
    }

    private fun expandedWidthPx(): Float {
        val sw = screenWidthPx().toFloat()
        return min(sw - dpF(EXPANDED_SIDE_MARGIN_DP * 2f), dpF(EXPANDED_MAX_WIDTH_DP))
            .coerceAtLeast(dpF(prefs.pillWidthDp.toFloat()))
    }

    private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private data class CameraCircle(val cx: Float, val cy: Float, val diameter: Float)

    // --------------------------------------------------------------- contents

    private fun configureContent(mode: Mode) {
        when (mode) {
            Mode.IDLE -> configureIdle()
            Mode.MEDIA_COMPACT, Mode.MEDIA_EXPANDED -> {
                val info = mediaInfo ?: return
                configureMediaCompact(info)
                configureMediaCard(info, isDemo = false)
            }
            Mode.DEMO_EXPANDED -> configureMediaCard(demoInfo(), isDemo = true)
            Mode.CHARGING -> configureCharging(chargingLevel ?: 0)
            Mode.NOTIFICATION -> {
                val n = notification ?: return
                configureNotification(n)
            }
            Mode.HIDDEN -> {}
        }
    }

    private fun configureIdle() {
        compactArt?.visibility = View.GONE
        compactWave?.visibility = View.GONE
        compactWave?.setPlaying(false)
        compactChargingGroup?.visibility = View.GONE
        stopBolt()
        chargingPercentAnimator?.cancel()
    }

    private fun configureMediaCompact(info: MediaInfo) {
        stopBolt()
        chargingPercentAnimator?.cancel()
        compactChargingGroup?.visibility = View.GONE
        compactArt?.visibility = View.VISIBLE
        compactWave?.visibility = View.VISIBLE
        setCircularArt(compactArt, info.artwork)
        compactWave?.setPlaying(info.isPlaying, Color.WHITE)
    }

    private fun configureCharging(level: Int) {
        compactArt?.visibility = View.GONE
        compactWave?.visibility = View.GONE
        compactWave?.setPlaying(false)
        compactChargingGroup?.visibility = View.VISIBLE
        compactBolt?.visibility = View.VISIBLE
        if (lastCountedLevel != level || compactPercent?.text.isNullOrEmpty()) {
            lastCountedLevel = level
            animatePercent(level)
        } else if (boltAnimator?.isRunning != true) {
            startBoltAnimation()
        }
    }

    private fun animatePercent(target: Int) {
        chargingPercentAnimator?.cancel()
        val safeTarget = target.coerceIn(0, 100)
        startBoltAnimation()
        val va = ValueAnimator.ofInt(0, safeTarget)
        va.duration = 850L
        va.interpolator = DecelerateInterpolator()
        va.addUpdateListener { a ->
            compactPercent?.text = "${a.animatedValue}%"
        }
        va.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                compactPercent?.text = "$safeTarget%"
            }
        })
        chargingPercentAnimator = va
        va.start()
    }

    private fun startBoltAnimation() {
        val bolt = compactBolt ?: return
        if (boltAnimator?.isRunning == true) return
        boltAnimator?.cancel()
        bolt.scaleX = 1f
        bolt.scaleY = 1f
        val va = ValueAnimator.ofFloat(1f, 1.25f)
        va.duration = 420L
        va.repeatCount = ValueAnimator.INFINITE
        va.repeatMode = ValueAnimator.REVERSE
        va.interpolator = AccelerateDecelerateInterpolator()
        va.addUpdateListener { a ->
            val s = a.animatedValue as Float
            compactBolt?.scaleX = s
            compactBolt?.scaleY = s
        }
        boltAnimator = va
        va.start()
    }

    private fun stopBolt() {
        boltAnimator?.cancel()
        boltAnimator = null
        compactBolt?.scaleX = 1f
        compactBolt?.scaleY = 1f
    }

    private fun configureMediaCard(info: MediaInfo, isDemo: Boolean) {
        mediaTitle?.text = info.title
        mediaArtist?.text = info.artist
        setCircularArt(mediaArt, info.artwork)
        val playIcon = if (isDemo || info.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        btnPlay?.setImageResource(playIcon)
        val controlAlpha = if (isDemo) 0.35f else 1f
        btnPrev?.alpha = controlAlpha
        btnPlay?.alpha = controlAlpha
        btnNext?.alpha = controlAlpha
        if (isDemo) {
            mediaProgress?.visibility = View.GONE
        } else {
            updateMediaProgress()
        }
    }

    private fun setCircularArt(view: ImageView?, bitmap: Bitmap?) {
        if (view == null) return
        if (bitmap != null) {
            view.background = null
            view.clearColorFilter()
            view.setImageBitmap(bitmap)
        } else {
            view.setImageResource(R.drawable.ic_music_note)
            view.setColorFilter(Color.WHITE)
            view.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF2B3350.toInt())
            }
        }
    }

    private fun configureNotification(info: NotifInfo) {
        val accent = info.accentColor ?: IslandColors.DEFAULT
        val contrast = if (isLightColor(accent)) 0xFF191919.toInt() else Color.WHITE

        val badge = notifBadge
        if (badge != null) {
            badge.text = info.appName
            badge.setTextColor(contrast)
            badge.setPadding(dp(8), dp(3), dp(8), dp(3))
            badge.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(100f)
                setColor(accent)
            }
        }
        notifTitle?.text = info.headline
        notifBody?.text = info.body
        notifTime?.text = try {
            DateFormat.getTimeFormat(this).format(Date(info.postedAt))
        } catch (_: Exception) {
            ""
        }
        // (android.text.format.DateFormat 사용)

        val iconView = notifIcon
        if (iconView != null) {
            iconView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(14f)
                setColor(accent)
            }
            if (info.icon != null) {
                iconView.setPadding(dp(6), dp(6), dp(6), dp(6))
                iconView.clearColorFilter()
                iconView.setImageBitmap(info.icon)
            } else {
                iconView.setPadding(dp(11), dp(11), dp(11), dp(11))
                iconView.setImageResource(R.drawable.ic_chat)
                iconView.setColorFilter(contrast)
            }
        }
    }

    private fun isLightColor(color: Int): Boolean {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        return (0.299 * r + 0.587 * g + 0.114 * b) > 170
    }

    private fun demoInfo(): MediaInfo = MediaInfo(
        packageName = packageName,
        appName = getString(R.string.app_name),
        title = getString(R.string.demo_title),
        artist = getString(R.string.demo_subtitle),
        artwork = null,
        isPlaying = true,
        controller = null,
        duration = 0L
    )

    private fun updateTicker() {
        handler.removeCallbacks(progressTicker)
        if (visible && displayMode == Mode.MEDIA_EXPANDED && mediaInfo != null) {
            updateMediaProgress()
            handler.postDelayed(progressTicker, 500L)
        }
    }

    private fun updateMediaProgress() {
        val pb = mediaProgress ?: return
        val info = mediaInfo
        if (info == null) {
            pb.visibility = View.GONE
            return
        }
        val c = info.controller
        if (c == null || info.duration <= 0L) {
            pb.visibility = View.GONE
            return
        }
        val state = try {
            c.playbackState
        } catch (_: Exception) {
            null
        }
        val pos = state?.position ?: 0L
        val fraction = (pos.toFloat() / info.duration.toFloat()).coerceIn(0f, 1f)
        pb.visibility = View.VISIBLE
        pb.max = 1000
        pb.progress = (fraction * 1000f).toInt()
    }

    // ---------------------------------------------------------- user interaction

    private fun onHostTapped() {
        when (displayMode) {
            Mode.NOTIFICATION -> {
                val n = notification
                dismissNotification()
                launchPendingIntent(n?.pendingIntent)
            }
            Mode.MEDIA_COMPACT -> {
                userExpanded = true
                applyMode()
            }
            Mode.MEDIA_EXPANDED -> {
                userExpanded = false
                applyMode()
            }
            Mode.DEMO_EXPANDED -> {
                demoActive = false
                applyMode()
            }
            Mode.IDLE -> {
                if (mediaInfo != null) {
                    userExpanded = true
                    applyMode()
                }
            }
            else -> {
            }
        }
    }

    private fun dismissNotification() {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        notification = null
        applyMode()
    }

    private fun launchPendingIntent(pi: PendingIntent?) {
        if (pi == null) return
        try {
            pi.send()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch pending intent", e)
        }
    }

    private fun onPlayPauseTapped() {
        if (displayMode == Mode.DEMO_EXPANDED) return
        val info = mediaInfo ?: return
        val controls = try {
            info.controller?.transportControls
        } catch (_: Exception) {
            null
        } ?: return
        try {
            if (info.isPlaying) controls.pause() else controls.play()
        } catch (_: Exception) {
        }
    }

    private fun transport(block: (MediaController.TransportControls) -> Unit) {
        if (displayMode == Mode.DEMO_EXPANDED) return
        val controls = try {
            mediaInfo?.controller?.transportControls
        } catch (_: Exception) {
            null
        }
        if (controls != null) {
            try {
                block(controls)
            } catch (_: Exception) {
            }
        }
    }

    // ------------------------------------------------------------- charging flow

    private fun onBatteryEvent(level: Int, charging: Boolean, action: String?) {
        val turnedOn = charging && !lastCharging
        lastCharging = charging

        if (action == Intent.ACTION_POWER_DISCONNECTED || (!charging && chargingLevel != null)) {
            if (chargingLevel != null) {
                chargingTimeout?.let { handler.removeCallbacks(it) }
                chargingTimeout = null
                chargingLevel = null
                stopBolt()
                chargingPercentAnimator?.cancel()
                applyMode()
            }
            return
        }

        if (charging && (action == Intent.ACTION_POWER_CONNECTED || turnedOn)) {
            showCharging(level)
        } else if (charging && chargingLevel != null && level != chargingLevel) {
            chargingLevel = level
            lastCountedLevel = Int.MIN_VALUE
            applyMode()
        }
    }

    private fun showCharging(level: Int) {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        notification = null
        demoActive = false
        chargingLevel = level
        lastCountedLevel = Int.MIN_VALUE
        chargingTimeout?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            chargingTimeout = null
            chargingLevel = null
            stopBolt()
            chargingPercentAnimator?.cancel()
            applyMode()
        }
        chargingTimeout = r
        handler.postDelayed(r, CHARGING_SHOW_MS)
        applyMode()
    }

    // ------------------------------------------------------------------- tests

    private fun onTestExpand() {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        notification = null
        chargingTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout = null
        if (chargingLevel != null) {
            chargingLevel = null
            stopBolt()
            chargingPercentAnimator?.cancel()
        }
        if (demoActive) {
            demoActive = false
            applyMode()
            return
        }
        if (mediaInfo != null) {
            userExpanded = !userExpanded
            applyMode()
            return
        }
        demoActive = true
        userExpanded = false
        applyMode()
    }

    private fun testNotification(type: Int) {
        val now = System.currentTimeMillis()
        val info = when (type) {
            TEST_TYPE_LINE -> NotifInfo(
                packageName = "jp.naver.line.android",
                appName = getString(R.string.app_name_line),
                headline = getString(R.string.test_line_sender),
                body = getString(R.string.test_line_body),
                accentColor = IslandColors.LINE,
                icon = loadPackageIcon("jp.naver.line.android"),
                pendingIntent = null,
                postedAt = now,
                isKakao = false,
                isLine = true
            )
            TEST_TYPE_GENERIC -> NotifInfo(
                packageName = "com.google.android.apps.messaging",
                appName = getString(R.string.app_name_sms),
                headline = getString(R.string.test_sms_sender),
                body = getString(R.string.test_sms_body),
                accentColor = null,
                icon = loadPackageIcon("com.google.android.apps.messaging"),
                pendingIntent = null,
                postedAt = now
            )
            else -> NotifInfo(
                packageName = "com.kakao.talk",
                appName = getString(R.string.app_name_kakao),
                headline = getString(R.string.test_kakao_sender),
                body = getString(R.string.test_kakao_body),
                accentColor = IslandColors.KAKAO,
                icon = loadPackageIcon("com.kakao.talk"),
                pendingIntent = null,
                postedAt = now,
                isKakao = true,
                isLine = false
            )
        }
        onNotificationReceived(info)
    }

    private fun loadPackageIcon(pkg: String): Bitmap? {
        return try {
            val d = packageManager.getApplicationIcon(pkg)
            drawableToBitmap(d, dp(96))
        } catch (_: Exception) {
            null
        }
    }

    // --------------------------------------------------------------- foreground

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(NOTIFICATION_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.channel_service_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_service_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_text))
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun cancelAnimators() {
        try {
            sizeAnimator?.cancel()
        } catch (_: Exception) {
        }
        sizeAnimator = null
        try {
            chargingPercentAnimator?.cancel()
        } catch (_: Exception) {
        }
        chargingPercentAnimator = null
        try {
            boltAnimator?.cancel()
        } catch (_: Exception) {
        }
        boltAnimator = null
        try {
            hideAnimator?.cancel()
        } catch (_: Exception) {
        }
        hideAnimator = null
        try {
            emergeAnimator?.cancel()
        } catch (_: Exception) {
        }
        emergeAnimator = null
    }
}
