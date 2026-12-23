package com.jihoon.dynamicisland

/**
 * v1.3.8: 스마트 감지 센서 (Auto-Peek) 순수 정책 (Android import 없음 — JVM 단위 테스트 대상).
 *
 * 평소에는 숨어 있다가 아래 감지 순간에만 N초(3~10, 기본 5) 등장하고 조작 중엔 타이머를 멈췄다가
 * 손을 떼면 다시 N초 뒤 숨깁니다.
 *  - 알림 / 앱 전환 / 음악 시작·곡 변경 / 충전(꽂기·10% 단위·완충 기준·저전력) / 타이머(고정) / 깨우기 존
 *
 * 정책 근거(3자 의논 discussion.md):
 *  - pinned = (TIMER && alwaysShow) || CALL — 통화는 안전상 항상 표시, 내비/전송은 갱신 때마다 재등장.
 *  - 저전력 지속 시간 = max(8, N+3)초.
 *  - 충전 이벤트 우선순위: plugged > step > full > lowBattery, 꽂을 때 이미 완충이면 plug+full 동시.
 *  - 음악은 재생 시작(false→true) 또는 곡 키(패키지|제목|아티스트) 변경만 트리거.
 */
object AutoPeekBook {

    const val MIN_TIMEOUT_SEC = 3
    const val MAX_TIMEOUT_SEC = 10
    const val DEFAULT_TIMEOUT_SEC = 5

    const val MIN_FULL_CHARGE_PCT = 80
    const val MAX_FULL_CHARGE_PCT = 100
    const val DEFAULT_FULL_CHARGE_PCT = 95

    /** 저전력 경고 기준 (%) */
    const val LOW_BATTERY_PCT = 20
    /** 저전력 경고 최소 표시 시간(초) */
    const val LOW_BATTERY_MIN_SEC = 8
    /** 저전력 경고 추가 시간(초) — max(8, N+3) */
    const val LOW_BATTERY_EXTRA_SEC = 3
    /** 충전 10% 단위 */
    const val CHARGE_STEP_PCT = 10

    /** 깨우기 존 최소 크기(dp) — 엄지 터치 인체공학 기준 */
    const val WAKE_MIN_WIDTH_DP = 96f
    const val WAKE_MIN_HEIGHT_DP = 24f

    fun clampTimeout(sec: Int): Int = sec.coerceIn(MIN_TIMEOUT_SEC, MAX_TIMEOUT_SEC)

    fun clampFullChargePct(pct: Int): Int = pct.coerceIn(MIN_FULL_CHARGE_PCT, MAX_FULL_CHARGE_PCT)

    /** 노출 시간(ms) */
    fun timeoutMs(sec: Int): Long = clampTimeout(sec) * 1000L

    /** 저전력(≤20%) 경고 표시 시간(ms) = max(8, N+3)초 */
    fun lowBatteryDurationMs(sec: Int): Long =
        maxOf(LOW_BATTERY_MIN_SEC, clampTimeout(sec) + LOW_BATTERY_EXTRA_SEC) * 1000L

    /** prevLevel → newLevel 로 건너뛴 10% 단위(10..90) 목록. 89→91처럼 건너뛰어도 90을 포함. */
    fun stepsCrossed(prevLevel: Int, newLevel: Int): List<Int> {
        if (newLevel <= prevLevel) return emptyList()
        val out = ArrayList<Int>(2)
        var step = CHARGE_STEP_PCT
        while (step < 100) {
            if (prevLevel < step && newLevel >= step) out.add(step)
            step += CHARGE_STEP_PCT
        }
        return out
    }

    /** 완충 기준을 이번 변화에서 처음 넘었는지 */
    fun fullChargeCrossed(prevLevel: Int, newLevel: Int, fullPct: Int): Boolean {
        val f = clampFullChargePct(fullPct)
        return newLevel >= f && prevLevel < f
    }

    data class ChargeEvents(
        val plugged: Boolean,
        val step: Int?,
        val full: Boolean,
        val lowBattery: Boolean
    ) {
        val any: Boolean get() = plugged || step != null || full || lowBattery
    }

    /**
     * 배터리 변화 1건에서 Auto-Peek 충전 이벤트를 계산합니다.
     * - 충전 중: plugged(꽂음) > step(가장 높은 10% 단위) > full(완충 첫 도달) 순.
     *   꽂는 순간엔 step을 억제하고, 꽂을 때 이미 완충 기준 이상이면 plugged와 full을 함께 냅니다.
     * - 비충전: 1회성 lowBattery(≤20%, 아직 알리지 않음).
     */
    fun chargeEvents(
        wasCharging: Boolean,
        charging: Boolean,
        prevLevel: Int,
        newLevel: Int,
        fullPct: Int,
        fullNotified: Boolean,
        lowBatteryNotified: Boolean
    ): ChargeEvents {
        if (!charging) {
            val low = newLevel in 1..LOW_BATTERY_PCT && !lowBatteryNotified
            return ChargeEvents(plugged = false, step = null, full = false, lowBattery = low)
        }
        val f = clampFullChargePct(fullPct)
        val plugged = !wasCharging
        val step = if (!plugged) stepsCrossed(prevLevel, newLevel).lastOrNull() else null
        val full = !fullNotified && newLevel >= f && (plugged || fullChargeCrossed(prevLevel, newLevel, f))
        return ChargeEvents(plugged = plugged, step = step, full = full, lowBattery = false)
    }

