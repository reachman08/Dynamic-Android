package com.jihoon.dynamicisland

/**
 * v1.3.6: 모양·애니메이션 스타일 선택 옵션 (순수 Kotlin — JVM 단위 테스트 대상, Android import 없음).
 * - 알약/확장 알림창 모양 프리셋(PillShapeStyle) + 모서리 둥글기(%) 매핑
 * - 알림 확장 애니메이션 5종(ExpandAnimStyle)의 커브·스케일·글로우 파라미터
 */

/** 알약 모양 프리셋 — corner_radius_pct(0~100%)에 매핑됩니다. */
enum class PillShapeStyle(val key: String, val cornerPct: Int?) {
    /** 타원형/캡슐 (기본, 100% = 높이의 절반 라운드) */
    PILL("PILL", 100),
    /** 둥근 직사각형 스쿼클 */
    SQUIRCLE("SQUIRCLE", 55),
    /** 각진 직사각형 */
    RECT("RECT", 0),
    /** 부드러운 카드 */
    SOFT_CARD("SOFT_CARD", 35),
    /** 말풍선 (둥근 카드 + 아래 삼각 꼬리) */
    BUBBLE("BUBBLE", 45),
    /** 직접 조절 (슬라이더 값 그대로) */
    CUSTOM("CUSTOM", null);

    companion object {
        fun fromKey(key: String?): PillShapeStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: PILL

        /** corner_radius_pct 값에 해당하는 프리셋 (정확히 일치하지 않으면 CUSTOM) */
        fun fromCornerPct(pct: Int): PillShapeStyle =
            entries.firstOrNull { it.cornerPct != null && it.cornerPct == pct } ?: CUSTOM
    }
}

/** 알약/확장 창 테두리 두께(dp) 계산 (0이면 테두리 없음, 강조 테두리는 1.8배) */object PillBorderBook {
    const val MIN_DP: Float = 0f
    const val MAX_DP: Float = 6f
    const val DEFAULT_DP: Float = 1.1f

    fun clamp(dp: Float): Float = dp.coerceIn(MIN_DP, MAX_DP)

    /** 실제 그릴 stroke 두께(dp). accent=true(알림/AI/통화 등 강조 테두리)면 1.8배. */
    fun strokeDp(borderDp: Float, accent: Boolean): Float {
        val b = clamp(borderDp)
        if (b <= 0f) return 0f
        return if (accent) b * 1.8f else b
    }
}

/**
 * v1.3.6: 말풍선 꼬리 기하 계산 (순수 Kotlin).
 * 꼬리는 알약/카드 아래 창 여백 안에만 그려서 창 밖으로 잘리지 않게 합니다.
 */
object SpeechBubbleGeometry {
    /** 꼬리 높이 최대 dp */
    const val TAIL_HEIGHT_DP: Float = 7f
    /** 꼬리 반폭 최대 dp */
    const val TAIL_HALF_WIDTH_DP: Float = 10f

    /** 사용할 수 있는 아래 여백과 알약 높이로 정한 실제 꼬리 높이(px) */
    fun tailHeight(availBelowPx: Float, pillHPx: Float, maxTailPx: Float): Float {
        val avail = availBelowPx.coerceAtLeast(0f)
        val cap = minOf(maxTailPx, avail, pillHPx * 0.45f)
        return cap.coerceAtLeast(0f)
    }

    /** 아랫변 직선 구간(bottomSpanPx) 안에 들어오도록 제한한 꼬리 반폭(px) */
    fun tailHalfWidth(pillWPx: Float, cornerRadiusPx: Float, maxHalfPx: Float, minGapPx: Float): Float {
        val span = (pillWPx - 2f * cornerRadiusPx).coerceAtLeast(0f)
        val byPill = minOf(pillWPx * 0.14f, maxHalfPx)
        val bySpan = ((span - minGapPx) / 2f).coerceAtLeast(0f)
        return minOf(byPill, bySpan)
    }
}

/** 알림 확장 애니메이션 스타일 5종 */
enum class ExpandAnimStyle(val key: String) {
    /** 기본 스프링 (기존 탄성 확장) */
    SPRING("SPRING"),
    /** 부드러운 슬라이드 (오버슈트 없는 매끈한 감속) */
    GLIDE("GLIDE"),
    /** 통통 바운스 (강한 오버슈트) */
    BOUNCE("BOUNCE"),
    /** 아코디언 펼침 (높이 먼저 → 가로가 좌우로 펼쳐짐) */
    UNFOLD("UNFOLD"),
    /** 빛 번짐 줌 (0.90→1.0 스케일 + 테두리 글로우 강조) */
    GLOW_ZOOM("GLOW_ZOOM");

    companion object {
        fun fromKey(key: String?): ExpandAnimStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SPRING
    }
}

