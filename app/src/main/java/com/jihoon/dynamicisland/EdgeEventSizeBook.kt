package com.jihoon.dynamicisland

/**
 * v1.3.11 → v1.3.12: 세로 엣지 패널의 이벤트 정사각 박스(전송 진행률 "50%"·타이머·시스템 확인) 크기 정책
 * (순수 Kotlin — JVM 단위 테스트 대상, Android import 없음).
 *
 * 변천:
 *  - v1.3.10: verticalBarTargetDp = max(edgeWidth + 12, 36) 을 56dp 까지 허용 → 사용자가 엣지 폭을 넓게
 *    잡으면 "50%" 원이 56dp 로 커져 "너무 크다"는 피드백.
 *  - v1.3.11: 24~36dp 로 캡 → 작은 edgeWidth 에서는 24~28dp 까지 줄어 "너무 작고 조잡스럽다"는 피드백.
 *    (게다가 30dp 미만이면 edgePercentText 가 "%" 를 생략해 "50" 만 보였습니다.)
 *  - v1.3.12: 36dp(작음)와 56dp(큼)의 중간 균형점 — clamp(edgeWidth + 20, 42, 48)dp.
 *    기본 edgeWidth(24dp)면 44dp. 어떤 설정에서도 42~48dp 를 벗어나지 않습니다.
 *    링 두께는 박스에 비례한 3.2~3.5dp, 링은 프레임 안쪽 2dp 인셋, 라벨은 9.5~11sp("100%" 도 안 잘림).
 */
object EdgeEventSizeBook {
    const val BOOST_DP: Float = 20f
    const val MIN_EDGE_DP: Float = 12f
    const val MAX_EDGE_DP: Float = 56f
    const val MIN_BOX_DP: Float = 42f
    const val MAX_BOX_DP: Float = 48f
    /** 기본 엣지 폭(24dp)일 때의 박스 크기 — 24 + 20 = 44dp (36~56 중간의 균형점) */
    const val DEFAULT_BOX_DP: Float = 44f

    /** 링 두께 = 박스 지름 × 0.075 (44dp → 3.3dp), 3.2~3.5dp 로 제한 */
    const val STROKE_RATIO: Float = 0.075f
    const val MIN_STROKE_DP: Float = 3.2f
    const val MAX_STROKE_DP: Float = 3.5f
    /** 원형 프레임 가장자리에서 링을 살짝 안쪽으로 띄우는 인셋 */
    const val RING_INSET_DP: Float = 2f
    /** 라벨 글자 크기 = 박스 × 0.24 (44dp → 10.56sp), 9.5~11sp */
    const val LABEL_RATIO: Float = 0.24f
    const val MIN_LABEL_SP: Float = 9.5f
    const val MAX_LABEL_SP: Float = 11f
    /** "%" 기호는 숫자에 비해 0.62배 작게 — 조잡하지 않게 계층을 줌 */
    const val PERCENT_RELATIVE_SCALE: Float = 0.62f
    /** 라벨이 원 안쪽 글자 영역에 들어가는지 판정할 때의 안전 여백(원의 현 폭 여유) */
    const val LABEL_WIDTH_SAFETY: Float = 0.86f

    /** 정사각 이벤트 박스 한 변(dp). 기본 44dp, 엣지가 얇아도 42dp, 넓어도 48dp 를 넘지 않습니다. */
    fun boxDp(baseEdgeWidthDp: Float): Float {
        val base = baseEdgeWidthDp.coerceIn(MIN_EDGE_DP, MAX_EDGE_DP)
        return (base + BOOST_DP).coerceIn(MIN_BOX_DP, MAX_BOX_DP)
    }

    /** 박스에 비례한 링 두께(dp). 42dp → 3.2dp, 44dp → 3.3dp, 48dp → 3.5dp */
    fun ringStrokeDp(boxDp: Float): Float =
        (boxDp.coerceAtLeast(1f) * STROKE_RATIO).coerceIn(MIN_STROKE_DP, MAX_STROKE_DP)

    /** 원형 프레임 안쪽 인셋(dp). 큰 박스에서도 2dp 를 넘지 않아 숨 쉴 공간만 살짝 줍니다. */
    fun ringInsetDp(boxDp: Float): Float =
        RING_INSET_DP.coerceAtMost(boxDp.coerceAtLeast(1f) * 0.05f)

    /** 진행률 라벨 글자 크기(dp/sp 값). 박스에 비례해 9.5~11 */
    fun labelTextSp(boxDp: Float): Float =
        (boxDp.coerceAtLeast(1f) * LABEL_RATIO).coerceIn(MIN_LABEL_SP, MAX_LABEL_SP)

    /** 링 안쪽(글자 영역) 지름(dp) = 박스 − 2 × (링 두께 + 인셋) */
    fun labelInnerDiameterDp(boxDp: Float): Float =
        (boxDp - 2f * (ringStrokeDp(boxDp) + ringInsetDp(boxDp))).coerceAtLeast(0f)

    /** 라벨 대략 폭(dp). 숫자는 0.60em, "%" 는 0.62배 축소된 0.56em 로 계산합니다. */
    fun labelWidthDp(text: String, textSp: Float): Float {
        var em = 0f
        for (ch in text) {
            em += if (ch == '%') 0.56f else 0.60f
        }
        return em * textSp
    }

    /** 이 정사각 박스 안에 "50%"·"100%" 같은 진행률 글자가 잘리지 않고 들어가는지 */
    fun progressTextFits(boxDp: Float, text: String, textSp: Float): Boolean {
        val available = labelInnerDiameterDp(boxDp) * LABEL_WIDTH_SAFETY
        return labelWidthDp(text, textSp) <= available
    }

    /** 진행률 라벨 문자열. 좁은 엣지 바(30dp 미만, IDLE/MUSIC 등)에서만 "%" 를 생략합니다. */
    fun percentLabel(value: Int, narrow: Boolean): String =
        if (narrow) value.toString() else "$value%"
}
