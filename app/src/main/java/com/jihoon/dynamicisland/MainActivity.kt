package com.jihoon.dynamicisland

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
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
    private lateinit var btnTestNotification: TextView
    private lateinit var btnTestCharging: TextView
    private lateinit var btnTestExpand: TextView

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
        btnTestNotification = findViewById(R.id.btnTestNotification)
        btnTestCharging = findViewById(R.id.btnTestCharging)
        btnTestExpand = findViewById(R.id.btnTestExpand)

        btnToggle.setOnClickListener {
            if (DynamicIslandService.isRunning) stopIsland() else startIsland()
        }

        rowOverlay.setOnClickListener { openOverlaySettings() }
        rowNotifAccess.setOnClickListener { openNotifSettings() }

        setupSliders()

        switchHideWhenIdle.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingUi) prefs.hideWhenIdle = isChecked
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
        updatingUi = false

        updateValueLabels()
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
