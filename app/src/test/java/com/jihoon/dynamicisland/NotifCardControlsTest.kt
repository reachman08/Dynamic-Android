package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.7: 알림창 자유 두께·크기 조절 단위 테스트 (순수 Kotlin).
 * - 높이/폭 클램프, 초슬림(≤64dp) 자동 축소, 밴드 경계, fontScale 적응
 * - 테두리 1:1, 프리셋 3종 매핑·매칭, 폭 계산, 반지름 클램프
 */
class NotifCardControlsTest {

    // ---------- 클램프 ----------

    @Test
    fun heightAndWidth_areClampedToRange() {
        assertEquals(52f, NotifCardBook.clampHeight(10f), 0.001f)
        assertEquals(112f, NotifCardBook.clampHeight(300f), 0.001f)
        assertEquals(80f, NotifCardBook.clampHeight(80f), 0.001f)
        assertEquals(68, NotifCardBook.clampWidthPct(20))
        assertEquals(96, NotifCardBook.clampWidthPct(150))
        assertEquals(92, NotifCardBook.clampWidthPct(92))
        assertEquals(80f, NotifCardBook.DEFAULT_HEIGHT_DP, 0.001f)
        assertEquals(92, NotifCardBook.DEFAULT_WIDTH_PCT)
    }

    // ---------- 초슬림 자동 축소 정책 ----------

    @Test
    fun compact_isAutoAppliedAt64dpOrBelow() {
        assertTrue(NotifCardBook.isCompact(52f))
        assertTrue(NotifCardBook.isCompact(64f))
        assertFalse(NotifCardBook.isCompact(65f))
        assertFalse(NotifCardBook.isCompact(80f))
        val m = NotifCardBook.metrics(58f)
        assertEquals(NotifBand.COMPACT, m.band)
        assertFalse("초슬림은 앱 배지 숨김", m.badgeVisible)
        assertFalse("초슬림은 시간 숨김", m.timeVisible)
        assertFalse(m.headerRowVisible)
        assertEquals(1, m.bodyMaxLines)
        assertEquals(1, m.bodyMaxLines)
        assertEquals(28f, m.iconDp, 0.001f)
        assertEquals(6f, m.paddingDp, 0.001f)
        assertTrue(m.requiredHeightDp <= 58f)
    }

    @Test
    fun bandBoundaries_coverEveryHeightWithoutGaps() {
        assertEquals(NotifBand.COMPACT, NotifCardBook.bandFor(52f))
        assertEquals(NotifBand.COMPACT, NotifCardBook.bandFor(64f))
        assertEquals(NotifBand.MEDIUM, NotifCardBook.bandFor(65f))
        assertEquals(NotifBand.MEDIUM, NotifCardBook.bandFor(95f))
        assertEquals(NotifBand.LARGE, NotifCardBook.bandFor(96f))
        assertEquals(NotifBand.LARGE, NotifCardBook.bandFor(106f))
        assertEquals(NotifBand.MAX, NotifCardBook.bandFor(107f))
        assertEquals(NotifBand.MAX, NotifCardBook.bandFor(112f))
    }

    @Test
    fun mediumBand_usesTwoBodyLinesOnlyFrom77dp() {
        val m76 = NotifCardBook.metrics(76f)
        val m77 = NotifCardBook.metrics(77f)
        assertEquals(NotifBand.MEDIUM, m76.band)
        assertEquals(1, m76.bodyMaxLines)
        assertEquals(NotifBand.MEDIUM, m77.band)
        assertEquals(2, m77.bodyMaxLines)
        assertTrue(NotifCardBook.metrics(65f).badgeVisible)
        assertTrue(NotifCardBook.metrics(65f).timeVisible)
    }

    @Test
    fun maxBand_preservesOriginalLookFrom107dp() {
        val m = NotifCardBook.metrics(112f)
        assertEquals(NotifBand.MAX, m.band)
        assertEquals(15f, m.titleSp, 0.001f)
        assertEquals(13f, m.bodySp, 0.001f)
        assertEquals(46f, m.iconDp, 0.001f)
        assertEquals(14f, m.paddingDp, 0.001f)
        assertEquals(2, m.bodyMaxLines)
        // 106dp 는 큼직 밴드(원래 크기 15sp 는 아직 안 들어감)
        assertEquals(NotifBand.LARGE, NotifCardBook.metrics(106f).band)
    }

    // ---------- 잘림 없음 자동 검증 ----------

    @Test
    fun metricsNeverRequireMoreThanCardHeight_standardFontScale() {
        for (h in 52..112) {
            val m = NotifCardBook.metrics(h.toFloat(), 1f)
            assertTrue("height=$h required=${m.requiredHeightDp}", m.requiredHeightDp <= h + 0.0001f)
        }
    }

    @Test
    fun metricsNeverRequireMoreThanCardHeight_largeFontScales() {
        for (k in listOf(1.15f, 1.3f, 1.5f)) {
            for (h in 52..112) {
                val m = NotifCardBook.metrics(h.toFloat(), k)
                assertTrue("k=$k height=$h required=${m.requiredHeightDp}", m.requiredHeightDp <= h + 0.0001f)
            }
        }
    }

