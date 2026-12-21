package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

/**
 * 접힌 알약 오른쪽에 표시되는 움직이는 파형(이퀄라이저) 뷰입니다.
 * 음악이 재생 중일 때 다섯 개의 막대가 부드럽게 춤춥니다.
 */
class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var playing = false
    private var startTime = 0L
    private val phases = floatArrayOf(0.0f, 1.3f, 2.7f, 0.8f, 2.1f)
    private val staticAmps = floatArrayOf(0.35f, 0.62f, 0.45f, 0.72f, 0.40f)

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val frame = object : Runnable {
        override fun run() {
            if (playing && isAttachedToWindow) {
                invalidate()
                postOnAnimation(this)
            }
        }
    }

    fun setPlaying(playing: Boolean, color: Int = Color.WHITE) {
        barPaint.color = color
        if (this.playing == playing) {
            if (!playing) invalidate()
            return
        }
        this.playing = playing
        removeCallbacks(frame)
        if (playing) {
            startTime = SystemClock.uptimeMillis()
            postOnAnimation(frame)
        } else {
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(frame)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val n = phases.size
        val gap = w * 0.07f
        val barW = (w - gap * (n - 1)) / n
        val radius = barW / 2f
        val t = (SystemClock.uptimeMillis() - startTime) / 1000f

        for (i in 0 until n) {
            val amp: Float = if (playing) {
                val s1 = sin(t * (4.2f + i * 0.55f) + phases[i]) * 0.5f + 0.5f
                val s2 = sin(t * 2.3f + phases[i] * 1.7f) * 0.5f + 0.5f
                (0.24f + 0.62f * s1 * s2).coerceIn(0.18f, 0.95f)
            } else {
                staticAmps[i]
            }
            val barH = h * amp
            val left = i * (barW + gap)
            val top = (h - barH) / 2f
            canvas.drawRoundRect(left, top, left + barW, top + barH, radius, radius, barPaint)
        }
    }
}