    // ---------------------------------------------------------------- 음악

    enum class MusicEvent { NONE, START, TRACK_CHANGE }

    /** 곡 동일 판정 키: 패키지|제목|아티스트 (공백 축약·소문자·트림) */
    fun musicKey(pkg: String, title: String, artist: String): String {
        fun norm(s: String): String = s.trim().lowercase().replace(Regex("\\s+"), " ")
        return norm(pkg) + "|" + norm(title) + "|" + norm(artist)
    }

    /**
     * 음악 이벤트 판정.
     * - 재생 중이 아니면 NONE (일시정지로는 띄우지 않음)
     * - 재생 시작(false→true) = START
     * - 재생 중 곡 키 변경 = TRACK_CHANGE
     * - 재생 중 같은 곡 = NONE (재생 중 아무 변화 없으면 숨김 유지)
     */
    fun musicEvent(wasPlaying: Boolean, lastKey: String?, playing: Boolean, key: String): MusicEvent = when {
        !playing -> MusicEvent.NONE
        !wasPlaying -> MusicEvent.START
        lastKey != null && key != lastKey -> MusicEvent.TRACK_CHANGE
        else -> MusicEvent.NONE
    }

    // ------------------------------------------------------------ 고정/숨김

    fun isTimerPinned(isTimer: Boolean, alwaysShow: Boolean): Boolean = isTimer && alwaysShow

    fun isCallPinned(isCall: Boolean): Boolean = isCall

    fun isPinned(isTimer: Boolean, isCall: Boolean, alwaysShow: Boolean): Boolean =
        isTimerPinned(isTimer, alwaysShow) || isCallPinned(isCall)

    /** auto-peek 모드에서 숨김을 강제해야 하는지 (peek 중도 아니고 고정 표시도 아님) */
    fun autoPeekHidden(autoPeekEnabled: Boolean, peekActive: Boolean, pinned: Boolean): Boolean =
        autoPeekEnabled && !peekActive && !pinned

    // ------------------------------------------------------------ 깨우기 존

    data class Box(val left: Int, val top: Int, val width: Int, val height: Int)

    /**
     * 숨겨져 있을 때 탭하면 즉시 소환되는 투명 깨우기 영역(px).
     * - 최소 96×24dp, 아일랜드 앵커(computeWindowXy 와 같은 중심)에 맞추고 화면 안으로 클램프.
     * - CAMERA: 상단 중앙, top = offsetY + 알약높이/2 중심.
     * - FREE: posX/posY 중심 (offset 미사용 — computeWindowXy 와 동일).
     * - EDGE: 세로 패널 자리(posY 중심, edgeMargin 만큼 가장자리에서 띄움).
     */
    fun wakeZoneBox(
        screenW: Int,
        screenH: Int,
        density: Float,
        placement: Int,
        posX: Float,
        posY: Float,
        offsetXDp: Int,
        offsetYDp: Int,
        pillWidthDp: Int,
        pillHeightDp: Int,
        edgeWidthDp: Int,
        edgeLengthDp: Int,
        edgeMarginDp: Int
    ): Box {
        fun px(dp: Float): Int = (dp * density + 0.5f).toInt()
        val minW = px(WAKE_MIN_WIDTH_DP).coerceAtLeast(1)
        val minH = px(WAKE_MIN_HEIGHT_DP).coerceAtLeast(1)
        var w: Int
        var h: Int
        var left: Int
        var top: Int
        when (placement) {
            IslandPrefs.PLACEMENT_FREE -> {
                w = maxOf(minW, px(pillWidthDp.toFloat()))
                h = maxOf(minH, px(pillHeightDp.toFloat()))
                left = (posX * screenW - w / 2f).toInt()
                top = (posY * screenH - h / 2f).toInt()
            }
            IslandPrefs.PLACEMENT_EDGE_LEFT, IslandPrefs.PLACEMENT_EDGE_RIGHT -> {
                w = maxOf(px(24f), px(edgeWidthDp.toFloat()))
                h = maxOf(minH, px(edgeLengthDp.toFloat()))
                left = if (placement == IslandPrefs.PLACEMENT_EDGE_LEFT) px(edgeMarginDp.toFloat())
                else screenW - w - px(edgeMarginDp.toFloat())
                top = (posY * screenH - h / 2f).toInt()
            }
            else -> { // CAMERA
                val pw = px(pillWidthDp.toFloat())
                val ph = px(pillHeightDp.toFloat())
                w = maxOf(minW, pw)
                h = maxOf(minH, ph)
                val cx = screenW / 2f + px(offsetXDp.toFloat())
                val cy = px(offsetYDp.toFloat()) + ph / 2f
                left = (cx - w / 2f).toInt()
                top = (cy - h / 2f).toInt()
            }
        }
        left = left.coerceIn(0, maxOf(0, screenW - w))
        top = top.coerceIn(0, maxOf(0, screenH - h))
        return Box(left, top, w, h)
    }
}
