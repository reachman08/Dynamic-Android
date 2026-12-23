package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.9: 음악 플레이어 카드 슬림 조절 단위 테스트 (순수 Kotlin).
 * - 알림창과 높이·폭·모서리·테두리 1:1 일치
 * - ≤86dp 1줄 모드 vs >86dp 2줄 모드 경계
 * - 52/58/80/98/112dp + fontScale 1.3(및 1.0/1.6) 잘림 없음
 * - 좁은 폭(narrow) 축소·버튼 최소 터치 영역 36~40dp
 */
class MediaCardBookTest {

    private val allHeights = listOf(52f, 58f, 64f, 65f, 80f, 86f, 87f, 95f, 96f, 98f, 112f)
    private val briefHeights = listOf(52f, 58f, 80f, 98f, 112f)

    // ---------- 경계 · 밴드 ----------

    @Test
    fun oneRowBoundary_is86dpInclusive() {
        assertTrue(MediaCardBook.isOneRow(52f))
        assertTrue(MediaCardBook.isOneRow(58f))
        assertTrue(MediaCardBook.isOneRow(80f))
        assertTrue(MediaCardBook.isOneRow(86f))
        assertFalse(MediaCardBook.isOneRow(86.1f))
        assertFalse(MediaCardBook.isOneRow(87f))
        assertFalse(MediaCardBook.isOneRow(98f))
        assertFalse(MediaCardBook.isOneRow(112f))
    }

    @Test
    fun bandFor_coversEveryHeightWithoutGaps() {
        assertEquals(MediaCardBand.SLIM_ROW, MediaCardBook.bandFor(52f))
        assertEquals(MediaCardBand.SLIM_ROW, MediaCardBook.bandFor(58f))
        assertEquals(MediaCardBand.SLIM_ROW, MediaCardBook.bandFor(64f))
        assertEquals(MediaCardBand.DEFAULT_ROW, MediaCardBook.bandFor(65f))
        assertEquals(MediaCardBand.DEFAULT_ROW, MediaCardBook.bandFor(80f))
        assertEquals(MediaCardBand.DEFAULT_ROW, MediaCardBook.bandFor(86f))
        assertEquals(MediaCardBand.COMPACT_TWO, MediaCardBook.bandFor(87f))
        assertEquals(MediaCardBand.COMPACT_TWO, MediaCardBook.bandFor(95f))
        assertEquals(MediaCardBand.LARGE_TWO, MediaCardBook.bandFor(96f))
        assertEquals(MediaCardBand.LARGE_TWO, MediaCardBook.bandFor(112f))
        // 범위 밖은 알림창 높이(52~112)로 클램프
        assertEquals(52f, MediaCardBook.cardHeightDp(10f), 0.001f)
        assertEquals(112f, MediaCardBook.cardHeightDp(300f), 0.001f)
    }

    @Test
    fun presets_mapToSameSizeAsNotificationPresets() {
        val slim = NotifSizePreset.SLIM      // 58dp · 88% · 0.8dp
        val def = NotifSizePreset.DEFAULT    // 80dp · 92% · 1.0dp
        val large = NotifSizePreset.LARGE    // 98dp · 95% · 2.0dp
        assertTrue(MediaCardBook.isOneRow(slim.heightDp))
        assertEquals(MediaCardBand.SLIM_ROW, MediaCardBook.bandFor(slim.heightDp))
        assertTrue(MediaCardBook.isOneRow(def.heightDp))
        assertEquals(MediaCardBand.DEFAULT_ROW, MediaCardBook.bandFor(def.heightDp))
        assertFalse(MediaCardBook.isOneRow(large.heightDp))
        assertEquals(MediaCardBand.LARGE_TWO, MediaCardBook.bandFor(large.heightDp))
        val m = MediaCardBook.metrics(large.heightDp, 360f * large.widthPct / 100f, 1f)
        assertFalse(m.oneRow)
        assertEquals(large.widthPct, NotifCardBook.clampWidthPct(large.widthPct))
    }

    // ---------- 알림창과 1:1 ----------

    @Test
    fun heightAndWidth_matchNotificationCardExactly() {
        for (h in listOf(10f, 52f, 58f, 80f, 98f, 112f, 300f)) {
            assertEquals(NotifCardBook.clampHeight(h), MediaCardBook.cardHeightDp(h), 0.001f)
        }
        for (sw in listOf(320f, 360f, 412f)) {
            for (pct in listOf(68, 80, 92, 96)) {
                val notif = NotifCardBook.cardWidthPx(sw, pct, 400f)
                val media = MediaCardBook.cardWidthPx(sw, pct, 400f)
                assertEquals(notif, media, 0.001f)
            }
        }
        // 알림창 프리셋 폭 그대로: 360dp 화면의 92% = 331.2dp
        assertEquals(331.2f, MediaCardBook.cardWidthPx(360f, 92, 400f), 0.01f)
    }

