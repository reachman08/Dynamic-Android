package com.jihoon.dynamicisland

/**
 * v1.3.11: 세로 엣지 패널의 이벤트 정사각 박스(전송 진행률 "50%"·타이머·시스템 확인) 크기 정책
 * (순수 Kotlin — JVM 단위 테스트 대상, Android import 없음).
 *
 * 예전에는 verticalBarTargetDp = max(edgeWidth + 12, 36) 을 56dp 까지 허용해서,
 * 사용자가 엣지 바 폭을 넓게 잡으면 왼쪽 화면의 초록 "50%" 진행 사각형이 56dp 로 커졌습니다.
 * 정사각 이벤트 박스는 사용자 엣지 폭과 무관하게 24~36dp 로 캡해 작고 슬림하게 유지합니다.
 */
object EdgeEventSizeBook {
    const val BOOST_DP: Float = 12f
    const val MIN_EDGE_DP: Float = 12f
    const val MAX_EDGE_DP: Float = 56f
    const val MIN_BOX_DP: Float = 24f
    const val MAX_BOX_DP: Float = 36f
    /** 기본 엣지 폭(24dp)일 때의 박스 크기 — 예전 기본값과 동일한 36dp */
    const val DEFAULT_BOX_DP: Float = 36f

    /** 정사각 이벤트 박스 한 변(dp). 기본 36dp, 엣지가 얇으면 24dp 까지, 넓어도 36dp 를 넘지 않습니다. */
    fun boxDp(baseEdgeWidthDp: Float): Float {
        val base = baseEdgeWidthDp.coerceIn(MIN_EDGE_DP, MAX_EDGE_DP)
        return (base + BOOST_DP).coerceIn(MIN_BOX_DP, MAX_BOX_DP)
    }

    /** 이 정사각 박스 안에 "50%" 같은 진행률 글자가 들어가는지 (대략 폭: 글자 수 × 0.62em × textSp). */
    fun progressTextFits(boxDp: Float, text: String, textSp: Float, paddingDp: Float = 3f): Boolean {
        val em = text.length * 0.62f * textSp
        return em <= (boxDp - paddingDp * 2f).coerceAtLeast(0f)
    }
}
