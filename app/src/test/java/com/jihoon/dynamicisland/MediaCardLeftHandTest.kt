package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.13: 왼손잡이 음악 미니플레이어 배치 단위 테스트 (순수 Kotlin).
 * 사용자 요청: "음악 플레이어 재생 뒤로가기 앞으로 가기 버튼을 음악 제목과 위치를 바꿔줘 내가 왼손잡이라서"
 *  - 1줄(≤86dp): [⏮] [⏸] [⏭]  제목·아티스트  [앨범아트]
 *  - 2줄(>86dp): 위 줄 제목·아티스트+진행바 → 오른쪽 아트 / 아래 줄 ⏮ ⏸ ⏭ 왼쪽 정렬
 *  - 버튼-제목 간격 8dp(3자 점검 권장), 터치 최소 36dp(1줄)·44dp(2줄), 좁은 폭에서도 안 겹침
 */
class MediaCardLeftHandTest {

    private val oneRowHeights = listOf(52f, 58f, 64f, 65f, 80f, 86f)
    private val twoRowHeights = listOf(87f, 90f, 95f, 96f, 98f, 105f, 112f)
    private val widths = listOf(217.6f, 244.8f, 331.2f, 395.52f)

    @Test
    fun oneRow_isLeftHanded_controlsFirst_artLast() {
        for (h in oneRowHeights) {
            for (w in widths) {
                val m = MediaCardBook.metrics(h, w, 1.3f)
                assertTrue("h=$h oneRow", m.oneRow)
                assertTrue("h=$h leftHanded", m.leftHanded)
                assertTrue("h=$h artLast", m.artLast)
                assertTrue("h=$h controlsAlignStart", m.controlsAlignStart)
                assertEquals("h=$h controlsGap", 8f, m.controlsGapDp, 0.001f)
            }
        }
    }

    @Test
    fun twoRow_isLeftHanded_controlsStartAligned_artLast() {
        for (h in twoRowHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.3f)
            assertTrue("h=$h !oneRow", !m.oneRow)
            assertTrue("h=$h leftHanded", m.leftHanded)
            assertTrue("h=$h artLast", m.artLast)
            assertTrue("h=$h controlsAlignStart", m.controlsAlignStart)
            assertEquals("2줄 컨트롤 줄에는 좌우 간격 없음", 0f, m.controlsGapDp, 0.001f)
        }
    }

    @Test
    fun oneRow_widthBudget_putsButtonsLeft_textMiddle_artRight() {
        for (h in oneRowHeights) {
            for (w in widths) {
                val m = MediaCardBook.metrics(h, w, 1.3f)
                val buttons = m.prevWidthDp + m.playWidthDp + m.nextWidthDp + m.controlGapDp * 2f
                val expected = m.paddingH * 2f + buttons + m.controlsGapDp + m.textMinWidthDp + m.artGapDp + m.artDp
                assertEquals("h=$h w=$w requiredWidth", expected, m.requiredWidthDp, 0.001f)
                assertTrue("h=$h w=$w fits: ${m.requiredWidthDp}", m.requiredWidthDp <= w + 0.001f)
                // 텍스트가 컨트롤과 아트 사이에 최소 44/56dp 이상 남아 ellipsis 가 깔끔히 동작
                val textAvail = w - (m.paddingH * 2f + buttons + m.controlsGapDp + m.artGapDp + m.artDp)
                assertTrue("h=$h w=$w textAvail=$textAvail min=${m.textMinWidthDp}", textAvail >= m.textMinWidthDp - 0.001f)
            }
        }
    }

    @Test
    fun oneRow_gapIsInRecommendedRange_andButtonTouchComfortKept() {
        for (h in oneRowHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1f)
            // Gemini·Groq 권장: 버튼-제목 8dp(4dp 이상), 실수 터치 방지
            assertTrue(m.controlsGapDp >= 4f && m.controlsGapDp <= 10f)
            // 왼손 버튼 터치 영역: 36~40dp 유지, 좁은 폭에서도 36dp
            assertTrue("h=$h button=${m.buttonDp}", m.buttonDp >= 36f && m.buttonDp <= 40f)
            val narrow = MediaCardBook.metrics(h, 217.6f, 1f)
            assertTrue("narrow h=$h button=${narrow.buttonDp}", narrow.buttonDp >= 36f)
            assertEquals(36f, narrow.buttonDp, 0.001f)
        }
    }

    @Test
    fun artGap_staysPositiveAndSeparatesTitleFromArt() {
        for (h in oneRowHeights + twoRowHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.3f)
            assertTrue("h=$h artGap=${m.artGapDp}", m.artGapDp >= 6f)
            assertTrue("h=$h art=${m.artDp}", m.artDp > 0f && m.artDp <= h)
        }
    }

    @Test
    fun twoRow_progressBarStaysUnderTextColumnOnLeft() {
        // 진행바는 mediaTextColumn 안에 있으므로 왼쪽 텍스트 아래(=왼손 영역)에 놓인다
        val m = MediaCardBook.metrics(112f, 331.2f, 1.0f)
        assertTrue(m.progressVisible)
        assertTrue(m.progressTopDp > 0f)
        assertTrue(m.progressHeightDp >= 2f)
        // 2줄 위 줄 텍스트 가용 폭 = 카드폭 - 패딩 - 아트 - 아트간격
        val textWidth = 331.2f - m.paddingH * 2f - m.artDp - m.artGapDp
        assertTrue("text width $textWidth", textWidth >= m.textMinWidthDp)
        // 컨트롤 줄 폭은 버튼 3개 + 간격 2개
        val controls = m.prevWidthDp + m.playWidthDp + m.nextWidthDp + m.controlGapDp * 2f
        assertTrue(controls <= 331.2f - m.paddingH * 2f)
    }

    @Test
    fun heightSwitch_keepsLeftHandedOrderConsistent() {
        // 같은 알림창 높이에서 1줄 ↔ 2줄 전환 시 왼손 배치 철학(컨트롤 왼쪽·아트 오른쪽)이 유지된다
        for (h in oneRowHeights + twoRowHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.3f)
            assertTrue(m.leftHanded && m.artLast && m.controlsAlignStart)
            // 컨트롤은 항상 마지막이 아니라 첫 번째 블록(1줄) 또는 왼쪽 정렬 줄(2줄)
            if (m.oneRow) assertTrue(m.controlsGapDp > 0f) else assertEquals(0f, m.controlsGapDp, 0.001f)
        }
    }
}
