package com.jihoon.dynamicisland

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * Dynamic Android 메인 화면.
 * ① 권한 2개 버튼(다른 앱 위에 표시, 알림 접근 허용)
 * ② 위치·크기 슬라이더(X, Y, 너비, 높이) + 대기 중 숨기기
 * ③ 즉시 테스트 버튼(카톡/LINE 알림 테스트, 충전 테스트, 펼치기 테스트)
 */
class MainActivity : Activity() {

    // v1.3.9: 인앱 언어 선택 — 화면을 만들기 전에 저장된 언어로 리소스를 감쌉니다.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    /** v1.3.9: 원격 언어 팩(선택 언어가 있으면) → 내장 strings.xml 리소스 순으로 문자열 조회 */
    private fun tr(resId: Int, vararg args: Any): String = RemoteLanguageManager.tr(this, resId, *args)

    companion object {
        private const val REQ_POST_NOTIFICATIONS = 1001
    }

    private lateinit var prefs: IslandPrefs
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var txtStatus: TextView
    private lateinit var btnToggle: TextView
    private lateinit var rowOverlay: View
    private lateinit var rowNotifAccess: View
    private lateinit var txtOverlayStatus: TextView
    private lateinit var txtNotifAccessStatus: TextView
    private lateinit var seekX: SeekBar
    private lateinit var seekY: SeekBar
    private lateinit var seekScale: SeekBar
    private lateinit var seekThickness: SeekBar
    private lateinit var seekEdgeWidth: SeekBar
    private lateinit var seekEdgeLength: SeekBar
    private lateinit var seekEdgeMargin: SeekBar
    private lateinit var seekCorner: SeekBar
    private lateinit var seekAlpha: SeekBar
    private lateinit var txtValueX: TextView
    private lateinit var txtValueY: TextView
    private lateinit var txtValueScale: TextView
    private lateinit var txtValueThickness: TextView
    private lateinit var txtValueEdgeWidth: TextView
    private lateinit var txtValueEdgeLength: TextView
    private lateinit var txtValueEdgeMargin: TextView
    private lateinit var txtValueCorner: TextView
    private lateinit var txtValueAlpha: TextView
    private lateinit var switchIdleAutoDim: Switch
    private lateinit var switchBorderGlow: Switch
    private lateinit var btnSlot1Save: TextView
    private lateinit var btnSlot1Load: TextView
    private lateinit var btnSlot2Save: TextView
    private lateinit var btnSlot2Load: TextView
    private lateinit var btnResetDefaults: TextView
    private lateinit var switchHideWhenIdle: Switch
    private lateinit var switchHideInCapture: Switch
    private lateinit var switchDragToMove: Switch
    private lateinit var switchSnapEdge: Switch
    private lateinit var switchAutoHideVideo: Switch
    private lateinit var switchAutoHideLandscape: Switch
    private lateinit var switchVideoHideNotifications: Switch
    // v1.3.5: 영상 숨김 정밀 감지 + 숨김 앱 직접 관리
    private lateinit var switchVideoUsageDetect: Switch
    private lateinit var txtVideoUsageStatus: TextView
    private lateinit var txtVideoDiag: TextView
    private lateinit var rowManageVideoApps: View
    private lateinit var txtManageVideoAppsStatus: TextView
    private lateinit var btnTestNotification: TextView
    private lateinit var btnTestCharging: TextView
    private lateinit var btnTestExpand: TextView
    private lateinit var btnTestProfiles: TextView
    private lateinit var rowManageNotifApps: View
    private lateinit var txtManageNotifAppsStatus: TextView
    private lateinit var presetRow: LinearLayout
    private lateinit var orientationRow: LinearLayout
    private lateinit var charGrid: LinearLayout
    private lateinit var charColorRow: LinearLayout
    private lateinit var charSpeedRow: LinearLayout
    private lateinit var switchCharAnim: Switch
    private lateinit var switchShowIdleDot: Switch
    private lateinit var switchCharLowPower: Switch
    private lateinit var seekIdleIconSize: SeekBar
    private lateinit var txtValueIdleIconSize: TextView
    private lateinit var switchIdleFrameless: Switch
    private lateinit var switchIdleIconShadow: Switch
    private lateinit var txtRemotePackStatus: TextView
    private lateinit var btnCharUpdate: TextView
    private lateinit var txtUpdateCurrent: TextView
    private lateinit var txtUpdateStatus: TextView
    private lateinit var txtUpdateNotes: TextView
    private lateinit var btnUpdateCheck: TextView
    private lateinit var btnUpdateInstall: TextView
    private val presetChips = ArrayList<TextView>()
    private val orientationChips = ArrayList<TextView>()
    // v1.3.6: 모양 프리셋 · 확장 애니메이션
    private lateinit var pillShapeRow: LinearLayout
    private lateinit var expandAnimRow: LinearLayout
    private lateinit var seekPillCorner: SeekBar
    private lateinit var txtValuePillCorner: TextView
    private lateinit var seekBorderWidth: SeekBar
    private lateinit var txtValueBorderWidth: TextView
    private lateinit var btnExpandAnimPreview: TextView
    // v1.3.9: 인앱 언어 선택 · 음악 미리보기
    private lateinit var btnLanguage: TextView
    private lateinit var txtLanguagePackStatus: TextView
    private lateinit var btnLanguageUpdate: TextView
    private lateinit var btnMusicPreview: TextView
    private var langPackBusy = false
    private val shapeChips = ArrayList<TextView>()
    private val expandAnimChips = ArrayList<TextView>()
    private val shapeStyles = listOf(
        PillShapeStyle.PILL, PillShapeStyle.SQUIRCLE, PillShapeStyle.RECT,
        PillShapeStyle.SOFT_CARD, PillShapeStyle.BUBBLE
    )
    private val expandStyles = ExpandAnimStyle.entries.toList()
    // v1.3.7: 알림창 두께·크기 자유 조절 + 실시간 미리보기
    private lateinit var notifPresetRow: LinearLayout
    private lateinit var seekNotifHeight: SeekBar
    private lateinit var txtValueNotifHeight: TextView
    private lateinit var seekNotifWidth: SeekBar
    private lateinit var txtValueNotifWidth: TextView
    private val notifPresetChips = ArrayList<TextView>()
    private val notifPresets = NotifSizePreset.entries.toList()
    // v1.3.8: 스마트 감지 센서 (Auto-Peek)
    private lateinit var switchAutoPeek: Switch
    private lateinit var switchAutoPeekAppSwitch: Switch
    private lateinit var switchAutoPeekMusic: Switch
    private lateinit var switchAutoPeekCharge: Switch
    private lateinit var switchAutoPeekTimerAlways: Switch
    private lateinit var switchAutoPeekWakeZone: Switch
    private lateinit var seekAutoPeekTimeout: SeekBar
    private lateinit var txtValueAutoPeekTimeout: TextView
    private lateinit var seekAutoPeekFullCharge: SeekBar
    private lateinit var txtValueAutoPeekFullCharge: TextView
    private lateinit var txtAutoPeekUsage: TextView
    private var previewScheduled = false
    private val previewRunnable = Runnable {
        previewScheduled = false
        sendPreviewIntent()
    }

    // v1.3.2: 원격 캐릭터 팩 · 인앱 업데이트 상태
    private var remotePack: RemoteCharacterManager.RemotePack? = null
    private var pendingUpdate: UpdateInfo? = null
    private var updateBusy = false
    private var updateSilentChecked = false
    private var updateDownloadedFile: java.io.File? = null

    private var updatingUi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = IslandPrefs(this)

