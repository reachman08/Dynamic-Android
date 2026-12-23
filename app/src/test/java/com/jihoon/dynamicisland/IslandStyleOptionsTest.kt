package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.6: 모양 프리셋(BUBBLE 말풍선 포함) · 모서리 둥글기 매핑 · 테두리 두께 · 확장 애니메이션 5종 단위 테스트.
 */
class IslandStyleOptionsTest {

    // ---------- 모양 프리셋 ----------

    @Test
    fun shapePresets_mapToCornerPct() {
        assertEquals(100, PillShapeStyle.PILL.cornerPct)
        assertEquals(55, PillShapeStyle.SQUIRCLE.cornerPct)
        assertEquals(0, PillShapeStyle.RECT.cornerPct)
        assertEquals(35, PillShapeStyle.SOFT_CARD.cornerPct)
        assertEquals(45, PillShapeStyle.BUBBLE.cornerPct)
        assertEquals(null, PillShapeStyle.CUSTOM.cornerPct)
    }

    @Test
    fun cornerPctToShape_mapsPresetsElseCustom() {
        assertEquals(PillShapeStyle.PILL, PillShapeStyle.fromCornerPct(100))
        assertEquals(PillShapeStyle.SQUIRCLE, PillShapeStyle.fromCornerPct(55))
        assertEquals(PillShapeStyle.RECT, PillShapeStyle.fromCornerPct(0))
        assertEquals(PillShapeStyle.SOFT_CARD, PillShapeStyle.fromCornerPct(35))
        assertEquals(PillShapeStyle.BUBBLE, PillShapeStyle.fromCornerPct(45))
        assertEquals(PillShapeStyle.CUSTOM, PillShapeStyle.fromCornerPct(72))
    }

    @Test
    fun shapeFromKey_handlesBubbleAndUnknown() {
        assertEquals(PillShapeStyle.BUBBLE, PillShapeStyle.fromKey("BUBBLE"))
        assertEquals(PillShapeStyle.BUBBLE, PillShapeStyle.fromKey("bubble"))
        assertEquals(PillShapeStyle.PILL, PillShapeStyle.fromKey(null))
        assertEquals(PillShapeStyle.PILL, PillShapeStyle.fromKey("NOPE"))
    }

    // ---------- 테두리 두께 (v1.3.7: 강조 테두리 1.8배 제거 → 1:1) ----------

    @Test
    fun borderWidth_clampsAndAppliesHonestOneToOne() {
        assertEquals(0f, PillBorderBook.strokeDp(0f, false), 0.001f)
        assertEquals(0f, PillBorderBook.strokeDp(-2f, true), 0.001f)
        assertEquals(1.1f, PillBorderBook.strokeDp(1.1f, false), 0.001f)
        // v1.3.7: 예전 1.98f(1.8배)가 아니라 설정값 그대로 1.1dp
        assertEquals(1.1f, PillBorderBook.strokeDp(1.1f, true), 0.001f)
        assertEquals(0.8f, PillBorderBook.strokeDp(0.8f, true), 0.001f)
        assertEquals(0f, PillBorderBook.strokeDp(0f, true), 0.001f)
        assertEquals(6f, PillBorderBook.strokeDp(99f, false), 0.001f)
        assertEquals(6f, PillBorderBook.strokeDp(99f, true), 0.001f)
        assertEquals(6f, PillBorderBook.clamp(99f), 0.001f)
        assertEquals(1.0f, PillBorderBook.DEFAULT_DP, 0.001f)
    }

    // ---------- 말풍선 꼬리 기하 ----------

    @Test
    fun bubbleTail_fitsAvailableSpaceBelowAndPillHeight() {
        // 아래 여백 12dp(≈33px)면 요청 7dp(≈19px) 그대로
        assertEquals(19f, SpeechBubbleGeometry.tailHeight(33f, 81f, 19f), 0.001f)
        // 아래 여백이 3dp(≈8px) 뿐이면 그만큼만
        assertEquals(8f, SpeechBubbleGeometry.tailHeight(8f, 81f, 19f), 0.001f)
        // 아래 여백이 0이면 꼬리 없음
        assertEquals(0f, SpeechBubbleGeometry.tailHeight(-5f, 81f, 19f), 0.001f)
        // 알약 높이의 45% 를 넘지 않음 (매우 얇은 알약)
        assertEquals(4.5f, SpeechBubbleGeometry.tailHeight(50f, 10f, 19f), 0.001f)
    }

    @Test
    fun bubbleTail_halfWidth_staysInsideBottomStraightSpan() {
        // 넓은 알약: 최대 반폭 10dp(≈27px) 허용
        assertEquals(27f, SpeechBubbleGeometry.tailHalfWidth(300f, 20f, 27f, 10f), 0.001f)
        // 아랫변 직선 구간이 좁으면 그 안으로 제한 (w=70, r=25 → 직선 20, 여유 10 → 반폭 5)
        val half = SpeechBubbleGeometry.tailHalfWidth(70f, 25f, 27f, 10f)
        assertEquals(5f, half, 0.001f)
        // 완전 타원(2*r == w)이면 직선 구간이 없어 꼬리 반폭 0
        assertEquals(0f, SpeechBubbleGeometry.tailHalfWidth(50f, 25f, 27f, 10f), 0.001f)
    }

