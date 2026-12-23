package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.8: 스마트 감지 센서 (Auto-Peek) 정책 단위 테스트 (순수 Kotlin).
 * - 노출 시간/완충 기준 클램프, 저전력 max(8, N+3)
 * - 충전 이벤트: 꽂기·10% 단위(다단계 포함)·완충 첫 도달·저전력 1회성
 * - 음악: 재생 시작/곡 변경만 트리거, 같은 곡 재생 중엔 무시
 * - 고정(pinned): 타이머(alwaysShow)·통화, autoPeekHidden, 깨우기 존 사각형
 */
class AutoPeekPolicyTest {

    // ---------- 클램프 · 기본값 ----------

    @Test
    fun defaultsAndRangeConstants_matchConfirmedSpec() {
        assertEquals(5, AutoPeekBook.DEFAULT_TIMEOUT_SEC)
        assertEquals(3, AutoPeekBook.MIN_TIMEOUT_SEC)
        assertEquals(10, AutoPeekBook.MAX_TIMEOUT_SEC)
        assertEquals(95, AutoPeekBook.DEFAULT_FULL_CHARGE_PCT)
        assertEquals(80, AutoPeekBook.MIN_FULL_CHARGE_PCT)
        assertEquals(100, AutoPeekBook.MAX_FULL_CHARGE_PCT)
        assertEquals(20, AutoPeekBook.LOW_BATTERY_PCT)
        assertEquals(96f, AutoPeekBook.WAKE_MIN_WIDTH_DP, 0.001f)
        assertEquals(24f, AutoPeekBook.WAKE_MIN_HEIGHT_DP, 0.001f)
    }

    @Test
    fun clampTimeout_bounds() {
        assertEquals(3, AutoPeekBook.clampTimeout(0))
        assertEquals(3, AutoPeekBook.clampTimeout(2))
        assertEquals(5, AutoPeekBook.clampTimeout(5))
        assertEquals(10, AutoPeekBook.clampTimeout(10))
        assertEquals(10, AutoPeekBook.clampTimeout(15))
        assertEquals(5000L, AutoPeekBook.timeoutMs(5))
        assertEquals(3000L, AutoPeekBook.timeoutMs(-1))
        assertEquals(10000L, AutoPeekBook.timeoutMs(99))
    }

    @Test
    fun clampFullChargePct_bounds() {
        assertEquals(80, AutoPeekBook.clampFullChargePct(50))
        assertEquals(95, AutoPeekBook.clampFullChargePct(95))
        assertEquals(100, AutoPeekBook.clampFullChargePct(120))
        assertEquals(8.0f, AutoPeekBook.lowBatteryDurationMs(0) / 1000f, 0.001f)
    }

    @Test
    fun lowBatteryDuration_isMaxOf8AndNPlus3() {
        assertEquals(8_000L, AutoPeekBook.lowBatteryDurationMs(3))
        assertEquals(8_000L, AutoPeekBook.lowBatteryDurationMs(5)) // max(8, 8)
        assertEquals(9_000L, AutoPeekBook.lowBatteryDurationMs(6))
        assertEquals(10_000L, AutoPeekBook.lowBatteryDurationMs(7))
        assertEquals(13_000L, AutoPeekBook.lowBatteryDurationMs(10))
    }

    // ---------- 충전 ----------

    @Test
    fun stepsCrossed_coversTenPercentStepsAndJumps() {
        assertEquals(listOf(50, 60, 70), AutoPeekBook.stepsCrossed(45, 72))
        assertEquals(listOf(90), AutoPeekBook.stepsCrossed(89, 90))
        assertEquals(listOf(90), AutoPeekBook.stepsCrossed(89, 91)) // 건너뛰어도 경계 포함
        assertEquals(listOf(20), AutoPeekBook.stepsCrossed(10, 20))
        assertTrue(AutoPeekBook.stepsCrossed(0, 5).isEmpty())
        assertTrue(AutoPeekBook.stepsCrossed(90, 99).isEmpty())
        assertTrue("100%는 완충 기준 몫", AutoPeekBook.stepsCrossed(90, 100).isEmpty())
        assertTrue(AutoPeekBook.stepsCrossed(95, 95).isEmpty())
    }