    @Test
    fun radius_matchesNotificationCardFormulaAndClamp() {
        val base = MediaCardBook.MESSAGING_RADIUS_DP
        assertEquals(28f, base, 0.001f)
        for (h in briefHeights) {
            for (pct in listOf(0, 35, 45, 55, 100)) {
                val expected = NotifCardBook.effectiveRadiusDp(h, base * pct / 100f)
                val actual = MediaCardBook.radiusDp(h, pct)
                assertEquals(expected, actual, 0.001f)
                assertTrue("반지름은 높이의 절반을 넘지 않음", actual <= h / 2f + 0.001f)
            }
        }
        // 52dp · 100% → 높이 절반(26dp)으로 클램프
        assertEquals(26f, MediaCardBook.radiusDp(52f, 100), 0.001f)
        // 80dp · 55%(스쿼클) → 15.4dp
        assertEquals(15.4f, MediaCardBook.radiusDp(80f, 55), 0.001f)
    }

    @Test
    fun border_isOneToOneWithPillBorderBook() {
        for (dp in listOf(0f, 0.8f, 1f, 2f, 6f, 9f, -1f)) {
            assertEquals(PillBorderBook.strokeDp(dp), MediaCardBook.borderDp(dp), 0.001f)
        }
    }

    // ---------- 반응형: 잘림 없음 ----------