    // ---------- 확장 애니메이션 5종 ----------

    @Test
    fun allFiveExpandStyles_haveDistinctSpecs() {
        val styles = ExpandAnimStyle.entries
        assertEquals(5, styles.size)
        val specs = styles.map { ExpandAnimStyleBook.spec(it) }
        // 모든 스타일이 서로 다른 파라미터 조합
        assertEquals(5, specs.toSet().size)
        // 기본 SPRING 은 프로필 기본 overshoot 사용(기존 동작)
        assertEquals(-1f, ExpandAnimStyleBook.spec(ExpandAnimStyle.SPRING).tension, 0.001f)
        // BOUNCE 는 강한 오버슈트
        assertTrue(ExpandAnimStyleBook.spec(ExpandAnimStyle.BOUNCE).tension > 1.5f)
        // GLIDE 는 오버슈트 없음 + 커브 4점
        assertEquals(0f, ExpandAnimStyleBook.spec(ExpandAnimStyle.GLIDE).tension, 0.001f)
        assertEquals(4, ExpandAnimStyleBook.spec(ExpandAnimStyle.GLIDE).curve.size)
    }

    @Test
    fun glide_isSmooth_noOvershoot() {
        for (t in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val w = ExpandAnimStyleBook.widthProgress(ExpandAnimStyle.GLIDE, t)
            assertTrue("GLIDE width must stay in 0..1", w in 0f..1f)
            assertEquals(1f, ExpandAnimStyleBook.zoomFactor(ExpandAnimStyle.GLIDE, t), 0.0001f)
        }
        assertEquals(0f, ExpandAnimStyleBook.glowStrength(ExpandAnimStyle.GLIDE, 0.2f), 0.0001f)
    }

    @Test
    fun unfold_expandsHeightBeforeWidth() {
        // t=0.2: 높이는 이미 절반 넘게 자랐고 폭은 아직 시작 전(0)
        assertEquals(0f, ExpandAnimStyleBook.widthProgress(ExpandAnimStyle.UNFOLD, 0.2f), 0.0001f)
        assertTrue(ExpandAnimStyleBook.heightProgress(ExpandAnimStyle.UNFOLD, 0.2f) > 0.3f)
        // t=0.28 에서 폭 시작, t=1 에서 둘 다 1
        assertEquals(0f, ExpandAnimStyleBook.widthProgress(ExpandAnimStyle.UNFOLD, 0.28f), 0.0001f)
        assertTrue(ExpandAnimStyleBook.widthProgress(ExpandAnimStyle.UNFOLD, 0.6f) > 0.3f)
        assertEquals(1f, ExpandAnimStyleBook.widthProgress(ExpandAnimStyle.UNFOLD, 1f), 0.0001f)
        assertEquals(1f, ExpandAnimStyleBook.heightProgress(ExpandAnimStyle.UNFOLD, 1f), 0.0001f)
        // UNFOLD 는 줌/글로우 없음
        assertEquals(1f, ExpandAnimStyleBook.zoomFactor(ExpandAnimStyle.UNFOLD, 0.5f), 0.0001f)
    }

    @Test
    fun glowZoom_scalesFrom090AndFadesGlow() {
        assertEquals(0.9f, ExpandAnimStyleBook.zoomFactor(ExpandAnimStyle.GLOW_ZOOM, 0f), 0.001f)
        assertEquals(1f, ExpandAnimStyleBook.zoomFactor(ExpandAnimStyle.GLOW_ZOOM, 1f), 0.001f)
        assertEquals(0.9f, ExpandAnimStyleBook.spec(ExpandAnimStyle.GLOW_ZOOM).zoomFrom, 0.001f)
        assertEquals(1f, ExpandAnimStyleBook.glowStrength(ExpandAnimStyle.GLOW_ZOOM, 0f), 0.001f)
        assertEquals(0f, ExpandAnimStyleBook.glowStrength(ExpandAnimStyle.GLOW_ZOOM, 1f), 0.001f)
        assertTrue(ExpandAnimStyleBook.spec(ExpandAnimStyle.GLOW_ZOOM).glowBoost)
        assertFalse(ExpandAnimStyleBook.spec(ExpandAnimStyle.SPRING).glowBoost)
    }

    @Test
    fun expandAnimStyle_fromKey_defaultsToSpring() {
        assertEquals(ExpandAnimStyle.SPRING, ExpandAnimStyle.fromKey(null))
        assertEquals(ExpandAnimStyle.SPRING, ExpandAnimStyle.fromKey("?"))
        assertEquals(ExpandAnimStyle.UNFOLD, ExpandAnimStyle.fromKey("UNFOLD"))
        assertEquals(ExpandAnimStyle.GLOW_ZOOM, ExpandAnimStyle.fromKey("glow_zoom"))
    }
}
