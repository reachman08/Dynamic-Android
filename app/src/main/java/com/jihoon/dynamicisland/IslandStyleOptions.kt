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

/**
 * 알약/확장 창 테두리 두께(dp) 계산 (0이면 테두리 없음).
 * v1.3.7: 강조 테두리(노란 카카오 테두리 등)의 1.8배 부풀림을 제거하고 모든 테두리에 1:1 적용합니다.
 */
object PillBorderBook {
    const val MIN_DP: Float = 0f
    const val MAX_DP: Float = 6f
    const val DEFAULT_DP: Float = 1.0f

    fun clamp(dp: Float): Float = dp.coerceIn(MIN_DP, MAX_DP)

    /** 실제 그릴 stroke 두께(dp). accent 여부와 무관하게 사용자가 정한 두께 그대로(1:1). */
    @Suppress("UNUSED_PARAMETER")
    fun strokeDp(borderDp: Float, accent: Boolean): Float = clamp(borderDp)

    fun strokeDp(borderDp: Float): Float = clamp(borderDp)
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

/** v1.3.7: 확장 알림창 크기 프리셋 3종 — 누르는 즉시 높이·폭·테두리를 함께 적용 */
enum class NotifSizePreset(val key: String, val heightDp: Float, val widthPct: Int, val borderDp: Float) {
    /** 초슬림: 한두 줄 배너 (58dp · 88% · 0.8dp) */
    SLIM("SLIM", 58f, 88, 0.8f),
    /** 기본: 80dp · 92% · 1.0dp */
    DEFAULT("DEFAULT", 80f, 92, 1.0f),
    /** 큼직: 98dp · 95% · 2.0dp */
    LARGE("LARGE", 98f, 95, 2.0f);

    companion object {
        fun fromKey(key: String?): NotifSizePreset? =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) }

        /** 현재 높이·폭·테두리가 이 프리셋과 정확히 같으면 그 프리셋, 아니면 null(직접 조절). */
        fun match(heightDp: Float, widthPct: Int, borderDp: Float): NotifSizePreset? =
            entries.firstOrNull {
                kotlin.math.abs(it.heightDp - heightDp) < 0.05f &&
                    it.widthPct == widthPct &&
                    kotlin.math.abs(it.borderDp - borderDp) < 0.01f
            }
    }
}

/** v1.3.7: 알림창 높이에 따른 내용 축소 밴드 */
enum class NotifBand { COMPACT, MEDIUM, LARGE, MAX }

/**
 * v1.3.7: 확장 알림창 내용 메트릭 (순수 Kotlin).
 * 글자 높이는 Roboto 실측치 기준: includeFontPadding=true 한 줄 = 1.327em, false = 1.171em.
 */
data class NotifContentMetrics(
    val band: NotifBand,
    val paddingDp: Float,
    val iconDp: Float,
    val iconPaddingDp: Float,
    val gapDp: Float,
    val badgeVisible: Boolean,
    val badgeSp: Float,
    val badgePadVDp: Float,
    val timeVisible: Boolean,
    val timeSp: Float,
    val titleSp: Float,
    val titleTopDp: Float,
    val bodySp: Float,
    val bodyMaxLines: Int,
    val bodyTopDp: Float,
    val fontScale: Float,
    val shrink: Float
) {
    val headerRowVisible: Boolean get() = badgeVisible || timeVisible

    /** 헤더(배지·시간) 한 줄의 높이(dp) */
    val headerRowHeightDp: Float
        get() = if (!headerRowVisible) 0f else {
            val badgeH = if (badgeVisible) badgeSp * fontScale * TIGHT_LINE_EM + badgePadVDp * 2f else 0f
            val timeH = if (timeVisible) timeSp * fontScale * LINE_BOX_EM else 0f
            maxOf(badgeH, timeH)
        }

    /** 제목 1줄 높이(dp) */
    val titleHeightDp: Float get() = titleSp * fontScale * LINE_BOX_EM

    /** 본문 maxLines 줄 높이(dp) */
    val bodyHeightDp: Float get() = bodySp * fontScale * LINE_BOX_EM * bodyMaxLines

    /** 텍스트 기둥(헤더+제목+본문) 전체 높이(dp) — 제목 위 margin 은 헤더 유무와 무관하게 적용 */
    val textColumnHeightDp: Float
        get() = headerRowHeightDp +
            titleTopDp +
            titleHeightDp +
            bodyTopDp +
            bodyHeightDp

    /** 카드가 실제로 필요로 하는 최소 높이(dp) = 상하 패딩 + max(아이콘, 텍스트 기둥) */
    val requiredHeightDp: Float
        get() = paddingDp * 2f + maxOf(iconDp, textColumnHeightDp)

    companion object {
        /** includeFontPadding=true 한 줄 박스(em) */
        const val LINE_BOX_EM: Float = 1.327f
        /** includeFontPadding=false 한 줄 박스(em) */
        const val TIGHT_LINE_EM: Float = 1.171f
    }
}

/** v1.3.7: 알림창 높이·폭 자유 조절 + 자동 축소 정책 (순수 Kotlin, JVM 테스트 대상) */
object NotifCardBook {
    const val MIN_HEIGHT_DP: Float = 52f
    const val MAX_HEIGHT_DP: Float = 112f
    const val DEFAULT_HEIGHT_DP: Float = 80f
    const val MIN_WIDTH_PCT: Int = 68
    const val MAX_WIDTH_PCT: Int = 96
    const val DEFAULT_WIDTH_PCT: Int = 92
    /** 이 높이 이하이면 자동 컴팩트(배지·시간 숨김, 본문 1줄, 아이콘·글자 축소) */
    const val COMPACT_MAX_DP: Float = 64f
    /** 보통 밴드에서 본문 2줄이 들어가는 최소 높이 */
    const val MEDIUM_TWO_LINE_MIN_DP: Float = 77f
    /** 큼직 밴드 시작 */
    const val LARGE_MIN_DP: Float = 96f
    /** 최대 밴드 시작 (106dp에서 0.3dp 부족 → 107dp) */
    const val MAX_MIN_DP: Float = 107f