    @Test
    fun requiredHeight_fitsAtEveryHeight_fontScale1_0() {
        for (h in allHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.0f)
            assertTrue("h=$h required=${m.requiredHeightDp}", m.requiredHeightDp <= h + 0.001f)
        }
    }

    @Test
    fun requiredHeight_fitsAtEveryHeight_fontScale1_3() {
        for (h in allHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.3f)
            assertTrue("h=$h required=${m.requiredHeightDp}", m.requiredHeightDp <= h + 0.001f)
            assertTrue("h=$h text=${m.textColumnHeightDp}", m.textColumnHeightDp <= h - m.paddingV * 2f + 0.001f)
        }
    }

    @Test
    fun requiredHeight_fitsAtEveryHeight_fontScale1_6() {
        for (h in allHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.6f)
            assertTrue("h=$h required=${m.requiredHeightDp}", m.requiredHeightDp <= h + 0.001f)
            assertTrue(m.shrink >= MediaCardBook.MIN_SHRINK - 0.001f)
        }
    }

    @Test
    fun briefHeights_fontScale1_3_havePositiveTextAndValidShrink() {
        for (h in briefHeights) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.3f)
            assertTrue("title sp > 0", m.titleSp > 0f)
            assertTrue("artist sp > 0", m.artistSp > 0f)
            assertTrue(m.shrink in 0.6f..1.0f)
            assertEquals(m.oneRow, h <= 86f)
            // 1줄은 항상 진행바 숨김
            if (m.oneRow) assertFalse(m.progressVisible)
        }
    }

    // ---------- 1줄 모드 ----------

    @Test
    fun oneRow_hidesProgressAndKeepsButtonsInTouchRange() {
        for (h in listOf(52f, 58f, 64f, 65f, 80f, 86f)) {
            for (w in listOf(217.6f, 331.2f)) {
                val m = MediaCardBook.metrics(h, w, 1.3f)
                assertTrue(m.oneRow)
                assertFalse("1줄은 진행바 숨김", m.progressVisible)
                assertTrue("버튼 터치 최소 36dp: ${m.buttonDp}", m.buttonDp >= 36f)
                assertTrue("버튼 40dp 이하", m.buttonDp <= 40f)
                assertTrue(m.buttonDp <= h - 2f * m.paddingV + 0.001f)
                assertTrue(m.artDp <= h - 2f * m.paddingV + 0.001f)
                assertEquals(m.buttonDp, m.prevWidthDp, 0.001f)
                assertEquals(m.buttonDp, m.playWidthDp, 0.001f)
                assertEquals(m.buttonDp, m.nextWidthDp, 0.001f)
                assertTrue(m.artGapDp > 0f)
            }
        }
        // 초슬림 58 = 버튼 36, 기본 80 = 버튼 40
        assertEquals(36f, MediaCardBook.metrics(58f, 331.2f, 1f).buttonDp, 0.001f)
        assertEquals(40f, MediaCardBook.metrics(80f, 331.2f, 1f).buttonDp, 0.001f)
        assertEquals(32f, MediaCardBook.metrics(58f, 331.2f, 1f).artDp, 0.001f)
        assertEquals(44f, MediaCardBook.metrics(80f, 331.2f, 1f).artDp, 0.001f)
    }

    @Test
    fun oneRow_textShrinksOnlyWhenNeeded() {
        // 80dp · fontScale 1.0 → 축소 불필요
        assertEquals(1f, MediaCardBook.metrics(80f, 331.2f, 1.0f).shrink, 0.001f)
        // 52dp · fontScale 1.6 → 공간 부족으로 축소되지만 0.6 이상
        val m = MediaCardBook.metrics(52f, 217.6f, 1.6f)
        assertTrue(m.shrink < 1f)
        assertTrue(m.shrink >= 0.6f)
        assertEquals(12.5f * m.shrink, m.titleSp, 0.01f)
        assertEquals(10.5f * m.shrink, m.artistSp, 0.01f)
    }

    // ---------- 2줄 모드 ----------

    @Test
    fun twoRow_keepsClassicControlsAndFitsTopRow() {
        for (h in listOf(87f, 90f, 95f, 96f, 98f, 105f, 112f)) {
            val m = MediaCardBook.metrics(h, 331.2f, 1.3f)
            assertFalse("h=$h", m.oneRow)
            assertEquals(44f, m.controlsRowDp, 0.001f)
            assertEquals(44f, m.buttonDp, 0.001f)
            assertEquals(24f, m.buttonIconDp, 0.001f)
            assertEquals(44f, m.prevWidthDp, 0.001f)
            assertEquals(52f, m.playWidthDp, 0.001f)
            assertEquals(44f, m.nextWidthDp, 0.001f)
            assertEquals(12f, m.controlGapDp, 0.001f)
            val topAvail = h - 2f * m.paddingV - 44f - m.rowGapDp
            assertTrue("h=$h art=${m.artDp} top=$topAvail", m.artDp <= topAvail + 0.001f && m.artDp > 0f)
            assertTrue("h=$h required=${m.requiredHeightDp}", m.requiredHeightDp <= h + 0.001f)
        }
    }

    @Test
    fun twoRow_progressVisibleOnlyWhenSpaceAllows() {
        // 112dp · 1.0 / 1.3 → 진행바 유지
        assertTrue(MediaCardBook.metrics(112f, 331.2f, 1.0f).progressVisible)
        assertTrue(MediaCardBook.metrics(112f, 331.2f, 1.3f).progressVisible)
        // 98dp · 1.3은 배율이 0.75 미만이라 진행바를 먼저 숨김
        assertFalse(MediaCardBook.metrics(98f, 331.2f, 1.3f).progressVisible)
        assertFalse(MediaCardBook.metrics(87f, 331.2f, 1.3f).progressVisible)
        // 90dp · 1.3은 배율 0.766으로 유지 가능
        assertTrue(MediaCardBook.metrics(90f, 331.2f, 1.3f).progressVisible)
        // 진행바를 숨긴 경우에도 잘림 없음
        val m = MediaCardBook.metrics(98f, 331.2f, 1.3f)
        assertTrue(m.requiredHeightDp <= 98f + 0.001f)
        assertTrue(m.shrink >= 0.75f)
    }

    @Test
    fun twoRow_padVGrowsWithHeightInLargeBand() {
        val m96 = MediaCardBook.metrics(96f, 331.2f, 1f)
        val m112 = MediaCardBook.metrics(112f, 331.2f, 1f)
        assertEquals(6f, m96.paddingV, 0.01f)
        assertEquals(8f, m112.paddingV, 0.01f)
        assertEquals(5f, MediaCardBook.metrics(90f, 331.2f, 1f).paddingV, 0.01f)
    }

    // ---------- 폭 ----------

    @Test
    fun requiredWidth_fitsAtPresetWidths() {
        val widths = listOf(
            320f * 0.68f,  // 217.6 — 최소 폭 설정 + 작은 화면
            360f * 0.68f,  // 244.8
            360f * 0.92f,  // 331.2 — 기본
            412f * 0.96f   // 395.52
        )
        for (w in widths) {
            for (h in briefHeights) {
                val m = MediaCardBook.metrics(h, w, 1.3f)
                assertTrue("w=$w h=$h required=${m.requiredWidthDp}", m.requiredWidthDp <= w + 0.001f)
            }
        }
    }

    @Test
    fun narrowWidth_shrinksArtAndButtons() {
        val wide = MediaCardBook.metrics(80f, 331.2f, 1f)
        val narrow = MediaCardBook.metrics(80f, 240f, 1f)
        assertFalse(wide.narrow)
        assertTrue(narrow.narrow)
        assertEquals(40f, wide.buttonDp, 0.001f)
        assertEquals(36f, narrow.buttonDp, 0.001f)
        assertTrue(narrow.artDp < wide.artDp)
        assertEquals(44f, narrow.textMinWidthDp, 0.001f)
        assertEquals(56f, wide.textMinWidthDp, 0.001f)
        // narrow 240dp 에도 들어감
        assertTrue(narrow.requiredWidthDp <= 240f + 0.001f)
        // 2줄은 narrow 개념 없이도 217.6dp 에 들어감
        val two = MediaCardBook.metrics(98f, 217.6f, 1f)
        assertTrue(two.requiredWidthDp <= 217.6f + 0.001f)
        assertFalse(two.narrow)
    }
}
