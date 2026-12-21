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
 *   ValueAnimator + OvershootInterpolator 로 부드럽게 오가며 전환합니다.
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

        // v1.1.0 애니메이션 다듬기: 펼침은 살짝 스프링(오버슈트), 접힘은 부드러운 감속 곡선
        private const val EXPAND_DURATION_MS = 380L
        private const val COLLAPSE_DURATION_MS = 320L
        private const val EXPAND_OVERSHOOT_TENSION = 0.95f
        // 전환 중에만 창을 최대 크기보다 약간 큰 "박스"로 키워 두고, 끝나면 정확한 크기로 줄입니다.
        private const val BOX_MARGIN_FACTOR = 1.06f
        private const val BOX_MARGIN_DP = 8f
        // 카메라 구멍 속으로 빨려 들어가는 숨김 / 구멍에서 나타나는 등장 애니메이션
        private const val HIDE_DURATION_MS = 300L
        private const val EMERGE_DURATION_MS = 320L
        private const val DOT_SIZE_DP = 28f
        private const val DOT_LIFT_DP = 3f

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
    private var hostView: FrameLayout? = null
    private var hostBg: GradientDrawable? = null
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
        hostView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ------------------------------------------------------------- overlay views

    private fun inflateOverlay() {
        if (rootView != null) return
        if (!Settings.canDrawOverlays(this)) return
        val v = LayoutInflater.from(this).inflate(R.layout.island_overlay, null) as? FrameLayout ?: return

        rootView = v
        hostView = v.findViewById(R.id.islandHost)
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

        val bg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFF11141E.toInt(), 0xFF000000.toInt())
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(prefs.pillHeightDp.toFloat()) / 2f
            setStroke(dp(1), 0x26FFFFFF)
        }
        hostBg = bg
        hostView?.background = bg

        // 둥근 클리핑: 앨범 아트는 원형, 알림 아이콘은 둥근 사각형, 알약은 라운드 사각형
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

        hostView?.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val r = hostBg?.cornerRadius ?: (view.height / 2f)
                outline.setRoundRect(0, 0, view.width, view.height, r)
            }
        }
        hostView?.clipToOutline = true

        hostView?.setOnClickListener { onHostTapped() }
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
            hostView = null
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

        val targetW = if (toExpanded) expandedWidthPx() else dpF(prefs.pillWidthDp.toFloat())
        val targetH = when (mode) {
            Mode.NOTIFICATION -> dpF(NOTIF_CARD_HEIGHT_DP)
            Mode.MEDIA_EXPANDED, Mode.DEMO_EXPANDED -> dpF(MEDIA_CARD_HEIGHT_DP)
            else -> dpF(prefs.pillHeightDp.toFloat())
        }

        if (!visible) {
            // 화면에 새로 나타날 때: 카메라 구멍 속 점에서 밀려 나오듯 시작합니다.
            hideAnimator?.cancel()
            hideAnimator = null
            emergeAnimator?.cancel()
            emergeAnimator = null
            resetHostTransform()
            root.animate().cancel()
            root.animate().setListener(null)
            visible = true
            root.visibility = View.VISIBLE
            root.alpha = 1f

            val pillW = dpF(prefs.pillWidthDp.toFloat())
            val pillH = dpF(prefs.pillHeightDp.toFloat())
            // 숨어 있던 동안 남아 있던 컴팩트 내용이 펼침 전환에 비치지 않게 정리
            if (targetCat != Cat.COMPACT) configureIdle()
            showCategoryNow(Cat.COMPACT)
            if (targetCat == Cat.COMPACT) {
                applyHostGeometry(targetW, targetH, targetH / 2f, strokeAccent)
                setWindowRest(targetW, targetH)
                currentExpanded = false
                startEmergeAnimation()
            } else {
                applyHostGeometry(pillW, pillH, pillH / 2f, strokeAccent)
                prepareTransition(Cat.COMPACT, targetCat)
                currentCat = targetCat
                currentExpanded = true
                animateGeometry(
                    fromW = pillW, fromH = pillH, toW = targetW, toH = targetH,
                    fromExpanded = false, toExpanded = true,
                    fromCat = Cat.COMPACT, toCat = targetCat, stroke = strokeAccent,
                    emergeFromDot = true
                )
            }
            updateTicker()
            return
        }

        if (targetCat == currentCat) {
            // 같은 종류끼리(컴팩트↔컴팩트, 카드↔카드)는 즉시 갱신
            sizeAnimator?.cancel()
            sizeAnimator = null
            showCategoryNow(targetCat)
            val radius = if (toExpanded) dpF(EXPANDED_RADIUS_DP) else targetH / 2f
            applyHostGeometry(targetW, targetH, radius, strokeAccent)
            setWindowRest(targetW, targetH)
            currentExpanded = toExpanded
            updateTicker()
            return
        }

        // 컴팩트 ↔ 펼침, 또는 미디어 카드 ↔ 알림 카드: 스프링 오버슈트 애니메이션
        val fromCat = currentCat
        val fromW = currentW
        val fromH = currentH
        val fromExpanded = currentExpanded
        sizeAnimator?.cancel()
        sizeAnimator = null
        prepareTransition(fromCat, targetCat)
        currentCat = targetCat
        currentExpanded = toExpanded
        animateGeometry(
            fromW = fromW, fromH = fromH, toW = targetW, toH = targetH,
            fromExpanded = fromExpanded, toExpanded = toExpanded,
            fromCat = fromCat, toCat = targetCat, stroke = strokeAccent
        )
        updateTicker()
    }

    private fun animateGeometry(
        fromW: Float, fromH: Float, toW: Float, toH: Float,
        fromExpanded: Boolean, toExpanded: Boolean,
        fromCat: Cat, toCat: Cat, stroke: Int?,
        emergeFromDot: Boolean = false
    ) {
        val radiusFrom = if (fromExpanded) dpF(EXPANDED_RADIUS_DP) else fromH / 2f
        val radiusTo = if (toExpanded) dpF(EXPANDED_RADIUS_DP) else toH / 2f
        val fromView = viewFor(fromCat)
        val toView = viewFor(toCat)
        val hv = hostView

        // 1) 창(rootView)은 전환을 감당할 수 있는 "박스" 크기로 시작할 때 딱 한 번만 키웁니다.
        //    예전에는 프레임마다 windowManager.updateViewLayout() 를 불러 지연이 심했습니다.
        //    이제 애니메이션 중에는 창을 건드리지 않고 hostView 크기·라운드만 바꿉니다.
        setWindowBox(fromW, fromH, toW, toH)
        applyHostGeometry(fromW, fromH, radiusFrom, stroke)

        // 카메라 구멍에서 나타나는 경우: 작은 점(구멍 크기)에서 시작해 알약·카드로 펼쳐집니다.
        val startSx: Float
        val startSy: Float
        if (hv != null) {
            hv.alpha = 1f
            if (emergeFromDot) {
                applyCameraPivot(hv, fromW, fromH)
                val (sx, sy) = dotScaleFor(fromW, fromH)
                startSx = sx
                startSy = sy
                hv.scaleX = sx
                hv.scaleY = sy
                hv.translationY = -dpF(DOT_LIFT_DP)
            } else {
                startSx = 1f
                startSy = 1f
                hv.scaleX = 1f
                hv.scaleY = 1f
                hv.translationY = 0f
            }
        } else {
            startSx = 1f
            startSy = 1f
        }

        // 2) 전환 중에는 두 내용을 하드웨어 레이어로 올려 부드럽게 교차 페이드합니다.
        fromView?.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        toView?.setLayerType(View.LAYER_TYPE_HARDWARE, null)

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
            val r = lerpF(radiusFrom, radiusTo, t.coerceIn(0f, 1f))
            applyHostGeometry(w, h, r, stroke)
            if (emergeFromDot && hv != null) {
                hv.scaleX = lerpF(startSx, 1f, t)
                hv.scaleY = lerpF(startSy, 1f, t)
                hv.translationY = lerpF(-dpF(DOT_LIFT_DP), 0f, t)
            }
            // 나가는 내용은 빠르게(0~45%), 들어오는 내용은 살짝 늦게(35~100%) 나타나
            // 전환 중 글자·아이콘이 찌그러지거나 겹쳐 보이지 않습니다.
            if (emergeFromDot) {
                val fadeIn = (f / 0.18f).coerceIn(0f, 1f)
                val fadeOut = (1f - (f / 0.45f)).coerceIn(0f, 1f)
                fromView?.alpha = minOf(fadeIn, fadeOut)
            } else {
                fromView?.alpha = (1f - (f / 0.45f)).coerceIn(0f, 1f)
            }
            toView?.alpha = ((f - 0.35f) / 0.65f).coerceIn(0f, 1f)
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                val av = animation as? ValueAnimator
                if (av != null && sizeAnimator === av) sizeAnimator = null
                fromView?.setLayerType(View.LAYER_TYPE_NONE, null)
                toView?.setLayerType(View.LAYER_TYPE_NONE, null)
                if (hv != null) {
                    hv.scaleX = 1f
                    hv.scaleY = 1f
                    hv.translationY = 0f
                    hv.alpha = 1f
                }
                if (!cancelled) {
                    finalizeTransition(toCat)
                    applyHostGeometry(toW, toH, radiusTo, stroke)
                    // 3) 애니메이션이 끝나면 창을 정확한 최종 크기로 한 번만 줄여,
                    //    카드 바깥 터치가 아래 앱으로 그대로 통과되게 합니다.
                    setWindowRest(toW, toH)
                }
            }
        })
        sizeAnimator = anim
        anim.start()
    }

    /** 카메라 펀치홀(알약 높이의 절반, 위쪽 중앙)을 피벗으로 잡습니다. */
    private fun applyCameraPivot(hv: View, w: Float, h: Float) {
        hv.pivotX = w / 2f
        val punchCenter = dpF(prefs.pillHeightDp.toFloat()) / 2f
        hv.pivotY = minOf(h / 2f, punchCenter)
    }

    /** 카메라 구멍 크기(약 28dp)의 작은 점으로 보이게 하는 축소 배율. */
    private fun dotScaleFor(w: Float, h: Float): Pair<Float, Float> {
        val dot = dpF(DOT_SIZE_DP)
        val sx = (dot / max(1f, w)).coerceIn(0.16f, 0.5f)
        val sy = (dot / max(1f, h)).coerceIn(0.22f, 0.6f)
        return sx to sy
    }

    private fun resetHostTransform() {
        val hv = hostView ?: return
        hv.scaleX = 1f
        hv.scaleY = 1f
        hv.translationY = 0f
        hv.alpha = 1f
        for ((_, v) in categoryViews()) v.alpha = 1f
    }

    /**
     * 카메라 구멍 속에서 점이 밀려 나오듯 등장하는 애니메이션 (에서→알약).
     * hostView 의 scaleX/scaleY/translationY 만 움직이며 창은 건드리지 않습니다.
     */
    private fun startEmergeAnimation() {
        val hv = hostView ?: return
        emergeAnimator?.cancel()
        val w = max(1f, currentW)
        val h = max(1f, currentH)
        applyCameraPivot(hv, w, h)
        val (startSx, startSy) = dotScaleFor(w, h)
        val liftY = -dpF(DOT_LIFT_DP)
        val innerViews = categoryViews().filter { it.second.visibility == View.VISIBLE }.map { it.second }
        for (iv in innerViews) iv.alpha = 0f
        hv.scaleX = startSx
        hv.scaleY = startSy
        hv.translationY = liftY
        hv.alpha = 1f
        hv.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = EMERGE_DURATION_MS
        anim.interpolator = OvershootInterpolator(0.85f)
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val f = va.animatedFraction
            hv.scaleX = lerpF(startSx, 1f, t)
            hv.scaleY = lerpF(startSy, 1f, t)
            hv.translationY = lerpF(liftY, 0f, t)
            val contentAlpha = ((f - 0.15f) / 0.55f).coerceIn(0f, 1f)
            for (iv in innerViews) iv.alpha = contentAlpha
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (emergeAnimator === animation) emergeAnimator = null
                hv.setLayerType(View.LAYER_TYPE_NONE, null)
                hv.scaleX = 1f
                hv.scaleY = 1f
                hv.translationY = 0f
                for (iv in innerViews) iv.alpha = 1f
            }
        })
        emergeAnimator = anim
        anim.start()
    }

    private fun hideOverlay(immediate: Boolean = false) {
        val v = rootView ?: return
        val hv = hostView ?: return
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
            hv.setLayerType(View.LAYER_TYPE_NONE, null)
            resetHostTransform()
            v.visibility = View.INVISIBLE
            v.alpha = 0f
            currentCat = Cat.NONE
            currentExpanded = false
            shrinkWindowToPoint(v)
            return
        }

        // 카메라 구멍 속으로 빨려 들어가는 숨김 애니메이션:
        // 창은 전혀 건드리지 않고 hostView 를 카메라 쪽으로 작아지게만 만든 뒤,
        // 끝나면 한 번만 1x1 px 로 줄여 아래 앱 터치를 막지 않게 합니다.
        val w = max(1f, currentW)
        val h = max(1f, currentH)
        applyCameraPivot(hv, w, h)
        val (endSx, endSy) = dotScaleFor(w, h)
        val liftY = -dpF(DOT_LIFT_DP)
        val innerViews = categoryViews().map { it.second }
        hv.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = HIDE_DURATION_MS
        anim.interpolator = PathInterpolator(0.45f, 0.0f, 0.85f, 0.35f)
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val f = va.animatedFraction
            // 1) 안쪽 글자·아이콘은 앞부분(0~38%)에서 먼저 사라지고
            val contentAlpha = (1f - (f / 0.38f)).coerceIn(0f, 1f)
            for (iv in innerViews) iv.alpha = contentAlpha
            // 2) 검은 알약은 카메라 구멍 쪽으로 작아지며 위로 살짝 빨려 들어가고
            hv.scaleX = lerpF(1f, endSx, t)
            hv.scaleY = lerpF(1f, endSy, t)
            hv.translationY = lerpF(0f, liftY, t)
            // 3) 마지막 40%에서 살짝 사라지며 카메라 안으로 들어갑니다.
            hv.alpha = (1f - ((f - 0.6f) / 0.4f)).coerceIn(0f, 1f)
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (hideAnimator === animation) hideAnimator = null
                hv.setLayerType(View.LAYER_TYPE_NONE, null)
                if (cancelled) return
                if (!visible) {
                    v.visibility = View.INVISIBLE
                    v.alpha = 0f
                    currentCat = Cat.NONE
                    currentExpanded = false
                    resetHostTransform()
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

    /**
     * hostView(알약/카드 본체)의 크기·모서리 라운드·테두리만 갱신합니다.
     * WindowManager.LayoutParams 나 updateViewLayout() 는 건드리지 않아
     * 시스템 창 재배치(IPC) 없이 우리 창 안에서만 레이아웃·그리기가 일어납니다.
     */
    private fun applyHostGeometry(w: Float, h: Float, radius: Float, stroke: Int?) {
        val hv = hostView ?: return
        val newW = max(1, w.toInt())
        val newH = max(1, h.toInt())
        val hlp = hv.layoutParams as? FrameLayout.LayoutParams
        if (hlp != null) {
            var changed = false
            if (hlp.width != newW || hlp.height != newH) {
                hlp.width = newW
                hlp.height = newH
                changed = true
            }
            val gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            if (hlp.gravity != gravity) {
                hlp.gravity = gravity
                changed = true
            }
            if (changed) hv.requestLayout()
        }
        hostBg?.cornerRadius = radius
        if (stroke != null) {
            hostBg?.setStroke(dp(2), stroke)
        } else {
            hostBg?.setStroke(dp(1), 0x26FFFFFF)
        }
        hv.invalidateOutline()
        currentW = w
        currentH = h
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
