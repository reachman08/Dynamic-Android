package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v1.3.1: 배터리 상태 알약을 터치해 확장했을 때 보여 주는 큰 배터리 카드.
 *
 * 순수 블랙 카드 안에 가로형 흰색 아웃라인 배터리(오른쪽 단자 캡)와
 * 왼쪽→오른쪽으로 채워지는 세로 칸 10개(실제 휴대폰 배터리 잔량과 1:1 비례),
 * 큰 퍼센트 숫자와 충전 상태(충전 중/사용 중/완충)를 그립니다.
 * 20% 이하 저전력은 빨간색, 충전 중에는 다음 칸이 부드럽게 점멸합니다.
 */
class BatteryCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var level: Int = 0
    private var charging: Boolean = false
    private var statusText: String = ""
    private var pulseRunning = false
    private var startTime: Long = 0L

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cellStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val bodyRect = RectF()
    private val capRect = RectF()
    private val cellRect = RectF()
    private val strokeRect = RectF()
    private var sheenShader: LinearGradient? = null
    private var sheenShaderKey: Int = 0

    private val frame = object : Runnable {
        override fun run() {
            if (pulseRunning && isAttachedToWindow && isShown) {
                invalidate()
                postOnAnimation(this)
            }
        }
    }

    fun setBattery(level: Int, charging: Boolean, status: String) {
        val lv = level.coerceIn(0, 100)
        val changed = this.level != lv || this.charging != charging || this.statusText != status
        val wasCharging = this.charging
        this.level = lv
        this.charging = charging
        this.statusText = status
        if (changed) {
            if (charging && !wasCharging) startTime = SystemClock.uptimeMillis()
            syncPulse()
            invalidate()
        }
    }

    private fun syncPulse() {
        removeCallbacks(frame)
        val want = charging && isAttachedToWindow && isShown
        pulseRunning = want
        if (want) postOnAnimation(frame)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) {
            syncPulse()
        } else {
            removeCallbacks(frame)
            pulseRunning = false
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(frame)
        pulseRunning = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 8f || h <= 8f) return

        val low = level <= 20
        val main = if (low) 0xFFEF4444.toInt() else 0xFF22C55E.toInt()
        val dp = resources.displayMetrics.density

        // --- 배터리 그래픽 영역 (카드 위쪽 60%) ---
        val padH = w * 0.075f
        val stroke = (h * 0.024f).coerceIn(2.2f * dp, 3.4f * dp)
        val batH = min(h * 0.36f, 62f * dp)
        val capW = batH * 0.15f
        val capGap = batH * 0.045f
        val batW = w - padH * 2f - capW - capGap
        val batTop = h * 0.14f
        val batLeft = padH
        val batRight = batLeft + batW
        val batBottom = batTop + batH

        // 1) 오른쪽 단자 캡 (흰색 채움)
        fillPaint.color = 0xF5FFFFFF.toInt()
        val capH = batH * 0.42f
        capRect.set(
            batRight + capGap,
            batTop + (batH - capH) / 2f,
            batRight + capGap + capW,
            batTop + (batH + capH) / 2f
        )
        val capR = capW * 0.42f
        canvas.drawRoundRect(capRect, capR, capR, fillPaint)

        // 2) 가로 배터리 몸통 (흰색 아웃라인)
        bodyRect.set(batLeft + stroke / 2f, batTop + stroke / 2f, batRight - stroke / 2f, batBottom - stroke / 2f)
        val bodyR = batH * 0.24f
        outlinePaint.strokeWidth = stroke
        outlinePaint.color = 0xF5FFFFFF.toInt()
        canvas.drawRoundRect(bodyRect, bodyR, bodyR, outlinePaint)

        // 3) 세로 칸 10개 — 왼쪽 → 오른쪽, 실제 잔량과 1:1 비례(부분 칸 포함)
        // v1.3.11: 칸 밖으로 번지던 글로우를 제거하고 간격을 어뜹게 잡아 채워진 칸과 빈 칸이 선명하게 구분됩니다.
        val pad = stroke * 1.9f + batH * 0.075f
        val innerLeft = batLeft + pad
        val innerRight = batRight - pad
        val innerTop = batTop + pad
        val innerBottom = batBottom - pad
        val innerW = innerRight - innerLeft
        val innerH = innerBottom - innerTop
        if (innerW > 4f && innerH > 4f) {
            val cells = CELL_COUNT
            // 칸 사이 어뜸운 간격 — 휴대폰이 작아도 최소 2dp 를 보장합니다.
            val gap = max(innerW * 0.026f, 2f * dp)
            val cellW = (innerW - gap * (cells - 1)) / cells
            val cellR = min(cellW * 0.28f, innerH * 0.30f)
            val t = (SystemClock.uptimeMillis() - startTime) / 1000f
            val nextIdx = floor(level / 10f).toInt().coerceIn(0, cells - 1)
            val outlineW = (1.1f * dp).coerceAtMost(cellW * 0.12f).coerceAtLeast(1f)
            cellStrokePaint.strokeWidth = outlineW

            for (i in 0 until cells) {
                val left = innerLeft + i * (cellW + gap)
                cellRect.set(left, innerTop, left + cellW, innerBottom)
                val frac = ((level - i * 10).coerceIn(0, 10)) / 10f
                if (frac >= 0.999f) {
                    drawFilledCell(canvas, main, 1f, cellR)
                } else if (frac > 0.01f) {
                    // 부분 칸: 실제 잔량 비율만큼만 잘라서 그림 (클리핑 범위도 칸 안쪽으로 제한)
                    val saved = canvas.save()
                    canvas.clipRect(cellRect.left, cellRect.top, cellRect.left + cellW * frac, cellRect.bottom)
                    drawFilledCell(canvas, main, 1f, cellR)
                    canvas.restoreToCount(saved)
                } else if (charging && i == nextIdx && level < 100) {
                    // 충전 중: 다음 칸만 천천히 차오하듯 점멸(칸 밖으로 나가지 않음)
                    val pulse = 0.5f + 0.5f * sin(t * TWO_PI / 1.15f)
                    fillPaint.color = withAlpha(main, 0.16f + 0.34f * pulse)
                    canvas.drawRoundRect(cellRect, cellR, cellR, fillPaint)
                } else {
                    // 빈 칸: 은은한 씀색 채움 + 안쪽 테두리로 빈 자리를 분명하게 표시
                    fillPaint.color = withAlpha(0xFFFFFF, 0.05f)
                    canvas.drawRoundRect(cellRect, cellR, cellR, fillPaint)
                    strokeRect.set(
                        cellRect.left + outlineW / 2f, cellRect.top + outlineW / 2f,
                        cellRect.right - outlineW / 2f, cellRect.bottom - outlineW / 2f
                    )
                    cellStrokePaint.color = withAlpha(0xFFFFFF, 0.16f)
                    canvas.drawRoundRect(strokeRect, (cellR - outlineW / 2f).coerceAtLeast(0f), (cellR - outlineW / 2f).coerceAtLeast(0f), cellStrokePaint)
                }
            }
        }

        // 4) 큰 퍼센트 숫자 + 충전 상태
        textPaint.textSize = min(30f * dp, h * 0.24f)
        textPaint.color = if (low) BatteryGaugeView.COLOR_LOW else 0xFFF2F5F7.toInt()
        val pctBaseline = batBottom + textPaint.textSize * 1.08f
        canvas.drawText("$level%", w / 2f, pctBaseline, textPaint)

        if (statusText.isNotEmpty()) {
            statusPaint.textSize = 12.5f * dp
            statusPaint.color = if (low) 0xFFFF8A8A.toInt() else 0xFF9AA4B8.toInt()
            val stBaseline = min(pctBaseline + statusPaint.textSize * 1.35f, h - 4f * dp)
            canvas.drawText(statusText, w / 2f, stBaseline, statusPaint)
        }
    }

    /** v1.3.11: 칸 안쪽만 꽉 채우는 선명한 초록 바 + 위쪽 미세한 광택(칸 밖으로 번지는 글로우 없음). */
    private fun drawFilledCell(canvas: Canvas, color: Int, brightness: Float, radius: Float) {
        fillPaint.color = withAlpha(color, brightness)
        canvas.drawRoundRect(cellRect, radius, radius, fillPaint)
        // 유리 같은 슬림 광택: 칸 상단에만 아주 옅은 흰 하이라이트를 덜어 넣습니다(칸 밖으로 새지 않음).
        // 그라데이션 셰이더는 칸 높이·위치가 같으면 재사용합니다(충전 펄스 중 할당 0).
        val top = cellRect.top
        val bottom = top + cellRect.height() * 0.45f
        val key = (top.toInt() * 31) xor bottom.toInt()
        val shader = if (sheenShaderKey == key && sheenShader != null) sheenShader!! else LinearGradient(
            0f, top, 0f, bottom,
            withAlpha(0xFFFFFF, 0.14f * brightness), withAlpha(0xFFFFFF, 0f), Shader.TileMode.CLAMP
        ).also {
            sheenShader = it
            sheenShaderKey = key
        }
        sheenPaint.shader = shader
        val saved = canvas.save()
        canvas.clipRect(cellRect.left, cellRect.top, cellRect.right, bottom)
        canvas.drawRoundRect(cellRect, radius, radius, sheenPaint)
        canvas.restoreToCount(saved)
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (Color.red(color) shl 16) or (Color.green(color) shl 8) or Color.blue(color) or (a shl 24)
    }

    companion object {
        private const val CELL_COUNT = 10
        private const val TWO_PI = 6.2831855f
    }
}