    @Test
    fun fullChargeCrossed_hitsOnceAtThreshold() {
        assertTrue(AutoPeekBook.fullChargeCrossed(94, 95, 95))
        assertFalse(AutoPeekBook.fullChargeCrossed(95, 96, 95))
        assertFalse(AutoPeekBook.fullChargeCrossed(94, 94, 95))
        assertFalse(AutoPeekBook.fullChargeCrossed(90, 94, 95))
        // 120% 는 100 으로 클램프
        assertTrue(AutoPeekBook.fullChargeCrossed(99, 100, 120))
        assertFalse(AutoPeekBook.fullChargeCrossed(100, 100, 95))
    }

    @Test
    fun chargeEvents_plugPriorityAndPlugAtFull() {
        // 꽂을 때(30%): plugged 만, step 억제
        val plug = AutoPeekBook.chargeEvents(
            wasCharging = false, charging = true, prevLevel = 30, newLevel = 30,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertTrue(plug.plugged)
        assertNull(plug.step)
        assertFalse(plug.full)
        assertFalse(plug.lowBattery)

        // 꽂을 때 이미 완충 기준 이상이면 plugged + full 동시
        val plugFull = AutoPeekBook.chargeEvents(
            wasCharging = false, charging = true, prevLevel = 96, newLevel = 96,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertTrue(plugFull.plugged)
        assertTrue(plugFull.full)
        assertNull(plugFull.step)
        assertTrue(plugFull.any)
    }

    @Test
    fun chargeEvents_stepAndFullDuringCharging() {
        // 84 → 96: 90% 단위와 95% 완충이 함께
        val both = AutoPeekBook.chargeEvents(
            wasCharging = true, charging = true, prevLevel = 84, newLevel = 96,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertFalse(both.plugged)
        assertEquals(90, both.step)
        assertTrue(both.full)

        // 94 → 95: 완충 첫 도달 (10% 단위는 90 까지라 step 없음)
        val full = AutoPeekBook.chargeEvents(
            wasCharging = true, charging = true, prevLevel = 94, newLevel = 95,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertNull(full.step)
        assertTrue(full.full)

        // 이미 완충 알림했으면 다시 안 띄움
        val again = AutoPeekBook.chargeEvents(
            wasCharging = true, charging = true, prevLevel = 95, newLevel = 96,
            fullPct = 95, fullNotified = true, lowBatteryNotified = false
        )
        assertFalse(again.full)
        assertNull(again.step)
        assertFalse(again.any)

        // 89 → 90: 90% 단위만
        val step = AutoPeekBook.chargeEvents(
            wasCharging = true, charging = true, prevLevel = 89, newLevel = 90,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertEquals(90, step.step)
        assertFalse(step.full)
    }

    @Test
    fun chargeEvents_lowBatteryOnlyOnceWhileDischarging() {
        val first = AutoPeekBook.chargeEvents(
            wasCharging = false, charging = false, prevLevel = 21, newLevel = 19,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertTrue(first.lowBattery)
        assertFalse(first.any && (first.plugged || first.full || first.step != null))

        val again = AutoPeekBook.chargeEvents(
            wasCharging = false, charging = false, prevLevel = 19, newLevel = 18,
            fullPct = 95, fullNotified = false, lowBatteryNotified = true
        )
        assertFalse(again.lowBattery)

        val above = AutoPeekBook.chargeEvents(
            wasCharging = false, charging = false, prevLevel = 22, newLevel = 21,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertFalse(above.lowBattery)

        val charging = AutoPeekBook.chargeEvents(
            wasCharging = true, charging = true, prevLevel = 16, newLevel = 15,
            fullPct = 95, fullNotified = false, lowBatteryNotified = false
        )
        assertFalse("충전 중엔 저전력 경고 없음", charging.lowBattery)
    }

    // ---------- 음악 ----------

    @Test
    fun musicKey_normalization() {
        val a = AutoPeekBook.musicKey("com.spotify.music", "  Song   Name ", "Artist")
        val b = AutoPeekBook.musicKey("COM.SPOTIFY.MUSIC", "song name", "ARTIST")
        assertEquals(a, b)
        assertEquals("com.spotify.music|song name|artist", a)
        assertTrue(a != AutoPeekBook.musicKey("com.spotify.music", "song name", "other artist"))
        assertTrue(a != AutoPeekBook.musicKey("com.other.player", "song name", "artist"))
    }

    @Test
    fun musicEvent_onlyStartOrTrackChange() {
        val k1 = AutoPeekBook.musicKey("pkg", "Song A", "Singer")
        val k2 = AutoPeekBook.musicKey("pkg", "Song B", "Singer")
        assertEquals(AutoPeekBook.MusicEvent.START, AutoPeekBook.musicEvent(false, null, true, k1))
        assertEquals(AutoPeekBook.MusicEvent.NONE, AutoPeekBook.musicEvent(true, k1, true, k1))
        assertEquals(AutoPeekBook.MusicEvent.TRACK_CHANGE, AutoPeekBook.musicEvent(true, k1, true, k2))
        assertEquals(AutoPeekBook.MusicEvent.NONE, AutoPeekBook.musicEvent(true, k1, false, k1))
        // 일시정지 → 다시 재생(같은 곡)은 시작 이벤트
        assertEquals(AutoPeekBook.MusicEvent.START, AutoPeekBook.musicEvent(false, k1, true, k1))
    }

    // ---------- 고정 · 숨김 ----------

    @Test
    fun pinnedPolicy_timerAlwaysShowAndCall() {
        assertTrue(AutoPeekBook.isTimerPinned(true, true))
        assertFalse(AutoPeekBook.isTimerPinned(true, false))
        assertFalse(AutoPeekBook.isTimerPinned(false, true))
        assertTrue(AutoPeekBook.isCallPinned(true))
        assertFalse(AutoPeekBook.isCallPinned(false))

        assertTrue(AutoPeekBook.isPinned(isTimer = true, isCall = false, alwaysShow = true))
        assertFalse(AutoPeekBook.isPinned(isTimer = true, isCall = false, alwaysShow = false))
        assertTrue(AutoPeekBook.isPinned(isTimer = false, isCall = true, alwaysShow = false))
        assertFalse("내비·전송 등 일반 알림은 고정 아님", AutoPeekBook.isPinned(isTimer = false, isCall = false, alwaysShow = true))
    }

    @Test
    fun autoPeekHidden_onlyWhenEnabledAndNotPeekingOrPinned() {
        assertFalse("auto-peek 꺼짐 → 기존 동작", AutoPeekBook.autoPeekHidden(false, false, false))
        assertTrue("켜짐 + peek 아님 + 고정 아님 → 숨김", AutoPeekBook.autoPeekHidden(true, false, false))
        assertFalse("peek 중 → 표시", AutoPeekBook.autoPeekHidden(true, true, false))
        assertFalse("타이머/통화 고정 → 표시", AutoPeekBook.autoPeekHidden(true, false, true))
        assertFalse(AutoPeekBook.autoPeekHidden(true, true, true))
    }

    // ---------- 깨우기 존 ----------

    @Test
    fun wakeZoneBox_camera_centeredMin96x24() {
        // 1080x2400, density 3.0, 상단 중앙, offsetY 8dp, 알약 132x27dp
        val box = AutoPeekBook.wakeZoneBox(
            screenW = 1080, screenH = 2400, density = 3f,
            placement = IslandPrefs.PLACEMENT_CAMERA,
            posX = 0.5f, posY = 0.62f, offsetXDp = 0, offsetYDp = 8,
            pillWidthDp = 132, pillHeightDp = 27,
            edgeWidthDp = 24, edgeLengthDp = 104, edgeMarginDp = 0
        )
        assertEquals(396, box.width)   // max(96dp=288, 132dp=396)
        assertEquals(81, box.height)   // max(24dp=72, 27dp=81)
        assertEquals(342, box.left)    // 540 - 198
        assertEquals(24, box.top)      // offsetY 24 + 81/2 - 81/2
        // 아주 얇은 알약이어도 최소 96x24dp 보장
        val tiny = AutoPeekBook.wakeZoneBox(
            screenW = 1080, screenH = 2400, density = 3f,
            placement = IslandPrefs.PLACEMENT_CAMERA,
            posX = 0.5f, posY = 0.62f, offsetXDp = 0, offsetYDp = 10,
            pillWidthDp = 80, pillHeightDp = 20,
            edgeWidthDp = 24, edgeLengthDp = 104, edgeMarginDp = 0
        )
        assertEquals(288, tiny.width)
        assertEquals(72, tiny.height)
        assertEquals(396, tiny.left)   // 540 - 144
        assertEquals(24, tiny.top)     // offsetY 30 + 60/2 - 72/2 = 24
    }

    @Test
    fun wakeZoneBox_free_centeredOnPosAndClampedToScreen() {
        val box = AutoPeekBook.wakeZoneBox(
            screenW = 1080, screenH = 2400, density = 3f,
            placement = IslandPrefs.PLACEMENT_FREE,
            posX = 0.5f, posY = 0.62f, offsetXDp = 40, offsetYDp = 40,
            pillWidthDp = 132, pillHeightDp = 27,
            edgeWidthDp = 24, edgeLengthDp = 104, edgeMarginDp = 0
        )
        // FREE 는 offset 미사용 (computeWindowXy 와 동일)
        assertEquals(396, box.width)
        assertEquals(81, box.height)
        assertEquals(342, box.left)
        assertEquals(1447, box.top) // 0.62*2400=1488 - 40.5 = 1447.5 → 1447

        val corner = AutoPeekBook.wakeZoneBox(
            screenW = 1080, screenH = 2400, density = 3f,
            placement = IslandPrefs.PLACEMENT_FREE,
            posX = 0.01f, posY = 0.0f, offsetXDp = 0, offsetYDp = 0,
            pillWidthDp = 132, pillHeightDp = 27,
            edgeWidthDp = 24, edgeLengthDp = 104, edgeMarginDp = 0
        )
        assertEquals(0, corner.left)
        assertEquals(0, corner.top)
    }

    @Test
    fun wakeZoneBox_edges_useEdgeSizeAndMargin() {
        val right = AutoPeekBook.wakeZoneBox(
            screenW = 1080, screenH = 2400, density = 3f,
            placement = IslandPrefs.PLACEMENT_EDGE_RIGHT,
            posX = 1f, posY = 0.5f, offsetXDp = 0, offsetYDp = 0,
            pillWidthDp = 132, pillHeightDp = 27,
            edgeWidthDp = 24, edgeLengthDp = 104, edgeMarginDp = 0
        )
        assertEquals(72, right.width)   // 24dp
        assertEquals(312, right.height) // 104dp
        assertEquals(1008, right.left)  // 1080 - 72
        assertEquals(1044, right.top)   // 1200 - 156

        val left = AutoPeekBook.wakeZoneBox(
            screenW = 1080, screenH = 2400, density = 3f,
            placement = IslandPrefs.PLACEMENT_EDGE_LEFT,
            posX = 0f, posY = 0.5f, offsetXDp = 0, offsetYDp = 0,
            pillWidthDp = 132, pillHeightDp = 27,
            edgeWidthDp = 12, edgeLengthDp = 20, edgeMarginDp = 4
        )
        assertEquals(72, left.width)    // 12dp → 최소 24dp=72px
        assertEquals(72, left.height)   // 20dp → 최소 24dp=72px
        assertEquals(12, left.left)     // margin 4dp
        assertEquals(1164, left.top)    // 1200 - 36
    }
}