/**
 * 확장 애니메이션 파라미터.
 * @param tension >0: OvershootInterpolator(tension), -1: 프로필 기본 overshoot 사용, 0: curve 사용
 * @param curve PathInterpolator(x1,y1,x2,y2) — 오버슈트 없는 스타일
 * @param fromFadeEnd 기존 내용이 사라지는 구간 끝(0~1)
 * @param toFadeStart 새 내용이 나타나기 시작하는 지점(0~1)
 * @param toFadeSpan 새 내용 알파 상승 구간 길이(0~1)
 * @param toScaleFrom 새 내용 시작 스케일
 * @param widthDelay >0 이면 UNFOLD: 이 진행률부터 폭이 펼쳐짐 (높이는 먼저 자람)
 * @param glowBoost GLOW_ZOOM: 테두리 글로우 강조 여부
 * @param zoomFrom <1 이면 GLOW_ZOOM: 전체 프레임 스케일 시작값
 */
data class ExpandAnimSpec(
    val durationScale: Float,
    val tension: Float,
    val curve: List<Float>,
    val fromFadeEnd: Float,
    val toFadeStart: Float,
    val toFadeSpan: Float,
    val toScaleFrom: Float,
    val widthDelay: Float,
    val glowBoost: Boolean,
    val zoomFrom: Float
)

object ExpandAnimStyleBook {

    fun spec(style: ExpandAnimStyle): ExpandAnimSpec = when (style) {
        ExpandAnimStyle.SPRING -> ExpandAnimSpec(
            durationScale = 1.0f,
            tension = -1f, // 프로필 기본 overshoot 사용 (기존 동작 그대로)
            curve = listOf(0f, 0f, 1f, 1f),
            fromFadeEnd = 0.35f,
            toFadeStart = 0.35f,
            toFadeSpan = 0.65f,
            toScaleFrom = 0.94f,
            widthDelay = 0f,
            glowBoost = false,
            zoomFrom = 1f
        )
        ExpandAnimStyle.GLIDE -> ExpandAnimSpec(
            durationScale = 1.05f,
            tension = 0f,
            curve = listOf(0.35f, 0f, 0.15f, 1f),
            fromFadeEnd = 0.25f,
            toFadeStart = 0.15f,
            toFadeSpan = 0.85f,
            toScaleFrom = 0.96f,
            widthDelay = 0f,
            glowBoost = false,
            zoomFrom = 1f
        )
        ExpandAnimStyle.BOUNCE -> ExpandAnimSpec(
            durationScale = 1.15f,
            tension = 2.6f,
            curve = listOf(0f, 0f, 1f, 1f),
            fromFadeEnd = 0.35f,
            toFadeStart = 0.35f,
            toFadeSpan = 0.65f,
            toScaleFrom = 0.92f,
            widthDelay = 0f,
            glowBoost = false,
            zoomFrom = 1f
        )
        ExpandAnimStyle.UNFOLD -> ExpandAnimSpec(
            durationScale = 1.2f,
            tension = 0f,
            curve = listOf(0.25f, 0.9f, 0.3f, 1f),
            fromFadeEnd = 0.2f,
            toFadeStart = 0.4f,
            toFadeSpan = 0.6f,
            toScaleFrom = 0.98f,
            widthDelay = 0.28f,
            glowBoost = false,
            zoomFrom = 1f
        )
        ExpandAnimStyle.GLOW_ZOOM -> ExpandAnimSpec(
            durationScale = 1.1f,
            tension = 0f,
            curve = listOf(0.2f, 0.85f, 0.25f, 1f),
            fromFadeEnd = 0.3f,
            toFadeStart = 0.25f,
            toFadeSpan = 0.65f,
            toScaleFrom = 0.9f,
            widthDelay = 0f,
            glowBoost = true,
            zoomFrom = 0.9f
        )
    }

    /** 폭 진행률. UNFOLD 는 widthDelay 이후에만 폭이 펼쳐집니다. */
    fun widthProgress(style: ExpandAnimStyle, t: Float): Float {
        val d = spec(style).widthDelay
        if (d <= 0f) return t
        return ((t.coerceIn(0f, 1f) - d) / (1f - d)).coerceIn(0f, 1f)
    }

    /** 높이 진행률. UNFOLD 는 앞 60% 구간에서 높이가 먼저 자랍니다. */
    fun heightProgress(style: ExpandAnimStyle, t: Float): Float {
        val d = spec(style).widthDelay
        if (d <= 0f) return t
        return (t.coerceIn(0f, 1f) / 0.6f).coerceIn(0f, 1f)
    }

    /** GLOW_ZOOM 프레임 스케일(0.90→1.0), 그 외 1. */
    fun zoomFactor(style: ExpandAnimStyle, t: Float): Float {
        val z = spec(style).zoomFrom
        if (z >= 0.999f) return 1f
        val p = t.coerceIn(0f, 1f)
        return z + (1f - z) * p
    }

    /** GLOW_ZOOM 테두리 글로우 강도(시작 1 → 끝 0), 그 외 0. */
    fun glowStrength(style: ExpandAnimStyle, f: Float): Float =
        if (spec(style).glowBoost) (1f - f.coerceIn(0f, 1f)).coerceIn(0f, 1f) else 0f
}
