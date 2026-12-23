package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

/**
 * v1.3.1: 세로 엣지 패널용 5칸 배터리 게이지.
 *
 * 흰색 아웃라인 세로 배터리(상단 단자 캡 + 라운드 사각 몸통) 안에 잔량에 비례한
 * 5개의 라운드 가로 칸이 아래→위로 채워지고, 충전 중에는 은은한 물결 펄스가
 * 위로 흐릅니다. 21% 이상 초록(#22C55E), 20% 이하 빨강(#EF4444).
 * 숫자(70% 등)는 이 뷰 바로 아래 vPercent 가 표시합니다.
 */
class BatteryGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var level: Int = 0
    private var charging: Boolean = false
    private var pulseRunning = false
    private var startTime: Long = 0L

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bodyRect = RectF()
    private val capRect = RectF()
    private val barRect = RectF()
    private val glowRect = RectF()

    private val frame = object : Runnable {
        override fun run() {
            if (pulseRunning && isAttachedToWindow && isShown) {
                invalidate()
                postOnAnimation(this)
            }
        }
    }

    fun setBattery(level: Int, charging: Boolean) {
        val lv = level.coerceIn(0, 100)
        val changed = this.level != lv || this.charging != charging
        if (!changed) {
            if (!charging) invalidate()
            return
        }
        val wasCharging = this.charging
        this.level = lv
        this.charging = charging
        if (charging && !wasCharging) startTime = SystemClock.uptimeMillis()
        if (changed) syncPulse()
        invalidate()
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
        if (w <= 2f || h <= 2f) return

        val sw = (w * 0.075f).coerceIn(context.dpF(1.1f), context.dpF(2.2f))
        val capW = w * 0.34f
        val capH = h * 0.085f
        val bodyTop = capH * 0.92f
        val bodyLeft = sw / 2f
        val bodyRight = w - sw / 2f
        val bodyBottom = h - sw / 2f

        // 1) 상단 단자 캡 (흰색 아웃라인)
        outlinePaint.strokeWidth = sw
        outlinePaint.color = 0xE6FFFFFF.toInt()
        capRect.set(
            (w - capW) / 2f + sw / 2f,
            sw / 2f,
            (w + capW) / 2f - sw / 2f,
            bodyTop + sw
        )
        val capR = sw * 0.9f
        canvas.drawRoundRect(capRect, capR, capR, outlinePaint)

        // 2) 배터리 몸통 (흰색 아웃라인)
        bodyRect.set(bodyLeft, bodyTop, bodyRight, bodyBottom)
        val bodyR = (bodyRight - bodyLeft) * 0.24f
        outlinePaint.color = 0xF2FFFFFF.toInt()
        canvas.drawRoundRect(bodyRect, bodyR, bodyR, outlinePaint)

        // 3) 5칸 (아래 → 위)
        val pad = sw * 1.9f + w * 0.06f
        val innerLeft = bodyLeft + pad
        val innerRight = bodyRight - pad
        val innerTop = bodyTop + pad
        val innerBottom = bodyBottom - pad
        val innerH = innerBottom - innerTop
        if (innerH <= 2f) return
        val gap = innerH * 0.055f
        val barH = (innerH - gap * 4f) / 5f
        if (barH <= 0.5f) return
        val barR = barH * 0.30f

        val low = level <= 20
        val main = if (low) 0xFFEF4444.toInt() else 0xFF22C55E.toInt()
        // 0~20%=1칸, 21~40%=2칸, 41~60%=3칸, 61~80%=4칸, 81~100%=5칸 (0%는 빈 배터리)
        val filled = if (level <= 0) 0 else ((level - 1) / 20 + 1).coerceIn(1, 5)
        val t = (SystemClock.uptimeMillis() - startTime) / 1000f

        for (i in 0 until 5) {
            val idx = 4 - i // i=0 이 바닥 칸
            val top = innerTop + idx * (barH + gap)
            barRect.set(innerLeft, top, innerRight, top + barH)
            if (i < filled) {
                var wave = 1f
                if (charging) {
                    val s = 0.5f + 0.5f * sin((t * 1.9f - i * 0.22f) * TWO_PI)
                    wave = 0.62f + 0.38f * s
                }
                // 네온 글로우 (바깥 번짐 — 몸통 안쪽으로만)
                val g = barH * 0.18f
                glowRect.set(
                    maxOf(barRect.left - g, bodyLeft + sw * 0.9f),
                    maxOf(barRect.top - g, bodyTop + sw * 0.9f),
                    minOf(barRect.right + g, bodyRight - sw * 0.9f),
                    minOf(barRect.bottom + g, bodyBottom - sw * 0.9f)
                )
                barPaint.color = withAlpha(main, 0.24f * wave)
                canvas.drawRoundRect(glowRect, barR + g * 0.5f, barR + g * 0.5f, barPaint)

                barPaint.color = withAlpha(main, 0.96f * wave)
                canvas.drawRoundRect(barRect, barR, barR, barPaint)
            } else {
                barPaint.color = withAlpha(0xFFFFFF, 0.055f)
                canvas.drawRoundRect(barRect, barR, barR, barPaint)
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (Color.red(color) shl 16) or (Color.green(color) shl 8) or Color.blue(color) or (a shl 24)
    }

    companion object {
        private const val TWO_PI = 6.2831855f
        const val COLOR_OK = 0xFF22C55E.toInt()
        const val COLOR_LOW = 0xFFEF4444.toInt()
    }
}
