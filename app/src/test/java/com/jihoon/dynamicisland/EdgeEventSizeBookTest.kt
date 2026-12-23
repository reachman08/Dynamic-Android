package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.11: 세로 엣지 정사각 이벤트 박스("50%" 진행 사각형·타이머·시스템 확인) 크기 캡 단위 테스트.
 */
class EdgeEventSizeBookTest {

    @Test
    fun defaultEdgeWidth_gives36dpBoxLikeBefore() {
        assertEquals(36f, EdgeEventSizeBook.boxDp(24f), 0.001f)
        assertEquals(EdgeEventSizeBook.DEFAULT_BOX_DP, EdgeEventSizeBook.boxDp(24f), 0.001f)
    }

    @Test
    fun wideEdgeWidth_isCappedAt36dp_neverGrowsTo56dp() {
        // 실기기 스크린샷: edgeWidth 가 넓으면 56dp 정사각형으로 커졌습니다 → 이제 36dp 로 캡.
        for (base in listOf(28f, 36f, 44f, 48f, 56f, 80f)) {
            assertEquals(36f, EdgeEventSizeBook.boxDp(base), 0.001f)
            assertTrue(EdgeEventSizeBook.boxDp(base) <= EdgeEventSizeBook.MAX_BOX_DP)
        }
    }

    @Test
    fun thinEdgeWidth_staysSmallButNotTiny() {
        assertEquals(24f, EdgeEventSizeBook.boxDp(12f), 0.001f)
        assertEquals(28f, EdgeEventSizeBook.boxDp(16f), 0.001f)
        assertEquals(32f, EdgeEventSizeBook.boxDp(20f), 0.001f)
        assertTrue(EdgeEventSizeBook.boxDp(0f) >= EdgeEventSizeBook.MIN_BOX_DP)
    }

    @Test
    fun boxIsMonotonicAndBounded() {
        var prev = 0f
        for (base in 0..80 step 4) {
            val box = EdgeEventSizeBook.boxDp(base.toFloat())
            assertTrue(box >= prev)
            assertTrue(box in EdgeEventSizeBook.MIN_BOX_DP..EdgeEventSizeBook.MAX_BOX_DP)
            prev = box
        }
    }

    @Test
    fun progressTextFitsInsideCompactBox() {
        // 기본 36dp 박스에 9sp "50%" 는 잘리지 않습니다.
        assertTrue(EdgeEventSizeBook.progressTextFits(36f, "50%", 9f))
        assertTrue(EdgeEventSizeBook.progressTextFits(36f, "100%", 9f))
        // 24dp 박스에서는 % 를 뺀 "50"(좁은 폭에서 edgePercentText 가 % 생략)만 들어갑니다.
        assertTrue(EdgeEventSizeBook.progressTextFits(24f, "50", 9f))
        assertFalse(EdgeEventSizeBook.progressTextFits(24f, "100%", 9f))
    }
}
