package com.jihoon.dynamicisland

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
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
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.RelativeSizeSpan
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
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
import java.util.Date
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 다이나믹 아일랜드 알약 오버레이 서비스 (v1.3.0).
 *
 * - v1.2.0: IslandMorphLayout 위에서 requestLayout 없이 120Hz 모프·교차 페이드.
 * - v1.3.0: 카메라 펀치홀 고정을 탈피한 자유 배치(6종 프리셋·길게 눌러 드래그·비율 저장)와
 *   세로 엣지 패널 모드, 영상 재생/가로 모드 자동 숨김, 13종 앱/이벤트별 모프 프로필
 *   (MUSIC·NAVIGATION·MESSAGING·AI_APP·TIMER·BATTERY·SYSTEM_EVENT·CALL·TRANSFER·
 *    RINGER_MODE·BLUETOOTH·ALARM_CALENDAR·POWER_SAVE)을 지원합니다.
 */
class DynamicIslandService : Service() {

    // v1.3.9: 인앱 언어 선택 — 서비스가 만드는 오버레이 문자열·채널·미리보기 문구에 적용
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    /** v1.3.9: 원격 언어 팩(선택 언어가 있으면) → 내장 strings.xml 리소스 순으로 문자열 조회 */
    private fun tr(resId: Int, vararg args: Any): String = RemoteLanguageManager.tr(this, resId, *args)

