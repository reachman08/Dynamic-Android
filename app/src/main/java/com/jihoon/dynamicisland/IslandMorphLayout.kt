package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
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
    // v1.3.1: 외곽을 따라 도는 border progress 용 Path (세로/가로/정사각 모두 왜곡 없음)
    private val ringPath = Path()
    private val ringSegPath = Path()
    private val ringMeasure = android.graphics.PathMeasure()
    private val cornerRect = RectF()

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
    // v1.3.1: 사용자 테두리 글로우 강조 (기본 OFF)
    private var borderGlow: Boolean = false
    private var borderGlowColor: Int = 0xFF34C759.toInt()
    // v1.3.6: GLOW_ZOOM 확장 애니메이션 중 테두리 빛 번짐 강도 (0~1)
    private var expandGlow: Float = 0f
    // v1.3.6: 말풍선 모양 프리셋(BUBBLE) — 알약/카드 아래에 삼각 꼬리를 붙임
    private var speechTail: Boolean = false
    private val speechPath = Path()
    private val speechCornerRect = RectF()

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

    // ---- v1.3.2 대기 캐릭터 · 상태 점 ----
    private var charVisible = false
    private var charId = ""
    private var charAccent = Color.WHITE
    private var charAnimEnabled = true
    private var charSpeed = 1f
    private var charLowPower = false
    private var charRemote: RemoteCharacter? = null
    private var charShowDot = false
    private var charDotColor = 0xFF4DA3FF.toInt()
    private var charShownAt = 0L
    private var charFrameRunning = false

    // ---- v1.3.3 배경 없는 단일 아이콘(프레임리스) ----
    /** 배경(알약 채움·테두리·글로우·링·체크·자식) 0~1 배율. 0 이면 배경 없이 캐릭터만 그림. */
    private var frameFillAlpha = 1f
    /** 캐릭터 0~1 배율 (등장·전환 페이드) */
    private var charAlphaMul = 1f
    /** >0 이면 대기 캐릭터를 이 크기(px)로 그림 (아이콘 단독 크기) */
    private var charIconSizePx = 0f
    /** 프레임리스 대기 모드 여부 */
    private var charFrameless = false
    /** 밝은 배경용 은은한 검정 헤일로/드롭섀도우 */
    private var charShadow = true
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private var haloShader: RadialGradient? = null
    private var haloRadius = 0f

    private val charFrame = object : Runnable {
        override fun run() {
            if (!charFrameRunning) return
            if (!charVisible || !charAnimEnabled || !isAttachedToWindow || !charDrawsCharacter()) {
                charFrameRunning = false
                return
            }
            invalidate()
            postDelayed(this, if (charLowPower) 66L else 33L)
        }
    }

    private fun charDrawsCharacter(): Boolean =
        charId.isNotEmpty() && (!charId.equals("PILL", ignoreCase = true) || charRemote != null)

    private fun updateCharLoop() {
        val should = charVisible && charAnimEnabled && isAttachedToWindow && charDrawsCharacter()
        if (should && !charFrameRunning) {
            charFrameRunning = true
            postDelayed(charFrame, 0L)
        } else if (!should && charFrameRunning) {
            charFrameRunning = false
            removeCallbacks(charFrame)
        }
    }

    /**
     * v1.3.2: 대기(IDLE) 상태 캐릭터를 설정합니다. invalidate() 만 호출하며 requestLayout 은 하지 않습니다.
     * @param remote 원격 캐릭터(있으면 내장 대신 이 도형들을 그림), 원격 anim 문자열은 remote.anim 사용
     */
    @Suppress("LongParameterList")
    fun setCharacter(
        visible: Boolean,
        id: String = "",
        accent: Int = Color.WHITE,
        animEnabled: Boolean = true,
        speed: Float = 1f,
        lowPower: Boolean = false,
        remote: RemoteCharacter? = null,
        showIdleDot: Boolean = false,
        dotColor: Int = 0xFF4DA3FF.toInt(),
        iconSizePx: Float = 0f,
        frameless: Boolean = false,
        shadow: Boolean = true
    ) {
        val idChanged = charId != id || charRemote !== remote
        if (charVisible == visible && !idChanged && charAccent == accent &&
            charAnimEnabled == animEnabled && charSpeed == speed && charLowPower == lowPower &&
            charShowDot == showIdleDot && charDotColor == dotColor &&
            charIconSizePx == iconSizePx && charFrameless == frameless && charShadow == shadow
        ) return
        val wasVisible = charVisible
        charVisible = visible
        charId = id
        charAccent = accent
        charAnimEnabled = animEnabled
        charSpeed = speed
        charLowPower = lowPower
        charRemote = remote
        charShowDot = showIdleDot
        charDotColor = dotColor
        charIconSizePx = iconSizePx
        charFrameless = frameless
        charShadow = shadow
        if (visible && (!wasVisible || idChanged || !animEnabled)) charShownAt = SystemClock.uptimeMillis()
        updateCharLoop()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateCharLoop()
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
        alpha: Float = 1f,
        frameAlpha: Float = 1f,
        charAlpha: Float = 1f
    ) {
        val nw = maxOf(0f, w)
        val nh = maxOf(0f, h)
        val nr = maxOf(0f, radius)
        val cxChanged = if (cx.isNaN() && centerX.isNaN()) false else cx != centerX
        val alphaChanged = alpha != this.alpha
        val fa = frameAlpha.coerceIn(0f, 1f)
        val ca = charAlpha.coerceIn(0f, 1f)
        val changed = nw != pillW || nh != pillH || nr != cornerRadius ||
            top != topOffset || cxChanged || stroke != strokeColor ||
            strokePx != strokeWidthPx || fill != fillColor || alphaChanged ||
            fa != frameFillAlpha || ca != charAlphaMul
        if (!changed) return

        pillW = nw
        pillH = nh
        cornerRadius = nr
        topOffset = top
        centerX = cx
        fillColor = fill
        strokeColor = stroke
        strokeWidthPx = strokePx
        frameFillAlpha = fa
        charAlphaMul = ca
        if (alphaChanged) this.alpha = alpha
        invalidate()
    }

    /** v1.3.6: GLOW_ZOOM 확장 중 테두리 빛 번짐 강도(0~1). requestLayout 없이 invalidate 만 호출. */
    fun setExpandGlow(strength: Float) {
        val s = strength.coerceIn(0f, 1f)
        if (s == expandGlow) return
        expandGlow = s
        invalidate()
    }

    /** v1.3.6: 말풍선 꼬리 표시 여부 (BUBBLE 모양 프리셋). requestLayout 없이 invalidate 만 호출. */
    fun setSpeechTail(enabled: Boolean) {
        if (speechTail == enabled) return
        speechTail = enabled
        invalidate()
    }

    /** v1.3.0 프로필 장식(글로우/진행률 링/체크마크)을 갱신합니다. invalidate() 만 호출합니다. */
    @Suppress("LongParameterList")
    fun setDecor(
        glowColor: Int,
        glowAlpha: Float,
        glowPulse: Boolean,
        ringProgress: Float = -1f,
        ringColor: Int = Color.WHITE,
        ringStrokeDp: Float = 3f,
        checkVisible: Boolean = false,
        checkColor: Int = 0xFF30D158.toInt(),
        borderGlow: Boolean = false,
        borderGlowColor: Int = 0xFF34C759.toInt()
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
        this.borderGlow = borderGlow
        this.borderGlowColor = borderGlowColor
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
        charFrameRunning = false
        removeCallbacks(charFrame)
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

        // v1.3.3: 프레임리스 — 배경(알약 채움·테두리·자식) 없이 캐릭터 단일 아이콘만 그립니다.
        val frameA = frameFillAlpha.coerceIn(0f, 1f)
        if (frameA <= 0.004f) {
            drawFramelessIcon(canvas, cx, top + h / 2f, w, h)
            return
        }

        // v1.3.6: 말풍선 모양 프리셋(BUBBLE) — 알약/카드 아래 창 여백에 삼각 꼬리를 붙인 하나의 닫힌 Path
        val availBelow = (height - (top + h) - context.dpF(1f)).coerceAtLeast(0f)
        val tailH = if (speechTail && !charFrameless) {
            SpeechBubbleGeometry.tailHeight(availBelow, h, context.dpF(SpeechBubbleGeometry.TAIL_HEIGHT_DP))
        } else 0f
        val tailHalf = if (speechTail && !charFrameless) {
            SpeechBubbleGeometry.tailHalfWidth(
                w, r,
                context.dpF(SpeechBubbleGeometry.TAIL_HALF_WIDTH_DP),
                context.dpF(4f)
            )
        } else 0f
        val bubble = tailH >= context.dpF(2f) && tailHalf >= context.dpF(3f)
        if (bubble) {
            val tailCx = cx.coerceIn(left + r + tailHalf, left + w - r - tailHalf)
            buildSpeechPath(speechPath, pillRect, r, tailCx, tailHalf, tailH)
        }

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

        // 1) 알약/카드 채우기 (안티앨리어싱) — 말풍선이면 꼬리 포함 같은 Path 로 채움
        fillPaint.color = scaleAlpha(fillColor, frameA)
        if (bubble) {
            canvas.drawPath(speechPath, fillPaint)
        } else {
            canvas.drawRoundRect(pillRect, r, r, fillPaint)
        }

        // 2) 둥근 사각형/말풍선으로 클리핑하고 자식 내용을 한 번에 그림.
        val saved = canvas.save()
        clipPath.reset()
        if (bubble) {
            clipPath.set(speechPath)
        } else {
            clipPath.addRoundRect(pillRect, r, r, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)
        if (topOffset != 0f) canvas.translate(0f, topOffset)
        super.dispatchDraw(canvas)

        // 2-a) (v1.3.2) 대기 캐릭터 · 상태 점 — 클립 안, 자식 내용 뒤(대기 상태에는 내용이 비어 있음)
        if (charVisible) {
            val ccx = pillRect.centerX()
            val ccy = h / 2f
            if (!charDrawsCharacter()) {
                if (charShowDot) {
                    fillPaint.color = charDotColor
                    val dotR = (min(w, h) * 0.10f).coerceIn(context.dpF(2.2f), context.dpF(6f))
                    canvas.drawCircle(ccx, ccy, dotR, fillPaint)
                }
            } else {
                val now = SystemClock.uptimeMillis()
                val fade = if (charAnimEnabled) ((now - charShownAt) / 220f).coerceIn(0f, 1f) else 1f
                val effA = (fade * charAlphaMul).coerceIn(0f, 1f)
                val box = if (charFrameless && charIconSizePx > 0.5f) {
                    min(charIconSizePx, min(w, h) * 0.98f)
                } else if (h > w * 1.25f) {
                    min(w * 0.82f, h * 0.32f)
                } else {
                    min(h * 0.74f, w * 0.32f)
                }
                if (effA > 0.004f) {
                    val tSec = if (charAnimEnabled) ((now - charShownAt) / 1000f) * charSpeed else 0f
                    val layer = if (effA < 0.995f) {
                        canvas.saveLayerAlpha(pillRect.left, 0f, pillRect.right, h, (effA * 255f).toInt().coerceIn(0, 255))
                    } else -1
                    IslandCharacterRenderer.draw(canvas, charId, ccx, ccy, box, tSec, charAccent, charRemote)
                    if (layer >= 0) canvas.restoreToCount(layer)
                }
            }
        }

        // 2-b) (v1.3.0) 체크마크 (완료/인증) — 클립 안에 그립니다.
        if (checkVisible) {
            val s = min(w, h)
            val ccx = pillRect.centerX()
            val ccy = pillRect.centerY() + topOffset
            val scale = if (glowPulse) 0.92f + 0.08f * breath else 1f
            val k = s * 0.46f * scale
            checkPaint.color = scaleAlpha(checkColor, frameA)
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
            val a = (glowAlpha * breath * frameA).coerceIn(0f, 1f)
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

        // 3-b) (v1.3.1) 사용자 테두리 글로우 강조 — 프로필 강조색으로 외곽을 은은하게
        if (borderGlow && Color.alpha(borderGlowColor) != 0 && w > 4f && h > 4f) {
            val minDim = min(w, h)
            val outerW = (minDim * 0.10f).coerceIn(context.dpF(1.8f), context.dpF(4.5f))
            val insetO = outerW / 2f + context.dpF(0.4f)
            if (w > insetO * 2f + 1f && h > insetO * 2f + 1f) {
                decorRect.set(left + insetO, top + insetO, left + w - insetO, top + h - insetO)
                val rrO = (r - insetO).coerceAtLeast(0f)
                glowPaint.strokeWidth = outerW
                glowPaint.color = withAlpha(borderGlowColor, 0.30f * breath * frameA)
                canvas.drawRoundRect(decorRect, rrO, rrO, glowPaint)

                val innerW = context.dpF(1.4f)
                val insetI = innerW / 2f + context.dpF(0.3f)
                decorRect.set(left + insetI, top + insetI, left + w - insetI, top + h - insetI)
                val rrI = (r - insetI).coerceAtLeast(0f)
                glowPaint.strokeWidth = innerW
                glowPaint.color = withAlpha(borderGlowColor, 0.85f * frameA)
                canvas.drawRoundRect(decorRect, rrI, rrI, glowPaint)
            }
        }

        // 3-c) (v1.3.6) GLOW_ZOOM 확장 중 빛 번짐 — 테두리 안쪽 흰 테두리 강조
        if (expandGlow > 0.004f && w > 4f && h > 4f) {
            val minDim = min(w, h)
            val glowW = (minDim * 0.11f).coerceIn(context.dpF(2f), context.dpF(6f))
            val insetG = glowW / 2f + context.dpF(0.5f)
            if (w > insetG * 2f + 1f && h > insetG * 2f + 1f) {
                decorRect.set(left + insetG, top + insetG, left + w - insetG, top + h - insetG)
                val rg = (r - insetG).coerceAtLeast(0f)
                glowPaint.strokeWidth = glowW
                glowPaint.color = withAlpha(Color.WHITE, 0.55f * expandGlow)
                canvas.drawRoundRect(decorRect, rg, rg, glowPaint)

                val innerWg = context.dpF(1.4f)
                val insetIg = innerWg / 2f + context.dpF(0.3f)
                decorRect.set(left + insetIg, top + insetIg, left + w - insetIg, top + h - insetIg)
                val rg2 = (r - insetIg).coerceAtLeast(0f)
                glowPaint.strokeWidth = innerWg
                glowPaint.color = withAlpha(Color.WHITE, 0.9f * expandGlow)
                canvas.drawRoundRect(decorRect, rg2, rg2, glowPaint)
            }
        }

        // 4) (v1.3.1 / v1.3.9 / v1.3.12) 진행률 게이지 — 왜곡 없는 두 가지 방식
        //    · 세로로 긴 엣지 패널(h > w*1.25) 또는 정원 프레임(전송·타이머 44dp 원): min(w,h) 지름의 정사각 정원 링
        //    · 그 외(가로 알약·정사각 스쿼클·말풍선): 프레임 경계 Path 1개를 PathMeasure.getSegment 로 progress 비율만큼
        //    v1.3.9: 진행률이 표시 중이면 외곽 strokePaint 테두리를 겹쳐 그리지 않고(이중 초록 선 0),
        //            같은 프레임 경로 1개 위에 어두운 얇은 트랙 + 선명한 진행률 아크 한 줄만 그립니다.
        //    v1.3.12: 링을 프레임 가장자리에서 약간 안쪽으로 띄우는 인셋 패딩 + 반투명 트랙(원본 알파 반영).
        val minDim = min(w, h)
        val gaugeShown = ringProgress >= 0f && w > 6f && h > 6f
        val ringSw = ringStrokePx.coerceAtMost(minDim * 0.14f).coerceAtLeast(context.dpF(1.5f))
        if (gaugeShown) {
            val progress = ringProgress.coerceIn(0f, 1f)
            val verticalBar = h > w * 1.25f
            val circularFrame = !bubble && abs(w - h) <= context.dpF(1f) && r >= minDim * 0.45f
            if (verticalBar || circularFrame) {
                val pad = if (verticalBar) {
                    min(context.dpF(2.2f), minDim * 0.09f)
                } else {
                    min(context.dpF(2f), minDim * 0.05f)
                }
                val inset = ringSw / 2f + pad
                val d = (minDim - inset * 2f).coerceAtLeast(4f)
                val ccx = left + w / 2f
                val ccy = top + h / 2f
                ringRect.set(ccx - d / 2f, ccy - d / 2f, ccx + d / 2f, ccy + d / 2f)
                ringPaint.strokeWidth = ringSw
                ringPaint.color = withAlpha(GAUGE_TRACK_COLOR, frameA)
                canvas.drawArc(ringRect, -90f, 360f, false, ringPaint)
                if (progress > 0.001f) {
                    ringPaint.color = withAlpha(ringColor, frameA)
                    canvas.drawArc(ringRect, -90f, 360f * progress, false, ringPaint)
                }
            } else {
                val inset = ringSw / 2f
                if (bubble) {
                    // 말풍선: 배경과 같은 닫힌 경로를 그대로 게이지 경로로 사용
                    ringPath.set(speechPath)
                } else if (w > inset * 2f + 2f && h > inset * 2f + 2f) {
                    ringRect.set(left + inset, top + inset, left + w - inset, top + h - inset)
                    val rr = (r - inset).coerceAtLeast(0f)
                    buildBorderPath(ringPath, ringRect, rr)
                } else {
                    ringPath.reset()
                }
                ringMeasure.setPath(ringPath, false)
                val len = ringMeasure.length
                if (len > 0.5f) {
                    ringPaint.strokeWidth = ringSw
                    ringPaint.color = withAlpha(GAUGE_TRACK_COLOR, frameA)
                    canvas.drawPath(ringPath, ringPaint)
                    if (progress > 0.001f) {
                        ringPaint.color = withAlpha(ringColor, frameA)
                        ringSegPath.reset()
                        val stop = len * progress
                        if (stop > 0.1f && ringMeasure.getSegment(0f, stop, ringSegPath, true)) {
                            canvas.drawPath(ringSegPath, ringPaint)
                        }
                    }
                }
            }
        }

        // 5) 얇은 테두리 — 진행률 게이지가 표시 중이면 외곽 테두리를 겹쳐 그리지 않습니다(이중 선 0).
        val sw = strokeWidthPx
        if (!gaugeShown && sw > 0f && Color.alpha(strokeColor) != 0 && w > sw && h > sw) {
            strokePaint.color = scaleAlpha(strokeColor, frameA)
            strokePaint.strokeWidth = sw
            if (bubble) {
                // 말풍선: 배경과 같은 닫힌 Path 로 테두리도 그려 꼬리까지 이음새 없이 이어짐
                canvas.drawPath(speechPath, strokePaint)
            } else {
                val inset = sw / 2f
                strokeRect.set(left + inset, top + inset, left + w - inset, top + h - inset)
                val sr = (r - inset).coerceAtLeast(0f)
                canvas.drawRoundRect(strokeRect, sr, sr, strokePaint)
            }
        }
    }

    /**
     * v1.3.6: 말풍선 모양의 닫힌 Path — 둥근 사각형 본문 아랫변 가운데에 삼각 꼬리를 자연스럽게 이어 붙입니다.
     * 배경 채움과 테두리 stroke 가 같은 Path 를 사용합니다.
     */
    private fun buildSpeechPath(
        path: Path,
        rect: RectF,
        radius: Float,
        tailCx: Float,
        tailHalf: Float,
        tailH: Float
    ) {
        val l = rect.left
        val t = rect.top
        val rr = rect.right
        val b = rect.bottom
        val rad = radius.coerceIn(0f, min(rect.width(), rect.height()) / 2f)
        path.reset()
        if (rad <= 0.01f) {
            path.moveTo(l, t)
            path.lineTo(rr, t)
            path.lineTo(rr, b)
            path.lineTo(tailCx + tailHalf, b)
            path.lineTo(tailCx, b + tailH)
            path.lineTo(tailCx - tailHalf, b)
            path.lineTo(l, b)
            path.close()
            return
        }
        path.moveTo(l + rad, t)
        path.lineTo(rr - rad, t)
        speechCornerRect.set(rr - 2f * rad, t, rr, t + 2f * rad)
        path.arcTo(speechCornerRect, -90f, 90f, false)
        path.lineTo(rr, b - rad)
        speechCornerRect.set(rr - 2f * rad, b - 2f * rad, rr, b)
        path.arcTo(speechCornerRect, 0f, 90f, false)
        path.lineTo(tailCx + tailHalf, b)
        path.lineTo(tailCx, b + tailH)
        path.lineTo(tailCx - tailHalf, b)
        path.lineTo(l + rad, b)
        speechCornerRect.set(l, b - 2f * rad, l + 2f * rad, b)
        path.arcTo(speechCornerRect, 90f, 90f, false)
        path.lineTo(l, t + rad)
        speechCornerRect.set(l, t, l + 2f * rad, t + 2f * rad)
        path.arcTo(speechCornerRect, 180f, 90f, false)
        path.close()
    }

    /**
     * v1.3.3: 배경 없이 캐릭터 단일 아이콘만 그립니다.
     * 밝은 배경화면에서도 또렷하도록 은은한 검정 RadialGradient 헤일로(드롭섀도우)를 캐릭터 뒤에 1회 그립니다.
     */
    private fun drawFramelessIcon(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float) {
        if (!charVisible || !charDrawsCharacter()) return
        val now = SystemClock.uptimeMillis()
        val fade = if (charAnimEnabled) ((now - charShownAt) / 220f).coerceIn(0f, 1f) else 1f
        val effA = (fade * charAlphaMul).coerceIn(0f, 1f)
        if (effA <= 0.004f) return
        // 창(히트박스)이 줄어드는 숨김 애니메이션에서도 아이콘이 함께 작아지도록 비율을 곱합니다.
        val restSpan = max(context.dpF(44f), charIconSizePx + context.dpF(8f))
        val spanK = if (restSpan > 0.5f) (min(w, h) / restSpan).coerceIn(0.25f, 1.05f) else 1f
        val baseBox = if (charFrameless && charIconSizePx > 0.5f) charIconSizePx else min(w, h) * 0.74f
        val box = baseBox * spanK
        val tSec = if (charAnimEnabled) ((now - charShownAt) / 1000f) * charSpeed else 0f
        val haloPad = context.dpF(8.5f)
        val layerHalf = box * 0.5f + haloPad
        val layer = if (effA < 0.995f) {
            canvas.saveLayerAlpha(cx - layerHalf, cy - layerHalf, cx + layerHalf, cy + layerHalf, (effA * 255f).toInt().coerceIn(0, 255))
        } else -1
        if (charShadow) drawHalo(canvas, cx, cy, box)
        IslandCharacterRenderer.draw(canvas, charId, cx, cy, box, tSec, charAccent, charRemote)
        if (layer >= 0) canvas.restoreToCount(layer)
    }

    /** v1.3.3: 부드러운 검정 방사형 헤일로. 하드웨어 가속에서도 동작하고 크기별로 한 번만 셰이더를 만듭니다. */
    private fun drawHalo(canvas: Canvas, cx: Float, cy: Float, box: Float) {
        val radius = box * 0.5f + context.dpF(7f)
        if (haloShader == null || abs(haloRadius - radius) > 0.4f) {
            val edge = (box * 0.5f / radius).coerceIn(0.25f, 0.92f)
            haloRadius = radius
            haloShader = RadialGradient(
                0f, 0f, radius,
                intArrayOf(0x59000000, 0x56000000, 0x1C000000, 0x00000000),
                floatArrayOf(0f, edge, edge + (1f - edge) * 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        haloPaint.shader = haloShader
        canvas.save()
        canvas.translate(cx, cy + context.dpF(1.5f))
        canvas.drawCircle(0f, 0f, radius, haloPaint)
        canvas.restore()
    }

    private fun scaleAlpha(color: Int, k: Float): Int {
        val a = (Color.alpha(color) * k.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        // v1.3.12: 원본 색의 알파에 배율을 곱합니다. 예전에는 원본 알파를 버려서
        // GAUGE_TRACK_COLOR(0x33FFFFFF, 20% 흰색)이 완전 불투명 흰색 링으로 그려졌습니다.
        return scaleAlpha(color, alpha)
    }

    /**
     * v1.3.1: 위쪽 중앙에서 시작해 시계 방향으로 도는 둥근 사각형 Path 를 만듭니다.
     * border progress 가 어느 비율(w/h)에서도 정확히 외곽을 따라가게 합니다.
     */
    private fun buildBorderPath(path: Path, rect: RectF, radius: Float) {
        val rw = rect.width()
        val rh = rect.height()
        val rad = radius.coerceIn(0f, min(rw, rh) / 2f)
        path.reset()
        if (rad <= 0.01f) {
            path.addRect(rect, Path.Direction.CW)
            return
        }
        val cx = rect.centerX()
        val d = rad * 2f
        path.moveTo(cx, rect.top)
        path.lineTo(rect.right - rad, rect.top)
        cornerRect.set(rect.right - d, rect.top, rect.right, rect.top + d)
        path.arcTo(cornerRect, -90f, 90f, false)
        cornerRect.set(rect.right - d, rect.bottom - d, rect.right, rect.bottom)
        path.arcTo(cornerRect, 0f, 90f, false)
        cornerRect.set(rect.left, rect.bottom - d, rect.left + d, rect.bottom)
        path.arcTo(cornerRect, 90f, 90f, false)
        cornerRect.set(rect.left, rect.top, rect.left + d, rect.top + d)
        path.arcTo(cornerRect, 180f, 90f, false)
        path.lineTo(cx, rect.top)
        path.close()
    }

    companion object {
        const val DEFAULT_STROKE_COLOR = 0x26FFFFFF
        /** v1.3.9: 진행률 게이지 트랙 — 어두운 얇은 트랙(20% 흰색, 100% 알파) */
        const val GAUGE_TRACK_COLOR = 0x33FFFFFF
        private const val TWO_PI = 6.2831855f
    }
}
