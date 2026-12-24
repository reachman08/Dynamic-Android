package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.12: 세로 엣지 정사각 이벤트 박스("50%" 진행 원·타이머·시스템 확인) 크기·링 두께·라벨 단위 테스트.
 *
 * 사용자 피드백:
 *  - v1.3.10: 56dp 까지 커져 "너무 크다"
 *  - v1.3.11: 24~36dp 로 캡 → "너무 작고 조잡스럽게 보인다, 사이즈는 적당한 크기"
 *  - v1.3.12: 42~48dp (기본 44dp) 중간 균형점 + 비례 링/라벨.
 */
class EdgeEventSizeBookTest {

    @Test
    fun defaultEdgeWidth_gives44dpBalancedBox() {
        assertEquals(44f, EdgeEventSizeBook.boxDp(24f), 0.001f)
        assertEquals(EdgeEventSizeBook.DEFAULT_BOX_DP, EdgeEventSizeBook.boxDp(24f), 0.001f)
    }

    @Test
    fun wideEdgeWidth_isCappedAt48dp_neverGrowsTo56dp() {
        for (base in listOf(28f, 36f, 44f, 48f, 56f, 80f)) {
            assertEquals(48f, EdgeEventSizeBook.boxDp(base), 0.001f)
            assertTrue(EdgeEventSizeBook.boxDp(base) <= EdgeEventSizeBook.MAX_BOX_DP)
        }
    }

    @Test
    fun thinEdgeWidth_staysAtLeast42dp_neverDropsToTiny24to36() {
        // 예전 작은 설정(edgeWidth 12~20dp)에서 24~32dp 로 줄어 조잡해 보였습니다 → 이제 42dp 하한.
        for (base in listOf(0f, 12f, 16f, 20f, 22f)) {
            assertEquals(42f, EdgeEventSizeBook.boxDp(base), 0.001f)
            assertTrue(EdgeEventSizeBook.boxDp(base) >= EdgeEventSizeBook.MIN_BOX_DP)
        }
        // 42dp 는 "너무 작다"던 36dp 보다 확실히 크고, "너무 크다"던 56dp 보다 확실히 작습니다.
        assertTrue(EdgeEventSizeBook.MIN_BOX_DP > 36f)
        assertTrue(EdgeEventSizeBook.MAX_BOX_DP < 56f)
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
    fun ringStrokeIsProportionalAndBalanced() {
        // 44dp → 3.3dp, 42dp → 3.2dp, 48dp → 3.5dp
        assertEquals(3.3f, EdgeEventSizeBook.ringStrokeDp(44f), 0.001f)
        assertEquals(3.2f, EdgeEventSizeBook.ringStrokeDp(42f), 0.001f)
        assertEquals(3.5f, EdgeEventSizeBook.ringStrokeDp(48f), 0.001f)
        // 링 두께는 지름의 약 7~8% 수준으로 두껍지도 얇지도 않음
        val ratio = EdgeEventSizeBook.ringStrokeDp(44f) / 44f
        assertTrue(ratio in 0.06f..0.09f)
        // 인셋은 가장자리에서 살짝(2dp) 띄움
        assertEquals(2f, EdgeEventSizeBook.ringInsetDp(44f), 0.001f)
        assertTrue(EdgeEventSizeBook.labelInnerDiameterDp(44f) > 32f)
    }

    @Test
    fun labelTextIsCrispAndFitsInsideEveryEventBox() {
        for (box in listOf(42f, 44f, 48f)) {
            val sp = EdgeEventSizeBook.labelTextSp(box)
            assertTrue(sp in EdgeEventSizeBook.MIN_LABEL_SP..EdgeEventSizeBook.MAX_LABEL_SP)
            // 50% 와 가장 긴 100% 모두 원 안쪽 글자 영역에 여유 있게 들어감
            assertTrue("50% at $box", EdgeEventSizeBook.progressTextFits(box, "50%", sp))
            assertTrue("100% at $box", EdgeEventSizeBook.progressTextFits(box, "100%", sp))
            // 44dp 기준 라벨은 10.5sp 내외
            if (box == 44f) assertEquals(10.56f, sp, 0.01f)
        }
        // 44dp 원 안쪽(약 33dp)에 "100%" 폭은 25dp 이하로 남는 공간이 있어야 함
        val inner = EdgeEventSizeBook.labelInnerDiameterDp(44f)
        val w100 = EdgeEventSizeBook.labelWidthDp("100%", EdgeEventSizeBook.labelTextSp(44f))
        assertTrue(w100 < inner - 5f)
    }

    @Test
    fun percentSignIsAlwaysShownForEventBoxes() {
        // 이벤트 박스는 항상 42dp 이상 → narrow(wDp < 30) 조건에 걸리지 않아 "%" 가 붙습니다.
        for (base in 0..80 step 4) {
            val box = EdgeEventSizeBook.boxDp(base.toFloat())
            assertFalse(box < 30f)
            assertEquals("50%", EdgeEventSizeBook.percentLabel(50, box < 30f))
            assertEquals("100%", EdgeEventSizeBook.percentLabel(100, box < 30f))
        }
        // 좁은 일반 엣지 바에서만 % 생략
        assertEquals("50", EdgeEventSizeBook.percentLabel(50, true))
        assertTrue(EdgeEventSizeBook.PERCENT_RELATIVE_SCALE in 0.55f..0.7f)
    }
}
