package com.jihoon.dynamicisland

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ComponentName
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
    private lateinit var seekWidth: SeekBar
    private lateinit var seekHeight: SeekBar
    private lateinit var txtValueX: TextView
    private lateinit var txtValueY: TextView
    private lateinit var txtValueWidth: TextView
    private lateinit var txtValueHeight: TextView
    private lateinit var switchHideWhenIdle: Switch
    private lateinit var switchHideInCapture: Switch
    private lateinit var btnTestNotification: TextView
    private lateinit var btnTestCharging: TextView
    private lateinit var btnTestExpand: TextView
    private lateinit var rowManageNotifApps: View
    private lateinit var txtManageNotifAppsStatus: TextView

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
        seekWidth = findViewById(R.id.seekWidth)
        seekHeight = findViewById(R.id.seekHeight)
        txtValueX = findViewById(R.id.txtValueX)
        txtValueY = findViewById(R.id.txtValueY)
        txtValueWidth = findViewById(R.id.txtValueWidth)
        txtValueHeight = findViewById(R.id.txtValueHeight)
        switchHideWhenIdle = findViewById(R.id.switchHideWhenIdle)
        switchHideInCapture = findViewById(R.id.switchHideInCapture)
        btnTestNotification = findViewById(R.id.btnTestNotification)
        btnTestCharging = findViewById(R.id.btnTestCharging)
        btnTestExpand = findViewById(R.id.btnTestExpand)
        rowManageNotifApps = findViewById(R.id.rowManageNotifApps)
        txtManageNotifAppsStatus = findViewById(R.id.txtManageNotifAppsStatus)

        btnToggle.setOnClickListener {
            if (DynamicIslandService.isRunning) stopIsland() else startIsland()
        }

        rowOverlay.setOnClickListener { openOverlaySettings() }
        rowNotifAccess.setOnClickListener { openNotifSettings() }
        rowManageNotifApps.setOnClickListener { showNotificationAppsDialog() }

        setupSliders()

        switchHideWhenIdle.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.hideWhenIdle = isChecked
        }

        // v1.1.1: 캡처·녹화에서 아일랜드 가리기(FLAG_SECURE) 스위치
        switchHideInCapture.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.hideInCapture = isChecked
        }

        btnTestNotification.setOnClickListener { showNotificationTestDialog() }
        btnTestCharging.setOnClickListener {
            sendTest(DynamicIslandService.ACTION_TEST_CHARGING)
        }
        btnTestExpand.setOnClickListener {
            sendTest(DynamicIslandService.ACTION_TEST_EXPAND)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ------------------------------------------------------------- sliders

    private fun setupSliders() {
        bindSlider(
            seekX, txtValueX,
            IslandPrefs.MIN_OFFSET_X, IslandPrefs.MAX_OFFSET_X,
            getter = { prefs.offsetXDp },
            setter = { prefs.offsetXDp = it }
        )
        bindSlider(
            seekY, txtValueY,
            IslandPrefs.MIN_OFFSET_Y, IslandPrefs.MAX_OFFSET_Y,
            getter = { prefs.offsetYDp },
            setter = { prefs.offsetYDp = it }
        )
        bindSlider(
            seekWidth, txtValueWidth,
            IslandPrefs.MIN_PILL_WIDTH, IslandPrefs.MAX_PILL_WIDTH,
            getter = { prefs.pillWidthDp },
            setter = { prefs.pillWidthDp = it }
        )
        bindSlider(
            seekHeight, txtValueHeight,
            IslandPrefs.MIN_PILL_HEIGHT, IslandPrefs.MAX_PILL_HEIGHT,
            getter = { prefs.pillHeightDp },
            setter = { prefs.pillHeightDp = it }
        )
    }

    private fun bindSlider(
        seek: SeekBar,
        label: TextView,
        min: Int,
        max: Int,
        getter: () -> Int,
        setter: (Int) -> Unit
    ) {
        seek.max = max - min
        seek.progress = (getter() - min).coerceIn(0, max - min)
        label.text = getString(R.string.value_dp, getter())
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = min + progress
                label.text = getString(R.string.value_dp, value)
                if (fromUser) setter(value)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
            }
        })
    }

    private fun updateValueLabels() {
        txtValueX.text = getString(R.string.value_dp, prefs.offsetXDp)
        txtValueY.text = getString(R.string.value_dp, prefs.offsetYDp)
        txtValueWidth.text = getString(R.string.value_dp, prefs.pillWidthDp)
        txtValueHeight.text = getString(R.string.value_dp, prefs.pillHeightDp)
    }

    // --------------------------------------------------------------- ui state

    private fun refreshUi() {
        val running = DynamicIslandService.isRunning
        val overlayOk = Settings.canDrawOverlays(this)
        val notifOk = isNotificationAccessGranted()

        txtStatus.text = getString(if (running) R.string.status_running else R.string.status_stopped)
        txtStatus.setTextColor(getColor(if (running) R.color.ok else R.color.text_secondary))
        txtStatus.background = GradientDrawable().apply {
            cornerRadius = dpF(100f)
            setColor(if (running) 0xFF143024.toInt() else 0xFF1B2236.toInt())
        }

        if (running) {
            btnToggle.text = getString(R.string.btn_stop)
            btnToggle.setTextColor(0xFFFF8A8A.toInt())
            btnToggle.background = GradientDrawable().apply {
                cornerRadius = dpF(16f)
                setColor(0xFF2E1B24.toInt())
                setStroke(dp(1), 0xFF7A3B4B.toInt())
            }
        } else {
            btnToggle.text = getString(R.string.btn_start)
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
        updatingUi = false

        updateValueLabels()
        updateManageNotifAppsStatus()
    }

    private fun updatePermissionText(view: TextView, granted: Boolean) {
        view.text = getString(if (granted) R.string.perm_status_granted else R.string.perm_status_needed)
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
            !prefs.notifAppsEnabled -> getString(R.string.notif_apps_status_off)
            excluded == 0 -> getString(R.string.notif_apps_status_all)
            else -> getString(R.string.notif_apps_status_excluded, excluded)
        }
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
        QuickPreset(getString(R.string.chip_pickle), IslandColors.PICKLE) { app ->
            NotifBrands.match(app.packageName, app.label) == NotifBrand.PICKLE
        },
        QuickPreset(getString(R.string.chip_muse), IslandColors.MUSE) { app ->
            NotifBrands.match(app.packageName, app.label) == NotifBrand.MUSE
        },
        QuickPreset(getString(R.string.chip_gemini), IslandColors.GEMINI) { app ->
            NotifBrands.match(app.packageName, app.label) == NotifBrand.GEMINI
        },
        QuickPreset(getString(R.string.chip_kakao), IslandColors.KAKAO) { app ->
            app.packageName in IslandNotificationListener.KAKAO_PACKAGES
        },
        QuickPreset(getString(R.string.chip_line), IslandColors.LINE) { app ->
            app.packageName in IslandNotificationListener.LINE_PACKAGES
        },
        QuickPreset(getString(R.string.chip_mail), IslandColors.EMAIL) { app ->
            val l = app.label.lowercase()
            app.packageName in IslandNotificationListener.EMAIL_PACKAGES ||
                l.contains("mail") || l.contains("메일") || l.contains("メール") || l.contains("outlook")
        },
        QuickPreset(getString(R.string.chip_insta), IslandColors.INSTAGRAM) { app ->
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
            text = getString(R.string.notif_apps_master)
            setTextColor(getColor(R.color.text_primary))
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
        })
        masterTexts.addView(TextView(this).apply {
            text = getString(R.string.notif_apps_master_desc)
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
            text = getString(R.string.notif_apps_chips_hint)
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
            hint = getString(R.string.notif_apps_search_hint)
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
            text = getString(R.string.notif_apps_list_hint)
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
            text = getString(R.string.notif_apps_empty)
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
                        getString(R.string.notif_apps_preset_not_found, preset.label),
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
            getString(R.string.app_name_kakao),
            getString(R.string.app_name_line),
            getString(R.string.test_generic_label)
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