        txtStatus = findViewById(R.id.txtStatus)
        btnToggle = findViewById(R.id.btnToggle)
        rowOverlay = findViewById(R.id.rowOverlay)
        rowNotifAccess = findViewById(R.id.rowNotifAccess)
        txtOverlayStatus = findViewById(R.id.txtOverlayStatus)
        txtNotifAccessStatus = findViewById(R.id.txtNotifAccessStatus)
        seekX = findViewById(R.id.seekX)
        seekY = findViewById(R.id.seekY)
        seekScale = findViewById(R.id.seekScale)
        seekThickness = findViewById(R.id.seekThickness)
        seekEdgeWidth = findViewById(R.id.seekEdgeWidth)
        seekEdgeLength = findViewById(R.id.seekEdgeLength)
        seekEdgeMargin = findViewById(R.id.seekEdgeMargin)
        seekCorner = findViewById(R.id.seekCorner)
        seekAlpha = findViewById(R.id.seekAlpha)
        txtValueX = findViewById(R.id.txtValueX)
        txtValueY = findViewById(R.id.txtValueY)
        txtValueScale = findViewById(R.id.txtValueScale)
        txtValueThickness = findViewById(R.id.txtValueThickness)
        txtValueEdgeWidth = findViewById(R.id.txtValueEdgeWidth)
        txtValueEdgeLength = findViewById(R.id.txtValueEdgeLength)
        txtValueEdgeMargin = findViewById(R.id.txtValueEdgeMargin)
        txtValueCorner = findViewById(R.id.txtValueCorner)
        txtValueAlpha = findViewById(R.id.txtValueAlpha)
        switchIdleAutoDim = findViewById(R.id.switchIdleAutoDim)
        switchBorderGlow = findViewById(R.id.switchBorderGlow)
        btnSlot1Save = findViewById(R.id.btnSlot1Save)
        btnSlot1Load = findViewById(R.id.btnSlot1Load)
        btnSlot2Save = findViewById(R.id.btnSlot2Save)
        btnSlot2Load = findViewById(R.id.btnSlot2Load)
        btnResetDefaults = findViewById(R.id.btnResetDefaults)
        switchHideWhenIdle = findViewById(R.id.switchHideWhenIdle)
        switchHideInCapture = findViewById(R.id.switchHideInCapture)
        switchDragToMove = findViewById(R.id.switchDragToMove)
        switchSnapEdge = findViewById(R.id.switchSnapEdge)
        switchAutoHideVideo = findViewById(R.id.switchAutoHideVideo)
        switchAutoHideLandscape = findViewById(R.id.switchAutoHideLandscape)
        switchVideoHideNotifications = findViewById(R.id.switchVideoHideNotifications)
        switchVideoUsageDetect = findViewById(R.id.switchVideoUsageDetect)
        txtVideoUsageStatus = findViewById(R.id.txtVideoUsageStatus)
        txtVideoDiag = findViewById(R.id.txtVideoDiag)
        rowManageVideoApps = findViewById(R.id.rowManageVideoApps)
        txtManageVideoAppsStatus = findViewById(R.id.txtManageVideoAppsStatus)
        // v1.3.6: 모양 · 테두리 · 확장 애니메이션
        pillShapeRow = findViewById(R.id.pillShapeRow)
        expandAnimRow = findViewById(R.id.expandAnimRow)
        seekPillCorner = findViewById(R.id.seekPillCorner)
        txtValuePillCorner = findViewById(R.id.txtValuePillCorner)
        seekBorderWidth = findViewById(R.id.seekBorderWidth)
        txtValueBorderWidth = findViewById(R.id.txtValueBorderWidth)
        btnExpandAnimPreview = findViewById(R.id.btnExpandAnimPreview)
        // v1.3.9: 인앱 언어 선택 · 음악 미리보기
        btnLanguage = findViewById(R.id.btnLanguage)
        txtLanguagePackStatus = findViewById(R.id.txtLanguagePackStatus)
        btnLanguageUpdate = findViewById(R.id.btnLanguageUpdate)
        btnMusicPreview = findViewById(R.id.btnMusicPreview)        // v1.3.7: 알림창 두께·크기
        notifPresetRow = findViewById(R.id.notifPresetRow)
        seekNotifHeight = findViewById(R.id.seekNotifHeight)
        txtValueNotifHeight = findViewById(R.id.txtValueNotifHeight)
        seekNotifWidth = findViewById(R.id.seekNotifWidth)
        txtValueNotifWidth = findViewById(R.id.txtValueNotifWidth)
        // v1.3.8: 스마트 감지 센서 (Auto-Peek)
        switchAutoPeek = findViewById(R.id.switchAutoPeek)
        switchAutoPeekAppSwitch = findViewById(R.id.switchAutoPeekAppSwitch)
        switchAutoPeekMusic = findViewById(R.id.switchAutoPeekMusic)
        switchAutoPeekCharge = findViewById(R.id.switchAutoPeekCharge)
        switchAutoPeekTimerAlways = findViewById(R.id.switchAutoPeekTimerAlways)
        switchAutoPeekWakeZone = findViewById(R.id.switchAutoPeekWakeZone)
        seekAutoPeekTimeout = findViewById(R.id.seekAutoPeekTimeout)
        txtValueAutoPeekTimeout = findViewById(R.id.txtValueAutoPeekTimeout)
        seekAutoPeekFullCharge = findViewById(R.id.seekAutoPeekFullCharge)
        txtValueAutoPeekFullCharge = findViewById(R.id.txtValueAutoPeekFullCharge)
        txtAutoPeekUsage = findViewById(R.id.txtAutoPeekUsage)
        btnTestNotification = findViewById(R.id.btnTestNotification)
        btnTestCharging = findViewById(R.id.btnTestCharging)
        btnTestExpand = findViewById(R.id.btnTestExpand)
        btnTestProfiles = findViewById(R.id.btnTestProfiles)
        rowManageNotifApps = findViewById(R.id.rowManageNotifApps)
        txtManageNotifAppsStatus = findViewById(R.id.txtManageNotifAppsStatus)
        presetRow = findViewById(R.id.presetRow)
        orientationRow = findViewById(R.id.orientationRow)
        charGrid = findViewById(R.id.charGrid)
        charColorRow = findViewById(R.id.charColorRow)
        charSpeedRow = findViewById(R.id.charSpeedRow)
        switchCharAnim = findViewById(R.id.switchCharAnim)
        switchShowIdleDot = findViewById(R.id.switchShowIdleDot)
        switchCharLowPower = findViewById(R.id.switchCharLowPower)
        seekIdleIconSize = findViewById(R.id.seekIdleIconSize)
        txtValueIdleIconSize = findViewById(R.id.txtValueIdleIconSize)
        switchIdleFrameless = findViewById(R.id.switchIdleFrameless)
        switchIdleIconShadow = findViewById(R.id.switchIdleIconShadow)
        txtRemotePackStatus = findViewById(R.id.txtRemotePackStatus)
        btnCharUpdate = findViewById(R.id.btnCharUpdate)
        txtUpdateCurrent = findViewById(R.id.txtUpdateCurrent)
        txtUpdateStatus = findViewById(R.id.txtUpdateStatus)
        txtUpdateNotes = findViewById(R.id.txtUpdateNotes)
        btnUpdateCheck = findViewById(R.id.btnUpdateCheck)
        btnUpdateInstall = findViewById(R.id.btnUpdateInstall)

        btnToggle.setOnClickListener {
            if (DynamicIslandService.isRunning) stopIsland() else startIsland()
        }