    @Test
    fun fontScaleAdaptation_dropsToOneLineBeforeShrinkingText() {
        // 112dp: 표준 글자에선 2줄, 1.3배에선 1줄로 낮춰 번짐 없이 맞춤
        assertEquals(2, NotifCardBook.metrics(112f, 1.0f).bodyMaxLines)
        val big = NotifCardBook.metrics(112f, 1.3f)
        assertEquals(1, big.bodyMaxLines)
        assertEquals(1f, big.shrink, 0.001f)
        // 80dp @1.3: 이미 1줄(보통 밴드) → 추가로 줄이지 않고 1줄 유지
        assertEquals(1, NotifCardBook.metrics(80f, 1.3f).bodyMaxLines)
        // 52dp @1.3: 1줄로도 넘쳐 글자만 비례 축소
        val tiny = NotifCardBook.metrics(52f, 1.3f)
        assertTrue(tiny.shrink < 1f && tiny.shrink >= 0.6f)
        assertTrue(tiny.titleSp < 12f)
        assertTrue(tiny.requiredHeightDp <= 52f)
    }

    // ---------- 프리셋 3종 ----------

    @Test
    fun presets_mapToRequiredValues() {
        assertEquals(58f, NotifSizePreset.SLIM.heightDp, 0.001f)
        assertEquals(88, NotifSizePreset.SLIM.widthPct)
        assertEquals(0.8f, NotifSizePreset.SLIM.borderDp, 0.001f)
        assertEquals(80f, NotifSizePreset.DEFAULT.heightDp, 0.001f)
        assertEquals(92, NotifSizePreset.DEFAULT.widthPct)
        assertEquals(1.0f, NotifSizePreset.DEFAULT.borderDp, 0.001f)
        assertEquals(98f, NotifSizePreset.LARGE.heightDp, 0.001f)
        assertEquals(95, NotifSizePreset.LARGE.widthPct)
        assertEquals(2.0f, NotifSizePreset.LARGE.borderDp, 0.001f)
        assertEquals(3, NotifSizePreset.entries.size)
    }

    @Test
    fun presetMatching_reflectsCurrentValues() {
        // 앱 기본값(80dp·92%·1.0dp)은 "기본" 프리셋과 일치
        assertEquals(
            NotifSizePreset.DEFAULT,
            NotifSizePreset.match(NotifCardBook.DEFAULT_HEIGHT_DP, NotifCardBook.DEFAULT_WIDTH_PCT, PillBorderBook.DEFAULT_DP)
        )
        assertEquals(NotifSizePreset.SLIM, NotifSizePreset.match(58f, 88, 0.8f))
        assertEquals(NotifSizePreset.LARGE, NotifSizePreset.match(98f, 95, 2.0f))
        // 하나라도 다르면 직접 조절(null)
        assertNull(NotifSizePreset.match(80f, 92, 1.1f))
        assertNull(NotifSizePreset.match(81f, 92, 1.0f))
        assertNull(NotifSizePreset.match(80f, 90, 1.0f))
        assertEquals(NotifSizePreset.SLIM, NotifSizePreset.fromKey("slim"))
        assertEquals(NotifSizePreset.DEFAULT, NotifSizePreset.fromKey("DEFAULT"))
        assertNull(NotifSizePreset.fromKey("NOPE"))
    }

    // ---------- 폭 계산 · 반지름 클램프 ----------

    @Test
    fun cardWidth_isMinOfPercentAndExistingSafeMax() {
        // 1080px 화면, 92% = 993.6px, 기존 안전 최대 1000px → 993.6px
        assertEquals(993.6f, NotifCardBook.cardWidthPx(1080f, 92, 1000f), 0.01f)
        // 기존 안전 최대가 더 좁으면 그 값 유지(여백·엣지 상한 침범 안 함)
        assertEquals(600f, NotifCardBook.cardWidthPx(1080f, 92, 600f), 0.01f)
        // 범위 밖 %는 클램프 후 계산 (150% → 96% = 960px, 10% → 68% = 680px)
        assertEquals(960f, NotifCardBook.cardWidthPx(1000f, 150, 2000f), 0.01f)
        assertEquals(680f, NotifCardBook.cardWidthPx(1000f, 10, 2000f), 0.01f)
    }

    @Test
    fun effectiveRadius_neverExceedsHalfHeight() {
        // 52dp 초슬림에서 기존 28dp 반지름은 26dp 로 클램프
        assertEquals(26f, NotifCardBook.effectiveRadiusDp(52f, 28f), 0.001f)
        // 80dp 이상에서는 반지름 그대로
        assertEquals(28f, NotifCardBook.effectiveRadiusDp(80f, 28f), 0.001f)
        // 음수 방어
        assertEquals(0f, NotifCardBook.effectiveRadiusDp(80f, -4f), 0.001f)
        // 30% 모서리 둥글기(28*0.3=8.4dp)는 그대로
        assertEquals(8.4f, NotifCardBook.effectiveRadiusDp(52f, 8.4f), 0.001f)
    }

    @Test
    fun everyPreset_fitsItsOwnHeightWithMargins() {
        for (p in NotifSizePreset.entries) {
            val m = NotifCardBook.metrics(p.heightDp)
            assertNotNull(m)
            assertTrue("preset=${p.key} required=${m.requiredHeightDp} > ${p.heightDp}", m.requiredHeightDp <= p.heightDp)
            assertEquals(p.key, p.key.uppercase())
        }
    }
}