    companion object {
        private const val TAG = "DynamicIslandService"

        const val ACTION_START = "com.jihoon.dynamicisland.action.START"
        const val ACTION_STOP = "com.jihoon.dynamicisland.action.STOP"
        const val ACTION_TEST_NOTIFICATION = "com.jihoon.dynamicisland.action.TEST_NOTIFICATION"
        const val ACTION_TEST_CHARGING = "com.jihoon.dynamicisland.action.TEST_CHARGING"
        const val ACTION_TEST_EXPAND = "com.jihoon.dynamicisland.action.TEST_EXPAND"
        const val ACTION_TEST_PROFILE = "com.jihoon.dynamicisland.action.TEST_PROFILE"
        // v1.3.6: 선택한 알림 확장 애니메이션 스타일 미리보기
        const val ACTION_TEST_EXPAND_ANIM = "com.jihoon.dynamicisland.action.TEST_EXPAND_ANIM"
        const val ACTION_PREVIEW_EXPAND_ANIM = ACTION_TEST_EXPAND_ANIM
        // v1.3.7: 알림창 두께·크기 슬라이더용 실시간 샘플 알림 (고정 key → 재확장 없이 크기만 갱신)
        const val ACTION_TEST_NOTIFICATION_PREVIEW = "com.jihoon.dynamicisland.action.TEST_NOTIFICATION_PREVIEW"
        const val PREVIEW_NOTIF_KEY = "__preview_kakao__"
        // v1.3.9: 음악 플레이어 카드 미리보기 (설정 카드 ⑧ '음악 미리보기' 버튼)
        const val ACTION_TEST_MEDIA_PREVIEW = "com.jihoon.dynamicisland.action.TEST_MEDIA_PREVIEW"
        private const val DEMO_PREVIEW_SHOW_MS = 4500L
        const val EXTRA_TEST_TYPE = "test_type"
        const val TEST_TYPE_KAKAO = 0
        const val TEST_TYPE_LINE = 1
        const val TEST_TYPE_GENERIC = 2
        const val PROFILE_DEMO_COUNT = 14

        const val NOTIFICATION_CHANNEL_ID = "dynamic_island_service"
        const val FOREGROUND_NOTIFICATION_ID = 7101

        private const val NOTIFICATION_SHOW_MS = 4500L
        private const val STICKY_COLLAPSE_MS = 5200L
        private const val CHARGING_SHOW_MS = 3400L
        private const val LOW_BATTERY_SHOW_MS = 4200L
        private const val TRANSFER_DONE_SHOW_MS = 1800L
        private const val TRANSIENT_SHOW_MS = 2300L
        private const val IDLE_DEMO_SHOW_MS = 3600L
        private const val DRAG_LONG_PRESS_MS = 380L

        // v1.3.11: 음악 전송 명령이 반영됐는지 확인하는 지연과 미디어 상태 자가 복구 주기
        private const val TRANSPORT_VERIFY_MS = 450L
        private const val MEDIA_WATCHDOG_MS = 2000L
        private const val MEDIA_WATCHDOG_BG_MS = 8000L

        private const val BATTERY_CARD_HEIGHT_DP = 132f
        private const val EXPANDED_RADIUS_DP = 26f
        private const val EXPANDED_MAX_WIDTH_DP = 400f
        private const val EXPANDED_SIDE_MARGIN_DP = 12f

        // v1.3.1: 세로 엣지 패널 폭·길이 고정 상수 해제(IslandPrefs.edgeWidthDp / edgeLengthDp 사용)
        private const val EDGE_EXPANDED_MAX_W_DP = 330f
        // v1.3.1: 엣지 바 최소 터치 폭(바가 아주 얇아도 화면 안쪽으로 터치 여유를 확보)
        private const val EDGE_MIN_TOUCH_W_DP = 36f
        // v1.3.1: 세로 엣지 패널 이벤트 모프 확장 — 평소 슬림 두께에서 +12dp(최소 36dp)로 부드럽게 두꺼워짐
        private const val EDGE_EVENT_BOOST_DP = 12f
        private const val EDGE_EVENT_MIN_W_DP = 36f
        // v1.3.1: 유휴 자동 반투명 (5초 무조작 → 설정 투명도의 45%)
        private const val IDLE_DIM_DELAY_MS = 5000L
        private const val IDLE_DIM_FACTOR = 0.45f
        private const val DUAL_BUBBLE_D_DP = 30f
        private const val DUAL_BUBBLE_GAP_DP = 6f

        // v1.2.0 애니메이션: 펼침은 살짝 스프링, 접힘은 부드러운 감속 곡선
        private const val EXPAND_DURATION_MS = 380L
        private const val COLLAPSE_DURATION_MS = 320L
        private const val EXPAND_OVERSHOOT_TENSION = 0.85f
        private const val BOX_MARGIN_FACTOR = 1.08f
        private const val BOX_MARGIN_DP = 10f
        private const val HIDE_DURATION_MS = 280L
        private const val EMERGE_DURATION_MS = 340L
        private const val DOT_SIZE_DP = 24f

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var instance: DynamicIslandService? = null
            private set

        /** v1.3.0: 블루투스/유선 이어폰 등 오디오 기기 연결 감지 대상 */
        private val HEADSET_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER
        )
    }

    private enum class Mode { HIDDEN, IDLE, COMPACT, MEDIA_EXPANDED, NOTIF_EXPANDED, DEMO_EXPANDED, BATTERY_EXPANDED }
    private enum class Cat { NONE, COMPACT, VCOMPACT, MEDIA, NOTIF, BATTERY }
    private data class TransientEvent(val profile: IslandProfileType, val label: String, val sub: String = "")

    private lateinit var prefs: IslandPrefs
    private lateinit var windowManager: WindowManager
    private lateinit var batteryReceiver: BatteryReceiver

    // 오버레이 뷰
    private var rootView: FrameLayout? = null
    private var morphView: IslandMorphLayout? = null
    private var compactContent: LinearLayout? = null
    private var compactArt: ImageView? = null
    private var compactLabel: TextView? = null
    private var compactWave: WaveformView? = null
    private var compactChargingGroup: LinearLayout? = null
    private var compactBolt: ImageView? = null
    private var compactPercent: TextView? = null
    private var verticalCompact: LinearLayout? = null
    private var vStatusDot: View? = null
    private var vArt: ImageView? = null
    private var vBattery: BatteryGaugeView? = null
    private var vWave: WaveformView? = null
    private var vBolt: ImageView? = null
    private var vPercent: TextView? = null
    private var vPlay: ImageButton? = null
    private var mediaExpanded: LinearLayout? = null
    private var mediaRow: LinearLayout? = null
    private var mediaTextColumn: LinearLayout? = null
    private var mediaControls: LinearLayout? = null
    private var batteryCard: BatteryCardView? = null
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
    private var currentProfile: IslandProfileType = IslandProfileType.IDLE
    private var currentExpanded: Boolean = false
    private var visible: Boolean = false
    private var currentW: Float = 0f
    private var currentH: Float = 0f
    private var currentRadius: Float = 0f
    private var currentTop: Float = 0f
    private var currentCenterX: Float = 0f
    private var currentStroke: Int? = null
    private var stateReserveW: Float = 0f

    private var mediaInfo: MediaInfo? = null
    private var notification: NotifInfo? = null
    private var chargingLevel: Int? = null
    private var userExpanded: Boolean = false
    private var batteryExpanded: Boolean = false
    private var demoActive: Boolean = false
    private var demoPreviewTimeout: Runnable? = null
    private var demoProfileIndex: Int = -1
    private var lastCharging: Boolean = false
    private var lastCountedLevel: Int = Int.MIN_VALUE

    /** v1.1.1: 화면 녹화가 진행 중이면 알약을 완전히 숨김 */
    @Volatile
    private var screenRecordingActive: Boolean = IslandNotificationListener.isScreenRecordingActive

    // v1.3.1: 유휴 자동 반투명 상태
    private var idleDimmed: Boolean = false
    private val idleDimRunnable = object : Runnable {
        override fun run() {
            if (prefs.idleAutoDim && visible && displayMode != Mode.HIDDEN) {
                idleDimmed = true
                applyMode(resetIdle = false)
            }
        }
    }

    // ---- v1.3.0 상태 ----
    private var videoPlaying: Boolean = false
    private var musicOnlyPlaying: Boolean = false
    // v1.3.5: 선택(opt-in) UsageStats 포그라운드 감지 상태 + 앱 라벨 캐시
    private var foregroundPackage: String? = null
    private var foregroundMonitor: ForegroundAppMonitor? = null
    private val appLabelCache = HashMap<String, String>()
    private var notifCollapsed: Boolean = false
    private var transferDone: Boolean = false
    private var callStartElapsed: Long = 0L
    private var transient: TransientEvent? = null
    private var lowBatteryLevel: Int? = null
    private var lowBatteryNotified: Boolean = false
    private var lastBatteryLevel: Int = 100
    private var lastRingerMode: Int = -1
    private var lastPowerSave: Boolean? = null

    // ---- v1.3.8 스마트 감지 센서 (Auto-Peek) 상태 ----
    private var peekActive: Boolean = false
    private var peekDurationMs: Long = 5000L
    private var peekHeld: Boolean = false
    private var peekTimerScheduled: Boolean = false
    private var wakeZoneView: View? = null
    private var wakeZoneTouchDown: Boolean = false
    private var fullChargeNotified: Boolean = false
    private var lastMusicPlaying: Boolean = false
    private var lastMusicKey: String? = null
    private var homePackageName: String? = null
    private var homePackageResolved: Boolean = false
    private val peekEndRunnable = Runnable { onPeekEnd() }
    private val screenPowerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // v1.3.8: 화면이 꺼지면 peek·깨우기 존을 즉시 정리
                    if (prefs.autoPeekEnabled) {
                        if (peekActive || peekTimerScheduled) {
                            endPeek(expired = true)
                        } else {
                            clearAutoPeekTransients()
                            if (rootView != null) applyMode()
                        }
                    } else if (rootView != null) applyMode()
                }
                Intent.ACTION_SCREEN_ON -> {
                    // 화면 꺼진 동안 쌓인 stale 이벤트 정리 후 표시 갱신
                    if (prefs.autoPeekEnabled && !peekActive) clearAutoPeekTransients()
                    if (rootView != null) applyMode()
                }
            }
        }
    }

    // v1.3.2: GitHub 원격 캐릭터 팩 (filesDir/characters.json 캐시)
    private var remotePack: RemoteCharacterManager.RemotePack? = null

    // v1.3.3: 배경 없는 단일 아이콘(프레임리스) 대기 상태
    private var framelessIdle: Boolean = false
    private var idleDemoTimeout: Runnable? = null

    // 드래그 상태
    private var draggingNow: Boolean = false
    private var dragTapCancelled: Boolean = false
    private var dragMoved: Boolean = false
    private var dragDownRawX: Float = 0f
    private var dragDownRawY: Float = 0f

    // 애니메이터와 타이머
    private var sizeAnimator: ValueAnimator? = null
    private var edgeMorphAnimator: ValueAnimator? = null
    private var hideAnimator: ValueAnimator? = null
    private var emergeAnimator: ValueAnimator? = null
    private var chargingPercentAnimator: ValueAnimator? = null
    private var boltAnimator: ValueAnimator? = null
    private var notificationTimeout: Runnable? = null
    private var chargingTimeout: Runnable? = null
    private var transientTimeout: Runnable? = null
    private var lowBatteryTimeout: Runnable? = null
    private var transferDoneTimeout: Runnable? = null

    private val handler = Handler(Looper.getMainLooper())

    private val progressTicker = object : Runnable {
        override fun run() {
            if (!visible || displayMode != Mode.MEDIA_EXPANDED || mediaInfo == null) return
            updateMediaProgress()
            handler.postDelayed(this, 1000L)
        }
    }

    // v1.3.11: 미디어 세션 콜백이 누락되거나 플레이어가 상태 갱신을 늦게 해도 다시 읽어 자가 복구합니다.
    // 오버레이가 보일 때는 2초, 숨어 있을 때는 8초 간격(백그라운드 배터리 절약).
    private val mediaWatchdog = object : Runnable {
        override fun run() {
            handler.removeCallbacks(this)
            if (mediaInfo == null) return
            try {
                IslandNotificationListener.instance?.refreshNow()
            } catch (_: Exception) {
            }
            if (mediaInfo != null) handler.postDelayed(this, if (visible) MEDIA_WATCHDOG_MS else MEDIA_WATCHDOG_BG_MS)
        }
    }

    private val mediaRefreshRunnable = Runnable {
        try {
            IslandNotificationListener.instance?.refreshNow()
        } catch (_: Exception) {
        }
    }

    private val callTicker = object : Runnable {
        override fun run() {
            if (!visible || displayMode != Mode.COMPACT) return
            val n = notification ?: return
            if (n.profile != IslandProfileType.CALL || !notifCollapsed) return
            compactLabel?.text = callLabelText()
            handler.postDelayed(this, 1000L)
        }
    }

    private val dragLongPressRunnable = Runnable {
        if (!draggingNow && visible && displayMode != Mode.HIDDEN) {
            draggingNow = true
            dragMoved = false
            sizeAnimator?.cancel(); sizeAnimator = null
            emergeAnimator?.cancel(); emergeAnimator = null
            hideAnimator?.cancel(); hideAnimator = null
            edgeMorphAnimator?.cancel(); edgeMorphAnimator = null
            morphView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (rootView != null) {
            if (key == null || key == IslandPrefs.KEY_HIDE_IN_CAPTURE) applyCapturePolicy()
            // v1.3.5: 영상 숨김 관련 설정이 바뀌면 재생 요약을 다시 계산하고 포그라운드 감지도 즉시 갱신
            if (key == null || key.startsWith("video_") || key == "auto_hide_in_landscape") {
                try {
                    IslandNotificationListener.instance?.refreshNow()
                } catch (_: Exception) {
                }
                foregroundMonitor?.refreshNow()
            }
            // v1.3.8: Auto-Peek 설정이 바뀌면 포그라운드 감지(앱 전환 센서)를 즉시 갱신하고,
            // 마스터를 끄면 진행 중인 peek 를 이벤트 정리 없이 종료
            if (key == null || key.startsWith("auto_peek") || key == "full_charge_pct") {
                foregroundMonitor?.refreshNow()
                if (!prefs.autoPeekEnabled && peekActive) {
                    handler.removeCallbacks(peekEndRunnable)
                    peekTimerScheduled = false
                    peekActive = false
                    peekHeld = false
                }
            }
            applyMode()
        }
    }
    // v1.3.0 수신기들 (권한 추가 없음)
    private val ringerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val am = getSystemService(AudioManager::class.java) ?: return
            val mode = am.ringerMode
            if (mode == lastRingerMode) return
            lastRingerMode = mode
            val label = when (mode) {
                AudioManager.RINGER_MODE_SILENT -> tr(R.string.ringer_silent)
                AudioManager.RINGER_MODE_VIBRATE -> tr(R.string.ringer_vibrate)
                else -> tr(R.string.ringer_sound)
            }
            showTransient(IslandProfileType.RINGER_MODE, label, "", 2200L)
        }
    }

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val pm = getSystemService(PowerManager::class.java) ?: return
            val on = pm.isPowerSaveMode
            if (lastPowerSave == on) return
            lastPowerSave = on
            val label = tr(if (on) R.string.power_save_on else R.string.power_save_off)
            showTransient(IslandProfileType.POWER_SAVE, label, "", 2200L)
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            val devices = addedDevices ?: return
            val device = devices.firstOrNull { it.type in HEADSET_TYPES } ?: return
            val name = try {
                device.productName?.toString()?.trim().orEmpty()
            } catch (_: Exception) {
                ""
            }
            val label = name.ifEmpty { tr(R.string.bluetooth_audio_device) }
            showTransient(IslandProfileType.BLUETOOTH, label, tr(R.string.bluetooth_connected), 2600L)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate() {
        super.onCreate()
        instance = this
        isRunning = true
        prefs = IslandPrefs(this)
        windowManager = getSystemService(WindowManager::class.java)

        screenRecordingActive = IslandNotificationListener.isScreenRecordingActive

        createNotificationChannel()
        startForeground(FOREGROUND_NOTIFICATION_ID, buildForegroundNotification())
        remotePack = RemoteCharacterManager.loadCached(this)
        inflateOverlay()

        prefs.registerListener(prefListener)

        lastCharging = BatteryReceiver.isCurrentlyCharging(this)
        lastBatteryLevel = BatteryReceiver.readBatteryPercent(this)
        lowBatteryNotified = lastBatteryLevel in 1..20
        fullChargeNotified = lastCharging && lastBatteryLevel >= prefs.fullChargePct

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

        registerSystemListeners()

        handler.post { IslandNotificationListener.instance?.refreshNow() }

        // v1.3.5: 선택(opt-in) '사용 정보 접근' 기반 포그라운드 감시 시작 (권한 없으면 조용히 대기)
        // v1.3.8: Auto-Peek 앱 전환 센서도 같은 감시를 사용
        foregroundMonitor = ForegroundAppMonitor(
            context = this,
            isEnabled = {
                (prefs.autoHideInVideo && prefs.videoUsageDetect) ||
                    (prefs.autoPeekEnabled && prefs.autoPeekOnAppSwitch)
            }
        ) { pkg -> onForegroundPackageChanged(pkg) }
        foregroundMonitor?.start()
    }

    /** v1.3.2: 원격 캐릭터 팩 캐시를 다시 읽고 오버레이에 즉시 반영 (설정에서 업데이트 버튼을 누른 뒤 호출) */
    fun reloadRemotePack() {
        remotePack = RemoteCharacterManager.loadCached(this)
        handler.post { if (rootView != null) applyMode() }
    }

    private fun registerSystemListeners() {
        try {
            val am = getSystemService(AudioManager::class.java)
            lastRingerMode = am?.ringerMode ?: -1
            am?.registerAudioDeviceCallback(audioDeviceCallback, handler)
        } catch (e: Exception) {
            Log.w(TAG, "Audio manager hook failed", e)
        }
        try {
            registerReceiver(
                ringerReceiver,
                IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
                Context.RECEIVER_NOT_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "Ringer receiver register failed", e)
        }
        try {
            val pm = getSystemService(PowerManager::class.java)
            lastPowerSave = pm?.isPowerSaveMode
            registerReceiver(
                powerSaveReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                Context.RECEIVER_NOT_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "Power save receiver register failed", e)
        }
        // v1.3.8: 화면 꺼짐/켜짐 — peek·깨우기 존 정리
        try {
            registerReceiver(
                screenPowerReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                },
                Context.RECEIVER_NOT_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "Screen power receiver register failed", e)
        }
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
            ACTION_TEST_PROFILE -> {
                onTestProfile()
            }
            ACTION_TEST_EXPAND_ANIM -> {
                previewExpandAnimation()
            }
            ACTION_TEST_NOTIFICATION_PREVIEW -> {
                previewNotificationCard()
            }
            ACTION_TEST_MEDIA_PREVIEW -> {
                previewMusicCard()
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
        try {
            foregroundMonitor?.stop()
        } catch (_: Exception) {
        }
        handler.removeCallbacksAndMessages(null)
        notificationTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout?.let { handler.removeCallbacks(it) }
        transientTimeout?.let { handler.removeCallbacks(it) }
        lowBatteryTimeout?.let { handler.removeCallbacks(it) }
        transferDoneTimeout?.let { handler.removeCallbacks(it) }
        demoPreviewTimeout?.let { handler.removeCallbacks(it) }
        demoPreviewTimeout = null
        handler.removeCallbacks(dragLongPressRunnable)
        try {
            prefs.unregisterListener(prefListener)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(ringerReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(powerSaveReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(screenPowerReceiver)
        } catch (_: Exception) {
        }
        // v1.3.8: 깨우기 존 창 정리
        removeWakeZone()
        peekTimerScheduled = false
        peekActive = false
        try {
            getSystemService(AudioManager::class.java)?.unregisterAudioDeviceCallback(audioDeviceCallback)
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
        morphView = v.findViewById(R.id.islandHost)
        compactContent = v.findViewById(R.id.compactContent)
        compactArt = v.findViewById(R.id.compactArt)
        compactLabel = v.findViewById(R.id.compactLabel)
        compactWave = v.findViewById(R.id.compactWave)
        compactChargingGroup = v.findViewById(R.id.compactChargingGroup)
        compactBolt = v.findViewById(R.id.compactBolt)
        compactPercent = v.findViewById(R.id.compactPercent)
        verticalCompact = v.findViewById(R.id.verticalCompact)
        vStatusDot = v.findViewById(R.id.vStatusDot)
        vArt = v.findViewById(R.id.vArt)
        vBattery = v.findViewById(R.id.vBattery)
        vWave = v.findViewById(R.id.vWave)
        vBolt = v.findViewById(R.id.vBolt)
        vPercent = v.findViewById(R.id.vPercent)
        vPlay = v.findViewById(R.id.vPlay)
        mediaExpanded = v.findViewById(R.id.mediaExpanded)
        mediaRow = v.findViewById(R.id.mediaRow)
        mediaTextColumn = v.findViewById(R.id.mediaTextColumn)
        mediaControls = v.findViewById(R.id.mediaControls)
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
        batteryCard = v.findViewById(R.id.batteryCard)

        vWave?.vertical = true

        // v1.3.1: 엣지 패널 배터리 % 텍스트는 한 줄·폭 안에 고정
        vPercent?.let {
            it.isSingleLine = true
            it.ellipsize = android.text.TextUtils.TruncateAt.END
            it.gravity = Gravity.CENTER
            it.maxLines = 1
        }

        val ovalOutline = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        compactArt?.outlineProvider = ovalOutline
        compactArt?.clipToOutline = true
        mediaArt?.outlineProvider = ovalOutline
        mediaArt?.clipToOutline = true
        vArt?.outlineProvider = ovalOutline
        vArt?.clipToOutline = true

        notifIcon?.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dpF(14f))
            }
        }
        notifIcon?.clipToOutline = true

        morphView?.setOnTouchListener(object : View.OnTouchListener {
            override fun onTouch(view: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragDownRawX = e.rawX
                        dragDownRawY = e.rawY
                        dragTapCancelled = false
                        dragMoved = false
                        draggingNow = false
                        // v1.3.8: 손가락이 닿아 있는 동안 Auto-Peek 숨김 타이머 일시정지
                        peekHeld = true
                        ensurePeekTimer()
                        noteUserActivity()
                        if (prefs.dragToMove) handler.postDelayed(dragLongPressRunnable, DRAG_LONG_PRESS_MS)
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - dragDownRawX
                        val dy = e.rawY - dragDownRawY
                        if (draggingNow) {
                            if (!dragMoved && (abs(dx) > dpF(6f) || abs(dy) > dpF(6f))) dragMoved = true
                            if (dragMoved) moveWindowByCenter(e.rawX, e.rawY)
                        } else {
                            if (abs(dx) > dpF(14f) || abs(dy) > dpF(14f)) {
                                dragTapCancelled = true
                                handler.removeCallbacks(dragLongPressRunnable)
                            }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(dragLongPressRunnable)
                        val wasDrag = draggingNow
                        draggingNow = false
                        // v1.3.8: 손을 떼면 peek 타이머를 N초로 새로 시작
                        peekHeld = false
                        if (wasDrag && dragMoved) {
                            finishDrag()
                        } else if (e.actionMasked == MotionEvent.ACTION_UP && !dragTapCancelled) {
                            view.performClick()
                            onHostTapped()
                        } else {
                            ensurePeekTimer()
                        }
                        return true
                    }
                }
                return false
            }
        })
        btnPrev?.setOnClickListener { onSkipTapped(-1) }
        btnPlay?.setOnClickListener { onPlayPauseTapped() }
        btnNext?.setOnClickListener { onSkipTapped(1) }
        vPlay?.setOnClickListener { onPlayPauseTapped() }

        val initW = max(1, dp(prefs.effectivePillWidthDp))
        val initH = max(1, dp(prefs.pillHeightDp))
        val (initX, initY) = computeWindowXy(initW, initH)
        val lp = WindowManager.LayoutParams(
            initW,
            initH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            overlayWindowFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initX
            y = initY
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

    private fun overlayWindowFlags(): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (prefs.hideInCapture) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        return flags
    }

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
        // v1.3.8: 깨우기 존 창도 같은 캡처 차단 정책을 따른다
        wakeZoneView?.let { wv ->
            val wlp = wv.layoutParams as? WindowManager.LayoutParams ?: return@let
            val whas = (wlp.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
            if (want != whas) {
                wlp.flags = if (want) wlp.flags or WindowManager.LayoutParams.FLAG_SECURE
                else wlp.flags and WindowManager.LayoutParams.FLAG_SECURE.inv()
                try {
                    windowManager.updateViewLayout(wv, wlp)
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setScreenRecordingActive(active: Boolean) {
        if (screenRecordingActive == active) return
        screenRecordingActive = active
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (rootView != null) applyMode()
        } else {
            handler.post { if (rootView != null) applyMode() }
        }
    }

    /** v1.3.5: '사용 정보 접근' 허용 직후처럼 포그라운드 감지를 즉시 다시 읽게 함 (MainActivity 에서 호출) */
    fun refreshForegroundDetection() {
        val run = {
            foregroundMonitor?.refreshNow()
            if (rootView != null) applyMode()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else handler.post(run)
    }

    private fun onForegroundPackageChanged(pkg: String?) {
        // v1.3.6: 패키지가 바뀌면 항상 applyMode — before==after 로 상태 변화를 놓치지 않음
        val prev = foregroundPackage
        foregroundPackage = pkg
        // v1.3.8: 앱 전환 감지 — 새 앱으로 전환된 순간 N초 등장 후 자동 숨김
        //  · 자기 자신·기본 홈 런처·영상 숨김(우선)은 제외. 일시 시스템 패키지는 ForegroundAppMonitor가 이미 무시.
        val switched = !pkg.isNullOrEmpty() && pkg != prev && pkg != packageName && pkg != resolveHomePackage()
        if (switched && prefs.autoPeekEnabled && prefs.autoPeekOnAppSwitch && rootView != null) {
            if (!videoHideActive()) {
                startPeek(peekBaseMs())
            }
        }
        if (rootView != null) applyMode()
    }

    /** v1.3.8: 기본 홈 런처 패키지 (앱 전환 peek 제외용) */
    private fun resolveHomePackage(): String? {
        if (!homePackageResolved) {
            homePackageResolved = true
            homePackageName = try {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            } catch (_: Exception) {
                null
            }
        }
        return homePackageName
    }

    /** v1.3.6: 설정 ⑥ 카드 진단 1줄용 상태 텍스트 (실기기에서 마지막 감지 앱·분류·숨김·권한을 눈으로 확인) */
    fun detectionStatusText(): String {
        val granted = ForegroundAppMonitor.hasUsageAccess(this)
        val pkg = foregroundPackage
        val kind: String
        val appText: String
        if (pkg.isNullOrEmpty()) {
            kind = "-"
            appText = tr(R.string.video_diag_none)
        } else {
            val label = appLabelCached(pkg)
            appText = if (label.isNotEmpty() && label != pkg) "$label ($pkg)" else pkg
            kind = VideoAppClassifier.classify(pkg, label, videoOverrides()).name
        }
        val hideText = if (videoHideActive()) "ON" else "OFF"
        val permText = if (granted) "OK" else "OFF"
        return tr(R.string.video_diag_status, appText, kind, hideText, permText)
    }

    private fun videoOverrides(): VideoAppOverrides = VideoAppOverrides(
        forceHide = prefs.videoHideForcePackages,
        forceShow = prefs.videoHideExcludePackages
    )

    private fun appLabelCached(pkg: String): String {
        appLabelCache[pkg]?.let { return it }
        val label = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            ""
        }
        if (appLabelCache.size > 200) appLabelCache.clear()
        appLabelCache[pkg] = label
        return label
    }

    /** IslandNotificationListener 에서 미디어 세션이 바뀔 때 호출 */
    fun onMediaChanged(info: MediaInfo?) {
        // v1.3.11: 같은 상태가 다시 오면 UI를 다시 그리지 않습니다(2초 주기 watchdog 재조회와 충돌 방지).
        if (info != null && info == mediaInfo) return
        // v1.3.8: 음악 감지 — 재생 시작(false→true) 또는 곡/트랙 변경 시에만 N초 등장 후 숨김
        val playing = info?.isPlaying == true
        val key = if (info != null) AutoPeekBook.musicKey(info.packageName, info.title, info.artist) else ""
        val ev = AutoPeekBook.musicEvent(lastMusicPlaying, lastMusicKey, playing, key)
        lastMusicPlaying = playing
        if (playing) lastMusicKey = key
        mediaInfo = info
        if (info == null) {
            userExpanded = false
            handler.removeCallbacks(mediaWatchdog)
        } else {
            handler.removeCallbacks(mediaWatchdog)
            handler.postDelayed(mediaWatchdog, MEDIA_WATCHDOG_MS)
        }
        if (ev != AutoPeekBook.MusicEvent.NONE && prefs.autoPeekEnabled && prefs.autoPeekMusicEvents && rootView != null) {
            if (!videoHideActive()) startPeek(peekBaseMs())
        }
        if (rootView != null) applyMode()
    }

    /** v1.3.0: 미디어 세션 중 영상 앱 재생 여부 (영상 자동 숨김용) */
    fun onPlaybackPresence(video: Boolean, musicOnly: Boolean) {
        if (videoPlaying == video && musicOnlyPlaying == musicOnly) return
        videoPlaying = video
        musicOnlyPlaying = musicOnly
        if (rootView != null) {
            if (Looper.myLooper() == Looper.getMainLooper()) applyMode() else handler.post { applyMode() }
        }
    }

    /** IslandNotificationListener 에서 새 알림이 올 때 호출 */
    fun onNotificationReceived(info: NotifInfo) {
        val prevKey = notification?.key
        val sameKey = info.key.isNotEmpty() && info.key == prevKey
        notification = info
        demoActive = false
        cancelDemoPreview()
        batteryExpanded = false
        chargingTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout = null
        if (chargingLevel != null) {
            chargingLevel = null
            stopBolt()
            chargingPercentAnimator?.cancel()
        }
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        transferDoneTimeout?.let { handler.removeCallbacks(it) }
        transferDoneTimeout = null
        if (!sameKey || info.isLine) {
            // v1.3.10: 같은 키로 LINE 알림이 갱신(일본어→한국어 번역 교체)될 때도 펼친 상태로 즉시 표시
            notifCollapsed = false
            transferDone = false
            if (!sameKey && info.profile == IslandProfileType.CALL) callStartElapsed = SystemClock.elapsedRealtime()
        }

        if (info.profile == IslandProfileType.TRANSFER) {
            if (info.progress >= 100) {
                transferDone = true
                val r = Runnable {
                    transferDoneTimeout = null
                    transferDone = false
                    if (notification?.key == info.key) notification = null
                    applyMode()
                }
                transferDoneTimeout = r
                handler.postDelayed(r, TRANSFER_DONE_SHOW_MS)
            } else {
                transferDone = false
            }
        }

        if (info.sticky) {
            if (info.profile == IslandProfileType.CALL || info.profile == IslandProfileType.TIMER ||
                info.profile == IslandProfileType.NAVIGATION
            ) {
                val r = Runnable {
                    notificationTimeout = null
                    if (notification?.key == info.key) {
                        notifCollapsed = true
                        applyMode()
                    }
                }
                notificationTimeout = r
                handler.postDelayed(r, STICKY_COLLAPSE_MS)
            }
            // TRANSFER sticky 는 진행률이 갱신되는 동안 유지 (제거 시 onNotificationRemovedByKey)
        } else {
            // v1.3.8: Auto-Peek 모드에서는 비고정 알림의 4.5초 자동 제거 타이머를 걸지 않고
            // peek 만료(clearAutoPeekTransients)가 제어합니다.
            if (!prefs.autoPeekEnabled) {
                val r = Runnable {
                    notificationTimeout = null
                    if (notification?.key == info.key) notification = null
                    notifCollapsed = false
                    transferDone = false
                    applyMode()
                }
                notificationTimeout = r
                val delay = if (info.profile == IslandProfileType.TRANSFER) 3000L else NOTIFICATION_SHOW_MS
                handler.postDelayed(r, delay)
            }
        }
        // v1.3.8: 알림 감지 — 알림 올 때 등장, 터치/확장 중 정지, 손 떼고 N초 뒤 숨김.
        //  · 고정(pinned: 타이머 alwaysShow / 통화)은 peek 없이도 계속 표시.
        //  · 타이머 alwaysShow OFF(이벤트 모드)에서는 같은 알림 갱신(sameKey)으로 다시 띄우지 않음.
        if (prefs.autoPeekEnabled) {
            val isTimer = info.profile == IslandProfileType.TIMER
            val pinned = AutoPeekBook.isPinned(isTimer, info.profile == IslandProfileType.CALL, prefs.autoPeekTimerAlwaysShow)
            val timerEventUpdate = isTimer && !prefs.autoPeekTimerAlwaysShow && sameKey
            if (!pinned && !timerEventUpdate) {
                startPeek(peekBaseMs())
                return
            }
        }
        applyMode()
    }

    /** v1.3.0: 고정 알림(통화·타이머·내비·전송)이 사라졌을 때 */
    fun onNotificationRemovedByKey(key: String) {
        if (notification?.key != key) return
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        transferDoneTimeout?.let { handler.removeCallbacks(it) }
        transferDoneTimeout = null
        notification = null
        notifCollapsed = false
        transferDone = false
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (rootView != null) applyMode()
        } else {
            handler.post { if (rootView != null) applyMode() }
        }
    }

    private fun showTransient(profile: IslandProfileType, label: String, sub: String = "", durationMs: Long = TRANSIENT_SHOW_MS) {
        transientTimeout?.let { handler.removeCallbacks(it) }
        transient = TransientEvent(profile, label, sub)
        if (prefs.autoPeekEnabled) {
            // v1.3.8: Auto-Peek 모드에서는 이 이벤트도 peek 창으로 보여 주고 만료 시 정리
            transientTimeout = null
            startPeek(durationMs)
            return
        }
        val r = Runnable {
            transientTimeout = null
            transient = null
            applyMode()
        }
        transientTimeout = r
        handler.postDelayed(r, durationMs)
        applyMode()
    }

    // --------------------------------------------------- v1.3.8 스마트 감지 센서 (Auto-Peek)

    private fun peekBaseMs(): Long = AutoPeekBook.timeoutMs(prefs.autoPeekTimeoutSec)

    /**
     * Auto-Peek 기간 시작. 같은 순간 여러 트리거가 겹쳐도 타이머를 N초로 새로 채웁니다.
     * 화면이 꺼져 있으면 무시합니다(충전 중 꽂기 등).
     */
    private fun startPeek(durationMs: Long = peekBaseMs()) {
        if (!prefs.autoPeekEnabled) return
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return
        peekActive = true
        peekDurationMs = durationMs
        handler.removeCallbacks(peekEndRunnable)
        peekTimerScheduled = false
        if (rootView != null) applyMode() else ensurePeekTimer()
    }

    private fun endPeek(expired: Boolean) {
        handler.removeCallbacks(peekEndRunnable)
        peekTimerScheduled = false
        peekActive = false
        peekHeld = false
        if (expired) clearAutoPeekTransients()
        if (rootView != null) applyMode()
    }

    private fun onPeekEnd() {
        peekTimerScheduled = false
        if (!prefs.autoPeekEnabled || !peekActive) return
        // 손가락·확장 카드 등으로 보고 있는 중이면 만료하지 않고 대기(ensurePeekTimer 가 재개)
        if (peekHeld || userExpanded || batteryExpanded || demoActive) return
        endPeek(expired = true)
    }

    /**
     * peek 만료 시 화면 정리. 고정(pinned: 타이머 alwaysShow / 통화) 알림은 보존합니다.
     * 타이머 알림은 alwaysShow OFF 여도 지우지 않고 computeMode 가 숨김 — 깨우기로 다시 볼 수 있게.
     */
    private fun clearAutoPeekTransients() {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        transferDoneTimeout?.let { handler.removeCallbacks(it) }
        transferDoneTimeout = null
        val n = notification
        val pinned = n != null && AutoPeekBook.isPinned(
            isTimer = n.profile == IslandProfileType.TIMER,
            isCall = n.profile == IslandProfileType.CALL,
            alwaysShow = prefs.autoPeekTimerAlwaysShow
        )
        if (n != null && !pinned && n.profile != IslandProfileType.TIMER) {
            notification = null
            notifCollapsed = false
            transferDone = false
        }
        transientTimeout?.let { handler.removeCallbacks(it) }
        transientTimeout = null
        transient = null
        chargingTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout = null
        chargingLevel = null
        batteryExpanded = false
        stopBolt()
        chargingPercentAnimator?.cancel()
        lowBatteryTimeout?.let { handler.removeCallbacks(it) }
        lowBatteryTimeout = null
        lowBatteryLevel = null
        idleDemoTimeout?.let { handler.removeCallbacks(it) }
        idleDemoTimeout = null
        demoActive = false
        userExpanded = false
    }

    /**
     * 숨김 타이머 유지/재개. 유지 조건(손가락 DOWN · 미디어 확장 · 배터리 카드 · 데모)이면
     * 타이머를 제거해 계속 보이게 하고, 조건이 풀리면 N초를 새로 채웁니다.
     * applyMode 시작에서 매번 호출되지만 예약 중이면 건드리지 않아 타이머가 연장되지 않습니다.
     */
    private fun ensurePeekTimer() {
        if (!prefs.autoPeekEnabled || !peekActive) {
            if (peekTimerScheduled) {
                handler.removeCallbacks(peekEndRunnable)
                peekTimerScheduled = false
            }
            return
        }
        val held = peekHeld || userExpanded || batteryExpanded || demoActive
        if (held) {
            if (peekTimerScheduled) {
                handler.removeCallbacks(peekEndRunnable)
                peekTimerScheduled = false
            }
            return
        }
        if (!peekTimerScheduled) {
            peekTimerScheduled = true
            handler.postDelayed(peekEndRunnable, peekDurationMs)
        }
    }

    private fun isScreenInteractive(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return pm == null || pm.isInteractive
    }

    // -------------------------------------------------- v1.3.8 깨우기 존 (투명 오버레이 창)

    private fun updateWakeZoneFor(mode: Mode) {
        val show = mode == Mode.HIDDEN && prefs.autoPeekEnabled && prefs.autoPeekWakeZone &&
            !videoHideActive() && !screenRecordingActive && isScreenInteractive() && rootView != null
        if (!show) {
            removeWakeZone()
            return
        }
        if (wakeZoneView != null) {
            positionWakeZone()
            return
        }
        if (!Settings.canDrawOverlays(this)) return
        val box = wakeZoneBoxPx()
        val v = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = tr(R.string.auto_peek_wake_zone_cd)
            isClickable = true
            setOnTouchListener { view, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        wakeZoneTouchDown = true
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val tap = wakeZoneTouchDown
                        wakeZoneTouchDown = false
                        if (tap) {
                            view.performClick()
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            // 즉시 N초 소환
                            startPeek(peekBaseMs())
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        wakeZoneTouchDown = false
                        true
                    }
                    else -> true
                }
            }
        }
        val lp = WindowManager.LayoutParams(
            box.width,
            box.height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            wakeZoneWindowFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = box.left
            y = box.top
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            fitInsetsTypes = 0
            title = "DynamicIslandWakeZone"
        }
        try {
            windowManager.addView(v, lp)
            wakeZoneView = v
        } catch (e: Exception) {
            Log.w(TAG, "Failed to add wake zone window", e)
            wakeZoneView = null
        }
    }

    private fun wakeZoneWindowFlags(): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (prefs.hideInCapture) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        return flags
    }

    private fun positionWakeZone() {
        val v = wakeZoneView ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val box = wakeZoneBoxPx()
        if (lp.width == box.width && lp.height == box.height && lp.x == box.left && lp.y == box.top) return
        lp.width = box.width
        lp.height = box.height
        lp.x = box.left
        lp.y = box.top
        try {
            windowManager.updateViewLayout(v, lp)
        } catch (_: Exception) {
        }
    }

    private fun removeWakeZone() {
        val v = wakeZoneView ?: return
        wakeZoneView = null
        wakeZoneTouchDown = false
        try {
            windowManager.removeView(v)
        } catch (_: Exception) {
        }
    }

    private fun wakeZoneBoxPx(): AutoPeekBook.Box = AutoPeekBook.wakeZoneBox(
        screenW = screenWidthPx(),
        screenH = screenHeightPx(),
        density = resources.displayMetrics.density,
        placement = prefs.placement,
        posX = prefs.posXRatio,
        posY = prefs.posYRatio,
        offsetXDp = prefs.offsetXDp,
        offsetYDp = prefs.offsetYDp,
        pillWidthDp = prefs.effectivePillWidthDp,
        pillHeightDp = prefs.pillHeightDp,
        edgeWidthDp = prefs.edgeWidthDp,
        edgeLengthDp = prefs.edgeLengthDp,
        edgeMarginDp = prefs.edgeMarginDp
    )

    // ------------------------------------------------------------------ mode

    /** v1.3.5: 영상 자동 숨김 조건 — 다층 감지 결과를 순수 정책(VideoPlaybackPolicy)에 맡깁니다.
     *  - videoPlaying: MediaSession(음소거·세로 무관) 또는 알림 재생 신호 (IslandNotificationListener 가 계산)
     *  - foregroundKind: 선택(opt-in) UsageStats 포그라운드 앱이 영상 "전용" 앱이면 숨김 (갤러리·SNS 는 재생 신호 필요)
     *  - 가로 모드 규칙은 기존 v1.3.0 동작 유지 (음악 전용만 재생 중이면 예외)
     */
    private fun videoHideActive(): Boolean {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val fgPkg = foregroundPackage
        val fgKind: VideoAppKind? = if (prefs.videoUsageDetect && !fgPkg.isNullOrEmpty() && fgPkg != packageName) {
            VideoAppClassifier.classify(fgPkg, appLabelCached(fgPkg), videoOverrides())
        } else {
            null
        }
        return VideoPlaybackPolicy.videoHideActive(
            autoHideInVideo = prefs.autoHideInVideo,
            autoHideInLandscape = prefs.autoHideInLandscape,
            landscape = landscape,
            videoPlaying = videoPlaying,
            musicOnlyPlaying = musicOnlyPlaying,
            foregroundKind = fgKind
        )
    }

    private fun computeMode(): Mode {
        if (screenRecordingActive) return Mode.HIDDEN
        val vhide = videoHideActive()
        if (vhide && prefs.videoHideNotifications) return Mode.HIDDEN
        // v1.3.8: Auto-Peek 모드 — 평소엔 숨기고, peek 중이거나 고정(pinned) 알림이 있을 때만 표시
        val peekOn = prefs.autoPeekEnabled
        val n = notification
        val pinned = peekOn && n != null && AutoPeekBook.isPinned(
            isTimer = n.profile == IslandProfileType.TIMER,
            isCall = n.profile == IslandProfileType.CALL,
            alwaysShow = prefs.autoPeekTimerAlwaysShow
        )
        val peeking = !peekOn || peekActive || pinned
        if (n != null && peeking) {
            return when {
                n.profile == IslandProfileType.TRANSFER -> Mode.COMPACT
                notifCollapsed -> Mode.COMPACT
                else -> Mode.NOTIF_EXPANDED
            }
        }
        if (vhide) return Mode.HIDDEN
        if (transient != null && peeking) return Mode.COMPACT
        // v1.3.1: 배터리 상태 알약을 터치하면 배터리 충전 상태 카드로 확장
        if ((chargingLevel != null || lowBatteryLevel != null) && peeking) {
            return if (batteryExpanded) Mode.BATTERY_EXPANDED else Mode.COMPACT
        }
        if (demoActive) return Mode.DEMO_EXPANDED
        val m = mediaInfo
        if (m != null) {
            if (userExpanded) return Mode.MEDIA_EXPANDED
            if (m.isPlaying && peeking) return Mode.COMPACT
        }
        if (peekOn) {
            // peek 중인데 이벤트가 없으면 IDLE(아이콘·알약) 잠깐 보여 주고, 아니면 숨김
            return if (peekActive) Mode.IDLE else Mode.HIDDEN
        }
        return if (prefs.hideWhenIdle) Mode.HIDDEN else Mode.IDLE
    }

    private fun resolveProfile(mode: Mode): IslandProfileType = when (mode) {
        Mode.HIDDEN, Mode.IDLE -> IslandProfileType.IDLE
        Mode.MEDIA_EXPANDED, Mode.DEMO_EXPANDED -> IslandProfileType.MUSIC
        Mode.NOTIF_EXPANDED -> notification?.profile ?: IslandProfileType.MESSAGING
        Mode.BATTERY_EXPANDED -> IslandProfileType.BATTERY
        Mode.COMPACT -> when {
            notification != null -> {
                val n = notification!!
                when {
                    n.profile == IslandProfileType.TRANSFER && transferDone -> IslandProfileType.SYSTEM_EVENT
                    n.profile == IslandProfileType.TIMER && !prefs.isVerticalOrientation && mediaInfo?.isPlaying == true -> IslandProfileType.MUSIC
                    else -> n.profile
                }
            }
            transient != null -> transient!!.profile
            chargingLevel != null -> IslandProfileType.BATTERY
            lowBatteryLevel != null -> IslandProfileType.BATTERY
            mediaInfo != null && mediaInfo!!.isPlaying -> IslandProfileType.MUSIC
            else -> IslandProfileType.IDLE
        }
    }

    private fun applyMode(resetIdle: Boolean = true) {
        val root = rootView ?: return
        applyCapturePolicy()
        // v1.3.8: Auto-Peek 숨김 타이머 유지/재개(손·확장 중이면 정지, 풀리면 N초 새로)
        ensurePeekTimer()
        // v1.3.6: 말풍선 모양 프리셋이면 알약/카드 아래 여백에 삼각 꼬리를 그림
        morphView?.setSpeechTail(prefs.pillShapeStyle == PillShapeStyle.BUBBLE)
        val mode = computeMode()
        displayMode = mode
        // v1.3.8: 숨김 상태에서만 투명 깨우기 영역 표시 (영상 숨김·화면 녹화·화면 꺼짐 시 제외)
        updateWakeZoneFor(mode)

        // v1.3.1: 유휴 자동 반투명 — 상태 변화가 있으면 밝게 복귀하고 5초 타이머를 다시 시작
        if (resetIdle) idleDimmed = false
        handler.removeCallbacks(idleDimRunnable)
        if (prefs.idleAutoDim && mode != Mode.HIDDEN) {
            handler.postDelayed(idleDimRunnable, IDLE_DIM_DELAY_MS)
        }

        if (mode == Mode.HIDDEN) {
            handler.removeCallbacks(progressTicker)
            handler.removeCallbacks(callTicker)
            stopBolt()
            chargingPercentAnimator?.cancel()
            compactWave?.setPlaying(false)
            vWave?.setPlaying(false)
            // v1.3.6: 프레임리스 아이콘 → Mode.HIDDEN 전환도 반드시 감춘다.
            // planHidden(): clearCharacter·hideRootView·shrinkWindow 는 항상 true, framelessIdle 이면 페이드 아웃.
            val plan = IslandVisibilityPolicy.planHidden(framelessIdle)
            if (!plan.framelessFade) morphView?.setCharacter(false)
            hideOverlay(immediate = screenRecordingActive, plan = plan)
            framelessIdle = false
            return
        }

        val profile = resolveProfile(mode)
        currentProfile = profile
        val vertical = prefs.isVerticalOrientation
        val lowBattery = (mode == Mode.COMPACT || mode == Mode.BATTERY_EXPANDED) && lowBatteryLevel != null && chargingLevel == null &&
            notification == null && transient == null
        val dual = mode == Mode.COMPACT && !vertical && notification?.profile == IslandProfileType.TIMER &&
            notifCollapsed && mediaInfo?.isPlaying == true
        val expanded = mode == Mode.MEDIA_EXPANDED || mode == Mode.DEMO_EXPANDED || mode == Mode.NOTIF_EXPANDED ||
            mode == Mode.BATTERY_EXPANDED
        val displayProfile = if (dual) IslandProfileType.MUSIC else profile
        val spec = IslandMorphProfiles.spec(displayProfile, lowBattery)
        val notifProfile = notification?.profile ?: profile
        val notifSpec = IslandMorphProfiles.spec(notifProfile, false)

        val targetCat = when {
            mode == Mode.MEDIA_EXPANDED || mode == Mode.DEMO_EXPANDED -> Cat.MEDIA
            mode == Mode.NOTIF_EXPANDED -> Cat.NOTIF
            mode == Mode.BATTERY_EXPANDED -> Cat.BATTERY
            vertical -> Cat.VCOMPACT
            else -> Cat.COMPACT
        }

        applyContentSizes(mode, notifProfile, notifSpec, displayProfile, lowBattery)

        val cornerScale = prefs.cornerRadiusPct / 100f
        var targetW: Float
        var targetH: Float
        var targetRadius: Float
        var reserve = 0f
        when (targetCat) {
            Cat.COMPACT -> {
                targetW = if (spec.compactWidthDp > 0f) dpF(spec.compactWidthDp) else dpF(prefs.effectivePillWidthDp.toFloat())
                targetH = if (spec.compactHeightDp > 0f) dpF(spec.compactHeightDp) else dpF(prefs.pillHeightDp.toFloat())
                val naturalRadius = if (spec.compactRadiusDp >= 0f) dpF(spec.compactRadiusDp) else targetH / 2f
                targetRadius = naturalRadius * cornerScale
                if (dual) reserve = dpF(DUAL_BUBBLE_GAP_DP) + dpF(DUAL_BUBBLE_D_DP)
            }
            Cat.VCOMPACT -> {
                // v1.3.1: 폭·길이·모서리 둥글기를 사용자 슬라이더 값으로 자유롭게 (이벤트 시 살짝 두꺼워지는 모프 boost 포함)
                // v1.3.2: TRANSFER·TIMER 진행 링은 높이도 폭과 같게 정원으로 모핑, SYSTEM_EVENT 체크는 정사각 스쿼클
                val dW = dpF(verticalBarTargetDp(displayProfile))
                val circleRing = displayProfile == IslandProfileType.TRANSFER || displayProfile == IslandProfileType.TIMER
                when {
                    circleRing -> {
                        targetW = dW
                        targetH = dW
                        targetRadius = (dW / 2f) * cornerScale
                    }
                    displayProfile == IslandProfileType.SYSTEM_EVENT -> {
                        targetW = dW
                        targetH = dW
                        targetRadius = (dW * 0.42f) * cornerScale
                    }
                    else -> {
                        targetW = dW
                        targetH = edgeBarHeightPx()
                        targetRadius = (targetW / 2f) * cornerScale
                    }
                }
            }
            Cat.MEDIA -> {
                // v1.3.9: 음악 플레이어 카드도 알림창과 같은 두께·폭·모서리 설정을 1:1로 따릅니다.
                targetW = notifCardWidthPx(IslandProfileType.MUSIC)
                targetH = dpF(MediaCardBook.cardHeightDp(prefs.notifCardHeightDp))
                val baseR = IslandMorphProfiles.spec(IslandProfileType.MESSAGING).expandedRadiusDp * cornerScale
                targetRadius = dpF(NotifCardBook.effectiveRadiusDp(prefs.notifCardHeightDp, baseR))
            }
            Cat.NOTIF -> {
                targetW = notifCardWidthPx(notifProfile)
                targetH = dpF(prefs.notifCardHeightDp)
                val baseR = notifSpec.expandedRadiusDp * cornerScale
                targetRadius = dpF(NotifCardBook.effectiveRadiusDp(prefs.notifCardHeightDp, baseR))
            }
            Cat.BATTERY -> {
                // v1.3.1: 배터리 상태 알약을 터치해 확장한 큰 배터리 카드
                targetW = expandedWidthPx(displayProfile)
                targetH = dpF(BATTERY_CARD_HEIGHT_DP)
                targetRadius = dpF(28f) * cornerScale
            }
            Cat.NONE -> return
        }

        val strokeAccent: Int? = when {
            mode == Mode.NOTIF_EXPANDED -> profileAccent(notifProfile, notification)
            targetCat == Cat.COMPACT && (displayProfile == IslandProfileType.AI_APP ||
                displayProfile == IslandProfileType.CALL ||
                displayProfile == IslandProfileType.TRANSFER ||
                displayProfile == IslandProfileType.TIMER) -> profileAccent(displayProfile, notification)
            else -> null
        }

        stateReserveW = reserve
        val edgeAlign = when (prefs.placement) {
            IslandPrefs.PLACEMENT_EDGE_LEFT -> -1
            IslandPrefs.PLACEMENT_EDGE_RIGHT -> 1
            else -> 0
        }

        configureContent(mode, displayProfile, dual, lowBattery)
        applyDecor(mode, displayProfile, profile, spec, dual, targetCat, lowBattery, expanded)
        val wasFrameless = framelessIdle
        val frameless = shouldBeFrameless(mode)
        framelessIdle = frameless
        if (!(wasFrameless && mode != Mode.IDLE)) updateIdleCharacter(mode, frameless)

        if (frameless) {
            // v1.3.3: 배경 없는 단일 아이콘 — 정사각 투명 히트박스(최소 44dp)에 아이콘만 깔끔하게
            val span = framelessHitboxPx()
            if (!visible) {
                currentCat = targetCat
                currentExpanded = false
                startEmergeFromHidden(targetCat, span, span, span / 2f, strokeAccent, 0f, frameless = true)
                updateTicker()
                return
            }
            if (wasFrameless && targetCat == currentCat) {
                sizeAnimator?.cancel(); sizeAnimator = null
                emergeAnimator?.cancel(); emergeAnimator = null
                hideAnimator?.cancel(); hideAnimator = null
                edgeMorphAnimator?.cancel(); edgeMorphAnimator = null
                showCategoryNow(targetCat)
                resetContentTransforms()
                setWindowRest(span, span)
                updateMorph(span, span, span / 2f, 0f, frameCx(span, 0f), strokeAccent, alpha = 1f, frameAlpha = 0f, charAlpha = 1f, applyPillAlpha = false)
                currentExpanded = false
                updateTicker()
                return
            }
            // 카드/엣지 → 프레임리스 아이콘으로 복귀 (배경이 스르륵 사라지며 아이콘만 남음)
            val fromCat = currentCat
            sizeAnimator?.cancel(); sizeAnimator = null
            emergeAnimator?.cancel(); emergeAnimator = null
            hideAnimator?.cancel(); hideAnimator = null
            edgeMorphAnimator?.cancel(); edgeMorphAnimator = null
            currentCat = targetCat
            currentExpanded = false
            animateMorphTo(fromCat, targetCat, span, span, span / 2f, strokeAccent, 0f, fromFrameless = false, toFrameless = true)
            updateTicker()
            return
        }

        if (!visible) {
            currentCat = targetCat
            currentExpanded = expanded
            startEmergeFromHidden(targetCat, targetW, targetH, targetRadius, strokeAccent, reserve)
            updateTicker()
            return
        }

        if (targetCat == currentCat && !wasFrameless) {
            sizeAnimator?.cancel(); sizeAnimator = null
            emergeAnimator?.cancel(); emergeAnimator = null
            hideAnimator?.cancel(); hideAnimator = null
            // v1.3.1: 세로 엣지 패널은 프로필 이벤트(배터리 등)에 따라 폭이 달라지므로
            // 바뀔 때 120Hz 모프로 부드럽게 두꺼워지고/수축합니다 (requestLayout 없음)
            if (targetCat == Cat.VCOMPACT &&
                (abs(targetW - currentW) > 1f || abs(targetH - currentH) > 1f)
            ) {
                edgeMorphAnimator?.cancel(); edgeMorphAnimator = null
                showCategoryNow(targetCat)
                resetContentTransforms()
                currentExpanded = expanded
                animateVerticalResize(targetW, targetH, targetRadius, strokeAccent, reserve)
                updateTicker()
                return
            }
            edgeMorphAnimator?.cancel(); edgeMorphAnimator = null
            showCategoryNow(targetCat)
            resetContentTransforms()
            val windowW = if (targetCat == Cat.VCOMPACT) max(targetW, edgeTouchWindowW()) else targetW + reserve
            setWindowRest(windowW, targetH)
            updateMorph(targetW, targetH, targetRadius, 0f, frameCx(targetW, reserve), strokeAccent, alpha = 1f)
            currentExpanded = expanded
            updateTicker()
            return
        }

        val fromCat = currentCat
        sizeAnimator?.cancel(); sizeAnimator = null
        emergeAnimator?.cancel(); emergeAnimator = null
        hideAnimator?.cancel(); hideAnimator = null
        edgeMorphAnimator?.cancel(); edgeMorphAnimator = null
        currentCat = targetCat
        currentExpanded = expanded
        animateMorphTo(fromCat, targetCat, targetW, targetH, targetRadius, strokeAccent, reserve, fromFrameless = wasFrameless)
        updateTicker()
    }

    // ----------------------------------------------------------- shapes/decor

    private fun profileAccent(profile: IslandProfileType, n: NotifInfo?): Int = when (profile) {
        IslandProfileType.MESSAGING -> n?.accentColor ?: IslandColors.DEFAULT
        IslandProfileType.AI_APP -> n?.accentColor ?: IslandColors.PICKLE
        else -> IslandMorphProfiles.spec(profile).accent
    }

    private fun applyDecor(
        mode: Mode,
        displayProfile: IslandProfileType,
        resolvedProfile: IslandProfileType,
        spec: IslandMorphSpec,
        dual: Boolean,
        targetCat: Cat,
        lowBattery: Boolean,
        expanded: Boolean
    ) {
        val mv = morphView ?: return
        val accent = profileAccent(displayProfile, notification)
        var glowAlpha = 0f
        var glowPulse = false
        var ringProgress = -1f
        var ringColor = accent
        var showCheck = false

        when (resolvedProfile) {
            IslandProfileType.AI_APP -> {
                glowAlpha = 0.55f
                glowPulse = true
                if (!expanded) ringProgress = 1f
            }
            IslandProfileType.MESSAGING -> {
                if (mode == Mode.NOTIF_EXPANDED) glowAlpha = 0.38f
            }
            IslandProfileType.NAVIGATION -> {
                glowAlpha = if (mode == Mode.NOTIF_EXPANDED) 0.30f else 0.22f
            }
            IslandProfileType.CALL -> {
                glowAlpha = 0.42f
                glowPulse = true
            }
            IslandProfileType.TRANSFER -> {
                if (transferDone) {
                    showCheck = true
                    glowAlpha = 0.5f
                    glowPulse = true
                    ringProgress = 1f
                    ringColor = IslandMorphProfiles.spec(IslandProfileType.SYSTEM_EVENT).accent
                } else {
                    ringProgress = ((notification?.progress ?: 0).coerceIn(0, 100)) / 100f
                    ringColor = spec.accent
                    glowAlpha = 0.30f
                }
            }
            IslandProfileType.TIMER -> {
                if (!dual) {
                    val p = notification?.progress ?: -1
                    ringProgress = if (p >= 0) p.coerceIn(0, 100) / 100f else 1f
                    glowAlpha = 0.36f
                    glowPulse = true
                    ringColor = spec.accent
                }
            }
            IslandProfileType.BATTERY -> {
                if (targetCat == Cat.VCOMPACT || targetCat == Cat.BATTERY) {
                    // v1.3.1: 세로 엣지 패널은 5칸 게이지, 확장 카드는 BatteryCardView 가 진행률을 보여 주므로 외곽 링은 끔
                    ringProgress = -1f
                    ringColor = spec.accent
                    glowAlpha = if (lowBattery) 0.30f else 0.22f
                } else if (lowBattery) {
                    ringProgress = (lowBatteryLevel ?: 0).coerceIn(0, 100) / 100f
                    ringColor = 0xFFFF453A.toInt()
                    glowAlpha = 0.34f
                } else {
                    ringProgress = (chargingLevel ?: 0).coerceIn(0, 100) / 100f
                    ringColor = spec.accent
                    glowAlpha = 0.40f
                }
            }
            IslandProfileType.SYSTEM_EVENT -> {
                showCheck = targetCat == Cat.COMPACT || targetCat == Cat.VCOMPACT
                glowAlpha = 0.38f
                glowPulse = true
                if (targetCat == Cat.COMPACT || targetCat == Cat.VCOMPACT) ringProgress = -1f
            }
            IslandProfileType.BLUETOOTH -> {
                glowAlpha = 0.42f
                glowPulse = true
            }
            IslandProfileType.RINGER_MODE -> glowAlpha = 0.22f
            IslandProfileType.ALARM_CALENDAR -> glowAlpha = 0.24f
            IslandProfileType.POWER_SAVE -> glowAlpha = 0.28f
            IslandProfileType.MUSIC -> {
                glowAlpha = 0f
            }
            else -> {}
        }
        if (targetCat == Cat.VCOMPACT && !showCheck) {
            // 세로 슬림 바에서는 글로우를 약하게만
            glowAlpha *= 0.7f
        }

        // v1.3.12: 세로 엣지 원형 이벤트 링(전송 50%·타이머)은 42~48dp 박스에 비례한 3.2~3.5dp 두께
        val vEventRing = targetCat == Cat.VCOMPACT &&
            (resolvedProfile == IslandProfileType.TRANSFER || resolvedProfile == IslandProfileType.TIMER)
        mv.setDecor(
            glowColor = if (resolvedProfile == IslandProfileType.TRANSFER && transferDone) {
                IslandMorphProfiles.spec(IslandProfileType.SYSTEM_EVENT).accent
            } else accent,
            glowAlpha = glowAlpha,
            glowPulse = glowPulse,
            ringProgress = ringProgress,
            ringColor = ringColor,
            ringStrokeDp = when {
                vEventRing -> EdgeEventSizeBook.ringStrokeDp(verticalBarTargetDp(resolvedProfile))
                targetCat == Cat.VCOMPACT -> 2f
                else -> 3f
            },
            checkVisible = showCheck,
            checkColor = IslandMorphProfiles.spec(IslandProfileType.SYSTEM_EVENT).accent,
            borderGlow = prefs.borderGlow,
            borderGlowColor = accent
        )

        // 분리 원형 보조 버블 (타이머 + 미디어 동시 활동)
        // (모프 애니메이션이 끝나고 같은 상태로 자리 잡았을 때만 그림 — 애니메이션 종료 후 applyMode 재호출)
        if (dual && targetCat == Cat.COMPACT && currentCat == Cat.COMPACT) {
            val pw = dpF(prefs.effectivePillWidthDp.toFloat())
            val ph = dpF(prefs.pillHeightDp.toFloat())
            val gap = dpF(DUAL_BUBBLE_GAP_DP)
            val bd = dpF(DUAL_BUBBLE_D_DP)
            val tp = notification?.progress ?: -1
            mv.setBubble(
                true,
                pw + gap + bd / 2f,
                ph / 2f,
                bd,
                IslandMorphProfiles.spec(IslandProfileType.TIMER).accent,
                if (tp >= 0) tp.coerceIn(0, 100) / 100f else -1f
            )
        } else {
            mv.setBubble(false, 0f, 0f, 0f, 0, -1f)
        }
    }

    /** v1.3.2: IDLE 대기 캐릭터/상태 점을 오버레이에 반영. 이벤트 모드에서는 캐릭터를 즉시 숨김. */
    private fun updateIdleCharacter(mode: Mode, frameless: Boolean = false) {
        if (mode != Mode.IDLE) {
            morphView?.setCharacter(false)
            return
        }
        applyIdleCharacter(visible = true, frameless = frameless)
    }

    /** v1.3.3: 현재 대기 캐릭터 설정을 오버레이에 반영 (프레임리스 크기·그림자 포함) */
    private fun applyIdleCharacter(visible: Boolean, frameless: Boolean) {
        val mv = morphView ?: return
        val (id, remote, _) = resolveIdleCharacter()
        val accent = IslandCharacterPalette.parseHex(prefs.characterAccentHex, Color.WHITE)
        val speed = when (prefs.characterSpeed) {
            0 -> 0.7f
            2 -> 1.4f
            else -> 1f
        }
        mv.setCharacter(
            visible = visible,
            id = id,
            accent = accent,
            animEnabled = prefs.characterAnim,
            speed = speed,
            lowPower = prefs.characterLowPower,
            remote = remote,
            showIdleDot = prefs.showIdleDot,
            dotColor = IslandMorphProfiles.spec(IslandProfileType.IDLE).accent,
            iconSizePx = if (frameless) idleIconSizePx() else 0f,
            frameless = frameless,
            shadow = prefs.idleIconShadow
        )
    }

    /** v1.3.3: 선택된 대기 캐릭터 id·원격 정의·실제 그림 여부(PILL 은 그림 없음) */
    private fun resolveIdleCharacter(): Triple<String, RemoteCharacter?, Boolean> {
        val requested = prefs.idleCharacter
        val remote = remotePack?.characters?.firstOrNull { it.id.equals(requested, ignoreCase = true) }
        val builtin = IslandCharacters.findBuiltin(requested)
        val id = when {
            remote != null -> remote.id
            builtin != null -> builtin.id
            else -> IslandPrefs.DEFAULT_IDLE_CHARACTER
        }
        val draws = remote != null || !id.equals("PILL", ignoreCase = true)
        return Triple(id, remote, draws)
    }

    private fun idleIconSizePx(): Float = dpF(prefs.idleIconSizeDp.toFloat())

    /** v1.3.3: 프레임리스 단일 아이콘의 투명 터치 히트박스(정사각) — 최소 44dp */
    private fun framelessHitboxPx(): Float = max(dpF(44f), idleIconSizePx() + dpF(8f))

    /** v1.3.3: 지금 이 모드가 배경 없는 단일 아이콘으로 표시되어야 하는지 */
    private fun shouldBeFrameless(mode: Mode): Boolean =
        mode == Mode.IDLE && prefs.idleFramelessIcon && resolveIdleCharacter().third

    /**
     * 자식 내용 뷰들을 각자의 "최종 목표 크기" 로 한 번만 고정합니다.
     * 애니메이션 중에는 크기를 바꾸지 않으므로 measure/layout 이 반복되지 않습니다.
     */
    private fun applyContentSizes(
        mode: Mode,
        notifProfile: IslandProfileType,
        notifSpec: IslandMorphSpec,
        displayProfile: IslandProfileType,
        lowBattery: Boolean = false
    ) {
        // v1.3.4: 컴팩트 프레임은 프로필 사양(compactWidthDp/compactHeightDp)을 쓰는 경우가 있어
        // (배터리 98×32dp, 내비 168×28dp, 타이머 64×64dp, 전송 60×60dp 등) 내용 박스도 실제 그려지는
        // 프레임과 같은 크기로 맞춥니다. 사용자 알약 크기(예: 99×20dp)로 두면 내용이 프레임 위쪽에 붙고
        // 빈 가중치 라벨이 내용을 오른쪽으로 밀어 정중앙이 어긋났습니다.
        val compactSpec = IslandMorphProfiles.spec(displayProfile, lowBattery)
        val compactW = if (compactSpec.compactWidthDp > 0f) {
            max(1, dpF(compactSpec.compactWidthDp).toInt())
        } else {
            max(1, dp(prefs.effectivePillWidthDp))
        }
        val compactH = if (compactSpec.compactHeightDp > 0f) {
            max(1, dpF(compactSpec.compactHeightDp).toInt())
        } else {
            max(1, dp(prefs.pillHeightDp))
        }
        val barWDp = verticalBarTargetDp(displayProfile)
        val barW = max(1, dpF(barWDp).toInt())
        // v1.3.4: 세로 엣지 원형(전송·타이머)·정사각(시스템 이벤트) 프레임은 높이도 폭과 같습니다.
        val barSquare = displayProfile == IslandProfileType.TRANSFER ||
            displayProfile == IslandProfileType.TIMER ||
            displayProfile == IslandProfileType.SYSTEM_EVENT
        val barH = if (barSquare) barW else max(1, edgeBarHeightPx().toInt())
        val mediaW = max(1, notifCardWidthPx(IslandProfileType.MUSIC).toInt())
        val mediaH = max(1, dpF(MediaCardBook.cardHeightDp(prefs.notifCardHeightDp)).toInt())
        val notifW = max(1, notifCardWidthPx(notifProfile).toInt())
        val notifH = max(1, dpF(prefs.notifCardHeightDp).toInt())
        val batW = max(1, expandedWidthPx(displayProfile).toInt())
        val batH = max(1, dpF(BATTERY_CARD_HEIGHT_DP).toInt())
        val align = edgeAlignForContent()
        applyContentSize(compactContent, compactW, compactH, 0)
        // v1.3.1: 엣지 바는 왼/오른쪽 가장자리에 붙고, 최소 터치 폭만큼 넓은 창 안에서 같은 가장자리에 정렬
        applyContentSize(verticalCompact, barW, barH, align)
        applyVerticalContentScale(barW, barH, barWDp)
        applyContentSize(mediaExpanded, mediaW, mediaH, align)
        applyContentSize(notifExpanded, notifW, notifH, align)
        applyContentSize(batteryCard, batW, batH, align)
    }

    /**
     * v1.3.1: 세로 엣지 패널의 목표 폭(dp).
     * 평소(IDLE·MUSIC)에는 사용자 슬라이더 값 그대로, 이벤트/모프 프로필(배터리·전송·타이머·알림 등)이
     * 표시될 때는 +12dp(최소 36dp)로 살짝 두꺼워져 아이콘·숫자가 선뚜하게 보입니다.
     */
    private fun verticalBarTargetDp(profile: IslandProfileType): Float {
        val base = prefs.edgeWidthDp.toFloat()
        // v1.3.11: 세로 엣지의 정사각 이벤트 박스(전송 진행률 "50%"·타이머·시스템 확인)는
        // 엣지 바 폭 설정과 무관하게 24~36dp 로 캡해 작고 슬림하게 유지합니다.
        if (profile == IslandProfileType.TRANSFER ||
            profile == IslandProfileType.TIMER ||
            profile == IslandProfileType.SYSTEM_EVENT
        ) {
            return EdgeEventSizeBook.boxDp(base)
        }
        return if (profile != IslandProfileType.IDLE && profile != IslandProfileType.MUSIC) {
            max(base + EDGE_EVENT_BOOST_DP, EDGE_EVENT_MIN_W_DP)
                .coerceAtMost(IslandPrefs.MAX_EDGE_WIDTH.toFloat())
        } else {
            base
        }
    }

    /**
     * v1.3.1: 세로 엣지 패널 폭/길이 변경을 120Hz 모프로 부드럽게 전환(탄성 확장, 부드러운 수축).
     * setMorph() 만 호출하고 requestLayout / updateViewLayout 은 시작할 때 한 번만 일어남.
     */
    private fun animateVerticalResize(
        toW: Float,
        toH: Float,
        toRadius: Float,
        stroke: Int?,
        reserve: Float
    ) {
        val fromW = max(1f, currentW)
        val fromH = max(1f, currentH)
        val fromR = if (currentRadius > 0f) currentRadius else fromW / 2f
        setWindowBox(fromW, fromH, toW, toH, reserve)
        updateMorph(fromW, fromH, fromR, 0f, frameCx(fromW, reserve), stroke, alpha = 1f)
        val widening = toW > fromW + 0.5f || toH > fromH + 0.5f
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = if (widening) 300L else 240L
        anim.interpolator = if (widening) {
            OvershootInterpolator(0.65f)
        } else {
            PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)
        }
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val tc = t.coerceIn(0f, 1f)
            val w = lerpF(fromW, toW, t)
            val h = lerpF(fromH, toH, t)
            val r = lerpF(fromR, toRadius, tc)
            updateMorph(w, h, r, 0f, frameCx(w, reserve), stroke, alpha = 1f)
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (edgeMorphAnimator === animation) edgeMorphAnimator = null
                if (cancelled) return
                applyMode()
            }
        })
        edgeMorphAnimator = anim
        anim.start()
    }

    /**
     * v1.3.1: 세로 엣지 패널 내부 요소를 폭 구간에 맞춰 반응형으로 조정합니다.
     * - 폭 < 20dp(슬림): 상태점·축소 아트·축소 파형만 (숫자·재생 버튼·번개는 configureVerticalCompact 에서 숨김)
     * - 폭 20~29dp(좁음): 아트 13dp·파형 8x20dp·재생 버튼 14dp, % 기호 생략
     * - 폭 ≥ 30dp: 기본 크기
     */
    private fun applyVerticalContentScale(barW: Int, barH: Int, wDp: Float) {
        val slim = wDp < 20f
        val narrow = wDp < 30f
        val dotPx = dpF(if (slim) (wDp * 0.30f).coerceIn(3f, 5f) else 5f).toInt().coerceAtLeast(1)
        val artPx = dpF(if (slim) (wDp * 0.62f).coerceIn(8f, 13f) else if (narrow) 13f else 16f).toInt().coerceAtLeast(1)
        val waveWPx = dpF(if (slim) (wDp * 0.38f).coerceIn(4f, 8f) else if (narrow) 8f else 10f).toInt().coerceAtLeast(1)
        val waveMaxH = dp(if (slim) 14 else if (narrow) 20 else 24)
        val waveHPx = if (slim) {
            (barH * 0.22f).toInt().coerceIn(dp(6), waveMaxH).coerceAtLeast(dp(6))
        } else {
            minOf(waveMaxH, max(dp(8), barH / 2))
        }
        val boltPx = dp(if (narrow) 10 else 12)
        val playPx = dp(if (narrow) 14 else 18)
        val padV = dp(if (slim) 2 else 4)
        verticalCompact?.setPadding(0, padV, 0, padV)
        setChildSize(vStatusDot, dotPx, dotPx, 0)
        setChildSize(vArt, artPx, artPx, dp(if (slim) 1 else 3))
        setChildSize(vWave, waveWPx, waveHPx, dp(if (slim) 1 else 3))
        // v1.3.1: 5칸 배터리 게이지 — 폭에 맞춘 비율(가로:세로 = 1:1.55), 길이 안으로 clamp
        val gaugeWPx = dpF((wDp * 0.62f).coerceIn(9f, 30f)).toInt().coerceAtLeast(1)
        val gaugeHpx = min(dpF((wDp * 0.62f * 1.55f).coerceIn(14f, 46f)).toInt(), max(dp(14), barH / 2))
        setChildSize(vBattery, gaugeWPx, gaugeHpx.coerceAtLeast(dp(12)), dp(2))
        setChildSize(vBolt, boltPx, boltPx, dp(2))
        setChildSize(vPlay, playPx, playPx, dp(2))
        // vPercent: 패널 폭에 고정해 텍스트가 폭 밖으로 튀어나오지 않게 함
        vPercent?.let { tv ->
            val lp = tv.layoutParams as? LinearLayout.LayoutParams
            if (lp != null && (lp.width != barW || lp.height != LinearLayout.LayoutParams.WRAP_CONTENT)) {
                lp.width = barW
                lp.height = LinearLayout.LayoutParams.WRAP_CONTENT
                lp.topMargin = dp(1)
                tv.layoutParams = lp
            }
        }
    }

    private fun setChildSize(view: View?, w: Int, h: Int, topMargin: Int) {
        if (view == null) return
        val lp = view.layoutParams as? LinearLayout.LayoutParams ?: return
        if (lp.width == w && lp.height == h && lp.topMargin == topMargin && lp.gravity == Gravity.CENTER_HORIZONTAL) return
        lp.width = w
        lp.height = h
        lp.topMargin = topMargin
        lp.gravity = Gravity.CENTER_HORIZONTAL
        view.layoutParams = lp
    }

    private fun edgeAlignForContent(): Int = when (prefs.placement) {
        IslandPrefs.PLACEMENT_EDGE_LEFT -> -1
        IslandPrefs.PLACEMENT_EDGE_RIGHT -> 1
        IslandPrefs.PLACEMENT_FREE -> expansionAnchor()
        else -> 0
    }

    /** v1.3.1: 세로 엣지 패널 길이(px). 사용자 길이 슬라이더 dp 를 그대로 쓰고 화면 높이 안으로 clamp. */
    private fun edgeBarHeightPx(): Float {
        val sh = screenHeightPx().toFloat()
        val maxH = (sh - dpF(24f)).coerceAtLeast(dpF(60f))
        return dpF(prefs.edgeLengthDp.toFloat()).coerceIn(dpF(60f), maxH)
    }

    /** v1.3.1: 엣지 바가 아주 얇아도 화면 안쪽으로 36dp 터치 영역을 확보하기 위한 최소 창 폭(px). */
    private fun edgeTouchWindowW(): Float =
        min(dpF(EDGE_MIN_TOUCH_W_DP), (screenWidthPx() - dp(prefs.edgeMarginDp) * 2).toFloat()).coerceAtLeast(dpF(24f))

    private fun applyContentSize(view: View?, w: Int, h: Int, align: Int = 0) {
        if (view == null) return
        val lp = view.layoutParams as? FrameLayout.LayoutParams ?: return
        val gravity = Gravity.TOP or when (align) {
            -1 -> Gravity.START
            1 -> Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }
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
        alpha: Float = 1f,
        frameAlpha: Float = 1f,
        charAlpha: Float = 1f,
        applyPillAlpha: Boolean = true
    ) {
        val mv = morphView ?: return
        currentStroke = stroke
        val strokeColor = stroke ?: IslandMorphLayout.DEFAULT_STROKE_COLOR
        // v1.3.6: 사용자 테두리 두께(pill_border_width_dp, 0~6dp) 반영 — 강조 테두리는 1.8배
        val strokePx = dpF(PillBorderBook.strokeDp(prefs.pillBorderWidthDp, stroke != null))
        mv.setMorph(
            w = w,
            h = h,
            radius = radius,
            top = top,
            cx = cx,
            stroke = strokeColor,
            strokePx = strokePx,
            fill = Color.BLACK,
            alpha = if (applyPillAlpha) (alpha * pillAlphaScale()).coerceIn(0f, 1f) else alpha.coerceIn(0f, 1f),
            frameAlpha = frameAlpha,
            charAlpha = charAlpha
        )
        currentW = w
        currentH = h
        currentRadius = max(0f, radius)
        currentTop = top
        currentCenterX = if (cx.isNaN()) windowWidth() / 2f else cx
    }

    /**
     * v1.3.0: 현재 앵커(카메라 펀치홀 / 자유 배치 현재 위치 / 엣지 가장자리 중심)의
     * view-local 원을 계산합니다. 숨김·등장 애니메이션이 이 원으로 수축/팽창합니다.
     */
    private fun anchorCircleLocal(): CameraCircle {
        val root = rootView
        val ww = windowWidth()
        val wh = windowHeight()
        val compactW = if (prefs.isVerticalOrientation) dpF(verticalBarTargetDp(currentProfile)) else dpF(prefs.effectivePillWidthDp.toFloat())
        val compactH = if (prefs.isVerticalOrientation) edgeBarHeightPx() else dpF(prefs.pillHeightDp.toFloat())
        val fallbackDot = dpF(DOT_SIZE_DP).coerceAtMost(minOf(compactW, compactH)).coerceAtLeast(dpF(8f))

        when (prefs.placement) {
            IslandPrefs.PLACEMENT_EDGE_LEFT -> {
                val cx = min(compactW / 2f, ww - fallbackDot / 2f).coerceAtLeast(fallbackDot / 2f)
                return CameraCircle(cx, wh / 2f, fallbackDot)
            }
            IslandPrefs.PLACEMENT_EDGE_RIGHT -> {
                val cx = (ww - compactW / 2f).coerceIn(fallbackDot / 2f, max(fallbackDot / 2f, ww - fallbackDot / 2f))
                return CameraCircle(cx, wh / 2f, fallbackDot)
            }
            IslandPrefs.PLACEMENT_FREE -> {
                val anchorLeft = expansionAnchor() == -1
                val anchorRight = expansionAnchor() == 1
                val cx = when {
                    stateReserveW > 0.5f -> ((ww - stateReserveW) / 2f).coerceAtLeast(fallbackDot / 2f)
                    anchorLeft -> (compactW / 2f).coerceAtLeast(fallbackDot / 2f)
                    anchorRight -> (ww - compactW / 2f).coerceAtLeast(fallbackDot / 2f)
                    else -> ww / 2f
                }
                return CameraCircle(cx, wh / 2f, fallbackDot)
            }
        }

        // 카메라(상단 펀치홀) 모드: DisplayCutout 정보를 읽어 실제 렌즈 원을 계산
        val fallbackCx = (ww / 2f).coerceIn(fallbackDot / 2f, max(fallbackDot / 2f, ww - fallbackDot / 2f))
        val fallbackCy = min(compactH / 2f, wh / 2f).coerceIn(fallbackDot / 2f, max(fallbackDot / 2f, wh - fallbackDot / 2f))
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
        }
        return CameraCircle(fallbackCx, fallbackCy, fallbackDot)
    }

    /** 현재 모프 알약의 view-local 중심 X. NaN 이면 뷰 가로 중앙. */
    private fun frameCx(pillW: Float, reserve: Float): Float {
        // v1.3.2: 중앙 anchor 는 NaN(창 중앙 = 알약 중심 대칭), 가장자리 anchor 는 해당 변에 고정
        val leftAnchored = prefs.placement == IslandPrefs.PLACEMENT_EDGE_LEFT ||
            (prefs.placement == IslandPrefs.PLACEMENT_FREE && expansionAnchor() == -1)
        val rightAnchored = prefs.placement == IslandPrefs.PLACEMENT_EDGE_RIGHT ||
            (prefs.placement == IslandPrefs.PLACEMENT_FREE && expansionAnchor() == 1)
        return when {
            leftAnchored -> pillW / 2f
            rightAnchored -> windowWidth() - pillW / 2f
            reserve > 0.5f -> ((windowWidth() - reserve) / 2f).coerceAtLeast(pillW / 2f)
            else -> Float.NaN
        }
    }

    /** 숨어 있던 상태에서 현재 앵커의 점이 목표 알약/카드로 피어나는 애니메이션 */
    private fun startEmergeFromHidden(
        targetCat: Cat,
        toW: Float,
        toH: Float,
        toRadius: Float,
        stroke: Int?,
        reserve: Float,
        frameless: Boolean = false
    ) {
        val root = rootView ?: return
        val mv = morphView ?: return
        hideAnimator?.cancel(); hideAnimator = null
        emergeAnimator?.cancel(); emergeAnimator = null
        sizeAnimator?.cancel(); sizeAnimator = null
        edgeMorphAnimator?.cancel(); edgeMorphAnimator = null

        visible = true
        root.visibility = View.VISIBLE
        root.alpha = 1f
        mv.alpha = 1f

        showCategoryNow(targetCat)
        val targetView = viewFor(targetCat) ?: return
        targetView.alpha = 0f
        targetView.scaleX = 0.88f
        targetView.scaleY = 0.88f

        setWindowBox(toW, toH, toW, toH, reserve)
        val anchor = anchorCircleLocal()
        val maxDot = max(1f, minOf(windowWidth(), windowHeight(), dpF(prefs.pillHeightDp.toFloat()).coerceAtLeast(dpF(16f))))
        val dot = anchor.diameter.coerceIn(dpF(8f), maxDot)
        val startTop = (anchor.cy - dot / 2f).coerceIn(0f, max(0f, windowHeight() - dot))
        val startCx = anchor.cx.coerceIn(dot / 2f, max(dot / 2f, windowWidth() - dot / 2f))
        val endCxRaw = frameCx(toW, reserve)
        val targetCx = if (endCxRaw.isNaN()) windowWidth() / 2f else endCxRaw
        // v1.3.3: 프레임리스 등장은 큰 창 박스 한가운데에서 아이콘이 자리 잡습니다(카메라는 상단 고정).
        val targetTop = if (frameless && prefs.placement != IslandPrefs.PLACEMENT_CAMERA) {
            (windowHeight() - toH) / 2f
        } else 0f

        updateMorph(
            dot, dot, dot / 2f, startTop, startCx, stroke, alpha = 1f,
            frameAlpha = if (frameless) 0f else 1f,
            charAlpha = if (frameless) 0f else 1f,
            applyPillAlpha = !frameless
        )

        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = EMERGE_DURATION_MS
        anim.interpolator = PathInterpolator(0.2f, 0.9f, 0.25f, 1.0f)
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val f = va.animatedFraction
            val w = lerpF(dot, toW, t)
            val h = lerpF(dot, toH, t)
            val r = lerpF(dot / 2f, toRadius, t)
            val top = lerpF(startTop, targetTop, t)
            val cx = lerpF(startCx, targetCx, t)
            updateMorph(
                w, h, r, top, cx, stroke, alpha = 1f,
                frameAlpha = if (frameless) 0f else 1f,
                charAlpha = if (frameless) t.coerceIn(0f, 1f) else 1f,
                applyPillAlpha = !frameless
            )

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
                // 자리 잡은 뒤 applyMode 로 정확한 최종 크기·위치·장식(보조 버블 포함)을 한 번만 맞춤
                applyMode()
            }
        })
        emergeAnimator = anim
        anim.start()
    }

    /**
     * 컴팩트 ↔ 펼침, 또는 카드 ↔ 카드, 가로 ↔ 세로 전환.
     * 창은 시작할 때 박스로 한 번만 키우고, 매 프레임은 IslandMorphLayout.setMorph() 로만
     * 크기·라운드를 바꿉니다. (requestLayout / updateViewLayout 0회)
     */
    private fun animateMorphTo(
        fromCat: Cat,
        toCat: Cat,
        toW: Float,
        toH: Float,
        toRadius: Float,
        stroke: Int?,
        reserve: Float,
        fromFrameless: Boolean = false,
        toFrameless: Boolean = false
    ) {
        val fromW = max(1f, currentW)
        val fromH = max(1f, currentH)
        val fromRadius = if (currentRadius > 0f) {
            currentRadius
        } else if (fromCat == Cat.COMPACT || fromCat == Cat.VCOMPACT) {
            fromH / 2f
        } else {
            dpF(EXPANDED_RADIUS_DP)
        }
        val fromExpanded = fromCat == Cat.MEDIA || fromCat == Cat.NOTIF || fromCat == Cat.BATTERY
        val toExpanded = toCat == Cat.MEDIA || toCat == Cat.NOTIF || toCat == Cat.BATTERY
        val fromView = viewFor(fromCat)
        val toView = viewFor(toCat)

        setWindowBox(fromW, fromH, toW, toH, reserve)
        val toProfile = currentProfile
        val spec = IslandMorphProfiles.spec(toProfile, lowBatteryLevel != null)

        // v1.3.3: 프레임리스 아이콘 ⇄ 블랙 카드 모프 — 아이콘 위치에서 카드가 솟아오르고, 다시 아이콘으로 수축
        val framelessMove = fromFrameless || toFrameless
        val centeredBox = prefs.placement != IslandPrefs.PLACEMENT_CAMERA
        val boxLeft = windowLeft()
        val span = framelessHitboxPx()
        val iconCenterScreenX = when (prefs.placement) {
            IslandPrefs.PLACEMENT_EDGE_LEFT -> dpF(prefs.edgeMarginDp.toFloat()) + span / 2f
            IslandPrefs.PLACEMENT_EDGE_RIGHT -> screenWidthPx() - dpF(prefs.edgeMarginDp.toFloat()) - span / 2f
            IslandPrefs.PLACEMENT_FREE -> prefs.posXRatio * screenWidthPx()
            else -> screenWidthPx() / 2f + dpF(prefs.offsetXDp.toFloat())
        }
        val iconLocalX = if (framelessMove) (iconCenterScreenX - boxLeft).coerceIn(0f, windowWidth()) else 0f
        val cardLocalX = if (!framelessMove) {
            windowWidth() / 2f
        } else if (toFrameless && prefs.placement == IslandPrefs.PLACEMENT_FREE && expansionAnchor() != 0) {
            val sw = screenWidthPx()
            val cx = prefs.posXRatio * sw
            val half = compactGlyphHalfW()
            val safe = dpF(8f)
            val xRest = if (expansionAnchor() == -1) cx - half else cx + half - fromW
            val xr = if (fromW <= sw - safe * 2f) xRest.coerceIn(safe, sw - fromW - safe) else xRest
            (xr + fromW / 2f) - boxLeft
        } else {
            val raw = frameCx(if (fromFrameless) toW else fromW, reserve)
            if (raw.isNaN()) windowWidth() / 2f else raw
        }
        val startCx0 = if (fromFrameless) iconLocalX else cardLocalX
        val endCx0 = if (toFrameless) iconLocalX else cardLocalX
        val frameAt: (Float) -> Float = { f ->
            if (!framelessMove) 1f
            else if (fromFrameless) (f / 0.35f).coerceIn(0f, 1f)
            else 1f - ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
        }
        val charAt: (Float) -> Float = { f ->
            if (!framelessMove) 1f
            else if (fromFrameless) 1f - (f / 0.30f).coerceIn(0f, 1f)
            else ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
        }

        prepareTransition(fromCat, toCat)
        fromView?.let {
            it.alpha = 1f
            it.scaleX = 1f
            it.scaleY = 1f
        }
        toView?.let {
            it.alpha = 0f
            val s0 = if (toExpanded && !fromExpanded) ExpandAnimStyleBook.spec(prefs.expandAnimStyle).toScaleFrom else 0.94f
            it.scaleX = s0
            it.scaleY = s0
        }

        if (framelessMove) {
            val top0 = if (centeredBox) (windowHeight() - fromH) / 2f else 0f
            updateMorph(
                fromW, fromH, fromRadius, top0, startCx0, stroke, alpha = 1f,
                frameAlpha = frameAt(0f), charAlpha = charAt(0f), applyPillAlpha = false
            )
        } else {
            updateMorph(fromW, fromH, fromRadius, 0f, frameCx(fromW, reserve), stroke, alpha = 1f)
        }

        val expanding = toExpanded && !fromExpanded
        // v1.3.6: 알림/카드가 옆으로 펼쳐질 때 사용자가 고른 확장 애니메이션 스타일 5종 적용
        val animStyle = if (expanding) prefs.expandAnimStyle else ExpandAnimStyle.SPRING
        val animSpec = ExpandAnimStyleBook.spec(animStyle)
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = if (expanding) {
            (spec.expandDurationMs * animSpec.durationScale).toLong().coerceAtLeast(140L)
        } else {
            if (toExpanded) spec.expandDurationMs else spec.collapseDurationMs
        }
        anim.interpolator = if (expanding) {
            when {
                animStyle == ExpandAnimStyle.SPRING -> OvershootInterpolator(spec.overshoot)
                animSpec.tension > 0f -> OvershootInterpolator(animSpec.tension)
                animSpec.curve.size >= 4 ->
                    PathInterpolator(animSpec.curve[0], animSpec.curve[1], animSpec.curve[2], animSpec.curve[3])
                else -> PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)
            }
        } else {
            PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)
        }
        anim.addUpdateListener { va ->
            val t = va.animatedValue as Float
            val f = va.animatedFraction
            val wT = if (expanding) ExpandAnimStyleBook.widthProgress(animStyle, t) else t
            val hT = if (expanding) ExpandAnimStyleBook.heightProgress(animStyle, t) else t
            val zoom = if (expanding) ExpandAnimStyleBook.zoomFactor(animStyle, t) else 1f
            var w = lerpF(fromW, toW, wT)
            var h = lerpF(fromH, toH, hT)
            if (zoom != 1f) {
                w *= zoom
                h *= zoom
            }
            val r = lerpF(fromRadius, toRadius, t.coerceIn(0f, 1f))
            if (framelessMove) {
                val top = if (centeredBox) (windowHeight() - h) / 2f else 0f
                val cx = lerpF(startCx0, endCx0, t)
                updateMorph(
                    w, h, r, top, cx, stroke, alpha = 1f,
                    frameAlpha = frameAt(f), charAlpha = charAt(f), applyPillAlpha = false
                )
            } else {
                updateMorph(w, h, r, 0f, frameCx(w, reserve), stroke, alpha = 1f)
            }

            // v1.3.6: GLOW_ZOOM — 확장 중에만 테두리 빛 번짐 강조 (끝나면 0)
            if (expanding && animSpec.glowBoost) {
                morphView?.setExpandGlow(ExpandAnimStyleBook.glowStrength(animStyle, f))
            }

            val fromA = (1f - f / animSpec.fromFadeEnd.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            fromView?.alpha = fromA
            val fromScale = lerpF(0.94f, 1f, fromA)
            fromView?.scaleX = fromScale
            fromView?.scaleY = fromScale

            val toA = ((f - animSpec.toFadeStart) / animSpec.toFadeSpan.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            toView?.alpha = toA
            val toScale = lerpF(animSpec.toScaleFrom, 1f, toA)
            toView?.scaleX = toScale
            toView?.scaleY = toScale
        }
        var cancelled = false
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
                morphView?.setExpandGlow(0f)
            }

            override fun onAnimationEnd(animation: Animator) {
                morphView?.setExpandGlow(0f)
                if (sizeAnimator === animation) sizeAnimator = null
                if (cancelled) return
                resetContentTransforms()
                finalizeTransition(toCat)
                // 자리 잡은 뒤 applyMode 로 정확한 최종 크기·위치·장식(보조 버블 포함)을 한 번만 맞춤
                applyMode()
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
     * v1.3.0: 현재 앵커(카메라 렌즈 / 자유 배치 위치 / 엣지)의 작은 원으로 빨려 들어가는 숨김.
     */
    private fun hideOverlay(
        immediate: Boolean = false,
        plan: HiddenTransitionPlan = IslandVisibilityPolicy.planHidden(framelessIdle)
    ) {
        val v = rootView ?: return
        val mv = morphView ?: return
        if (!visible) {
            v.visibility = View.INVISIBLE
            v.alpha = 0f
            currentCat = Cat.NONE
            currentExpanded = false
            // v1.3.6: 이미 숨김 상태로 들어올 때도 캐릭터를 반드시 제거 (애니메이션 취소 잔상 방지)
            if (plan.clearCharacter) mv.setCharacter(false)
            if (immediate) shrinkWindowToPoint(v)
            return
        }
        visible = false
        sizeAnimator?.cancel(); sizeAnimator = null
        emergeAnimator?.cancel(); emergeAnimator = null
        hideAnimator?.cancel(); hideAnimator = null
        edgeMorphAnimator?.cancel(); edgeMorphAnimator = null
        v.animate().cancel()
        mv.setBubble(false, 0f, 0f, 0f, 0, -1f)
        val hideFromFrameless = framelessIdle && plan.framelessFade
        if (!hideFromFrameless) mv.setCharacter(false)

        if (immediate) {
            mv.alpha = 1f
            mv.setCharacter(false)
            resetContentTransforms()
            mv.setDecor(0, 0f, false, -1f, Color.WHITE, 3f, false, 0xFF30D158.toInt())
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

        // v1.3.3: 프레임리스 아이콘은 검정 점 없이 제자리에서 살짝 작아지며 스르륵 사라집니다.
        if (hideFromFrameless) {
            val anim = ValueAnimator.ofFloat(0f, 1f)
            anim.duration = HIDE_DURATION_MS
            anim.interpolator = PathInterpolator(0.45f, 0.0f, 0.85f, 0.25f)
            anim.addUpdateListener { va ->
                val f = va.animatedFraction
                val k = 1f - f
                val sc = 0.55f + 0.45f * k
                updateMorph(
                    fromW * sc, fromH * sc, fromW * 0.5f, 0f, fromCx, null, alpha = 1f,
                    frameAlpha = 0f, charAlpha = k, applyPillAlpha = false
                )
            }
            var cancelled = false
            anim.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (hideAnimator === animation) hideAnimator = null
                    // v1.3.6: 취소됐어도 아직 보이지 않는 상태(!visible)면 반드시 캐릭터 제거·INVISIBLE·창 축소
                    if (!IslandVisibilityPolicy.shouldFinalizeHiddenAfterAnimationEnd(visible, cancelled)) return
                    mv.alpha = 1f
                    mv.setCharacter(false)
                    resetContentTransforms()
                    mv.setDecor(0, 0f, false, -1f, Color.WHITE, 3f, false, 0xFF30D158.toInt())
                    v.visibility = View.INVISIBLE
                    v.alpha = 0f
                    currentCat = Cat.NONE
                    currentExpanded = false
                    shrinkWindowToPoint(v)
                }
            })
            hideAnimator = anim
            anim.start()
            return
        }

        val anchor = anchorCircleLocal()
        val maxDot = max(1f, minOf(fromW, fromH, windowWidth(), windowHeight()))
        val dot = anchor.diameter.coerceIn(dpF(8f), maxDot)
        val targetTop = (anchor.cy - dot / 2f).coerceIn(0f, max(0f, windowHeight() - dot))
        val targetCx = anchor.cx.coerceIn(dot / 2f, max(dot / 2f, windowWidth() - dot / 2f))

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
                // v1.3.6: 취소됐어도 아직 보이지 않는 상태(!visible)면 반드시 정리
                if (!IslandVisibilityPolicy.shouldFinalizeHiddenAfterAnimationEnd(visible, cancelled)) return
                mv.alpha = 1f
                mv.setCharacter(false)
                resetContentTransforms()
                mv.setDecor(0, 0f, false, -1f, Color.WHITE, 3f, false, 0xFF30D158.toInt())
                v.visibility = View.INVISIBLE
                v.alpha = 0f
                currentCat = Cat.NONE
                currentExpanded = false
                shrinkWindowToPoint(v)
            }
        })
        hideAnimator = anim
        anim.start()
    }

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
        val list = ArrayList<Pair<Cat, View>>(5)
        compactContent?.let { list.add(Cat.COMPACT to it) }
        verticalCompact?.let { list.add(Cat.VCOMPACT to it) }
        mediaExpanded?.let { list.add(Cat.MEDIA to it) }
        notifExpanded?.let { list.add(Cat.NOTIF to it) }
        batteryCard?.let { list.add(Cat.BATTERY to it) }
        return list
    }

    private fun viewFor(cat: Cat): View? = when (cat) {
        Cat.COMPACT -> compactContent
        Cat.VCOMPACT -> verticalCompact
        Cat.MEDIA -> mediaExpanded
        Cat.NOTIF -> notifExpanded
        Cat.BATTERY -> batteryCard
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

    private fun windowLeft(): Float {
        val lp = rootView?.layoutParams as? WindowManager.LayoutParams
        return (lp?.x ?: 0).toFloat()
    }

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

    /**
     * v1.3.2: 확장 방향(anchor) 자동 결정.
     * - 왼쪽 가장자리 근처(posX < 0.30): -1 (LEFT 고정 → 오른쪽으로 펼침)
     * - 오른쪽 가장자리 근처(posX > 0.70): 1 (RIGHT 고정 → 왼쪽으로 펼침)
     * - 화면 중앙 영역: 0 (CENTER 고정 → 캐릭터/알약 중심으로 좌·우 대칭 확장)
     */
    private fun expansionAnchor(): Int {
        val r = when (prefs.placement) {
            IslandPrefs.PLACEMENT_EDGE_LEFT -> 0f
            IslandPrefs.PLACEMENT_EDGE_RIGHT -> 1f
            IslandPrefs.PLACEMENT_FREE -> prefs.posXRatio
            else -> 0.5f
        }
        return when {
            r < 0.30f -> -1
            r > 0.70f -> 1
            else -> 0
        }
    }

    /** 자유 배치에서 확장 시 고정할 컴팩트 알약/엣지 바의 반폭(px) */
    private fun compactGlyphHalfW(): Float =
        if (prefs.isVerticalOrientation) dpF(prefs.edgeWidthDp.toFloat()) / 2f
        else dpF(prefs.effectivePillWidthDp.toFloat()) / 2f

    /** v1.3.0: 배치 모드(카메라/자유/좌우 엣지)에 따라 창의 x, y 를 계산합니다. */
    private fun computeWindowXy(w: Int, h: Int): Pair<Int, Int> {
        val sw = screenWidthPx()
        val sh = screenHeightPx()
        val marginPx = dp(prefs.edgeMarginDp)
        var x: Int
        var y: Int
        // v1.3.3: 프레임리스 단일 아이콘은 정사각 히트박스를 같은 중심(자유=posX/posY, 엣지=가장자리, 카메라=상단 중앙)에 놓습니다.
        if (framelessIdle) {
            when (prefs.placement) {
                IslandPrefs.PLACEMENT_EDGE_LEFT -> {
                    x = marginPx
                    y = (prefs.posYRatio * sh).toInt() - h / 2
                }
                IslandPrefs.PLACEMENT_EDGE_RIGHT -> {
                    x = sw - w - marginPx
                    y = (prefs.posYRatio * sh).toInt() - h / 2
                }
                IslandPrefs.PLACEMENT_FREE -> {
                    x = (prefs.posXRatio * sw - w / 2f).toInt()
                    y = (prefs.posYRatio * sh - h / 2f).toInt()
                }
                else -> {
                    val ccx = sw / 2f + dpF(prefs.offsetXDp.toFloat())
                    x = (ccx - w / 2f).toInt()
                    y = prefs.offsetYDp
                }
            }
            x = x.coerceIn(0, max(0, sw - w))
            y = y.coerceIn(0, max(0, sh - h))
            return Pair(x, y)
        }
        when (prefs.placement) {
            IslandPrefs.PLACEMENT_EDGE_LEFT -> {
                x = marginPx
                y = (prefs.posYRatio * sh).toInt() - h / 2
            }
            IslandPrefs.PLACEMENT_EDGE_RIGHT -> {
                x = sw - w - marginPx
                y = (prefs.posYRatio * sh).toInt() - h / 2
            }
            IslandPrefs.PLACEMENT_FREE -> {
                // v1.3.2: posX 에 따른 확장 anchor — 중앙은 양쪽 대칭, 가장자리 근처는 반대쪽으로만 펼칠 수 있게 고정
                val cx = prefs.posXRatio * sw
                val half = compactGlyphHalfW()
                val safe = dpF(8f).toInt()
                x = when (expansionAnchor()) {
                    -1 -> (cx - half).toInt()
                    1 -> (cx + half - w).toInt()
                    else -> (cx - w / 2f).toInt()
                }
                if (w <= sw - safe * 2) {
                    x = x.coerceIn(safe, sw - w - safe)
                }
                y = (prefs.posYRatio * sh).toInt() - h / 2
            }
            else -> { // CAMERA
                val cx = sw / 2f + dpF(prefs.offsetXDp.toFloat())
                x = (cx - w / 2f).toInt()
                y = dp(prefs.offsetYDp)
            }
        }
        x = x.coerceIn(0, max(0, sw - w))
        y = y.coerceIn(0, max(0, sh - h))
        return Pair(x, y)
    }

    /** 창(rootView) 크기·위치를 한 번만 갱신합니다. (애니메이션 프레임에서는 호출하지 않습니다) */
    private fun setWindowLayout(widthPx: Int, heightPx: Int) {
        val root = rootView ?: return
        val lp = root.layoutParams as? WindowManager.LayoutParams ?: return
        val newW = max(1, widthPx)
        val newH = max(1, heightPx)
        val (newX, newY) = computeWindowXy(newW, newH)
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

    private fun setWindowRest(windowW: Float, h: Float) {
        setWindowLayout(max(1, kotlin.math.ceil(windowW.toDouble()).toInt()), max(1, kotlin.math.ceil(h.toDouble()).toInt()))
    }

    private fun setWindowBox(fromW: Float, fromH: Float, toW: Float, toH: Float, reserve: Float = 0f) {
        val maxW = max(fromW, toW) + reserve
        val maxH = max(fromH, toH)
        val margin = dpF(BOX_MARGIN_DP).toInt()
        var boxW = (maxW * BOX_MARGIN_FACTOR).toInt() + margin
        var boxH = (maxH * BOX_MARGIN_FACTOR).toInt() + margin
        if (prefs.placement == IslandPrefs.PLACEMENT_EDGE_LEFT || prefs.placement == IslandPrefs.PLACEMENT_EDGE_RIGHT) {
            boxW = min(boxW, screenWidthPx() - dp(prefs.edgeMarginDp))
            boxH = min(boxH, screenHeightPx())
        }
        setWindowLayout(boxW, boxH)
    }

    private fun screenWidthPx(): Int {
        return try {
            windowManager.currentWindowMetrics.bounds.width()
        } catch (_: Exception) {
            resources.displayMetrics.widthPixels
        }
    }

    private fun screenHeightPx(): Int {
        return try {
            windowManager.currentWindowMetrics.bounds.height()
        } catch (_: Exception) {
            resources.displayMetrics.heightPixels
        }
    }

    private fun expandedWidthPx(profile: IslandProfileType = IslandProfileType.MESSAGING): Float {
        val sw = screenWidthPx().toFloat()
        val isEdge = prefs.placement == IslandPrefs.PLACEMENT_EDGE_LEFT || prefs.placement == IslandPrefs.PLACEMENT_EDGE_RIGHT
        if (isEdge) {
            val marginPx = dpF(prefs.edgeMarginDp.toFloat())
            return min(sw - marginPx * 2f - dpF(8f), dpF(EDGE_EXPANDED_MAX_W_DP)).coerceAtLeast(dpF(160f))
        }
        val maxW = if (profile == IslandProfileType.NAVIGATION) 380f else EXPANDED_MAX_WIDTH_DP
        val swSafe = sw - dpF(EXPANDED_SIDE_MARGIN_DP * 2f)
        // v1.3.2: 자유 배치에서는 anchor 쪽으로 펼칠 수 있는 여유 폭 안으로 제한(안전 여백 8dp 확보)
        val avail = if (prefs.placement == IslandPrefs.PLACEMENT_FREE) {
            val cx = prefs.posXRatio * sw
            val half = compactGlyphHalfW()
            val safe = dpF(8f)
            when (expansionAnchor()) {
                -1 -> sw - (cx - half) - safe
                1 -> (cx + half) - safe
                else -> swSafe
            }
        } else swSafe
        val base = dpF(prefs.effectivePillWidthDp.toFloat())
        return min(min(avail, dpF(maxW)), swSafe).coerceAtLeast(min(base, swSafe))
    }

    /**
     * v1.3.7: 확장 알림창 전용 폭(px) — 사용자가 고른 폭 %(68~96)를 적용하되, 기존 expandedWidthPx 의
     * 좌우 여백·자유 배치 여유·엣지 330dp 상한을 넘지 않도록 min 으로만 제한합니다.
     */
    private fun notifCardWidthPx(profile: IslandProfileType): Float {
        val base = expandedWidthPx(profile)
        val sw = screenWidthPx().toFloat()
        return NotifCardBook.cardWidthPx(sw, prefs.notifCardWidthPct, base)
            .coerceAtLeast(min(base, dpF(120f)))
    }

    private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** v1.3.1: 사용자 투명도(%) × 유휴 딤(0.45) 을 곱한 최종 알파 배율. */
    private fun pillAlphaScale(): Float {
        val user = prefs.pillAlphaPct / 100f
        val dim = if (prefs.idleAutoDim && idleDimmed) IDLE_DIM_FACTOR else 1f
        return (user * dim).coerceIn(0.05f, 1f)
    }

    /** v1.3.1: 터치 시 유휴 딤 해제 및 5초 타이머 재시작 */
    private fun noteUserActivity() {
        if (!prefs.idleAutoDim) return
        handler.removeCallbacks(idleDimRunnable)
        if (idleDimmed) {
            idleDimmed = false
            if (rootView != null) applyMode()
        } else if (visible && displayMode != Mode.HIDDEN) {
            handler.postDelayed(idleDimRunnable, IDLE_DIM_DELAY_MS)
        }
    }

    private data class CameraCircle(val cx: Float, val cy: Float, val diameter: Float)

    // --------------------------------------------------------------- drag

    private fun moveWindowByCenter(rawX: Float, rawY: Float) {
        val root = rootView ?: return
        val lp = root.layoutParams as? WindowManager.LayoutParams ?: return
        val sw = screenWidthPx()
        val sh = screenHeightPx()
        val w = lp.width
        val h = lp.height
        val newX = (rawX - w / 2f).toInt().coerceIn(0, max(0, sw - w))
        val newY = (rawY - h / 2f).toInt().coerceIn(0, max(0, sh - h))
        if (lp.x == newX && lp.y == newY) return
        lp.x = newX
        lp.y = newY
        try {
            windowManager.updateViewLayout(root, lp)
        } catch (_: Exception) {
        }
    }

    private fun finishDrag() {
        val root = rootView ?: return
        val lp = root.layoutParams as? WindowManager.LayoutParams ?: return
        val sw = screenWidthPx().toFloat()
        val sh = screenHeightPx().toFloat()
        if (sw <= 0f || sh <= 0f) return
        val centerX = lp.x + lp.width / 2f
        val centerY = lp.y + lp.height / 2f
        val xRatio = (centerX / sw).coerceIn(0f, 1f)
        val yRatio = (centerY / sh).coerceIn(0f, 1f)
        val threshold = 0.07f
        val snapLeft = prefs.snapToEdge && xRatio <= threshold
        val snapRight = prefs.snapToEdge && xRatio >= 1f - threshold
        val newPlacement = when {
            snapLeft -> IslandPrefs.PLACEMENT_EDGE_LEFT
            snapRight -> IslandPrefs.PLACEMENT_EDGE_RIGHT
            else -> IslandPrefs.PLACEMENT_FREE
        }
        prefs.placement = newPlacement
        prefs.posXRatio = when (newPlacement) {
            IslandPrefs.PLACEMENT_EDGE_LEFT -> 0f
            IslandPrefs.PLACEMENT_EDGE_RIGHT -> 1f
            else -> xRatio
        }
        prefs.posYRatio = yRatio
        applyMode()
    }

    // --------------------------------------------------------------- contents

    private fun configureContent(
        mode: Mode,
        profile: IslandProfileType,
        dual: Boolean,
        lowBattery: Boolean
    ) {
        configureHorizontalCompact(mode, profile, dual, lowBattery)
        configureVerticalCompact(mode, profile, dual, lowBattery)
        when (mode) {
            Mode.MEDIA_EXPANDED -> {
                val info = mediaInfo
                if (info != null) configureMediaCard(info, isDemo = false)
            }
            Mode.DEMO_EXPANDED -> configureMediaCard(demoInfo(), isDemo = true)
            Mode.NOTIF_EXPANDED -> {
                val n = notification
                if (n != null) configureNotification(n)
            }
            Mode.BATTERY_EXPANDED -> configureBatteryCard()
            else -> {}
        }
    }

    /** v1.3.1: 배터리 상태 알약을 터치해 펼친 카드 — 실제 휴대폰 배터리 잔량과 1:1 */
    private fun configureBatteryCard() {
        val lowBattery = lowBatteryLevel != null && chargingLevel == null && notification == null && transient == null
        val level = if (lowBattery) (lowBatteryLevel ?: lastBatteryLevel) else (chargingLevel ?: lastBatteryLevel)
        val charging = !lowBattery && chargingLevel != null
        val status = when {
            charging && level >= 100 -> tr(R.string.battery_full)
            charging -> tr(R.string.battery_charging)
            else -> tr(R.string.battery_discharging)
        }
        batteryCard?.setBattery(level, charging, status)
    }

    private fun configureHorizontalCompact(
        mode: Mode,
        profile: IslandProfileType,
        dual: Boolean,
        lowBattery: Boolean
    ) {
        compactArt?.visibility = View.GONE
        compactWave?.visibility = View.GONE
        compactWave?.setPlaying(false)
        compactChargingGroup?.visibility = View.GONE
        compactBolt?.visibility = View.VISIBLE
        compactLabel?.let { label ->
            label.visibility = View.INVISIBLE
            label.text = ""
            label.gravity = Gravity.CENTER_VERTICAL or Gravity.START
            label.setTextColor(Color.WHITE)
            label.textSize = 12f
        }
        // v1.3.4: 충전 모드가 아니면 기본 패딩(4/7dp)과 wrap_content 그룹으로 되돌립니다.
        setChargingGroupCentered(false)
        compactPercent?.setTextColor(getColor(R.color.ok))
        stopBolt()
        chargingPercentAnimator?.cancel()

        if (mode == Mode.HIDDEN) return
        if (dual) {
            mediaInfo?.let { configureMediaCompact(it) }
            return
        }
        when (profile) {
            IslandProfileType.IDLE -> {}
            IslandProfileType.MUSIC -> mediaInfo?.let { configureMediaCompact(it) }
            IslandProfileType.BATTERY -> {
                if (lowBattery) {
                    compactLabel?.apply {
                        visibility = View.VISIBLE
                        text = tr(R.string.low_battery_label)
                    }
                    compactChargingGroup?.visibility = View.VISIBLE
                    compactBolt?.visibility = View.GONE
                    compactPercent?.text = "${lowBatteryLevel ?: 0}%"
                    compactPercent?.setTextColor(0xFFFF453A.toInt())
                } else {
                    // v1.3.4: ⚡ 63% 를 알약 프레임 정확한 정중앙에 — 빈 가중치 라벨(INVISIBLE)이 그룹을
                    // 오른쪽으로 밀지 않도록 GONE, 좌우 패딩 0 + 그룹 match_parent·center 로 배치합니다.
                    compactLabel?.visibility = View.GONE
                    setChargingGroupCentered(true)
                    compactChargingGroup?.visibility = View.VISIBLE
                    compactBolt?.visibility = View.VISIBLE
                    val level = chargingLevel ?: 0
                    if (lastCountedLevel != level || compactPercent?.text.isNullOrEmpty()) {
                        lastCountedLevel = level
                        animatePercent(level)
                    } else if (boltAnimator?.isRunning != true) {
                        startBoltAnimation()
                    }
                }
            }
            IslandProfileType.TRANSFER -> {
                compactLabel?.apply {
                    visibility = View.VISIBLE
                    gravity = Gravity.CENTER
                    textSize = 12f
                    text = if (transferDone) tr(R.string.transfer_done)
                    else "${notification?.progress?.coerceIn(0, 100) ?: 0}%"
                }
            }
            IslandProfileType.TIMER -> {
                val n = notification
                compactLabel?.apply {
                    visibility = View.VISIBLE
                    gravity = Gravity.CENTER
                    textSize = 10f
                    text = n?.headline?.takeIf { it.isNotBlank() } ?: tr(R.string.timer_label)
                }
            }
            IslandProfileType.CALL -> {
                val n = notification
                setCompactIcon(R.drawable.ic_call, IslandMorphProfiles.spec(IslandProfileType.CALL).accent)
                compactLabel?.apply {
                    visibility = View.VISIBLE
                    textSize = 11f
                    text = if (notifCollapsed) callLabelText()
                    else (n?.headline?.ifBlank { tr(R.string.call_incoming_body) } ?: tr(R.string.call_incoming_body))
                }
                compactWave?.visibility = View.VISIBLE
                compactWave?.setPlaying(true, IslandMorphProfiles.spec(IslandProfileType.CALL).accent)
            }
            IslandProfileType.NAVIGATION -> {
                val n = notification
                setCompactIcon(R.drawable.ic_navigation, IslandMorphProfiles.spec(IslandProfileType.NAVIGATION).accent)
                compactLabel?.apply {
                    visibility = View.VISIBLE
                    text = listOfNotNull(
                        n?.headline?.takeIf { it.isNotBlank() },
                        n?.body?.takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank { tr(R.string.navigation_label) }
                }
            }
            IslandProfileType.SYSTEM_EVENT -> {
                // 완료/인증: 체크마크는 IslandMorphLayout 이 그리고, 내용은 비워 둠
            }
            IslandProfileType.AI_APP -> {}
            else -> {
                val ev = transient
                val n = notification
                setCompactIcon(IslandMorphProfiles.iconRes(profile), IslandMorphProfiles.spec(profile).accent)
                val label = when {
                    ev != null && ev.profile == profile ->
                        listOfNotNull(ev.label, ev.sub.takeIf { it.isNotBlank() }).joinToString(" · ")
                    n != null -> n.headline
                    else -> ""
                }
                compactLabel?.apply {
                    visibility = View.VISIBLE
                    text = label
                }
            }
        }
    }

    /**
     * v1.3.4: 가로 충전 알약의 ⚡ + % 그룹을 프레임 정중앙에 놓을지 설정합니다.
     * centered=true 이면 내용 박스 좌우 패딩 0 + 그룹 match_parent·center,
     * false 이면 기존 기본 패딩(4/7dp) + wrap_content 그룹으로 되돌립니다.
     */
    private fun setChargingGroupCentered(centered: Boolean) {
        val content = compactContent ?: return
        val ps = if (centered) 0 else dp(4)
        val pe = if (centered) 0 else dp(7)
        if (content.paddingStart != ps || content.paddingEnd != pe) {
            content.setPadding(ps, 0, pe, 0)
        }
        val group = compactChargingGroup ?: return
        val lp = group.layoutParams as? LinearLayout.LayoutParams ?: return
        val w = if (centered) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT
        val h = LinearLayout.LayoutParams.MATCH_PARENT
        if (lp.width != w || lp.height != h || lp.gravity != Gravity.CENTER) {
            lp.width = w
            lp.height = h
            lp.gravity = Gravity.CENTER
            group.layoutParams = lp
        }
    }

    private fun configureVerticalCompact(
        mode: Mode,
        profile: IslandProfileType,
        dual: Boolean,
        lowBattery: Boolean
    ) {
        val spec = IslandMorphProfiles.spec(profile, lowBattery)
        // v1.3.1: 폭 구간별 반응형 — 좁으면 % 생략·작은 폰트, 아주 얇으면 숫자·재생·번개 숨김
        // 이벤트 시 +12dp 확장해서 배터리·숫자를 선명하게 보여줌
        val wDp = verticalBarTargetDp(profile)
        val slim = wDp < 20f
        val narrow = wDp < 30f
        vStatusDot?.visibility = if (profile == IslandProfileType.IDLE && !prefs.showIdleDot) View.GONE else View.VISIBLE
        vStatusDot?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(spec.accent)
        }
        vArt?.visibility = View.GONE
        vArt?.clearColorFilter()
        vBattery?.visibility = View.GONE
        vWave?.visibility = View.GONE
        vWave?.setPlaying(false)
        vBolt?.visibility = View.GONE
        vPercent?.visibility = View.GONE
        vPlay?.visibility = View.GONE
        // v1.3.12: 이벤트 박스(42~48dp)는 박스에 비례한 9.5~11dp 라벨 — 시스템 글꼴 배율과 무관하게 원 안에 꼭 맞춤
        setVerticalPercentSize(if (narrow) 7.5f else EdgeEventSizeBook.labelTextSp(wDp))
        if (mode == Mode.HIDDEN) return

        when (profile) {
            IslandProfileType.IDLE -> {}
            IslandProfileType.MUSIC -> {
                val info = mediaInfo ?: demoInfo()
                setCircularArt(vArt, info.artwork)
                vArt?.visibility = View.VISIBLE
                vWave?.visibility = View.VISIBLE
                vWave?.setPlaying(info.isPlaying, Color.WHITE)
                vPlay?.visibility = View.VISIBLE
                vPlay?.setImageResource(mediaPlayIconRes(info.isPlaying))
            }
            IslandProfileType.BATTERY -> {
                // v1.3.1: 실제 폰 배터리 퍼센트와 1:1 — 5칸 세로 배터리 게이지 + 바로 아래 숫자
                val level = if (lowBattery) (lowBatteryLevel ?: lastBatteryLevel) else (chargingLevel ?: lastBatteryLevel)
                vStatusDot?.visibility = View.GONE
                vBattery?.visibility = View.VISIBLE
                vBattery?.setBattery(level, charging = !lowBattery)
                vPercent?.visibility = View.VISIBLE
                setVerticalPercentSize(if (narrow) 7.5f else EdgeEventSizeBook.labelTextSp(wDp))
                vPercent?.text = edgePercentLabel(level, narrow)
                vPercent?.setTextColor(if (lowBattery) BatteryGaugeView.COLOR_LOW else 0xFFF2F5F7.toInt())
            }
            IslandProfileType.TRANSFER -> {
                if (transferDone) {
                    vArt?.visibility = View.VISIBLE
                    vArt?.clearColorFilter()
                    vArt?.setImageResource(R.drawable.ic_check)
                    vArt?.setColorFilter(spec.accent)
                } else {
                    // 정원 링이 진행률을 보여 주므로 상태점은 숨기고 숫자만 깔끔하게
                    vStatusDot?.visibility = View.GONE
                    vPercent?.visibility = View.VISIBLE
                    setVerticalPercentSize(if (narrow) 7.5f else EdgeEventSizeBook.labelTextSp(wDp))
                    vPercent?.text = edgePercentLabel(notification?.progress?.coerceIn(0, 100) ?: 0, narrow)
                    vPercent?.setTextColor(spec.accent)
                }
            }
            IslandProfileType.TIMER -> {
                if (dual) {
                    val info = mediaInfo
                    setCircularArt(vArt, info?.artwork)
                    vArt?.visibility = View.VISIBLE
                    vWave?.visibility = View.VISIBLE
                    vWave?.setPlaying(info?.isPlaying == true, Color.WHITE)
                    vPlay?.visibility = View.VISIBLE
                    vPlay?.setImageResource(mediaPlayIconRes(info?.isPlaying == true))
                } else {
                    vStatusDot?.visibility = View.GONE
                    vPercent?.visibility = View.VISIBLE
                    setVerticalPercentSize(if (narrow) 7f else EdgeEventSizeBook.labelTextSp(wDp) * 0.85f)
                    vPercent?.text = notification?.body?.takeIf { it.isNotBlank() } ?: tr(R.string.timer_label)
                    vPercent?.setTextColor(spec.accent)
                }
            }
            IslandProfileType.CALL -> {
                vArt?.visibility = View.VISIBLE
                vArt?.setImageResource(R.drawable.ic_call)
                vArt?.setColorFilter(spec.accent)
                vWave?.visibility = View.VISIBLE
                vWave?.setPlaying(true, spec.accent)
            }
            IslandProfileType.SYSTEM_EVENT -> {
                vArt?.visibility = View.VISIBLE
                vArt?.setImageResource(R.drawable.ic_check)
                vArt?.setColorFilter(spec.accent)
            }
            IslandProfileType.AI_APP -> {}
            else -> {
                vArt?.visibility = View.VISIBLE
                vArt?.setImageResource(IslandMorphProfiles.iconRes(profile))
                vArt?.setColorFilter(spec.accent)
            }
        }
        // v1.3.1: 아주 얇은 폭(< 20dp)에서는 숫자·재생 버튼·번개 숨기고 색상 진행 바/링만 (배터리 아이콘은 유지)
        if (slim) {
            vPercent?.visibility = View.GONE
            vPlay?.visibility = View.GONE
            vBolt?.visibility = View.GONE
        }
    }

    /** v1.3.12: 세로 엣지 라벨 크기 — dp 고정(시스템 글꼴 배율로 커져 원 밖으로 넘치지 않게) */
    private fun setVerticalPercentSize(sizeDp: Float) {
        val tv = vPercent ?: return
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp)
    }

    /**
     * v1.3.12: "50%" 라벨 — 숫자는 또렷하게, "%" 는 0.62배 작게 붙여 계층을 주고
     * 42~48dp 박스 안에서도 잘리지 않습니다. (30dp 미만의 좁은 엣지 바에서만 % 생략)
     */
    private fun edgePercentLabel(value: Int, narrow: Boolean): CharSequence {
        val plain = EdgeEventSizeBook.percentLabel(value, narrow)
        if (narrow) return plain
        val sp = SpannableString(plain)
        sp.setSpan(
            RelativeSizeSpan(EdgeEventSizeBook.PERCENT_RELATIVE_SCALE),
            plain.length - 1,
            plain.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return sp
    }

    private fun setCompactIcon(res: Int, color: Int) {
        val art = compactArt ?: return
        art.visibility = View.VISIBLE
        art.clearColorFilter()
        art.setImageResource(res)
        art.setColorFilter(color)
        art.background = null
    }

    private fun callLabelText(): String {
        val elapsed = ((SystemClock.elapsedRealtime() - callStartElapsed) / 1000L).coerceAtLeast(0L)
        val mm = (elapsed / 60).toString().padStart(2, '0')
        val ss = (elapsed % 60).toString().padStart(2, '0')
        return "${tr(R.string.call_active)} $mm:$ss"
    }

    private fun configureIdle() {
        compactArt?.visibility = View.GONE
        compactWave?.visibility = View.GONE
        compactWave?.setPlaying(false)
        compactChargingGroup?.visibility = View.GONE
        compactLabel?.visibility = View.INVISIBLE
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
        btnPlay?.setImageResource(mediaPlayIconRes(info.isPlaying, isDemo))
        val controlAlpha = if (isDemo) 0.35f else 1f
        btnPrev?.alpha = controlAlpha
        btnPlay?.alpha = controlAlpha
        btnNext?.alpha = controlAlpha
        if (isDemo) {
            mediaProgress?.visibility = View.GONE
        } else {
            updateMediaProgress()
        }
        applyMediaCardMetrics(isDemo)
    }

    /**
     * v1.3.9: 음악 카드 내부 레이아웃을 알림창 설정(높이·폭)과 시스템 글자 크기에 맞춰 반응형으로 적용합니다.
     * v1.3.13 왼손잡이 배치(사용자 요청: "버튼을 음악 제목과 위치를 바꿔줘 내가 왼손잡이라서"):
     * - 높이 ≤86dp: 1줄 가로 미니 플레이어 [⏮ ⏸ ⏭] 제목·아티스트 [앨범아트] (버튼 36~40dp 정사각, 왼쪽 끝)
     * - 높이 > 86dp: 2줄 카드(위 줄 제목·아티스트+진행바 → 오른쪽 아트 / 아래 줄 ⏮ ⏸ ⏭ 왼쪽 정렬)
     */
    private fun applyMediaCardMetrics(isDemo: Boolean) {
        val card = mediaExpanded ?: return
        val m = MediaCardBook.metrics(
            prefs.notifCardHeightDp,
            notifCardWidthPx(IslandProfileType.MUSIC) / resources.displayMetrics.density,
            resources.configuration.fontScale
        )
        val padH = dpF(m.paddingH).toInt()
        val padV = dpF(m.paddingV).toInt()
        if (card.paddingLeft != padH || card.paddingTop != padV || card.paddingRight != padH || card.paddingBottom != padV) {
            card.setPadding(padH, padV, padH, padV)
        }
        val orientation = if (m.oneRow) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if (card.orientation != orientation) card.orientation = orientation

        // v1.3.13 왼손 배치: 1줄은 [컨트롤 → 텍스트/아트 행], 2줄은 [텍스트/아트 행 → 컨트롤 줄] 순서.
        // 두 모드 모두 텍스트 열이 먼저, 앨범아트가 마지막(오른쪽 끝)에 온다.
        if (m.oneRow) {
            orderChildren(card, mediaControls, mediaRow)
        } else {
            orderChildren(card, mediaRow, mediaControls)
        }
        orderChildren(mediaRow, mediaTextColumn, mediaArt)

        mediaRow?.let { row ->
            val lp = if (m.oneRow) {
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            row.layoutParams = lp
            row.gravity = Gravity.CENTER_VERTICAL
        }
        mediaControls?.let { ctl ->
            val lp = if (m.oneRow) {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT).apply {
                    // 컨트롤이 왼쪽 끝 → 텍스트와의 간격은 marginEnd (RTL 이면 자동 미러링)
                    marginEnd = dpF(m.controlsGapDp).toInt()
                }
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpF(m.controlsRowDp).toInt()).apply {
                    topMargin = dpF(m.rowGapDp).toInt()
                }
            }
            ctl.layoutParams = lp
            ctl.gravity = when {
                m.oneRow -> Gravity.CENTER_VERTICAL
                m.controlsAlignStart -> Gravity.START or Gravity.CENTER_VERTICAL
                else -> Gravity.CENTER
            }
        }

        mediaArt?.let { v ->
            val sz = dpF(m.artDp).toInt()
            val lp = v.layoutParams
            if (lp != null && (lp.width != sz || lp.height != sz)) {
                lp.width = sz
                lp.height = sz
                v.layoutParams = lp
            }
        }
        mediaTextColumn?.let { col ->
            val lp = col.layoutParams as? LinearLayout.LayoutParams
            val end = dpF(m.artGapDp).toInt()
            if (lp != null && (lp.marginStart != 0 || lp.marginEnd != end)) {
                lp.marginStart = 0
                lp.marginEnd = end
                col.layoutParams = lp
            }
        }
        mediaTitle?.let { v ->
            v.textSize = m.titleSp
            v.includeFontPadding = false
            v.maxLines = 1
        }
        mediaArtist?.let { v ->
            v.textSize = m.artistSp
            v.includeFontPadding = false
            v.maxLines = 1
            (v.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                val top = dpF(m.lineGapDp).toInt()
                if (lp.topMargin != top) {
                    lp.topMargin = top
                    v.layoutParams = lp
                }
            }
        }
        mediaProgress?.let { v ->
            val lp = v.layoutParams
            val ph = dpF(m.progressHeightDp).toInt()
            val pt = dpF(m.progressTopDp).toInt()
            val plp = lp as? LinearLayout.LayoutParams
            if (lp != null && (lp.height != ph || plp?.topMargin != pt)) {
                lp.height = ph
                plp?.topMargin = pt
                v.layoutParams = lp
            }
            if (isDemo || !m.progressVisible) v.visibility = View.GONE
        }
        val btnH = dpF(m.buttonDp).toInt()
        fun styleButton(btn: ImageButton?, widthDp: Float, marginStartDp: Float) {
            btn ?: return
            val w = dpF(widthDp).toInt()
            btn.layoutParams = LinearLayout.LayoutParams(w, btnH).apply {
                marginStart = dpF(marginStartDp).toInt()
            }
            val pad = ((min(w, btnH) - dpF(m.buttonIconDp)) / 2f).toInt().coerceAtLeast(0)
            if (btn.paddingLeft != pad || btn.paddingTop != pad) {
                btn.setPadding(pad, pad, pad, pad)
            }
        }
        styleButton(btnPrev, m.prevWidthDp, 0f)
        styleButton(btnPlay, m.playWidthDp, m.controlGapDp)
        styleButton(btnNext, m.nextWidthDp, m.controlGapDp)
    }

    /**
     * v1.3.13: LinearLayout 자식 순서를 [views] 순서로 맞춥니다. 이미 맞으면 아무 것도 하지 않습니다.
     * 왼손잡이 음악 카드([⏮ ⏸ ⏭] → 제목 → 아트)를 런타임에 재배열할 때 사용합니다.
     */
    private fun orderChildren(container: LinearLayout?, vararg views: View?) {
        container ?: return
        var changed = false
        views.forEachIndexed { index, v ->
            if (v == null || v.parent !== container) return@forEachIndexed
            if (container.indexOfChild(v) != index) {
                container.removeView(v)
                container.addView(v, index)
                changed = true
            }
        }
        if (changed) container.requestLayout()
    }

    private fun setCircularArt(view: ImageView?, bitmap: Bitmap?) {
        if (view == null) return
        if (bitmap != null) {
            view.clearColorFilter()
            view.background = null
            view.setImageBitmap(bitmap)
        } else {
            view.clearColorFilter()
            view.setImageResource(R.drawable.ic_music_note)
            view.setColorFilter(Color.WHITE)
            view.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF2B3350.toInt())
            }
        }
    }

    private fun configureNotification(info: NotifInfo) {
        val accent = info.accentColor ?: IslandMorphProfiles.spec(info.profile).accent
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
                iconView.setImageResource(IslandMorphProfiles.iconRes(info.profile))
                iconView.setColorFilter(contrast)
            }
        }
        applyNotifTextMetrics(info.icon != null)
    }

    /**
     * v1.3.7: 알림창 높이(prefs.notifCardHeightDp)와 시스템 글자 크기에 맞춰 내부 패딩·아이콘·글자 크기·
     * 줄 수를 실시간 적용합니다. 높이 64dp 이하면 자동 컴팩트(배지·시간 숨김, 본문 1줄, 축소 아이콘).
     */
    private fun applyNotifTextMetrics(hasIcon: Boolean) {
        val m = NotifCardBook.metrics(prefs.notifCardHeightDp, resources.configuration.fontScale)
        notifExpanded?.setPadding(dpF(m.paddingDp).toInt(), dpF(m.paddingDp).toInt(), dpF(m.paddingDp).toInt(), dpF(m.paddingDp).toInt())
        notifIcon?.let { v ->
            val lp = v.layoutParams
            val sz = dpF(m.iconDp).toInt()
            if (lp != null && (lp.width != sz || lp.height != sz)) {
                lp.width = sz; lp.height = sz
                v.layoutParams = lp
            }
            if (hasIcon) {
                val p = dpF(m.iconPaddingDp).toInt()
                v.setPadding(p, p, p, p)
            } else {
                val p = dpF(m.iconPaddingDp + 4f).toInt()
                v.setPadding(p, p, p, p)
            }
        }
        // 헤더 행(배지+시간) 컨테이너
        val header = notifBadge?.parent as? View
        header?.visibility = if (m.headerRowVisible) View.VISIBLE else View.GONE
        // 텍스트 기둥(제목·본문 부모) 시작 간격
        val column = notifTitle?.parent as? LinearLayout
        column?.let { c ->
            val lp = c.layoutParams as? LinearLayout.LayoutParams
            if (lp != null) {
                val gap = dpF(m.gapDp).toInt()
                if (lp.marginStart != gap) {
                    lp.marginStart = gap
                    c.layoutParams = lp
                }
            }
        }
        notifBadge?.let { v ->
            val padH = dp(8).toInt()
            val padV = dpF(m.badgePadVDp).toInt()
            v.setPadding(padH, padV, padH, padV)
            v.textSize = m.badgeSp
            v.visibility = if (m.badgeVisible) View.VISIBLE else View.GONE
        }
        notifTime?.let { v ->
            v.textSize = m.timeSp
            v.visibility = if (m.timeVisible) View.VISIBLE else View.GONE
        }
        notifTitle?.let { v ->
            v.textSize = m.titleSp
            v.maxLines = 1
            (v.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                val top = dpF(m.titleTopDp).toInt()
                if (lp.topMargin != top) {
                    lp.topMargin = top
                    v.layoutParams = lp
                }
            }
        }
        notifBody?.let { v ->
            v.textSize = m.bodySp
            v.maxLines = m.bodyMaxLines
            (v.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                val top = dpF(m.bodyTopDp).toInt()
                if (lp.topMargin != top) {
                    lp.topMargin = top
                    v.layoutParams = lp
                }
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
        appName = tr(R.string.app_name),
        title = tr(R.string.demo_title),
        artist = tr(R.string.demo_subtitle),
        artwork = null,
        isPlaying = true,
        controller = null,
        duration = 0L
    )

    private fun updateTicker() {
        handler.removeCallbacks(progressTicker)
        handler.removeCallbacks(callTicker)
        if (visible && displayMode == Mode.MEDIA_EXPANDED && mediaInfo != null) {
            updateMediaProgress()
            handler.postDelayed(progressTicker, 500L)
        }
        if (visible && displayMode == Mode.COMPACT && notification?.profile == IslandProfileType.CALL && notifCollapsed) {
            compactLabel?.text = callLabelText()
            handler.postDelayed(callTicker, 1000L)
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
            Mode.NOTIF_EXPANDED -> {
                val n = notification
                if (n != null && n.sticky) {
                    notifCollapsed = true
                    applyMode()
                } else {
                    // v1.3.8: 알림을 눌러 앱을 열면 peek 종료
                    if (prefs.autoPeekEnabled) {
                        handler.removeCallbacks(peekEndRunnable)
                        peekTimerScheduled = false
                        peekActive = false
                        peekHeld = false
                    }
                    dismissNotification()
                    launchPendingIntent(n?.pendingIntent)
                }
            }
            Mode.COMPACT -> {
                val n = notification
                if (n != null) {
                    when (n.profile) {
                        IslandProfileType.TIMER, IslandProfileType.NAVIGATION -> {
                            if (notifCollapsed) {
                                notifCollapsed = false
                                applyMode()
                            } else {
                                launchPendingIntent(n.pendingIntent)
                            }
                        }
                        IslandProfileType.CALL -> launchPendingIntent(n.pendingIntent)
                        IslandProfileType.TRANSFER -> launchPendingIntent(n.pendingIntent)
                        else -> {
                            // 일반 앱이 컴팩트로 보이는 경우는 거의 없음 → 앱 열기
                            launchPendingIntent(n.pendingIntent)
                        }
                    }
                } else if (chargingLevel != null || lowBatteryLevel != null) {
                    // v1.3.1: 배터리 상태 알약 터치 → 큰 배터리 상태 카드로 확장
                    batteryExpanded = true
                    applyMode()
                } else if (mediaInfo != null) {
                    userExpanded = true
                    applyMode()
                }
            }
            Mode.MEDIA_EXPANDED -> {
                userExpanded = false
                applyMode()
            }
            Mode.BATTERY_EXPANDED -> {
                batteryExpanded = false
                applyMode()
            }
            Mode.DEMO_EXPANDED -> {
                demoActive = false
                cancelDemoPreview()
                idleDemoTimeout?.let { handler.removeCallbacks(it) }
                idleDemoTimeout = null
                applyMode()
            }
            Mode.IDLE -> {
                if (mediaInfo != null) {
                    userExpanded = true
                    applyMode()
                } else if (framelessIdle) {
                    // v1.3.3: 배경 없는 아이콘을 툭 누르면 블랙 카드가 아이콘 위치에서 솟아오르고, 잠시 후 다시 접힙니다
                    demoActive = true
                    idleDemoTimeout?.let { handler.removeCallbacks(it) }
                    val r = Runnable {
                        idleDemoTimeout = null
                        if (demoActive) {
                            demoActive = false
                            applyMode()
                        }
                    }
                    idleDemoTimeout = r
                    handler.postDelayed(r, IDLE_DEMO_SHOW_MS)
                    applyMode()
                }
            }
            else -> {
                // COMPACT with charging/transient/idle → nothing
                if (chargingLevel != null || lowBatteryLevel != null) {
                    batteryExpanded = true
                    applyMode()
                } else if (notification == null && transient == null) {
                    if (mediaInfo != null) {
                        userExpanded = true
                        applyMode()
                    }
                }
            }
        }
    }

    private fun dismissNotification() {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        transferDoneTimeout?.let { handler.removeCallbacks(it) }
        transferDoneTimeout = null
        notification = null
        notifCollapsed = false
        transferDone = false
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
        // v1.3.11: 스냅샷(info.isPlaying)이 아니라 컨트롤러의 라이브 재생 상태로 토글합니다.
        val liveState = try {
            info.controller?.playbackState?.state
        } catch (_: Exception) {
            null
        }
        val action = MediaSessionPolicy.actionForPlayPause(liveState, info.isPlaying)
        runTransport(
            fallbackKeyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            verify = { before, after -> MediaSessionPolicy.playPauseTookEffect(before, after) }
        ) { controls ->
            if (action == MediaPlayPauseAction.PAUSE) controls.pause() else controls.play()
        }
    }

    /** 이전(−1)/다음(+1) 곡 버튼 */
    private fun onSkipTapped(direction: Int) {
        if (displayMode == Mode.DEMO_EXPANDED) return
        val key = if (direction > 0) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS
        runTransport(
            fallbackKeyCode = key,
            verify = { before, after -> MediaSessionPolicy.skipTookEffect(before, after) }
        ) { controls ->
            if (direction > 0) controls.skipToNext() else controls.skipToPrevious()
        }
    }

    private fun mediaPlayIconRes(isPlaying: Boolean, isDemo: Boolean = false): Int =
        if (MediaSessionPolicy.iconFor(isDemo || isPlaying) == MediaControlIcon.PAUSE) R.drawable.ic_pause
        else R.drawable.ic_play

    private fun transportSnapshot(c: MediaController?, fallback: MediaInfo?): TransportSnapshot {
        val state = try {
            c?.playbackState
        } catch (_: Exception) {
            null
        }
        val md = try {
            c?.metadata
        } catch (_: Exception) {
            null
        }
        val title = (md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "").trim()
        val artist = (md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "").trim()
        val playing = if (state != null) MediaSessionPolicy.isPlayingState(state.state) else (fallback?.isPlaying == true)
        return TransportSnapshot(
            playing = playing,
            title = title.ifEmpty { fallback?.title ?: "" },
            artist = artist.ifEmpty { fallback?.artist ?: "" },
            position = state?.position ?: 0L
        )
    }

    /** 시스템 미디어 키 폴백 — 현재 시스템이 고른 활성 미디어 세션에 재생/일시정지·이전/다음을 전달합니다. */
    private fun dispatchMediaKey(keyCode: Int) {
        try {
            val am = getSystemService(AudioManager::class.java) ?: return
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to dispatch media key $keyCode", e)
        }
    }

    private fun scheduleMediaRefresh(delayMs: Long) {
        handler.removeCallbacks(mediaRefreshRunnable)
        handler.postDelayed(mediaRefreshRunnable, delayMs)
    }

    /**
     * v1.3.11: transportControls 로 먼저 보내고(예외 시 즉시 시스템 미디어 키로 폴백),
     * 450ms 뒤 실제 상태·곡 변화를 확인해 반영되지 않았으면 시스템 미디어 키로 한 번 더 보냅니다.
     */
    private fun runTransport(
        fallbackKeyCode: Int,
        verify: (TransportSnapshot, TransportSnapshot) -> Boolean,
        block: (MediaController.TransportControls) -> Unit
    ) {
        if (displayMode == Mode.DEMO_EXPANDED) return
        val info = mediaInfo ?: return
        val c = info.controller
        val before = transportSnapshot(c, info)
        var sent = false
        if (c != null) {
            try {
                block(c.transportControls)
                sent = true
            } catch (_: Exception) {
                sent = false
            }
        }
        if (!sent) {
            dispatchMediaKey(fallbackKeyCode)
            scheduleMediaRefresh(250L)
            return
        }
        handler.postDelayed({
            val curInfo = mediaInfo
            val curController = curInfo?.controller ?: c
            val after = transportSnapshot(curController, curInfo)
            if (!verify(before, after)) {
                dispatchMediaKey(fallbackKeyCode)
            }
            scheduleMediaRefresh(320L)
        }, TRANSPORT_VERIFY_MS)
        scheduleMediaRefresh(180L)
    }

    // ------------------------------------------------------------- charging flow

    private fun onBatteryEvent(level: Int, charging: Boolean, action: String?) {
        val wasCharging = lastCharging
        val prevLevel = lastBatteryLevel
        val turnedOn = charging && !wasCharging
        lastCharging = charging
        if (level in 1..100) lastBatteryLevel = level

        // v1.3.8: 충전 세션 flag — 충전 해제 시 완충 알림 flag 리셋
        if (!charging) fullChargeNotified = false

        // v1.3.8: Auto-Peek 충전 감지 모드
        if (prefs.autoPeekEnabled) {
            onBatteryEventAutoPeek(level, charging, wasCharging, prevLevel, action)
            return
        }

        // v1.3.0: 저전력(20% 이하) 경고 바
        if (charging || level > 20) {
            lowBatteryNotified = false
            if (lowBatteryLevel != null) {
                lowBatteryTimeout?.let { handler.removeCallbacks(it) }
                lowBatteryTimeout = null
                lowBatteryLevel = null
            }
        } else if (!charging && level in 1..20 && !lowBatteryNotified && chargingLevel == null) {
            lowBatteryNotified = true
            lowBatteryLevel = level
            lowBatteryTimeout?.let { handler.removeCallbacks(it) }
            val r = Runnable {
                lowBatteryTimeout = null
                lowBatteryLevel = null
                batteryExpanded = false
                applyMode()
            }
            lowBatteryTimeout = r
            handler.postDelayed(r, LOW_BATTERY_SHOW_MS)
            applyMode()
        } else if (!charging && lowBatteryLevel != null && level in 1..20 && level != lowBatteryLevel) {
            // v1.3.1: 저전력 표시 중에도 실제 폰 배터리 값과 1:1 유지
            lowBatteryLevel = level
            applyMode()
        }

        if (action == Intent.ACTION_POWER_DISCONNECTED || (!charging && chargingLevel != null)) {
            if (chargingLevel != null) {
                chargingTimeout?.let { handler.removeCallbacks(it) }
                chargingTimeout = null
                chargingLevel = null
                batteryExpanded = false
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

    /**
     * v1.3.8: Auto-Peek 모드 충전 감지.
     *  - 꽂을 때 · 10% 단위(10..90) · 완충 기준(기본 95%) 첫 도달 → N초 peek
     *  - 비충전 ≤20% → max(8, N+3)초 peek (1회성)
     *  - auto_peek_charge_events OFF 면 충전 알약·저전력 표시를 하지 않음
     */
    private fun onBatteryEventAutoPeek(
        level: Int,
        charging: Boolean,
        wasCharging: Boolean,
        prevLevel: Int,
        action: String?
    ) {
        val eventsOn = prefs.autoPeekChargeEvents
        val ev = if (eventsOn) AutoPeekBook.chargeEvents(
            wasCharging = wasCharging,
            charging = charging,
            prevLevel = prevLevel,
            newLevel = level,
            fullPct = prefs.fullChargePct,
            fullNotified = fullChargeNotified,
            lowBatteryNotified = lowBatteryNotified
        ) else AutoPeekBook.ChargeEvents(false, null, false, false)

        // 저전력 경고 상태 해제 (충전 시작 또는 20% 초과)
        if (charging || level > 20) {
            lowBatteryNotified = false
            if (lowBatteryLevel != null) {
                lowBatteryTimeout?.let { handler.removeCallbacks(it) }
                lowBatteryTimeout = null
                lowBatteryLevel = null
            }
        }

        // 충전 해제
        if (!charging || action == Intent.ACTION_POWER_DISCONNECTED) {
            if (chargingLevel != null) {
                chargingTimeout?.let { handler.removeCallbacks(it) }
                chargingTimeout = null
                chargingLevel = null
                batteryExpanded = false
                stopBolt()
                chargingPercentAnimator?.cancel()
                applyMode()
            }
            if (!charging) {
                if (eventsOn && ev.lowBattery) {
                    lowBatteryNotified = true
                    lowBatteryLevel = level
                    batteryExpanded = false
                    lowBatteryTimeout?.let { handler.removeCallbacks(it) }
                    lowBatteryTimeout = null
                    startPeek(AutoPeekBook.lowBatteryDurationMs(prefs.autoPeekTimeoutSec))
                } else if (lowBatteryLevel != null && level in 1..20 && level != lowBatteryLevel) {
                    lowBatteryLevel = level
                    if (rootView != null) applyMode()
                }
            }
            return
        }

        // 충전 중
        if (ev.full) fullChargeNotified = true
        val stepOrFull = ev.step != null || ev.full
        if (ev.plugged) {
            showCharging(level)
        } else if (stepOrFull) {
            if (chargingLevel == null) {
                showCharging(level)
            } else {
                chargingLevel = level
                lastCountedLevel = Int.MIN_VALUE
                startPeek(peekBaseMs())
            }
        } else if (chargingLevel != null && level != chargingLevel) {
            chargingLevel = level
            lastCountedLevel = Int.MIN_VALUE
            if (rootView != null) applyMode()
        }
    }

    private fun showCharging(level: Int) {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        notification = null
        transientTimeout?.let { handler.removeCallbacks(it) }
        transient = null
        demoActive = false
        cancelDemoPreview()
        if (lowBatteryLevel != null) {
            lowBatteryTimeout?.let { handler.removeCallbacks(it) }
            lowBatteryTimeout = null
            lowBatteryLevel = null
        }
        chargingLevel = level
        lastCountedLevel = Int.MIN_VALUE
        batteryExpanded = false
        chargingTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout = null
        if (prefs.autoPeekEnabled) {
            // v1.3.8: 3.4초 고정 타이머 대신 peek 만료가 제어
            startPeek(peekBaseMs())
            return
        }
        val r = Runnable {
            chargingTimeout = null
            chargingLevel = null
            batteryExpanded = false
            stopBolt()
            chargingPercentAnimator?.cancel()
            applyMode()
        }
        chargingTimeout = r
        handler.postDelayed(r, CHARGING_SHOW_MS)
        applyMode()
    }

    private fun showLowBatteryDemo(level: Int) {
        lowBatteryLevel = level
        batteryExpanded = false
        lowBatteryTimeout?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            lowBatteryTimeout = null
            lowBatteryLevel = null
            applyMode()
        }
        lowBatteryTimeout = r
        handler.postDelayed(r, LOW_BATTERY_SHOW_MS)
        applyMode()
    }

    // ------------------------------------------------------------------- tests

    private fun onTestExpand() {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        notification = null
        notifCollapsed = false
        chargingTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout = null
        transientTimeout?.let { handler.removeCallbacks(it) }
        transient = null
        batteryExpanded = false
        if (chargingLevel != null) {
            chargingLevel = null
            stopBolt()
            chargingPercentAnimator?.cancel()
        }
        if (demoActive) {
            demoActive = false
            cancelDemoPreview()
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

    /**
     * v1.3.6: 설정의 '알림 확장 애니메이션 · 미리보기' 버튼 —
     * 선택한 스타일(prefs.expandAnimStyle)로 샘플 알림 카드가 알약에서 옆으로 펼쳐지는 모습을 즉시 시연합니다.
     */
    private fun previewExpandAnimation() {
        clearDemoOverlays()
        handler.postDelayed({
            if (rootView == null) return@postDelayed
            onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.MESSAGING,
                    tr(R.string.app_name_kakao),
                    tr(R.string.test_kakao_sender),
                    tr(R.string.test_kakao_body),
                    accent = IslandColors.KAKAO
                )
            )
        }, 300L)
    }

    /**
     * v1.3.7: 알림창 두께·크기 슬라이더/프리셋 미리보기 — 샘플 KakaoTalk 알림을 고정 key 로 띄웁니다.
     * 같은 key 가 다시 오면 onNotificationReceived 가 재확장 없이 applyMode() 로 크기만 갱신하고
     * 4.5초 자동 닫힘 타이머만 다시 채웁니다.
     */
    private fun previewNotificationCard() {
        val info = NotifInfo(
            packageName = "com.kakao.talk",
            appName = tr(R.string.app_name_kakao),
            headline = tr(R.string.test_kakao_sender),
            body = tr(R.string.test_kakao_body),
            accentColor = IslandColors.KAKAO,
            icon = loadPackageIcon("com.kakao.talk"),
            pendingIntent = null,
            postedAt = System.currentTimeMillis(),
            isKakao = true,
            isLine = false,
            profile = IslandProfileType.MESSAGING,
            key = PREVIEW_NOTIF_KEY
        )
        onNotificationReceived(info)
    }

    /**
     * v1.3.9: 설정 카드 ⑧ '음악 미리보기' — 슬라이더로 바꾼 알림창 설정을 그대로 적용한
     * 샘플 음악 카드(DEMO_EXPANDED)를 4.5초 동안 띄웁니다. 다시 누르면 유지 시간이 새로 시작됩니다.
     */
    private fun previewMusicCard() {
        clearDemoOverlays()
        demoActive = true
        val r = Runnable {
            demoPreviewTimeout = null
            if (demoActive) {
                demoActive = false
                applyMode()
            }
        }
        demoPreviewTimeout = r
        handler.postDelayed(r, DEMO_PREVIEW_SHOW_MS)
        applyMode()
    }

    private fun cancelDemoPreview() {
        demoPreviewTimeout?.let { handler.removeCallbacks(it) }
        demoPreviewTimeout = null
    }

    private fun clearDemoOverlays() {
        notificationTimeout?.let { handler.removeCallbacks(it) }
        notificationTimeout = null
        transferDoneTimeout?.let { handler.removeCallbacks(it) }
        transferDoneTimeout = null
        notification = null
        notifCollapsed = false
        transferDone = false
        transientTimeout?.let { handler.removeCallbacks(it) }
        transientTimeout = null
        transient = null
        chargingTimeout?.let { handler.removeCallbacks(it) }
        chargingTimeout = null
        chargingLevel = null
        stopBolt()
        chargingPercentAnimator?.cancel()
        lowBatteryTimeout?.let { handler.removeCallbacks(it) }
        lowBatteryTimeout = null
        lowBatteryLevel = null
        batteryExpanded = false
        demoActive = false
        cancelDemoPreview()
        userExpanded = false
    }

    private fun syntheticNotif(
        profile: IslandProfileType,
        appName: String,
        headline: String,
        body: String,
        accent: Int? = null,
        progress: Int = -1
    ): NotifInfo = NotifInfo(
        packageName = packageName,
        appName = appName,
        headline = headline,
        body = body,
        accentColor = accent,
        icon = null,
        pendingIntent = null,
        postedAt = System.currentTimeMillis(),
        profile = profile,
        progress = progress,
        sticky = false,
        key = "demo|${profile.name}|${SystemClock.uptimeMillis()}"
    )

    /** v1.3.0: 테스트 버튼 — 누를 때마다 13종+저전력 프로필을 차례로 미리보기 */
    private fun onTestProfile() {
        clearDemoOverlays()
        demoProfileIndex = (demoProfileIndex + 1) % PROFILE_DEMO_COUNT
        when (demoProfileIndex) {
            0 -> { // MUSIC
                if (mediaInfo?.isPlaying == true) {
                    userExpanded = true
                    applyMode()
                } else {
                    demoActive = true
                    applyMode()
                }
            }
            1 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.NAVIGATION, "Google Maps",
                    tr(R.string.demo_nav_title), tr(R.string.demo_nav_body)
                )
            )
            2 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.MESSAGING, tr(R.string.app_name_kakao),
                    tr(R.string.test_kakao_sender), tr(R.string.test_kakao_body),
                    accent = IslandColors.KAKAO
                )
            )
            3 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.AI_APP, "Pickle", "Pickle",
                    tr(R.string.demo_ai_body), accent = IslandColors.PICKLE
                )
            )
            4 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.TIMER, tr(R.string.app_name_clock),
                    tr(R.string.timer_label), "03:00"
                )
            )
            5 -> showCharging(BatteryReceiver.readBatteryPercent(this))
            6 -> showLowBatteryDemo(BatteryReceiver.readBatteryPercent(this))
            7 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.SYSTEM_EVENT, tr(R.string.app_name_confirm),
                    tr(R.string.demo_system_title), tr(R.string.demo_system_body)
                )
            )
            8 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.CALL, tr(R.string.app_name_phone),
                    tr(R.string.test_line_sender), tr(R.string.call_incoming_body)
                )
            )
            9 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.TRANSFER, tr(R.string.app_name_transfer),
                    tr(R.string.demo_transfer_title), tr(R.string.demo_transfer_body),
                    progress = 63
                )
            )
            10 -> showTransient(IslandProfileType.RINGER_MODE, tr(R.string.ringer_sound), "", 2200L)
            11 -> showTransient(
                IslandProfileType.BLUETOOTH, "Baseus Bowie",
                tr(R.string.bluetooth_connected), 2600L
            )
            12 -> onNotificationReceived(
                syntheticNotif(
                    IslandProfileType.ALARM_CALENDAR, tr(R.string.app_name_calendar),
                    tr(R.string.demo_alarm_title), tr(R.string.demo_alarm_body)
                )
            )
            13 -> showTransient(IslandProfileType.POWER_SAVE, tr(R.string.power_save_on), "", 2200L)
        }
    }

    private fun testNotification(type: Int) {
        val now = System.currentTimeMillis()
        val info = when (type) {
            TEST_TYPE_LINE -> NotifInfo(
                packageName = "jp.naver.line.android",
                appName = tr(R.string.app_name_line),
                headline = tr(R.string.test_line_sender),
                body = tr(R.string.test_line_body),
                accentColor = IslandColors.LINE,
                icon = loadPackageIcon("jp.naver.line.android"),
                pendingIntent = null,
                postedAt = now,
                isKakao = false,
                isLine = true,
                profile = IslandProfileType.MESSAGING
            )
            TEST_TYPE_GENERIC -> NotifInfo(
                packageName = "com.google.android.apps.messaging",
                appName = tr(R.string.app_name_sms),
                headline = tr(R.string.test_sms_sender),
                body = tr(R.string.test_sms_body),
                accentColor = null,
                icon = loadPackageIcon("com.google.android.apps.messaging"),
                pendingIntent = null,
                postedAt = now
            )
            else -> NotifInfo(
                packageName = "com.kakao.talk",
                appName = tr(R.string.app_name_kakao),
                headline = tr(R.string.test_kakao_sender),
                body = tr(R.string.test_kakao_body),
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
        // v1.3.9: 언어 변경 후 서비스가 재시작돼도 채널 이름·설명이 새 언어로 갱신되도록 항상 호출합니다.
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            tr(R.string.channel_service_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = tr(R.string.channel_service_desc)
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
            .setContentTitle(tr(R.string.service_notification_title))
            .setContentText(tr(R.string.service_notification_text))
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
            edgeMorphAnimator?.cancel()
        } catch (_: Exception) {
        }
        edgeMorphAnimator = null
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