    fun clampHeight(dp: Float): Float = dp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)

    fun clampWidthPct(pct: Int): Int = pct.coerceIn(MIN_WIDTH_PCT, MAX_WIDTH_PCT)

    /** 컴팩트 자동 축소 정책 (높이 ≤ 64dp) */
    fun isCompact(heightDp: Float): Boolean = clampHeight(heightDp) <= COMPACT_MAX_DP

    fun bandFor(heightDp: Float): NotifBand {
        val h = clampHeight(heightDp)
        return when {
            h <= COMPACT_MAX_DP -> NotifBand.COMPACT
            h < LARGE_MIN_DP -> NotifBand.MEDIUM
            h < MAX_MIN_DP -> NotifBand.LARGE
            else -> NotifBand.MAX
        }
    }

    /** 실제 카드 폭(px) = min(기존 여유 폭, 화면폭 × %) — 기존 여백·자유배치·엣지 안전 규칙을 침범하지 않음 */
    fun cardWidthPx(screenWidthPx: Float, widthPct: Int, expandedMaxPx: Float): Float =
        minOf(expandedMaxPx, screenWidthPx * clampWidthPct(widthPct) / 100f)

    /** 반지름은 높이의 절반을 넘지 않게 클램프 */
    fun effectiveRadiusDp(heightDp: Float, radiusDp: Float): Float =
        minOf(radiusDp.coerceAtLeast(0f), clampHeight(heightDp) / 2f)

    /**
     * 높이·시스템 글자 크기에 맞는 내용 메트릭을 계산합니다.
     * 1) 밴드 기본 메트릭  2) 2줄 본문이 넘치면 1줄로  3) 그래도 넘치면 글자 sp 비례 축소(이진 탐색).
     * 결과는 항상 requiredHeightDp ≤ 높이 를 만족합니다.
     */
    fun metrics(heightDp: Float, fontScale: Float = 1f): NotifContentMetrics {
        val h = clampHeight(heightDp)
        val k = fontScale.coerceIn(0.85f, 1.6f)
        val band = bandFor(h)
        val base = when (band) {
            NotifBand.COMPACT -> NotifContentMetrics(
                band = band, paddingDp = 6f, iconDp = 28f, iconPaddingDp = 4f, gapDp = 8f,
                badgeVisible = false, badgeSp = 9.5f, badgePadVDp = 2f,
                timeVisible = false, timeSp = 9f,
                titleSp = 12f, titleTopDp = 2f,
                bodySp = 11f, bodyMaxLines = 1, bodyTopDp = 1f,
                fontScale = k, shrink = 1f
            )
            NotifBand.MEDIUM -> NotifContentMetrics(
                band = band, paddingDp = 7f, iconDp = 34f, iconPaddingDp = 5f, gapDp = 10f,
                badgeVisible = true, badgeSp = 9.5f, badgePadVDp = 2f,
                timeVisible = true, timeSp = 9f,
                titleSp = 12.5f, titleTopDp = 2f,
                bodySp = 10.5f,
                bodyMaxLines = if (h >= MEDIUM_TWO_LINE_MIN_DP) 2 else 1,
                bodyTopDp = 1f,
                fontScale = k, shrink = 1f
            )
            NotifBand.LARGE -> NotifContentMetrics(
                band = band, paddingDp = 11f, iconDp = 42f, iconPaddingDp = 6f, gapDp = 11f,
                badgeVisible = true, badgeSp = 10.5f, badgePadVDp = 2f,
                timeVisible = true, timeSp = 10f,
                titleSp = 14f, titleTopDp = 3f,
                bodySp = 12f, bodyMaxLines = 2, bodyTopDp = 1f,
                fontScale = k, shrink = 1f
            )
            NotifBand.MAX -> NotifContentMetrics(
                band = band, paddingDp = 14f, iconDp = 46f, iconPaddingDp = 6f, gapDp = 12f,
                badgeVisible = true, badgeSp = 11f, badgePadVDp = 3f,
                timeVisible = true, timeSp = 11f,
                titleSp = 15f, titleTopDp = 4f,
                bodySp = 13f, bodyMaxLines = 2, bodyTopDp = 1f,
                fontScale = k, shrink = 1f
            )
        }
        var m = base
        if (m.requiredHeightDp > h && m.bodyMaxLines > 1) {
            m = m.copy(bodyMaxLines = 1)
        }
        if (m.requiredHeightDp > h) {
            // 글자 크기만 비례 축소 (패딩·마진·아이콘 고정) — 이진 탐색으로 0.6~1.0 배율
            var lo = 0.6f
            var hi = 1f
            repeat(14) {
                val mid = (lo + hi) / 2f
                if (m.copy(shrink = mid, titleSp = m.titleSp * mid, bodySp = m.bodySp * mid,
                        badgeSp = m.badgeSp * mid, timeSp = m.timeSp * mid).requiredHeightDp <= h) {
                    lo = mid
                } else {
                    hi = mid
                }
            }
            m = m.copy(
                shrink = lo,
                titleSp = m.titleSp * lo,
                bodySp = m.bodySp * lo,
                badgeSp = m.badgeSp * lo,
                timeSp = m.timeSp * lo
            )
        }
        return m
    }
}
