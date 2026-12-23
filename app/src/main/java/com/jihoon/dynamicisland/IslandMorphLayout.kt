package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.min
import kotlin.math.sin

/**
 * v1.2.0 다이나믹 아일랜드 본체 (+ v1.3.0 프로필 장식/보조 버블).
 *
 * 예전에는 애니메이션 매 프레임마다 `LayoutParams.width/height` 를 바꿔
 * `requestLayout()` → measure → layout 전체 패스를 일으켰습니다(60~120회/초).
 *
 * 이제는 [setMorph] 로 알약/카드의 크기·모서리 반경·위치·테두리만 float 로 바꾸고
 * `invalidate()` 만 호출합니다. 자식 뷰들은 전환 시작 전에 목표 크기(slot)로 한 번만
 * 레이아웃되고, 애니메이션 중에는 다시 측정·배치되지 않습니다.
 *
 * 그리기는 [dispatchDraw] 에서 직접 합니다:
 * 1. (v1.3.0) 분리된 원형 보조 버블(Split Pill + Detached Circle)
 * 2. 부드러운 검은색(또는 지정한 색) 채우기
 * 3. 둥근 사각형 Path 로 클리핑한 뒤 자식 내용을 그림
 * 4. (v1.3.0) 알약 안쪽 테두리 글로우 / 진행률 링 / 체크마크 — 모두 Canvas 직접 그리기
 * 5. 가장자리에 날카로운 테두리 stroke 를 덧그림
 */
class IslandMorphLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.BLACK
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = DEFAULT_STROKE_COLOR
        strokeWidth = context.dpF(1f)
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val bubbleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.BLACK
    }

    private val bubbleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val clipPath = Path()
    private val checkPath = Path()
    private val pillRect = RectF()
    private val strokeRect = RectF()
    private val decorRect = RectF()
    private val ringRect = RectF()
    private val bubbleRect = RectF()

    var pillW: Float = 0f
        private set

    var pillH: Float = 0f
        private set

    var cornerRadius: Float = 0f
        private set

    /** 알약 윗변의 view-local Y 위치. 숨김/등장 때 앵커 쪽으로 이동합니다. */
    var topOffset: Float = 0f
        private set

    /** view-local X 중심. NaN 이면 view 가로 중앙. */
    var centerX: Float = Float.NaN
        private set

    var fillColor: Int = Color.BLACK
        private set

    var strokeColor: Int = DEFAULT_STROKE_COLOR
        private set

    var strokeWidthPx: Float = context.dpF(1f)
        private set

    // ---- v1.3.0 장식 상태 ----
    private var glowColor: Int = 0
    private var glowAlpha: Float = 0f
    private var glowPulse: Boolean = false
    private var ringProgress: Float = -1f
    private var ringColor: Int = Color.WHITE
    private var ringStrokePx: Float = context.dpF(3f)
    private var checkVisible: Boolean = false
    private var checkColor: Int = 0xFF30D158.toInt()

    // ---- v1.3.0 분리 원형 보조 버블 ----
    private var bubbleShown: Boolean = false
    private var bubbleCx: Float = 0f
    private var bubbleCy: Float = 0f
    private var bubbleD: Float = 0f
    private var bubbleAccent: Int = Color.WHITE
    private var bubbleProgress: Float = -1f

    private var pulseRunning = false
    private val pulseFrame = object : Runnable {
        override fun run() {
            if (pulseRunning && isAttachedToWindow) {
                invalidate()
                postOnAnimation(this)
            }
        }
    }

    /** 현재 실제로 그려질 중심 X. */
    fun effectiveCenterX(): Float = if (centerX.isNaN()) width / 2f else centerX

    /**
     * 모프 상태를 갱신합니다.
     * 이 함수는 절대 requestLayout() 을 호출하지 않고 invalidate() 만 합니다.
     */
    @Suppress("LongParameterList")
    fun setMorph(
        w: Float,
        h: Float,
        radius: Float,
        top: Float,
        cx: Float = Float.NaN,
        stroke: Int = DEFAULT_STROKE_COLOR,
        strokePx: Float = context.dpF(1f),
        fill: Int = Color.BLACK,
        alpha: Float = 1f
    ) {
        val nw = maxOf(0f, w)
        val nh = maxOf(0f, h)
        val nr = maxOf(0f, radius)
        val cxChanged = if (cx.isNaN() && centerX.isNaN()) false else cx != centerX
        val alphaChanged = alpha != this.alpha
        val changed = nw != pillW || nh != pillH || nr != cornerRadius ||
            top != topOffset || cxChanged || stroke != strokeColor ||
            strokePx != strokeWidthPx || fill != fillColor || alphaChanged
        if (!changed) return

        pillW = nw
        pillH = nh
        cornerRadius = nr
        topOffset = top
        centerX = cx
        fillColor = fill
        strokeColor = stroke
        strokeWidthPx = strokePx
        if (alphaChanged) this.alpha = alpha
        invalidate()
    }

    /**
     * v1.3.0 프로필 장식(글로우/진행률 링/체크마크)을 갱신합니다. invalidate() 만 호출합니다.
     */
    @Suppress("LongParameterList")
    fun setDecor(
        glowColor: Int,
        glowAlpha: Float,
        glowPulse: Boolean,
        ringProgress: Float = -1f,
        ringColor: Int = Color.WHITE,
        ringStrokeDp: Float = 3f,
        checkVisible: Boolean = false,
        checkColor: Int = 0xFF30D158.toInt()
    ) {
        val wasPulse = this.glowPulse && this.glowAlpha > 0f
        this.glowColor = glowColor
        this.glowAlpha = glowAlpha.coerceIn(0f, 1f)
        this.glowPulse = glowPulse
        this.ringProgress = ringProgress
        this.ringColor = ringColor
        this.ringStrokePx = context.dpF(ringStrokeDp)
        this.checkVisible = checkVisible
        this.checkColor = checkColor
        val nowPulse = this.glowPulse && this.glowAlpha > 0f
        if (nowPulse && !wasPulse) startPulse() else if (!nowPulse && wasPulse) stopPulse()
        invalidate()
    }

    /** v1.3.0 분리 원형 보조 버블. view-local 좌표 기준. */
    fun setBubble(
        visible: Boolean,
        cx: Float,
        cy: Float,
        d: Float,
        accent: Int,
        progress: Float = -1f
    ) {
        if (bubbleShown == visible && bubbleCx == cx && bubbleCy == cy &&
            bubbleD == d && bubbleAccent == accent && bubbleProgress == progress
        ) return
        bubbleShown = visible
        bubbleCx = cx
        bubbleCy = cy
        bubbleD = d
        bubbleAccent = accent
        bubbleProgress = progress
        invalidate()
    }

    private fun startPulse() {
        if (pulseRunning) return
        pulseRunning = true
        postOnAnimation(pulseFrame)
    }

    private fun stopPulse() {
        pulseRunning = false
        removeCallbacks(pulseFrame)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopPulse()
    }

    override fun dispatchDraw(canvas: Canvas) {
        val w = pillW
        val h = pillH
        if (w <= 0.5f || h <= 0.5f) {
            return
        }

        val cx = if (centerX.isNaN()) width / 2f else centerX
        val left = cx - w / 2f
        val top = topOffset
        val r = cornerRadius.coerceIn(0f, min(w, h) / 2f)
        pillRect.set(left, top, left + w, top + h)

        val time = SystemClock.uptimeMillis()
        val breath: Float = if (glowPulse) {
            0.55f + 0.45f * (0.5f + 0.5f * sin(time / 1500f * TWO_PI)).toFloat()
        } else {
            1f
        }

        // 0) 분리 원형 보조 버블 (듀얼 활동: 메인 알약 + 타이머 링 버블)
        if (bubbleShown && bubbleD > 0.5f) {
            val br = bubbleD / 2f
            bubbleRect.set(bubbleCx - br, bubbleCy - br, bubbleCx + br, bubbleCy + br)
            bubbleFill.color = fillColor
            canvas.drawCircle(bubbleCx, bubbleCy, br, bubbleFill)

            // 링: 항상 은은한 전체 링 + 진행률이 있으면 아크 스윕
            val ringW = (bubbleD * 0.085f).coerceIn(context.dpF(2f), context.dpF(4f))
            val inset = ringW / 2f + context.dpF(2f)
            ringRect.set(bubbleCx - br + inset, bubbleCy - br + inset, bubbleCx + br - inset, bubbleCy + br - inset)
            bubbleRing.strokeWidth = ringW
            bubbleRing.color = withAlpha(bubbleAccent, 0.30f)
            canvas.drawArc(ringRect, -90f, 360f, false, bubbleRing)
            if (bubbleProgress >= 0f) {
                bubbleRing.color = bubbleAccent
                canvas.drawArc(ringRect, -90f, 360f * bubbleProgress.coerceIn(0f, 1f), false, bubbleRing)
            } else {
                bubbleRing.color = withAlpha(bubbleAccent, 0.9f)
                canvas.drawArc(ringRect, -90f, 110f + 70f * breath, false, bubbleRing)
            }
            // 가운데 작은 점
            bubbleFill.color = withAlpha(bubbleAccent, 0.95f)
            canvas.drawCircle(bubbleCx, bubbleCy, br * 0.24f, bubbleFill)
        }

        // 1) 알약/카드 채우기 (안티앨리어싱)
        fillPaint.color = fillColor
        canvas.drawRoundRect(pillRect, r, r, fillPaint)

        // 2) 둥근 사각형으로 클리핑하고 자식 내용을 한 번에 그림.
        val saved = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(pillRect, r, r, Path.Direction.CW)
        canvas.clipPath(clipPath)
        if (topOffset != 0f) canvas.translate(0f, topOffset)
        super.dispatchDraw(canvas)

        // 2-b) (v1.3.0) 체크마크 (완료/인증) — 클립 안에 그립니다.
        if (checkVisible) {
            val s = min(w, h)
            val ccx = pillRect.centerX()
            val ccy = pillRect.centerY() + topOffset
            val scale = if (glowPulse) 0.92f + 0.08f * breath else 1f
            val k = s * 0.46f * scale
            checkPaint.color = checkColor
            checkPaint.strokeWidth = (s * 0.11f).coerceAtLeast(context.dpF(2f))
            checkPath.reset()
            checkPath.moveTo(ccx - k * 0.48f, ccy + 0.04f * k)
            checkPath.lineTo(ccx - 0.10f * k, ccy + 0.40f * k)
            checkPath.lineTo(ccx + 0.50f * k, ccy - 0.36f * k)
            canvas.drawPath(checkPath, checkPaint)
        }
        canvas.restoreToCount(saved)

        // 3) 알약 안쪽 테두리 글로우 (창 밖으로 잘리지 않도록 안쪽에 그림)
        if (glowAlpha > 0f && Color.alpha(glowColor) != 0 && w > 4f && h > 4f) {
            val a = (glowAlpha * breath).coerceIn(0f, 1f)
            val minDim = min(w, h)
            val outerW = (minDim * 0.16f).coerceIn(context.dpF(2.5f), context.dpF(7f))
            val innerW = (minDim * 0.075f).coerceIn(context.dpF(1.5f), context.dpF(3.5f))

            val insetOuter = outerW / 2f + context.dpF(0.6f)
            decorRect.set(left + insetOuter, top + insetOuter, left + w - insetOuter, top + h - insetOuter)
            val outerR = (r - insetOuter).coerceAtLeast(0f)
            glowPaint.strokeWidth = outerW
            glowPaint.color = withAlpha(glowColor, 0.30f * a)
            canvas.drawRoundRect(decorRect, outerR, outerR, glowPaint)

            val insetInner = innerW / 2f + context.dpF(1.4f)
            decorRect.set(left + insetInner, top + insetInner, left + w - insetInner, top + h - insetInner)
            val innerR = (r - insetInner).coerceAtLeast(0f)
            glowPaint.strokeWidth = innerW
            glowPaint.color = withAlpha(glowColor, 0.85f * a)
            canvas.drawRoundRect(decorRect, innerR, innerR, glowPaint)
        }

        // 4) (v1.3.0) 진행률 링/아크 (전송·타이머·배터리)
        if (ringProgress >= 0f && w > 6f && h > 6f) {
            val minDim = min(w, h)
            val sw = ringStrokePx.coerceAtMost(minDim * 0.14f).coerceAtLeast(context.dpF(1.5f))
            val inset = sw / 2f + context.dpF(2.2f)
            if (w > inset * 2f + 2f && h > inset * 2f + 2f) {
                ringRect.set(left + inset, top + inset, left + w - inset, top + h - inset)
                val rr = (r - inset).coerceAtLeast(0f)
                ringPaint.strokeWidth = sw
                ringPaint.color = withAlpha(ringColor, 0.24f)
                if (kotlin.math.abs(w - h) < minDim * 0.25f) {
                    canvas.drawArc(ringRect, -90f, 360f, false, ringPaint)
                } else {
                    canvas.drawRoundRect(ringRect, rr, rr, ringPaint)
                }
                ringPaint.color = ringColor
                if (kotlin.math.abs(w - h) < minDim * 0.25f) {
                    canvas.drawArc(ringRect, -90f, 360f * ringProgress.coerceIn(0f, 1f), false, ringPaint)
                } else {
                    // 가로로 긴 캡슐: 왼쪽→오른쪽 진행률 스윕을 둥근 사각형 위에 표시
                    val sweepW = (ringRect.width() * ringProgress.coerceIn(0f, 1f)).coerceAtLeast(sw)
                    decorRect.set(ringRect.left, ringRect.top, ringRect.left + sweepW, ringRect.bottom)
                    canvas.drawRoundRect(decorRect, rr, rr, ringPaint)
                }
            }
        }

        // 5) 얇은 테두리 (알림이면 앱 강조색 2dp, 평소에는 1dp 반투명 흰색)
        val sw = strokeWidthPx
        if (sw > 0f && Color.alpha(strokeColor) != 0 && w > sw && h > sw) {
            val inset = sw / 2f
            strokeRect.set(left + inset, top + inset, left + w - inset, top + h - inset)
            val sr = (r - inset).coerceAtLeast(0f)
            strokePaint.color = strokeColor
            strokePaint.strokeWidth = sw
            canvas.drawRoundRect(strokeRect, sr, sr, strokePaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (Color.red(color) shl 16) or (Color.green(color) shl 8) or Color.blue(color) or (a shl 24)
    }

    companion object {
        const val DEFAULT_STROKE_COLOR = 0x26FFFFFF
        private const val TWO_PI = 6.2831855f
    }
}
