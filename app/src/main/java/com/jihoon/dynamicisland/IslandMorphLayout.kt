package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.min

/**
 * v1.2.0 다이나믹 아일랜드 본체.
 *
 * 예전에는 애니메이션 매 프레임마다 `LayoutParams.width/height` 를 바꿔
 * `requestLayout()` → measure → layout 전체 패스를 일으켰습니다(60~120회/초).
 *
 * 이제는 [setMorph] 로 알약/카드의 크기·모서리 반경·위치·테두리만 float 로 바꾸고
 * `invalidate()` 만 호출합니다. 자식 뷰들은 전환 시작 전에 목표 크기(slot)로 한 번만
 * 레이아웃되고, 애니메이션 중에는 다시 측정·배치되지 않습니다.
 *
 * 그리기는 [dispatchDraw] 에서 직접 합니다:
 * 1. 부드러운 검은색(또는 지정한 색) 채우기
 * 2. 둥근 사각형 Path 로 클리핑한 뒤 자식 내용을 그림
 * 3. 가장자리에 날카로운 테두리 stroke 를 덧그림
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

    private val clipPath = Path()
    private val pillRect = RectF()
    private val strokeRect = RectF()

    var pillW: Float = 0f
        private set

    var pillH: Float = 0f
        private set

    var cornerRadius: Float = 0f
        private set

    /** 알약 윗변의 view-local Y 위치. 숨김/등장 때 카메라 구멍 쪽으로 이동합니다. */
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

        // 1) 알약/카드 채우기 (안티앨리어싱)
        fillPaint.color = fillColor
        canvas.drawRoundRect(pillRect, r, r, fillPaint)

        // 2) 둥근 사각형으로 클리핑하고 자식 내용을 한 번에 그림.
        //    자식들은 안정된 박스 안에 목표 크기로 배치되어 있고, topOffset 만큼 함께 내려가
        //    카메라 구멍으로 빨려 들어가는 동안 내용도 알약을 따라 움직입니다.
        val saved = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(pillRect, r, r, Path.Direction.CW)
        canvas.clipPath(clipPath)
        if (topOffset != 0f) canvas.translate(0f, topOffset)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(saved)

        // 3) 얇은 테두리 (알림이면 앱 강조색 2dp, 평소에는 1dp 반투명 흰색)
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

    companion object {
        const val DEFAULT_STROKE_COLOR = 0x26FFFFFF
    }
}