        rowOverlay.setOnClickListener { openOverlaySettings() }
        rowNotifAccess.setOnClickListener { openNotifSettings() }
        rowManageNotifApps.setOnClickListener { showNotificationAppsDialog() }
        // v1.3.5
        switchVideoUsageDetect.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) onVideoUsageDetectToggled(isChecked)
        }
        txtVideoUsageStatus.setOnClickListener { openUsageAccessSettings() }
        rowManageVideoApps.setOnClickListener { showVideoAppsDialog() }

        setupSliders()
        buildPresetChips()
        buildOrientationChips()
        // v1.3.6: 모양 프리셋 · 확장 애니메이션 칩 + 미리보기 버튼
        refreshPillShapeChips()
        refreshExpandAnimChips()
        // v1.3.7: 알림창 크기 프리셋 3칩
        refreshNotifPresetChips()
        btnExpandAnimPreview.setOnClickListener {
            sendTest(DynamicIslandService.ACTION_TEST_EXPAND_ANIM)
        }
        // v1.3.9: 언어 선택 다이얼로그 · 원격 언어 목록 업데이트 · 음악 카드 미리보기
        btnLanguage.setOnClickListener { showLanguageDialog() }
        btnLanguageUpdate.setOnClickListener { updateLanguagePack() }
        btnMusicPreview.setOnClickListener { sendTest(DynamicIslandService.ACTION_TEST_MEDIA_PREVIEW) }

        switchHideWhenIdle.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.hideWhenIdle = isChecked
        }

        // v1.3.8: 스마트 감지 센서 (Auto-Peek) 스위치들
        switchAutoPeek.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.autoPeekEnabled = isChecked
        }
        switchAutoPeekAppSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) {
                prefs.autoPeekOnAppSwitch = isChecked
                if (isChecked && !hasUsageAccess()) {
                    Toast.makeText(this, R.string.toast_usage_access_needed, Toast.LENGTH_LONG).show()
                    openUsageAccessSettings()
                }
            }
        }
        switchAutoPeekMusic.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.autoPeekMusicEvents = isChecked
        }
        switchAutoPeekCharge.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.autoPeekChargeEvents = isChecked
        }
        switchAutoPeekTimerAlways.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.autoPeekTimerAlwaysShow = isChecked
        }
        switchAutoPeekWakeZone.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.autoPeekWakeZone = isChecked
        }
        txtAutoPeekUsage.setOnClickListener {
            if (!hasUsageAccess()) openUsageAccessSettings()
        }

        // v1.1.1: 캡처·녹화에서 아일랜드 가리기(FLAG_SECURE) 스위치
        switchHideInCapture.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.hideInCapture = isChecked
        }

        // v1.3.0
        switchDragToMove.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.dragToMove = isChecked
        }
        switchSnapEdge.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.snapToEdge = isChecked
        }
        switchAutoHideVideo.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.autoHideInVideo = isChecked
        }
        switchAutoHideLandscape.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.autoHideInLandscape = isChecked
        }
        switchVideoHideNotifications.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.videoHideNotifications = isChecked
        }

        // v1.3.1: 엣지 패널 자유 조절 + 유휴 반투명·테두리 글로우
        switchIdleAutoDim.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.idleAutoDim = isChecked
        }
        switchBorderGlow.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.borderGlow = isChecked
        }
        btnSlot1Save.text = tr(R.string.btn_slot_save, 1)
        btnSlot1Load.text = tr(R.string.btn_slot_load, 1)
        btnSlot2Save.text = tr(R.string.btn_slot_save, 2)
        btnSlot2Load.text = tr(R.string.btn_slot_load, 2)
        btnSlot1Save.setOnClickListener {
            prefs.saveSlot(1)
            Toast.makeText(this, tr(R.string.toast_slot_saved, 1), Toast.LENGTH_SHORT).show()
            refreshUi()
        }
        btnSlot2Save.setOnClickListener {
            prefs.saveSlot(2)
            Toast.makeText(this, tr(R.string.toast_slot_saved, 2), Toast.LENGTH_SHORT).show()
            refreshUi()
        }
        btnSlot1Load.setOnClickListener { loadSlotWithToast(1) }
        btnSlot2Load.setOnClickListener { loadSlotWithToast(2) }
        btnResetDefaults.setOnClickListener {
            prefs.resetAppearanceDefaults()
            Toast.makeText(this, R.string.toast_reset_done, Toast.LENGTH_SHORT).show()
            refreshUi()
        }

        btnTestNotification.setOnClickListener { showNotificationTestDialog() }
        btnTestCharging.setOnClickListener {
            sendTest(DynamicIslandService.ACTION_TEST_CHARGING)
        }
        btnTestExpand.setOnClickListener {
            sendTest(DynamicIslandService.ACTION_TEST_EXPAND)
        }
        btnTestProfiles.setOnClickListener {
            sendTest(DynamicIslandService.ACTION_TEST_PROFILE)
        }

        // v1.3.2: ⑧ 캐릭터 · 대기 모양 + GitHub 원격 캐릭터 팩
        switchCharAnim.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) {
                prefs.characterAnim = isChecked
                buildCharacterGrid()
            }
        }
        switchShowIdleDot.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.showIdleDot = isChecked
        }
        switchCharLowPower.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.characterLowPower = isChecked
        }
        // v1.3.3: 배경 없이 아이콘만 표시 + 밝은 배경용 그림자
        switchIdleFrameless.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.idleFramelessIcon = isChecked
        }
        switchIdleIconShadow.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.idleIconShadow = isChecked
        }
        btnCharUpdate.setOnClickListener { fetchRemoteCharacters() }

        // v1.3.2: GitHub 인앱 앱 업데이트
        btnUpdateCheck.setOnClickListener { checkForUpdate(silent = false) }
        btnUpdateInstall.setOnClickListener { onUpdateInstallClicked() }
        remotePack = RemoteCharacterManager.loadCached(this)
        buildCharacterUi()
        refreshUpdateUi()
        // v1.3.9: 원격 언어 팩이 선택된 언어를 덮어쓰는 경우 정적 XML 텍스트도 반영
        RemoteLanguageManager.applyToViews(this, findViewById(android.R.id.content))
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
        remotePack = RemoteCharacterManager.loadCached(this)
        buildCharacterUi()
        refreshUpdateUi()
        // v1.3.5: 설정에서 '사용 정보 접근'을 허용하고 돌아왔을 수 있으니 감지를 즉시 갱신
        try {
            DynamicIslandService.instance?.refreshForegroundDetection()
        } catch (_: Exception) {
        }
        // v1.3.6: 설정 ⑥ 카드 진단 1줄을 포그라운드 동안 1초마다 갱신
        handler.removeCallbacks(diagTick)
        handler.post(diagTick)
        if (!updateSilentChecked) {
            updateSilentChecked = true
            checkForUpdate(silent = true)
        }
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(diagTick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(diagTick)
        handler.removeCallbacks(previewRunnable)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /** v1.3.6: 설정 ⑥ 카드 진단 1줄 주기 갱신 (1초) */
    private val diagTick = object : Runnable {
        override fun run() {
            updateVideoDiagUi()
            handler.postDelayed(this, 1000L)
        }
    }

    private fun updateVideoDiagUi() {
        if (!::txtVideoDiag.isInitialized) return
        val svc = DynamicIslandService.instance
        txtVideoDiag.text = if (svc != null) {
            svc.detectionStatusText()
        } else {
            tr(R.string.video_diag_service_off)
        }
    }

    // ------------------------------------------------------------- sliders

    private fun setupSliders() {
        bindSlider(
            seekX, txtValueX,
            0, 100,
            getter = { (prefs.posXRatio * 100f).toInt() },
            setter = {
                prefs.posXRatio = it / 100f
                if (prefs.placement == IslandPrefs.PLACEMENT_CAMERA) prefs.placement = IslandPrefs.PLACEMENT_FREE
            },
            format = { tr(R.string.value_percent, it) }
        )
        bindSlider(
            seekY, txtValueY,
            0, 100,
            getter = { (prefs.posYRatio * 100f).toInt() },
            setter = {
                prefs.posYRatio = it / 100f
                if (prefs.placement == IslandPrefs.PLACEMENT_CAMERA) prefs.placement = IslandPrefs.PLACEMENT_FREE
            },
            format = { tr(R.string.value_percent, it) }
        )
        bindSlider(
            seekScale, txtValueScale,
            IslandPrefs.MIN_PILL_SCALE, IslandPrefs.MAX_PILL_SCALE,
            getter = { prefs.pillScalePct },
            setter = { prefs.pillScalePct = it },
            format = { tr(R.string.value_percent, it) }
        )
        bindSlider(
            seekThickness, txtValueThickness,
            IslandPrefs.MIN_PILL_HEIGHT, IslandPrefs.MAX_PILL_HEIGHT,
            getter = { prefs.pillHeightDp },
            setter = { prefs.pillHeightDp = it },
            format = { tr(R.string.value_dp, it) }
        )
        bindSlider(
            seekEdgeWidth, txtValueEdgeWidth,
            IslandPrefs.MIN_EDGE_WIDTH, IslandPrefs.MAX_EDGE_WIDTH,
            getter = { prefs.edgeWidthDp },
            setter = { prefs.edgeWidthDp = it },
            format = { tr(R.string.value_dp, it) }
        )
        bindSlider(
            seekEdgeLength, txtValueEdgeLength,
            IslandPrefs.MIN_EDGE_LENGTH, IslandPrefs.MAX_EDGE_LENGTH,
            getter = { prefs.edgeLengthDp },
            setter = { prefs.edgeLengthDp = it },
            format = { tr(R.string.value_dp, it) }
        )
        bindSlider(
            seekEdgeMargin, txtValueEdgeMargin,
            IslandPrefs.MIN_EDGE_MARGIN, IslandPrefs.MAX_EDGE_MARGIN,
            getter = { prefs.edgeMarginDp },
            setter = { prefs.edgeMarginDp = it },
            format = { tr(R.string.value_dp, it) }
        )
        bindSlider(
            seekCorner, txtValueCorner,
            IslandPrefs.MIN_CORNER_PCT, IslandPrefs.MAX_CORNER_PCT,
            getter = { prefs.cornerRadiusPct },
            setter = {
                prefs.cornerRadiusPct = it
                // v1.3.6: 카드 ⑧ 모서리 슬라이더·모양 프리셋 칩과 공통 연동
                syncCornerUi(it)
            },
            format = { tr(R.string.value_percent, it) }
        )
        bindSlider(
            seekAlpha, txtValueAlpha,
            IslandPrefs.MIN_ALPHA_PCT, IslandPrefs.MAX_ALPHA_PCT,
            getter = { prefs.pillAlphaPct },
            setter = { prefs.pillAlphaPct = it },
            format = { tr(R.string.value_percent, it) }
        )
        // v1.3.3: 아이콘 단독 크기 (22~56dp, 기본 34dp)
        bindSlider(
            seekIdleIconSize, txtValueIdleIconSize,
            IslandPrefs.MIN_IDLE_ICON_SIZE, IslandPrefs.MAX_IDLE_ICON_SIZE,
            getter = { prefs.idleIconSizeDp },
            setter = { prefs.idleIconSizeDp = it },
            format = { tr(R.string.value_dp, it) }
        )
        // v1.3.6: 카드 ⑧ 모서리 둥글기(%) — 가로 알약·확장 알림창·세로 엣지 공통
        bindSlider(
            seekPillCorner, txtValuePillCorner,
            IslandPrefs.MIN_CORNER_PCT, IslandPrefs.MAX_CORNER_PCT,
            getter = { prefs.cornerRadiusPct },
            setter = {
                prefs.cornerRadiusPct = it
                txtValueCorner.text = tr(R.string.value_percent, it)
                seekCorner.progress = (it - IslandPrefs.MIN_CORNER_PCT)
                    .coerceIn(0, IslandPrefs.MAX_CORNER_PCT - IslandPrefs.MIN_CORNER_PCT)
                refreshPillShapeChips()
                previewNotifSoon()
            },
            format = { tr(R.string.value_percent, it) },
            onStop = { previewNotifNow() }
        )
        // v1.3.6: 테두리 두께 (0.0~6.0dp, 0.1dp 단위)
        bindSlider(
            seekBorderWidth, txtValueBorderWidth,
            0, 60,
            getter = { (prefs.pillBorderWidthDp * 10f + 0.5f).toInt() },
            setter = {
                prefs.pillBorderWidthDp = it / 10f
                refreshNotifPresetChips()
                previewNotifSoon()
            },
            format = { tr(R.string.value_dp_decimal, it / 10f) },
            onStop = { previewNotifNow() }
        )
        // v1.3.7: 알림창 높이 (52~112dp, 1dp 단위 — 64dp 이하면 자동 컴팩트)
        bindSlider(
            seekNotifHeight, txtValueNotifHeight,
            NotifCardBook.MIN_HEIGHT_DP.toInt(), NotifCardBook.MAX_HEIGHT_DP.toInt(),
            getter = { (prefs.notifCardHeightDp + 0.5f).toInt() },
            setter = {
                prefs.notifCardHeightDp = it.toFloat()
                refreshNotifPresetChips()
                previewNotifSoon()
            },
            format = { tr(R.string.value_dp, it) },
            onStop = { previewNotifNow() }
        )
        // v1.3.7: 알림창 폭 (68~96%)
        bindSlider(
            seekNotifWidth, txtValueNotifWidth,
            NotifCardBook.MIN_WIDTH_PCT, NotifCardBook.MAX_WIDTH_PCT,
            getter = { prefs.notifCardWidthPct },
            setter = {
                prefs.notifCardWidthPct = it
                refreshNotifPresetChips()
                previewNotifSoon()
            },
            format = { tr(R.string.value_percent, it) },
            onStop = { previewNotifNow() }
        )
        // v1.3.8: Auto-Peek 노출 시간(3~10초)
        bindSlider(
            seekAutoPeekTimeout, txtValueAutoPeekTimeout,
            AutoPeekBook.MIN_TIMEOUT_SEC, AutoPeekBook.MAX_TIMEOUT_SEC,
            getter = { prefs.autoPeekTimeoutSec },
            setter = { prefs.autoPeekTimeoutSec = it },
            format = { tr(R.string.value_sec, it) }
        )
        // v1.3.8: 완충 기준(80~100%, 기본 95%)
        bindSlider(
            seekAutoPeekFullCharge, txtValueAutoPeekFullCharge,
            AutoPeekBook.MIN_FULL_CHARGE_PCT, AutoPeekBook.MAX_FULL_CHARGE_PCT,
            getter = { prefs.fullChargePct },
            setter = { prefs.fullChargePct = it },
            format = { tr(R.string.value_percent, it) }
        )
    }

    // ------------------------------------------------- v1.3.7 알림창 크기 프리셋 · 실시간 미리보기

    private fun notifPresetLabelRes(p: NotifSizePreset): Int = when (p) {
        NotifSizePreset.SLIM -> R.string.notif_preset_slim
        NotifSizePreset.DEFAULT -> R.string.notif_preset_default
        NotifSizePreset.LARGE -> R.string.notif_preset_large
    }

    private fun refreshNotifPresetChips() {
        if (!::notifPresetRow.isInitialized) return
        if (notifPresetChips.isEmpty()) {
            notifPresets.forEach { preset ->
                val chip = makeChip(tr(notifPresetLabelRes(preset)), false)
                chip.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                chip.setOnClickListener {
                    prefs.notifCardHeightDp = preset.heightDp
                    prefs.notifCardWidthPct = preset.widthPct
                    prefs.pillBorderWidthDp = preset.borderDp
                    refreshUi()
                    previewNotifNow()
                }
                notifPresetRow.addView(chip)
                notifPresetChips.add(chip)
            }
        }
        val active = NotifSizePreset.match(prefs.notifCardHeightDp, prefs.notifCardWidthPct, prefs.pillBorderWidthDp)
        notifPresetChips.forEachIndexed { i, chip ->
            val sel = notifPresets[i] == active
            chip.setTextColor(if (sel) Color.WHITE else getColor(R.color.text_primary))
            chip.background = GradientDrawable().apply {
                cornerRadius = dpF(100f)
                if (sel) {
                    setColor(0xFF3F6EF5.toInt())
                } else {
                    setColor(getColor(R.color.row))
                    setStroke(dp(1), getColor(R.color.row_stroke))
                }
            }
        }
    }

    /** 슬라이더 드래그 중 최대 ~8회/초로 샘플 알림창을 갱신 */
    private fun previewNotifSoon() {
        if (previewScheduled) return
        previewScheduled = true
        handler.postDelayed(previewRunnable, 120L)
    }

    /** 슬라이더에서 손을 뗐을 때(또는 프리셋 클릭 시) 즉시 샘플 알림창을 띄우고 닫힘 타이머를 다시 채움 */
    private fun previewNotifNow() {
        handler.removeCallbacks(previewRunnable)
        previewScheduled = false
        sendPreviewIntent()
    }

    /** v1.3.7: 실시간 미리보기 전용 — sendTest 와 달리 350ms 뒤 refreshUi() 재호출을 예약하지 않음 */
    private fun sendPreviewIntent() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_need_overlay, Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        val i = Intent(this, DynamicIslandService::class.java)
            .setAction(DynamicIslandService.ACTION_TEST_NOTIFICATION_PREVIEW)
        startForegroundService(i)
    }

    /** v1.3.6: 모서리 값 변경 시 카드 ⑦·⑧ 슬라이더와 모양 칩을 함께 동기화 */
    private fun syncCornerUi(pct: Int) {
        val v = pct.coerceIn(IslandPrefs.MIN_CORNER_PCT, IslandPrefs.MAX_CORNER_PCT)
        txtValuePillCorner.text = tr(R.string.value_percent, v)
        val prog = (v - IslandPrefs.MIN_CORNER_PCT).coerceIn(0, IslandPrefs.MAX_CORNER_PCT - IslandPrefs.MIN_CORNER_PCT)
        if (seekPillCorner.progress != prog) seekPillCorner.progress = prog
        refreshPillShapeChips()
    }

    private fun loadSlotWithToast(slot: Int) {
        val ok = prefs.loadSlot(slot)
        Toast.makeText(
            this,
            tr(if (ok) R.string.toast_slot_loaded else R.string.toast_slot_empty, slot),
            Toast.LENGTH_SHORT
        ).show()
        if (ok) refreshUi()
    }

    private fun bindSlider(
        seek: SeekBar,
        label: TextView,
        min: Int,
        max: Int,
        getter: () -> Int,
        setter: (Int) -> Unit,
        format: (Int) -> String,
        onStop: (() -> Unit)? = null
    ) {
        seek.max = max - min
        seek.progress = (getter() - min).coerceIn(0, max - min)
        label.text = format(getter())
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = min + progress
                label.text = format(value)
                if (fromUser) setter(value)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                onStop?.invoke()
            }
        })
    }

    private fun updateValueLabels() {
        txtValueX.text = tr(R.string.value_percent, (prefs.posXRatio * 100f).toInt())
        txtValueY.text = tr(R.string.value_percent, (prefs.posYRatio * 100f).toInt())
        txtValueScale.text = tr(R.string.value_percent, prefs.pillScalePct)
        txtValueThickness.text = tr(R.string.value_dp, prefs.pillHeightDp)
        seekX.progress = (prefs.posXRatio * 100f).toInt().coerceIn(0, 100)
        seekY.progress = (prefs.posYRatio * 100f).toInt().coerceIn(0, 100)
        seekScale.progress = (prefs.pillScalePct - IslandPrefs.MIN_PILL_SCALE)
            .coerceIn(0, IslandPrefs.MAX_PILL_SCALE - IslandPrefs.MIN_PILL_SCALE)
        seekThickness.progress = (prefs.pillHeightDp - IslandPrefs.MIN_PILL_HEIGHT)
            .coerceIn(0, IslandPrefs.MAX_PILL_HEIGHT - IslandPrefs.MIN_PILL_HEIGHT)
        txtValueEdgeWidth.text = tr(R.string.value_dp, prefs.edgeWidthDp)
        txtValueEdgeLength.text = tr(R.string.value_dp, prefs.edgeLengthDp)
        txtValueEdgeMargin.text = tr(R.string.value_dp, prefs.edgeMarginDp)
        txtValueCorner.text = tr(R.string.value_percent, prefs.cornerRadiusPct)
        txtValueAlpha.text = tr(R.string.value_percent, prefs.pillAlphaPct)
        seekEdgeWidth.progress = (prefs.edgeWidthDp - IslandPrefs.MIN_EDGE_WIDTH)
            .coerceIn(0, IslandPrefs.MAX_EDGE_WIDTH - IslandPrefs.MIN_EDGE_WIDTH)
        seekEdgeLength.progress = (prefs.edgeLengthDp - IslandPrefs.MIN_EDGE_LENGTH)
            .coerceIn(0, IslandPrefs.MAX_EDGE_LENGTH - IslandPrefs.MIN_EDGE_LENGTH)
        seekEdgeMargin.progress = (prefs.edgeMarginDp - IslandPrefs.MIN_EDGE_MARGIN)
            .coerceIn(0, IslandPrefs.MAX_EDGE_MARGIN - IslandPrefs.MIN_EDGE_MARGIN)
        seekCorner.progress = (prefs.cornerRadiusPct - IslandPrefs.MIN_CORNER_PCT)
            .coerceIn(0, IslandPrefs.MAX_CORNER_PCT - IslandPrefs.MIN_CORNER_PCT)
        seekAlpha.progress = (prefs.pillAlphaPct - IslandPrefs.MIN_ALPHA_PCT)
            .coerceIn(0, IslandPrefs.MAX_ALPHA_PCT - IslandPrefs.MIN_ALPHA_PCT)
        txtValueIdleIconSize.text = tr(R.string.value_dp, prefs.idleIconSizeDp)
        seekIdleIconSize.progress = (prefs.idleIconSizeDp - IslandPrefs.MIN_IDLE_ICON_SIZE)
            .coerceIn(0, IslandPrefs.MAX_IDLE_ICON_SIZE - IslandPrefs.MIN_IDLE_ICON_SIZE)
        // v1.3.6: 카드 ⑧ 모서리·테두리 두께
        txtValuePillCorner.text = tr(R.string.value_percent, prefs.cornerRadiusPct)
        seekPillCorner.progress = (prefs.cornerRadiusPct - IslandPrefs.MIN_CORNER_PCT)
            .coerceIn(0, IslandPrefs.MAX_CORNER_PCT - IslandPrefs.MIN_CORNER_PCT)
        val borderTenths = (prefs.pillBorderWidthDp * 10f + 0.5f).toInt().coerceIn(0, 60)
        txtValueBorderWidth.text = tr(R.string.value_dp_decimal, borderTenths / 10f)
        seekBorderWidth.progress = borderTenths
        // v1.3.7: 알림창 높이·폭
        val notifHeight = (prefs.notifCardHeightDp + 0.5f).toInt().coerceIn(
            NotifCardBook.MIN_HEIGHT_DP.toInt(), NotifCardBook.MAX_HEIGHT_DP.toInt()
        )
        txtValueNotifHeight.text = tr(R.string.value_dp, notifHeight)
        seekNotifHeight.progress = notifHeight - NotifCardBook.MIN_HEIGHT_DP.toInt()
        txtValueNotifWidth.text = tr(R.string.value_percent, prefs.notifCardWidthPct)
        seekNotifWidth.progress = prefs.notifCardWidthPct - NotifCardBook.MIN_WIDTH_PCT
        // v1.3.8: Auto-Peek
        txtValueAutoPeekTimeout.text = tr(R.string.value_sec, prefs.autoPeekTimeoutSec)
        seekAutoPeekTimeout.progress = prefs.autoPeekTimeoutSec - AutoPeekBook.MIN_TIMEOUT_SEC
        txtValueAutoPeekFullCharge.text = tr(R.string.value_percent, prefs.fullChargePct)
        seekAutoPeekFullCharge.progress = prefs.fullChargePct - AutoPeekBook.MIN_FULL_CHARGE_PCT
    }

    // ------------------------------------------------- v1.3.6 모양 프리셋 · 확장 애니메이션

    private fun shapeLabelRes(s: PillShapeStyle): Int = when (s) {
        PillShapeStyle.PILL -> R.string.shape_pill
        PillShapeStyle.SQUIRCLE -> R.string.shape_squircle
        PillShapeStyle.RECT -> R.string.shape_rect
        PillShapeStyle.SOFT_CARD -> R.string.shape_soft_card
        PillShapeStyle.BUBBLE -> R.string.shape_bubble
        PillShapeStyle.CUSTOM -> R.string.shape_custom
    }

    private fun expandLabelRes(s: ExpandAnimStyle): Int = when (s) {
        ExpandAnimStyle.SPRING -> R.string.expand_anim_spring
        ExpandAnimStyle.GLIDE -> R.string.expand_anim_glide
        ExpandAnimStyle.BOUNCE -> R.string.expand_anim_bounce
        ExpandAnimStyle.UNFOLD -> R.string.expand_anim_unfold
        ExpandAnimStyle.GLOW_ZOOM -> R.string.expand_anim_glow_zoom
    }

    private fun refreshPillShapeChips() {
        val active = prefs.pillShapeStyle
        pillShapeRow.removeAllViews()
        shapeChips.clear()
        shapeStyles.forEach { style ->
            val chip = makeChip(tr(shapeLabelRes(style)), style == active)
            chip.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            chip.setOnClickListener {
                prefs.pillShapeStyle = style
                refreshUi()
            }
            pillShapeRow.addView(chip)
            shapeChips.add(chip)
        }
    }

    private fun refreshExpandAnimChips() {
        val active = prefs.expandAnimStyle
        expandAnimRow.removeAllViews()
        expandAnimChips.clear()
        expandStyles.forEach { style ->
            val chip = makeChip(tr(expandLabelRes(style)), style == active)
            chip.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            chip.setOnClickListener {
                prefs.expandAnimStyle = style
                refreshExpandAnimChips()
            }
            expandAnimRow.addView(chip)
            expandAnimChips.add(chip)
        }
    }

    // ------------------------------------------------------- v1.3.0 placement chips

    private fun makeChip(label: String, selected: Boolean): TextView {
        return TextView(this).apply {
            text = label
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            gravity = Gravity.CENTER
            setTextColor(if (selected) Color.WHITE else getColor(R.color.text_primary))
            background = GradientDrawable().apply {
                cornerRadius = dpF(100f)
                if (selected) {
                    setColor(0xFF3F6EF5.toInt())
                } else {
                    setColor(getColor(R.color.row))
                    setStroke(dp(1), getColor(R.color.row_stroke))
                }
            }
        }
    }

    private fun buildPresetChips() {
        val labels = listOf(
            R.string.preset_camera,
            R.string.preset_center,
            R.string.preset_lower,
            R.string.preset_bottom,
            R.string.preset_edge_left,
            R.string.preset_edge_right
        )
        presetRow.removeAllViews()
        presetChips.clear()
        labels.forEachIndexed { index, res ->
            val chip = makeChip(tr(res), false)
            chip.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            chip.setOnClickListener { applyPreset(index) }
            presetRow.addView(chip)
            presetChips.add(chip)
        }
    }

    private fun applyPreset(index: Int) {
        when (index) {
            0 -> { // 상단 중앙 (카메라)
                prefs.placement = IslandPrefs.PLACEMENT_CAMERA
                prefs.offsetXDp = 0
                prefs.offsetYDp = 8
            }
            1 -> { // 화면 중앙
                prefs.placement = IslandPrefs.PLACEMENT_FREE
                prefs.posXRatio = 0.5f
                prefs.posYRatio = 0.5f
            }
            2 -> { // 중앙 약간 아래 (한 손 추천)
                prefs.placement = IslandPrefs.PLACEMENT_FREE
                prefs.posXRatio = 0.5f
                prefs.posYRatio = 0.62f
            }
            3 -> { // 최하단 중앙
                prefs.placement = IslandPrefs.PLACEMENT_FREE
                prefs.posXRatio = 0.5f
                prefs.posYRatio = 0.90f
            }
            4 -> { // 왼쪽 엣지 (세로 패널)
                prefs.placement = IslandPrefs.PLACEMENT_EDGE_LEFT
                prefs.posXRatio = 0f
                prefs.posYRatio = 0.5f
            }
            5 -> { // 오른쪽 엣지 (세로 패널)
                prefs.placement = IslandPrefs.PLACEMENT_EDGE_RIGHT
                prefs.posXRatio = 1f
                prefs.posYRatio = 0.5f
            }
        }
        refreshUi()
    }

    private fun activePresetIndex(): Int {
        val x = prefs.posXRatio
        val y = prefs.posYRatio
        return when (prefs.placement) {
            IslandPrefs.PLACEMENT_CAMERA -> 0
            IslandPrefs.PLACEMENT_EDGE_LEFT -> if (kotlin.math.abs(y - 0.5f) < 0.03f) 4 else -1
            IslandPrefs.PLACEMENT_EDGE_RIGHT -> if (kotlin.math.abs(y - 0.5f) < 0.03f) 5 else -1
            else -> when {
                kotlin.math.abs(x - 0.5f) < 0.03f && kotlin.math.abs(y - 0.5f) < 0.03f -> 1
                kotlin.math.abs(x - 0.5f) < 0.03f && kotlin.math.abs(y - 0.62f) < 0.03f -> 2
                kotlin.math.abs(x - 0.5f) < 0.03f && kotlin.math.abs(y - 0.90f) < 0.03f -> 3
                else -> -1
            }
        }
    }

    private fun refreshPresetChips() {
        val active = activePresetIndex()
        presetRow.removeAllViews()
        presetChips.clear()
        val labels = listOf(
            R.string.preset_camera, R.string.preset_center, R.string.preset_lower,
            R.string.preset_bottom, R.string.preset_edge_left, R.string.preset_edge_right
        )
        labels.forEachIndexed { index, res ->
            val chip = makeChip(tr(res), index == active)
            chip.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            chip.setOnClickListener { applyPreset(index) }
            presetRow.addView(chip)
            presetChips.add(chip)
        }
    }

    private fun buildOrientationChips() {
        val labels = listOf(R.string.orient_auto, R.string.orient_horizontal, R.string.orient_vertical)
        orientationRow.removeAllViews()
        orientationChips.clear()
        labels.forEachIndexed { index, res ->
            val chip = makeChip(tr(res), false)
            chip.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = dp(8)
            }
            chip.setOnClickListener {
                prefs.panelOrientation = index
                refreshOrientationChips()
            }
            orientationRow.addView(chip)
            orientationChips.add(chip)
        }
    }

    private fun refreshOrientationChips() {
        val selected = prefs.panelOrientation
        val labels = listOf(R.string.orient_auto, R.string.orient_horizontal, R.string.orient_vertical)
        for (i in orientationChips.indices) {
            val chip = orientationChips[i]
            val on = i == selected
            chip.setTextColor(if (on) Color.WHITE else getColor(R.color.text_primary))
            chip.background = GradientDrawable().apply {
                cornerRadius = dpF(100f)
                if (on) {
                    setColor(0xFF3F6EF5.toInt())
                } else {
                    setColor(getColor(R.color.row))
                    setStroke(dp(1), getColor(R.color.row_stroke))
                }
            }
            chip.text = tr(labels[i])
        }
    }

    // --------------------------------------------------------------- ui state

    private fun refreshUi() {
        val running = DynamicIslandService.isRunning
        val overlayOk = Settings.canDrawOverlays(this)
        val notifOk = isNotificationAccessGranted()

        txtStatus.text = tr(if (running) R.string.status_running else R.string.status_stopped)
        txtStatus.setTextColor(getColor(if (running) R.color.ok else R.color.text_secondary))
        txtStatus.background = GradientDrawable().apply {
            cornerRadius = dpF(100f)
            setColor(if (running) 0xFF143024.toInt() else 0xFF1B2236.toInt())
        }

        if (running) {
            btnToggle.text = tr(R.string.btn_stop)
            btnToggle.setTextColor(0xFFFF8A8A.toInt())
            btnToggle.background = GradientDrawable().apply {
                cornerRadius = dpF(16f)
                setColor(0xFF2E1B24.toInt())
                setStroke(dp(1), 0xFF7A3B4B.toInt())
            }
        } else {
            btnToggle.text = tr(R.string.btn_start)
            btnToggle.setTextColor(Color.WHITE)
            btnToggle.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF6B97FF.toInt(), 0xFF3F6EF5.toInt())
            ).apply {
                cornerRadius = dpF(16f)
            }
        }

        updatePermissionText(txtOverlayStatus, overlayOk)
        updatePermissionText(txtNotifAccessStatus, notifOk)

        updatingUi = true
        switchHideWhenIdle.isChecked = prefs.hideWhenIdle
        switchHideInCapture.isChecked = prefs.hideInCapture
        switchDragToMove.isChecked = prefs.dragToMove
        switchSnapEdge.isChecked = prefs.snapToEdge
        switchAutoHideVideo.isChecked = prefs.autoHideInVideo
        switchAutoHideLandscape.isChecked = prefs.autoHideInLandscape
        switchVideoHideNotifications.isChecked = prefs.videoHideNotifications
        switchVideoUsageDetect.isChecked = prefs.videoUsageDetect
        switchIdleAutoDim.isChecked = prefs.idleAutoDim
        switchBorderGlow.isChecked = prefs.borderGlow
        switchCharAnim.isChecked = prefs.characterAnim
        switchShowIdleDot.isChecked = prefs.showIdleDot
        switchCharLowPower.isChecked = prefs.characterLowPower
        switchIdleFrameless.isChecked = prefs.idleFramelessIcon
        switchIdleIconShadow.isChecked = prefs.idleIconShadow
        // v1.3.8: Auto-Peek
        switchAutoPeek.isChecked = prefs.autoPeekEnabled
        switchAutoPeekAppSwitch.isChecked = prefs.autoPeekOnAppSwitch
        switchAutoPeekMusic.isChecked = prefs.autoPeekMusicEvents
        switchAutoPeekCharge.isChecked = prefs.autoPeekChargeEvents
        switchAutoPeekTimerAlways.isChecked = prefs.autoPeekTimerAlwaysShow
        switchAutoPeekWakeZone.isChecked = prefs.autoPeekWakeZone
        updatingUi = false

        updateValueLabels()
        refreshPresetChips()
        refreshOrientationChips()
        updateManageNotifAppsStatus()
        updateVideoUsageUi()
        updateAutoPeekUsageUi()
        updateManageVideoAppsStatus()
        refreshPillShapeChips()
        refreshExpandAnimChips()
        refreshNotifPresetChips()
        refreshLanguageUi()
    }

    // ------------------------------------------------- v1.3.9 인앱 언어 선택 (내장 8개 + GitHub 원격 언어 팩)

    private fun languageLabelRes(tag: String): Int = when (AppLocaleBook.normalize(tag)) {
        AppLocaleBook.TAG_KO -> R.string.lang_ko
        AppLocaleBook.TAG_EN -> R.string.lang_en
        AppLocaleBook.TAG_JA -> R.string.lang_ja
        AppLocaleBook.TAG_FIL -> R.string.lang_fil
        AppLocaleBook.TAG_MY -> R.string.lang_my
        AppLocaleBook.TAG_VI -> R.string.lang_vi
        AppLocaleBook.TAG_RU -> R.string.lang_ru
        AppLocaleBook.TAG_ES -> R.string.lang_es
        else -> R.string.lang_system
    }

    /** 언어 코드 표시 이름 — 내장 언어는 리소스, 원격 전용 언어(zh 등)는 원격 팩의 name */
    private fun languageLabelFor(tag: String): String {
        val t = AppLocaleBook.resolveTag(tag)
        if (t == AppLocaleBook.TAG_SYSTEM || AppLocaleBook.isBuiltin(t)) return tr(languageLabelRes(t))
        return RemoteLanguageManager.remoteName(this, t) ?: t
    }

    private fun refreshLanguageUi() {
        if (!::btnLanguage.isInitialized) return
        btnLanguage.text = tr(R.string.language_button, languageLabelFor(prefs.appLanguage))
        if (::txtLanguagePackStatus.isInitialized) {
            val pack = RemoteLanguageManager.loadCached(this)
            txtLanguagePackStatus.text = if (pack == null) {
                tr(R.string.language_pack_none, AppLocaleBook.localeFolderSuffixes.size + 1)
            } else {
                tr(R.string.language_pack_status, pack.version, pack.languages.size)
            }
        }
    }

    private fun showLanguageDialog() {
        val langs = RemoteLanguageManager.dialogLanguages(this) // (code, remoteName)
        val labels = langs.map { (code, rname) ->
            if (code == AppLocaleBook.TAG_SYSTEM || AppLocaleBook.isBuiltin(code)) tr(languageLabelRes(code))
            else rname.ifEmpty { code }
        }.toTypedArray()
        val current = langs.indexOfFirst { it.first == prefs.appLanguage }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(R.string.language_dialog_title)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                dialog.dismiss()
                applyAppLanguage(langs[which].first)
            }
            .setNegativeButton(R.string.btn_close, null)
            .show()
    }

    /** '언어 목록 업데이트' — GitHub releases/languages.json 을 받아 원격 언어 팩을 갱신합니다. */
    private fun updateLanguagePack() {
        if (langPackBusy) return
        langPackBusy = true
        val prevVersion = RemoteLanguageManager.loadCached(this)?.version
        if (::txtLanguagePackStatus.isInitialized) txtLanguagePackStatus.text = tr(R.string.language_pack_updating)
        RemoteLanguageManager.fetch(this) { pack, err ->
            langPackBusy = false
            if (!::txtLanguagePackStatus.isInitialized) return@fetch
            if (pack != null) {
                val same = prevVersion != null && prevVersion == pack.version
                val msg = if (same) {
                    tr(R.string.language_pack_latest, pack.version, pack.languages.size)
                } else {
                    tr(R.string.language_pack_updated, pack.version, pack.languages.size)
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                refreshLanguageUi()
                RemoteLanguageManager.applyToViews(this, findViewById(android.R.id.content))
            } else {
                txtLanguagePackStatus.text = tr(R.string.language_pack_failed, err ?: "?")
            }
        }
    }

    /** 언어를 바꾸면 서비스가 실행 중일 때만 재시작해 오버레이·알림 채널·미리보기 문구를 새 언어로 갱신하고 화면을 다시 만듭니다. */
    private fun applyAppLanguage(tag: String) {
        val resolved = AppLocaleBook.resolveTag(tag)
        if (resolved == prefs.appLanguage) return
        prefs.appLanguage = resolved
        if (DynamicIslandService.isRunning) {
            try {
                val app = applicationContext
                app.stopService(Intent(app, DynamicIslandService::class.java))
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        val i = Intent(app, DynamicIslandService::class.java)
                            .setAction(DynamicIslandService.ACTION_START)
                        app.startForegroundService(i)
                    } catch (_: Exception) {
                    }
                }, 300L)
            } catch (_: Exception) {
            }
        }
        recreate()
    }

    /** v1.3.8: Auto-Peek 카드의 '사용 정보 접근' 상태 한 줄 */
    private fun updateAutoPeekUsageUi() {
        if (!::txtAutoPeekUsage.isInitialized) return
        val granted = hasUsageAccess()
        txtAutoPeekUsage.text = tr(
            if (granted) R.string.auto_peek_usage_granted else R.string.auto_peek_usage_needed
        )
        txtAutoPeekUsage.setTextColor(
            if (granted) getColor(R.color.accent) else getColor(R.color.text_secondary)
        )
    }

    // ------------------------------------------------- v1.3.2 캐릭터 · 원격 팩 · 앱 업데이트

    private data class CharEntry(val id: String, val label: String, val remote: RemoteCharacter?)

    private fun charLang(): String = resources.configuration.locales[0].language.ifBlank { "en" }

    private fun speedFactor(): Float = when (prefs.characterSpeed) {
        0 -> 0.7f
        2 -> 1.4f
        else -> 1f
    }

    private fun withAlphaInt(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24)

    private fun allCharacterEntries(): List<CharEntry> {
        val lang = charLang()
        val out = ArrayList<CharEntry>()
        for (b in IslandCharacters.builtin) out.add(CharEntry(b.id, tr(b.nameRes), null))
        remotePack?.characters?.forEach { rc -> out.add(CharEntry(rc.id, rc.localizedName(lang), rc)) }
        return out
    }

    private fun buildCharacterUi() {
        buildCharacterGrid()
        buildColorRow()
        buildSpeedRow()
        refreshCharacterUi()
    }

    private fun buildCharacterGrid() {
        charGrid.removeAllViews()
        val entries = allCharacterEntries()
        val accent = IslandCharacterPalette.parseHex(prefs.characterAccentHex)
        val selectedId = prefs.idleCharacter
        val cols = 4
        var idx = 0
        var rowIndex = 0
        while (idx < entries.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = if (rowIndex == 0) 0 else dp(6) }
            }
            for (c in 0 until cols) {
                if (idx < entries.size) {
                    val e = entries[idx]
                    row.addView(makeCharacterTile(e, accent, e.id.equals(selectedId, ignoreCase = true)))
                    idx++
                } else {
                    row.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f).apply {
                            marginStart = dp(3); marginEnd = dp(3)
                        }
                    })
                }
            }
            charGrid.addView(row)
            rowIndex++
        }
    }

    private fun makeCharacterTile(entry: CharEntry, accent: Int, selected: Boolean): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(6), dp(4), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            }
            isClickable = true
            isFocusable = true
            background = GradientDrawable().apply {
                cornerRadius = dpF(14f)
                if (selected) {
                    setColor(withAlphaInt(accent, 0.16f))
                    setStroke(dp(2), accent)
                } else {
                    setColor(getColor(R.color.row))
                    setStroke(dp(1), getColor(R.color.row_stroke))
                }
            }
            setOnClickListener { selectCharacter(entry) }
        }
        val preview = CharacterPreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setCharacter(entry.id, accent, entry.remote, selected, prefs.characterAnim, speedFactor())
        }
        val name = TextView(this).apply {
            text = entry.label
            textSize = 10f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(if (selected) accent else getColor(R.color.text_secondary))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        tile.addView(preview)
        tile.addView(name)
        return tile
    }

    private fun selectCharacter(entry: CharEntry) {
        prefs.idleCharacter = entry.id
        buildCharacterGrid()
        Toast.makeText(this, tr(R.string.toast_char_selected, entry.label), Toast.LENGTH_SHORT).show()
    }

    private fun buildColorRow() {
        charColorRow.removeAllViews()
        val selected = prefs.characterAccentHex
        IslandCharacterPalette.entries.forEach { entry ->
            val color = IslandCharacterPalette.parseHex(entry.hex)
            val isSel = entry.hex.equals(selected, ignoreCase = true)
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                    marginStart = dp(2); marginEnd = dp(2)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (isSel) setStroke(dp(2), Color.WHITE) else setStroke(dp(1), 0x33FFFFFF)
                }
                contentDescription = tr(entry.nameRes)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    prefs.characterAccentHex = entry.hex
                    buildCharacterUi()
                }
            }
            charColorRow.addView(dot)
        }
    }

    private fun buildSpeedRow() {
        charSpeedRow.removeAllViews()
        val labels = listOf(R.string.char_speed_slow, R.string.char_speed_normal, R.string.char_speed_fast)
        val sel = prefs.characterSpeed
        labels.forEachIndexed { i, res ->
            val chip = makeChip(tr(res), i == sel)
            chip.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            chip.setOnClickListener {
                prefs.characterSpeed = i
                buildSpeedRow()
                buildCharacterGrid()
            }
            charSpeedRow.addView(chip)
        }
    }

    private fun refreshCharacterUi() {
        updatingUi = true
        switchCharAnim.isChecked = prefs.characterAnim
        switchShowIdleDot.isChecked = prefs.showIdleDot
        switchCharLowPower.isChecked = prefs.characterLowPower
        switchIdleFrameless.isChecked = prefs.idleFramelessIcon
        switchIdleIconShadow.isChecked = prefs.idleIconShadow
        updatingUi = false
        val rp = remotePack
        txtRemotePackStatus.text = if (rp != null) {
            tr(R.string.char_remote_status, rp.version, rp.updatedAt, rp.characters.size)
        } else {
            tr(R.string.char_remote_none)
        }
    }

    private fun fetchRemoteCharacters() {
        btnCharUpdate.isEnabled = false
        btnCharUpdate.alpha = 0.5f
        txtRemotePackStatus.text = tr(R.string.char_remote_updating)
        RemoteCharacterManager.fetch(this) { pack, err ->
            btnCharUpdate.isEnabled = true
            btnCharUpdate.alpha = 1f
            if (pack != null) {
                remotePack = pack
                buildCharacterUi()
                DynamicIslandService.instance?.reloadRemotePack()
                Toast.makeText(this, tr(R.string.toast_char_updated, pack.characters.size), Toast.LENGTH_SHORT).show()
            } else {
                refreshCharacterUi()
                Toast.makeText(this, tr(R.string.toast_char_update_failed, err ?: "?"), Toast.LENGTH_LONG).show()
            }
        }
    }

    // ------------------------------------------------- v1.3.2 GitHub 인앱 앱 업데이트

    private fun refreshUpdateUi() {
        txtUpdateCurrent.text = tr(
            R.string.update_current_version,
            AppUpdateManager.currentVersionName(this),
            AppUpdateManager.currentVersionCode(this)
        )
    }

    private fun checkForUpdate(silent: Boolean) {
        if (updateBusy) return
        updateBusy = true
        btnUpdateCheck.isEnabled = false
        btnUpdateCheck.alpha = 0.5f
        if (!silent) txtUpdateStatus.text = tr(R.string.update_checking)
        AppUpdateManager.check { info, err ->
            updateBusy = false
            btnUpdateCheck.isEnabled = true
            btnUpdateCheck.alpha = 1f
            if (info == null) {
                if (!silent) txtUpdateStatus.text = tr(R.string.update_check_failed, err ?: "?")
                return@check
            }
            if (AppUpdateManager.isNewer(this, info)) {
                pendingUpdate = info
                txtUpdateStatus.text = tr(R.string.update_available, info.latestVersionName, info.latestVersionCode)
                txtUpdateNotes.text = info.notes(charLang())
                txtUpdateNotes.visibility = View.VISIBLE
                btnUpdateInstall.visibility = View.VISIBLE
                btnUpdateInstall.text = tr(R.string.btn_update_install)
            } else if (!silent) {
                pendingUpdate = null
                txtUpdateStatus.text = tr(R.string.update_latest)
                txtUpdateNotes.visibility = View.GONE
                btnUpdateInstall.visibility = View.GONE
            }
        }
    }

    private fun onUpdateInstallClicked() {
        val info = pendingUpdate ?: return
        val cached = updateDownloadedFile?.takeIf { it.exists() }
            ?: AppUpdateManager.apkFile(this).takeIf { f ->
                f.exists() && f.length() > 100_000L &&
                    (info.sha256.length != 64 || AppUpdateManager.sha256(f).equals(info.sha256, ignoreCase = true))
            }
        if (cached != null) {
            updateDownloadedFile = cached
            if (!AppUpdateManager.install(this, cached)) {
                txtUpdateStatus.text = tr(R.string.update_need_install_permission)
            }
            return
        }
        if (updateBusy) return
        updateBusy = true
        btnUpdateInstall.isEnabled = false
        btnUpdateInstall.alpha = 0.5f
        btnUpdateCheck.isEnabled = false
        txtUpdateStatus.text = tr(R.string.update_downloading, 0)
        AppUpdateManager.download(
            this,
            info,
            onProgress = { pct ->
                txtUpdateStatus.text = tr(R.string.update_downloading, pct)
            },
            onDone = { file, err ->
                updateBusy = false
                btnUpdateInstall.isEnabled = true
                btnUpdateInstall.alpha = 1f
                btnUpdateCheck.isEnabled = true
                if (file == null) {
                    txtUpdateStatus.text = tr(R.string.update_download_failed, err ?: "?")
                    return@download
                }
                updateDownloadedFile = file
                txtUpdateStatus.text = tr(R.string.update_downloaded)
                btnUpdateInstall.text = tr(R.string.btn_update_install_now)
                if (!AppUpdateManager.install(this, file)) {
                    txtUpdateStatus.text = tr(R.string.update_need_install_permission)
                }
            }
        )
    }

    private fun updatePermissionText(view: TextView, granted: Boolean) {
        view.text = tr(if (granted) R.string.perm_status_granted else R.string.perm_status_needed)
        view.setTextColor(getColor(if (granted) R.color.ok else R.color.warn))
    }

    private fun isNotificationAccessGranted(): Boolean {
        return try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.isNotificationListenerAccessGranted(
                ComponentName(this, IslandNotificationListener::class.java)
            )
        } catch (_: Exception) {
            false
        }
    }

    // -------------------------------------------------------------- actions

    private fun startIsland() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_need_overlay, Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIFICATIONS)
            } catch (_: Exception) {
            }
        }
        val i = Intent(this, DynamicIslandService::class.java)
            .setAction(DynamicIslandService.ACTION_START)
        startForegroundService(i)
        handler.postDelayed({ refreshUi() }, 350L)
    }

    private fun stopIsland() {
        val i = Intent(this, DynamicIslandService::class.java)
            .setAction(DynamicIslandService.ACTION_STOP)
        startService(i)
        handler.postDelayed({ refreshUi() }, 350L)
    }

    private fun openOverlaySettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (_: Exception) {
            }
        }
    }

    private fun openNotifSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------ notification apps

    private data class InstalledApp(
        val label: String,
        val packageName: String,
        val icon: Drawable
    )

    private class QuickPreset(
        val label: String,
        val accent: Int,
        val match: (InstalledApp) -> Boolean
    )

    private fun updateManageNotifAppsStatus() {
        val excluded = prefs.excludedNotificationPackages.size
        txtManageNotifAppsStatus.text = when {
            !prefs.notifAppsEnabled -> tr(R.string.notif_apps_status_off)
            excluded == 0 -> tr(R.string.notif_apps_status_all)
            else -> tr(R.string.notif_apps_status_excluded, excluded)
        }
    }

    // ------------------------------------------------- v1.3.5 영상 숨김 정밀 감지 · 숨김 앱 직접 관리

    /** '사용 정보 접근'(PACKAGE_USAGE_STATS) 특수 권한이 허용되어 있는지 (서비스·모니터와 같은 판정 공유) */
    private fun hasUsageAccess(): Boolean = ForegroundAppMonitor.hasUsageAccess(this)

    private fun openUsageAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    private fun onVideoUsageDetectToggled(checked: Boolean) {
        prefs.videoUsageDetect = checked
        if (checked && !hasUsageAccess()) {
            Toast.makeText(this, R.string.toast_usage_access_needed, Toast.LENGTH_LONG).show()
            openUsageAccessSettings()
        }
        updateVideoUsageUi()
        try {
            DynamicIslandService.instance?.refreshForegroundDetection()
        } catch (_: Exception) {
        }
    }

    private fun updateVideoUsageUi() {
        val granted = hasUsageAccess()
        txtVideoUsageStatus.text = when {
            !prefs.videoUsageDetect -> tr(R.string.video_usage_status_off)
            granted -> tr(R.string.video_usage_status_granted)
            else -> tr(R.string.video_usage_status_needed)
        }
        txtVideoUsageStatus.setTextColor(
            if (prefs.videoUsageDetect && granted) getColor(R.color.accent) else getColor(R.color.text_secondary)
        )
        updateVideoDiagUi()
    }

    private fun updateManageVideoAppsStatus() {
        txtManageVideoAppsStatus.text = tr(
            R.string.video_apps_manage_status,
            prefs.videoHideForcePackages.size,
            prefs.videoHideExcludePackages.size
        )
    }

    /**
     * v1.3.5: 숨김 앱 직접 관리 다이얼로그.
     * - 상단 모드 칩 [항상 숨김] / [숨김 제외(항상 표시)]
     * - 검색 + 설치된 앱 목록 체크박스 → 선택한 목록에 즉시 저장(SharedPreferences)
     * - 기존 showNotificationAppsDialog 패턴(loadLaunchableApps, ListView+BaseAdapter) 재사용
     */
    private fun showVideoAppsDialog() {
        val apps = loadLaunchableApps()
        val forceHide: MutableSet<String> = prefs.videoHideForcePackages.toMutableSet()
        val forceShow: MutableSet<String> = prefs.videoHideExcludePackages.toMutableSet()
        var modeForceHide = true

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), 0)
        }
        root.addView(TextView(this).apply {
            text = tr(R.string.video_apps_dialog_hint)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 12f
        })

        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        val chipHide = TextView(this).apply {
            text = tr(R.string.video_apps_mode_hide)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
        }
        val chipShow = TextView(this).apply {
            text = tr(R.string.video_apps_mode_show)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            gravity = Gravity.CENTER
        }
        chipRow.addView(chipHide)
        chipRow.addView(chipShow)
        root.addView(chipRow)

        val searchEdit = EditText(this).apply {
            hint = tr(R.string.notif_apps_search_hint)
            setSingleLine(true)
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_secondary))
            textSize = 14f
            background = GradientDrawable().apply {
                cornerRadius = dpF(12f)
                setColor(getColor(R.color.row))
                setStroke(dp(1), getColor(R.color.row_stroke))
            }
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        root.addView(searchEdit, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        root.addView(TextView(this).apply {
            text = tr(R.string.video_apps_list_hint)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 11f
            setPadding(0, dp(10), 0, dp(6))
        })

        var visibleApps: List<InstalledApp> = apps
        val listView = ListView(this).apply {
            divider = null
            dividerHeight = 0
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                minOf(dp(320), (resources.displayMetrics.heightPixels * 0.38f).toInt())
            )
        }
        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = visibleApps.size
            override fun getItem(position: Int): Any = visibleApps[position]
            override fun getItemId(position: Int): Long = visibleApps[position].packageName.hashCode().toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val app = visibleApps[position]
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(8), dp(2), dp(8))
                }
                val iconView = ImageView(this@MainActivity).apply {
                    setImageDrawable(app.icon)
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                }
                val texts = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setPadding(dp(12), 0, dp(8), 0)
                }
                texts.addView(TextView(this@MainActivity).apply {
                    text = app.label
                    setTextColor(getColor(R.color.text_primary))
                    textSize = 15f
                })
                texts.addView(TextView(this@MainActivity).apply {
                    text = app.packageName
                    setTextColor(getColor(R.color.text_secondary))
                    textSize = 11f
                })
                val check = CheckBox(this@MainActivity).apply {
                    isChecked = if (modeForceHide) app.packageName in forceHide else app.packageName in forceShow
                    setOnCheckedChangeListener { _, checked ->
                        val pkg = app.packageName
                        if (modeForceHide) {
                            if (checked) {
                                forceHide.add(pkg)
                                forceShow.remove(pkg)
                                prefs.setVideoHideExcludePackage(pkg, false)
                                prefs.setVideoHideForcePackage(pkg, true)
                            } else {
                                forceHide.remove(pkg)
                                prefs.setVideoHideForcePackage(pkg, false)
                            }
                        } else {
                            if (checked) {
                                forceShow.add(pkg)
                                forceHide.remove(pkg)
                                prefs.setVideoHideForcePackage(pkg, false)
                                prefs.setVideoHideExcludePackage(pkg, true)
                            } else {
                                forceShow.remove(pkg)
                                prefs.setVideoHideExcludePackage(pkg, false)
                            }
                        }
                        updateManageVideoAppsStatus()
                    }
                }
                row.addView(iconView)
                row.addView(texts)
                row.addView(check)
                row.setOnClickListener { check.toggle() }
                return row
            }
        }
        listView.adapter = adapter
        root.addView(listView)

        val emptyView = TextView(this).apply {
            text = tr(R.string.video_apps_empty)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 13f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(72)
            )
            visibility = View.GONE
        }
        root.addView(emptyView)

        fun refreshChips() {
            val activeChip = if (modeForceHide) chipHide else chipShow
            val otherChip = if (modeForceHide) chipShow else chipHide
            activeChip.setTextColor(Color.WHITE)
            activeChip.background = GradientDrawable().apply {
                cornerRadius = dpF(100f)
                setColor(getColor(R.color.accent))
            }
            otherChip.setTextColor(getColor(R.color.text_secondary))
            otherChip.background = GradientDrawable().apply {
                cornerRadius = dpF(100f)
                setColor(getColor(R.color.row))
                setStroke(dp(1), getColor(R.color.row_stroke))
            }
        }

        fun applyFilter() {
            val q = searchEdit.text?.toString()?.trim()?.lowercase().orEmpty()
            visibleApps = if (q.isEmpty()) apps else apps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
            adapter.notifyDataSetChanged()
            emptyView.visibility = if (visibleApps.isEmpty()) View.VISIBLE else View.GONE
            listView.visibility = if (visibleApps.isEmpty()) View.GONE else View.VISIBLE
        }

        chipHide.setOnClickListener {
            if (!modeForceHide) {
                modeForceHide = true
                refreshChips()
                adapter.notifyDataSetChanged()
            }
        }
        chipShow.setOnClickListener {
            if (modeForceHide) {
                modeForceHide = false
                refreshChips()
                adapter.notifyDataSetChanged()
            }
        }
        searchEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilter()
            }
        })

        refreshChips()
        applyFilter()
        updateManageVideoAppsStatus()

        AlertDialog.Builder(this)
            .setTitle(R.string.video_apps_dialog_title)
            .setView(root)
            .setPositiveButton(R.string.btn_close, null)
            .setOnDismissListener {
                updateManageVideoAppsStatus()
                try {
                    DynamicIslandService.instance?.refreshForegroundDetection()
                } catch (_: Exception) {
                }
            }
            .show()
    }

    /** 런처에 보이는(설치된) 앱 목록을 읽어옵니다. (Android 11+ <queries> 덕분에 별도 권한 불필요) */
    private fun loadLaunchableApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            packageManager.queryIntentActivities(intent, 0)
        } catch (_: Exception) {
            emptyList()
        }
        val defaultIcon = packageManager.defaultActivityIcon
        return resolved.mapNotNull { ri ->
            val ai = ri.activityInfo?.applicationInfo ?: return@mapNotNull null
            if (ai.packageName == packageName) return@mapNotNull null
            val icon = try {
                packageManager.getApplicationIcon(ai)
            } catch (_: Exception) {
                defaultIcon
            }
            val label = try {
                packageManager.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                ai.packageName
            }
            InstalledApp(label, ai.packageName, icon)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    private fun buildQuickPresets(): List<QuickPreset> = listOf(
        QuickPreset(tr(R.string.chip_pickle), IslandColors.PICKLE) { app ->
            NotifBrands.match(app.packageName, app.label) == NotifBrand.PICKLE
        },
        QuickPreset(tr(R.string.chip_muse), IslandColors.MUSE) { app ->
            NotifBrands.match(app.packageName, app.label) == NotifBrand.MUSE
        },
        QuickPreset(tr(R.string.chip_gemini), IslandColors.GEMINI) { app ->
            NotifBrands.match(app.packageName, app.label) == NotifBrand.GEMINI
        },
        QuickPreset(tr(R.string.chip_kakao), IslandColors.KAKAO) { app ->
            app.packageName in IslandNotificationListener.KAKAO_PACKAGES
        },
        QuickPreset(tr(R.string.chip_line), IslandColors.LINE) { app ->
            app.packageName in IslandNotificationListener.LINE_PACKAGES
        },
        QuickPreset(tr(R.string.chip_mail), IslandColors.EMAIL) { app ->
            val l = app.label.lowercase()
            app.packageName in IslandNotificationListener.EMAIL_PACKAGES ||
                l.contains("mail") || l.contains("메일") || l.contains("メール") || l.contains("outlook")
        },
        QuickPreset(tr(R.string.chip_insta), IslandColors.INSTAGRAM) { app ->
            val l = app.label.lowercase()
            app.packageName in IslandNotificationListener.INSTAGRAM_PACKAGES || l.contains("instagram")
        }
    )

    /**
     * 알림 받을 앱 관리 화면 (v1.1.0)
     * - 맨 위: '모든 일반 앱 알림 받기' 스위치 (기본 ON)
     * - 빠른 선택 칩: Pickle · Muse · Gemini · 카톡 · LINE · 메일 · 인스타
     * - 검색창 + 설치된 앱 목록 체크박스 (체크 = 알림 받음)
     * - 끈 앱은 SharedPreferences(excluded_notif_pkgs)에 저장되어 기본은 모두 ON 그대로 동작합니다.
     */
    private fun showNotificationAppsDialog() {
        val apps = loadLaunchableApps()
        val presets = buildQuickPresets()
        val excluded: MutableSet<String> = prefs.excludedNotificationPackages.toMutableSet()

        val rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), 0)
        }

        // 1) 모두 받기 스위치
        val masterTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        masterTexts.addView(TextView(this).apply {
            text = tr(R.string.notif_apps_master)
            setTextColor(getColor(R.color.text_primary))
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
        })
        masterTexts.addView(TextView(this).apply {
            text = tr(R.string.notif_apps_master_desc)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 12f
            setPadding(0, dp(2), 0, 0)
        })
        val masterSwitch = Switch(this).apply { isChecked = prefs.notifAppsEnabled }
        val masterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(masterTexts)
            addView(masterSwitch)
        }
        rootView.addView(masterRow)

        // 2) 빠른 선택 칩
        rootView.addView(TextView(this).apply {
            text = tr(R.string.notif_apps_chips_hint)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 12f
            setPadding(0, dp(12), 0, dp(6))
        })
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
        }
        rootView.addView(chipScroll)

        val chipBindings = ArrayList<Pair<QuickPreset, TextView>>()
        for (preset in presets) {
            val chip = TextView(this).apply {
                text = preset.label
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
            }
            chipRow.addView(chip)
            chipBindings.add(preset to chip)
        }

        fun refreshChips() {
            for ((preset, chip) in chipBindings) {
                val matching = apps.filter(preset.match)
                val allowed = matching.isNotEmpty() && matching.any { it.packageName !in excluded }
                if (allowed) {
                    chip.setTextColor(if (isLightColor(preset.accent)) 0xFF191919.toInt() else Color.WHITE)
                    chip.background = GradientDrawable().apply {
                        cornerRadius = dpF(100f)
                        setColor(preset.accent)
                    }
                } else {
                    chip.setTextColor(getColor(R.color.text_secondary))
                    chip.background = GradientDrawable().apply {
                        cornerRadius = dpF(100f)
                        setColor(getColor(R.color.row))
                        setStroke(dp(1), getColor(R.color.row_stroke))
                    }
                }
            }
        }

        // 3) 앱 검색
        val searchEdit = EditText(this).apply {
            hint = tr(R.string.notif_apps_search_hint)
            setSingleLine(true)
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_secondary))
            textSize = 14f
            background = GradientDrawable().apply {
                cornerRadius = dpF(12f)
                setColor(getColor(R.color.row))
                setStroke(dp(1), getColor(R.color.row_stroke))
            }
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        rootView.addView(searchEdit, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        rootView.addView(TextView(this).apply {
            text = tr(R.string.notif_apps_list_hint)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 11f
            setPadding(0, dp(10), 0, dp(6))
        })

        // 4) 설치된 앱 목록 (검색으로 걸러진 목록을 보여 줍니다)
        var visibleApps: List<InstalledApp> = apps
        val listView = ListView(this).apply {
            divider = null
            dividerHeight = 0
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                minOf(dp(340), (resources.displayMetrics.heightPixels * 0.40f).toInt())
            )
        }
        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = visibleApps.size
            override fun getItem(position: Int): Any = visibleApps[position]
            override fun getItemId(position: Int): Long = visibleApps[position].packageName.hashCode().toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val app = visibleApps[position]
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(8), dp(2), dp(8))
                }
                val iconView = ImageView(this@MainActivity).apply {
                    setImageDrawable(app.icon)
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                }
                val texts = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setPadding(dp(12), 0, dp(8), 0)
                }
                texts.addView(TextView(this@MainActivity).apply {
                    text = app.label
                    setTextColor(getColor(R.color.text_primary))
                    textSize = 15f
                })
                texts.addView(TextView(this@MainActivity).apply {
                    text = app.packageName
                    setTextColor(getColor(R.color.text_secondary))
                    textSize = 11f
                })
                val check = CheckBox(this@MainActivity).apply {
                    isChecked = app.packageName !in excluded
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) excluded.remove(app.packageName) else excluded.add(app.packageName)
                        prefs.setNotificationExcluded(app.packageName, !checked)
                        refreshChips()
                        updateManageNotifAppsStatus()
                    }
                }
                row.addView(iconView)
                row.addView(texts)
                row.addView(check)
                row.setOnClickListener { check.toggle() }
                return row
            }
        }
        listView.adapter = adapter
        rootView.addView(listView)

        val emptyView = TextView(this).apply {
            text = tr(R.string.notif_apps_empty)
            setTextColor(getColor(R.color.text_secondary))
            textSize = 13f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(72)
            )
            visibility = View.GONE
        }
        rootView.addView(emptyView)

        fun applyFilter() {
            val q = searchEdit.text?.toString()?.trim()?.lowercase().orEmpty()
            visibleApps = if (q.isEmpty()) apps else apps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
            adapter.notifyDataSetChanged()
            emptyView.visibility = if (visibleApps.isEmpty()) View.VISIBLE else View.GONE
            listView.visibility = if (visibleApps.isEmpty()) View.GONE else View.VISIBLE
        }

        fun applyMasterDim() {
            val a = if (masterSwitch.isChecked) 1f else 0.45f
            listView.alpha = a
            chipScroll.alpha = a
            searchEdit.alpha = a
        }

        // 5) 이벤트 연결
        masterSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.notifAppsEnabled = checked
            applyMasterDim()
            updateManageNotifAppsStatus()
        }
        for ((preset, chip) in chipBindings) {
            chip.setOnClickListener {
                val matching = apps.filter(preset.match)
                if (matching.isEmpty()) {
                    Toast.makeText(
                        this@MainActivity,
                        tr(R.string.notif_apps_preset_not_found, preset.label),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                val pkgs = matching.map { it.packageName }
                val allExcluded = pkgs.all { it in excluded }
                if (allExcluded) {
                    excluded.removeAll(pkgs.toSet())
                    prefs.setNotificationExcludedPackages(pkgs, false)
                } else {
                    excluded.addAll(pkgs)
                    prefs.setNotificationExcludedPackages(pkgs, true)
                }
                adapter.notifyDataSetChanged()
                refreshChips()
                updateManageNotifAppsStatus()
            }
        }
        searchEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilter()
            }
        })

        refreshChips()
        applyMasterDim()
        applyFilter()

        AlertDialog.Builder(this)
            .setTitle(R.string.notif_apps_dialog_title)
            .setView(rootView)
            .setPositiveButton(R.string.btn_close, null)
            .setOnDismissListener { updateManageNotifAppsStatus() }
            .show()
    }

    private fun isLightColor(color: Int): Boolean {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        return (0.299 * r + 0.587 * g + 0.114 * b) > 170
    }

    private fun showNotificationTestDialog() {
        val items = arrayOf(
            tr(R.string.app_name_kakao),
            tr(R.string.app_name_line),
            tr(R.string.test_generic_label)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.test_choose_app)
            .setItems(items) { _, which ->
                val type = when (which) {
                    0 -> DynamicIslandService.TEST_TYPE_KAKAO
                    1 -> DynamicIslandService.TEST_TYPE_LINE
                    else -> DynamicIslandService.TEST_TYPE_GENERIC
                }
                sendTest(DynamicIslandService.ACTION_TEST_NOTIFICATION, type)
            }
            .show()
    }

    private fun sendTest(action: String, type: Int? = null) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_need_overlay, Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        val i = Intent(this, DynamicIslandService::class.java).setAction(action)
        if (type != null) i.putExtra(DynamicIslandService.EXTRA_TEST_TYPE, type)
        startForegroundService(i)
        handler.postDelayed({ refreshUi() }, 350L)
    }
}
