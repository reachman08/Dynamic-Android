package com.jihoon.dynamicisland

import android.content.Context
import android.content.SharedPreferences

/**
 * 다이나믹 아일랜드 알약의 위치·크기·숨김·자유 배치·영상 숨김 설정을 저장합니다.
 * 위치/크기 값의 단위는 dp, 자유 배치 위치는 화면 비율(0.0~1.0)입니다.
 */
class IslandPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 좌우 오프셋 (카메라 모드에서 화면 중앙 기준, 음수 = 왼쪽) */
    var offsetXDp: Int
        get() = prefs.getInt(KEY_OFFSET_X, DEFAULT_OFFSET_X).coerceIn(MIN_OFFSET_X, MAX_OFFSET_X)
        set(value) = prefs.edit().putInt(KEY_OFFSET_X, value.coerceIn(MIN_OFFSET_X, MAX_OFFSET_X)).apply()

    /** 위아래 오프셋 (카메라 모드에서 화면 맨 위 기준) */
    var offsetYDp: Int
        get() = prefs.getInt(KEY_OFFSET_Y, DEFAULT_OFFSET_Y).coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y)
        set(value) = prefs.edit().putInt(KEY_OFFSET_Y, value.coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y)).apply()

    /** 알약 기본 너비 (스케일 적용 전) */
    var pillWidthDp: Int
        get() = prefs.getInt(KEY_PILL_WIDTH, DEFAULT_PILL_WIDTH).coerceIn(MIN_PILL_WIDTH, MAX_PILL_WIDTH)
        set(value) = prefs.edit().putInt(KEY_PILL_WIDTH, value.coerceIn(MIN_PILL_WIDTH, MAX_PILL_WIDTH)).apply()

    /** 알약 두께(높이, v1.3.0 기본 27dp 로 슬림화) */
    var pillHeightDp: Int
        get() = prefs.getInt(KEY_PILL_HEIGHT, DEFAULT_PILL_HEIGHT).coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT)
        set(value) = prefs.edit().putInt(KEY_PILL_HEIGHT, value.coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT)).apply()

    /** 크기(너비) 스케일 % (70~150, 기본 100) */
    var pillScalePct: Int
        get() = prefs.getInt(KEY_PILL_SCALE, DEFAULT_PILL_SCALE).coerceIn(MIN_PILL_SCALE, MAX_PILL_SCALE)
        set(value) = prefs.edit().putInt(KEY_PILL_SCALE, value.coerceIn(MIN_PILL_SCALE, MAX_PILL_SCALE)).apply()

    /** 실제 컴팩트 알약 너비(dp) = 기본 너비 × 스케일 */
    val effectivePillWidthDp: Int
        get() = (pillWidthDp * pillScalePct / 100f).toInt().coerceIn(MIN_EFFECTIVE_PILL_WIDTH, MAX_EFFECTIVE_PILL_WIDTH)

    // ---------------------------------------------------------------- v1.3.0 자유 배치

    /** 배치 모드: 0 카메라(상단 펀치홀), 1 자유(FREE), 2 왼쪽 엣지, 3 오른쪽 엣지 */
    var placement: Int
        get() = prefs.getInt(KEY_PLACEMENT, PLACEMENT_CAMERA).coerceIn(PLACEMENT_CAMERA, PLACEMENT_EDGE_RIGHT)
        set(value) = prefs.edit().putInt(KEY_PLACEMENT, value.coerceIn(PLACEMENT_CAMERA, PLACEMENT_EDGE_RIGHT)).apply()

    /** 자유 배치 가로 중심 비율 0.0~1.0 */
    var posXRatio: Float
        get() = prefs.getFloat(KEY_POS_X, DEFAULT_POS_X).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_POS_X, value.coerceIn(0f, 1f)).apply()

    /** 자유 배치 세로 중심 비율 0.0~1.0 */
    var posYRatio: Float
        get() = prefs.getFloat(KEY_POS_Y, DEFAULT_POS_Y).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_POS_Y, value.coerceIn(0f, 1f)).apply()

    /** 길게 눌러 드래그 이동 (기본 ON) */
    var dragToMove: Boolean
        get() = prefs.getBoolean(KEY_DRAG_TO_MOVE, true)
        set(value) = prefs.edit().putBoolean(KEY_DRAG_TO_MOVE, value).apply()

    /** 손을 뗄 때 가장자리 가까우면 가장자리 세로 패널로 스냅 (기본 OFF) */
    var snapToEdge: Boolean
        get() = prefs.getBoolean(KEY_SNAP_TO_EDGE, false)
        set(value) = prefs.edit().putBoolean(KEY_SNAP_TO_EDGE, value).apply()

    /** 방향 모드: 0 자동, 1 가로 알약, 2 세로 엣지 패널 */
    var panelOrientation: Int
        get() = prefs.getInt(KEY_PANEL_ORIENTATION, ORIENT_AUTO).coerceIn(ORIENT_AUTO, ORIENT_VERTICAL)
        set(value) = prefs.edit().putInt(KEY_PANEL_ORIENTATION, value.coerceIn(ORIENT_AUTO, ORIENT_VERTICAL)).apply()

    /** 실제 세로 패널 모드인지 (자동이면 가장자리 배치일 때 세로) */
    val isVerticalOrientation: Boolean
        get() = when (panelOrientation) {
            ORIENT_VERTICAL -> true
            ORIENT_HORIZONTAL -> false
            else -> placement == PLACEMENT_EDGE_LEFT || placement == PLACEMENT_EDGE_RIGHT
        }

    // ---------------------------------------------------------------- v1.3.1 엣지 패널 자유 조절

    /** v1.3.1: 세로 엣지 패널 폭 dp (12~56, 기본 24). v1.3.0 의 고정 상수 24dp 해제. */
    var edgeWidthDp: Int
        get() = prefs.getInt(KEY_EDGE_WIDTH, DEFAULT_EDGE_WIDTH).coerceIn(MIN_EDGE_WIDTH, MAX_EDGE_WIDTH)
        set(value) = prefs.edit().putInt(KEY_EDGE_WIDTH, value.coerceIn(MIN_EDGE_WIDTH, MAX_EDGE_WIDTH)).apply()

    /** v1.3.1: 세로 엣지 패널 길이 dp (60~260, 기본 104). v1.3.0 의 고정 상수 104dp 해제. */
    var edgeLengthDp: Int
        get() = prefs.getInt(KEY_EDGE_LENGTH, DEFAULT_EDGE_LENGTH).coerceIn(MIN_EDGE_LENGTH, MAX_EDGE_LENGTH)
        set(value) = prefs.edit().putInt(KEY_EDGE_LENGTH, value.coerceIn(MIN_EDGE_LENGTH, MAX_EDGE_LENGTH)).apply()

    /** v1.3.1: 엣지 패널과 화면 가장자리 사이 여백 dp (0~24, 기본 0). */
    var edgeMarginDp: Int
        get() = prefs.getInt(KEY_EDGE_MARGIN, DEFAULT_EDGE_MARGIN).coerceIn(MIN_EDGE_MARGIN, MAX_EDGE_MARGIN)
        set(value) = prefs.edit().putInt(KEY_EDGE_MARGIN, value.coerceIn(MIN_EDGE_MARGIN, MAX_EDGE_MARGIN)).apply()

    /** v1.3.1: 모서리 둥글기 % (0~100, 기본 100 = 완전 알약 / 0 = 직각). 가로 알약·확장 알림창·세로 엣지 공통. */
    var cornerRadiusPct: Int
        get() = prefs.getInt(KEY_CORNER_PCT, DEFAULT_CORNER_PCT).coerceIn(MIN_CORNER_PCT, MAX_CORNER_PCT)
        set(value) {
            val v = value.coerceIn(MIN_CORNER_PCT, MAX_CORNER_PCT)
            // v1.3.6: 슬라이더로 직접 바꾸면 모양 프리셋을 자동으로 CUSTOM 전환 (프리셋 값과 정확히 같으면 해당 프리셋)
            prefs.edit()
                .putInt(KEY_CORNER_PCT, v)
                .putString(KEY_PILL_SHAPE, PillShapeStyle.fromCornerPct(v).key)
                .apply()
        }

    // ---------------------------------------------------------------- v1.3.6 모양 · 테두리 · 확장 애니메이션

    /** v1.3.6: 알약 모양 프리셋 (PILL/SQUIRCLE/RECT/SOFT_CARD/CUSTOM). 프리셋을 고르면 corner_radius_pct 도 함께 매핑됩니다. */
    var pillShapeStyle: PillShapeStyle
        get() = PillShapeStyle.fromKey(prefs.getString(KEY_PILL_SHAPE, null)).let { s ->
            if (s == PillShapeStyle.CUSTOM) PillShapeStyle.fromCornerPct(cornerRadiusPct) else s
        }
        set(value) {
            val edit = prefs.edit().putString(KEY_PILL_SHAPE, value.key)
            val pct = value.cornerPct
            if (pct != null) edit.putInt(KEY_CORNER_PCT, pct.coerceIn(MIN_CORNER_PCT, MAX_CORNER_PCT))
            edit.apply()
        }

    /** v1.3.6: 알약·확장 창 테두리 두께 dp (0~6, 기본 1.1dp). 0이면 테두리를 그리지 않음. */
    var pillBorderWidthDp: Float
        get() = prefs.getFloat(KEY_PILL_BORDER, PillBorderBook.DEFAULT_DP)
            .coerceIn(PillBorderBook.MIN_DP, PillBorderBook.MAX_DP)
        set(value) = prefs.edit().putFloat(KEY_PILL_BORDER, PillBorderBook.clamp(value)).apply()

    /** v1.3.6: 알림/카드 확장 애니메이션 스타일 (기본 SPRING = 기존 탄성 확장) */
    var expandAnimStyle: ExpandAnimStyle
        get() = ExpandAnimStyle.fromKey(prefs.getString(KEY_EXPAND_ANIM, ExpandAnimStyle.SPRING.key))
        set(value) = prefs.edit().putString(KEY_EXPAND_ANIM, value.key).apply()

    // ---------------------------------------------------------------- v1.3.7 알림창 자유 두께·크기

    /** v1.3.7: 확장 알림창 세로 높이 dp (52~112, 기본 80). 64dp 이하면 자동 컴팩트. */
    var notifCardHeightDp: Float
        get() = NotifCardBook.clampHeight(prefs.getFloat(KEY_NOTIF_HEIGHT, NotifCardBook.DEFAULT_HEIGHT_DP))
        set(value) = prefs.edit().putFloat(KEY_NOTIF_HEIGHT, NotifCardBook.clampHeight(value)).apply()

    /** v1.3.7: 확장 알림창 폭 % (68~96, 기본 92) — 화면폭 기준, 기존 안전 여백 안에서만. */
    var notifCardWidthPct: Int
        get() = NotifCardBook.clampWidthPct(prefs.getInt(KEY_NOTIF_WIDTH, NotifCardBook.DEFAULT_WIDTH_PCT))
        set(value) = prefs.edit().putInt(KEY_NOTIF_WIDTH, NotifCardBook.clampWidthPct(value)).apply()

    // ---------------------------------------------------------------- v1.3.8 스마트 감지 센서 (Auto-Peek)

    // ---------------------------------------------------------------- v1.3.9 인앱 언어 선택

    /** v1.3.9: 앱 언어 선택 (system + 내장 8개 언어, 원격 언어 팩 코드 포함, 기본 "system" = 기기 언어 자동). */
    var appLanguage: String
        get() = AppLocaleBook.resolveTag(prefs.getString(KEY_APP_LANGUAGE, AppLocaleBook.TAG_SYSTEM))
        set(value) = prefs.edit().putString(KEY_APP_LANGUAGE, AppLocaleBook.resolveTag(value)).apply()

    /** v1.3.8: 스마트 감지 센서 마스터 스위치 (기본 ON). 평소엔 숨어 있다가 감지 순간에만 N초 등장. */
    var autoPeekEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PEEK_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PEEK_ENABLED, value).apply()

    /** v1.3.8: Auto-Peek 노출 시간(초) 3~10, 기본 5. */
    var autoPeekTimeoutSec: Int
        get() = AutoPeekBook.clampTimeout(prefs.getInt(KEY_AUTO_PEEK_TIMEOUT, AutoPeekBook.DEFAULT_TIMEOUT_SEC))
        set(value) = prefs.edit().putInt(KEY_AUTO_PEEK_TIMEOUT, AutoPeekBook.clampTimeout(value)).apply()

    /** v1.3.8: 완충 기준 % 80~100, 기본 95 (사용자 휴대폰 완충 기준). */
    var fullChargePct: Int
        get() = AutoPeekBook.clampFullChargePct(prefs.getInt(KEY_FULL_CHARGE_PCT, AutoPeekBook.DEFAULT_FULL_CHARGE_PCT))
        set(value) = prefs.edit().putInt(KEY_FULL_CHARGE_PCT, AutoPeekBook.clampFullChargePct(value)).apply()

    /** v1.3.8: 앱 전환 감지 (기본 ON). 새 앱으로 전환된 순간 N초 등장. */
    var autoPeekOnAppSwitch: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PEEK_APP_SWITCH, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PEEK_APP_SWITCH, value).apply()

    /** v1.3.8: 음악 감지 (기본 ON). 재생 시작·곡 변경 시에만 N초 등장. */
    var autoPeekMusicEvents: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PEEK_MUSIC, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PEEK_MUSIC, value).apply()

    /** v1.3.8: 충전 감지 (기본 ON). 꽂기·10% 단위·완충 기준·저전력 경고. */
    var autoPeekChargeEvents: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PEEK_CHARGE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PEEK_CHARGE, value).apply()

    /** v1.3.8: 타이머 진행 중 항상 표시 (기본 ON). 끄면 시작 시 N초만 보여 주는 이벤트 방식. */
    var autoPeekTimerAlwaysShow: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PEEK_TIMER_ALWAYS, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PEEK_TIMER_ALWAYS, value).apply()

    /** v1.3.8: 숨겨져 있을 때 투명 깨우기 영역 탭으로 즉시 소환 (기본 ON). */
    var autoPeekWakeZone: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PEEK_WAKE_ZONE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PEEK_WAKE_ZONE, value).apply()

    /** v1.3.1: 알약·엣지 패널 투명도 % (35~100, 기본 100). */
    var pillAlphaPct: Int
        get() = prefs.getInt(KEY_ALPHA_PCT, DEFAULT_ALPHA_PCT).coerceIn(MIN_ALPHA_PCT, MAX_ALPHA_PCT)
        set(value) = prefs.edit().putInt(KEY_ALPHA_PCT, value.coerceIn(MIN_ALPHA_PCT, MAX_ALPHA_PCT)).apply()

    /** v1.3.1: 유휴 자동 반투명 (기본 OFF). 5초 무조작 시 설정 투명도의 45%로 흐려짐. */
    var idleAutoDim: Boolean
        get() = prefs.getBoolean(KEY_IDLE_AUTO_DIM, false)
        set(value) = prefs.edit().putBoolean(KEY_IDLE_AUTO_DIM, value).apply()

    /** v1.3.1: 테두리 글로우 강조 (기본 OFF). 알약/엣지 외곽을 프로필 강조색으로 은은하게 빛냄. */
    var borderGlow: Boolean
        get() = prefs.getBoolean(KEY_BORDER_GLOW, false)
        set(value) = prefs.edit().putBoolean(KEY_BORDER_GLOW, value).apply()

    // ---------------------------------------------------------------- v1.3.2 캐릭터 · 대기 모양

    /** v1.3.2: 대기(IDLE) 상태에서 상태 점 표시 (기본 OFF — 거슬리는 파란 점 제거) */
    var showIdleDot: Boolean
        get() = prefs.getBoolean(KEY_SHOW_IDLE_DOT, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_IDLE_DOT, value).apply()

    /** v1.3.2: 대기 상태 캐릭터/모양 id (기본 "PILL" = 순수 블랙 미니멀) */
    var idleCharacter: String
        get() = prefs.getString(KEY_IDLE_CHARACTER, DEFAULT_IDLE_CHARACTER)?.takeIf { it.isNotBlank() } ?: DEFAULT_IDLE_CHARACTER
        set(value) = prefs.edit().putString(KEY_IDLE_CHARACTER, value.take(32)).apply()

    /** v1.3.2: 캐릭터 색상 hex (기본 #FFFFFF 화이트) */
    var characterAccentHex: String
        get() = prefs.getString(KEY_CHAR_ACCENT, DEFAULT_CHAR_ACCENT)?.takeIf { it.isNotBlank() } ?: DEFAULT_CHAR_ACCENT
        set(value) = prefs.edit().putString(KEY_CHAR_ACCENT, value).apply()

    /** v1.3.2: 캐릭터 애니메이션 ON/OFF (기본 ON) */
    var characterAnim: Boolean
        get() = prefs.getBoolean(KEY_CHAR_ANIM, true)
        set(value) = prefs.edit().putBoolean(KEY_CHAR_ANIM, value).apply()

    /** v1.3.2: 캐릭터 애니메이션 속도 (0 느리게 0.7×, 1 보통 1×, 2 빠르게 1.4×) */
    var characterSpeed: Int
        get() = prefs.getInt(KEY_CHAR_SPEED, 1).coerceIn(0, 2)
        set(value) = prefs.edit().putInt(KEY_CHAR_SPEED, value.coerceIn(0, 2)).apply()

    /** v1.3.2: 캐릭터 저전력 모드 (기본 OFF — ON 이면 30fps 대신 15fps) */
    var characterLowPower: Boolean
        get() = prefs.getBoolean(KEY_CHAR_LOW_POWER, false)
        set(value) = prefs.edit().putBoolean(KEY_CHAR_LOW_POWER, value).apply()

    // ---------------------------------------------------------------- v1.3.3 배경 없는 단일 아이콘

    /** v1.3.3: 대기(IDLE) 상태에서 알약 배경 없이 캐릭터 아이콘만 단독으로 표시 (기본 ON). PILL 선택 시에는 클래식 알약 유지. */
    var idleFramelessIcon: Boolean
        get() = prefs.getBoolean(KEY_IDLE_FRAMELESS, true)
        set(value) = prefs.edit().putBoolean(KEY_IDLE_FRAMELESS, value).apply()

    /** v1.3.3: 아이콘 단독 크기 dp (22~56, 기본 34) */
    var idleIconSizeDp: Int
        get() = prefs.getInt(KEY_IDLE_ICON_SIZE, DEFAULT_IDLE_ICON_SIZE).coerceIn(MIN_IDLE_ICON_SIZE, MAX_IDLE_ICON_SIZE)
        set(value) = prefs.edit().putInt(KEY_IDLE_ICON_SIZE, value.coerceIn(MIN_IDLE_ICON_SIZE, MAX_IDLE_ICON_SIZE)).apply()

    /** v1.3.3: 밝은 배경화면에서도 아이콘이 묻히지 않게 은은한 검정 드롭 섀도우/헤일로 표시 (기본 ON) */
    var idleIconShadow: Boolean
        get() = prefs.getBoolean(KEY_IDLE_ICON_SHADOW, true)
        set(value) = prefs.edit().putBoolean(KEY_IDLE_ICON_SHADOW, value).apply()

    // ---------------------------------------------------------------- v1.3.1 내 프리셋 슬롯 1·2

    private fun slotPrefix(slot: Int): String = "slot${slot.coerceIn(1, 2)}_"

    fun hasSlot(slot: Int): Boolean = prefs.getBoolean(slotPrefix(slot) + "exists", false)

    /** 현재 배치·모양 설정 전체를 슬롯(1·2)에 저장 */
    fun saveSlot(slot: Int) {
        val p = slotPrefix(slot)
        prefs.edit()
            .putBoolean(p + "exists", true)
            .putInt(p + "placement", placement)
            .putFloat(p + "pos_x", posXRatio)
            .putFloat(p + "pos_y", posYRatio)
            .putInt(p + "orientation", panelOrientation)
            .putInt(p + "edge_width", edgeWidthDp)
            .putInt(p + "edge_length", edgeLengthDp)
            .putInt(p + "edge_margin", edgeMarginDp)
            .putInt(p + "corner_pct", cornerRadiusPct)
            .putInt(p + "alpha_pct", pillAlphaPct)
            .putInt(p + "pill_height", pillHeightDp)
            .putInt(p + "pill_scale", pillScalePct)
            .putInt(p + "offset_x", offsetXDp)
            .putInt(p + "offset_y", offsetYDp)
            .putString(p + "idle_character", idleCharacter)
            .putString(p + "char_accent", characterAccentHex)
            .putBoolean(p + "frameless", idleFramelessIcon)
            .putInt(p + "icon_size", idleIconSizeDp)
            .putBoolean(p + "icon_shadow", idleIconShadow)
            // v1.3.6: 모양·테두리·확장 애니메이션
            .putString(p + "pill_shape", pillShapeStyle.key)
            .putFloat(p + "pill_border", pillBorderWidthDp)
            .putString(p + "expand_anim", expandAnimStyle.key)
            // v1.3.7: 알림창 높이·폭
            .putFloat(p + "notif_height", notifCardHeightDp)
            .putInt(p + "notif_width", notifCardWidthPct)
            .apply()
    }

    /** 슬롯(1·2)에 저장한 설정을 한 번에 불러옴. 저장된 슬롯이 없으면 false. */
    fun loadSlot(slot: Int): Boolean {
        val p = slotPrefix(slot)
        if (!prefs.getBoolean(p + "exists", false)) return false
        prefs.edit()
            .putInt(KEY_PLACEMENT, prefs.getInt(p + "placement", placement).coerceIn(PLACEMENT_CAMERA, PLACEMENT_EDGE_RIGHT))
            .putFloat(KEY_POS_X, prefs.getFloat(p + "pos_x", posXRatio).coerceIn(0f, 1f))
            .putFloat(KEY_POS_Y, prefs.getFloat(p + "pos_y", posYRatio).coerceIn(0f, 1f))
            .putInt(KEY_PANEL_ORIENTATION, prefs.getInt(p + "orientation", panelOrientation).coerceIn(ORIENT_AUTO, ORIENT_VERTICAL))
            .putInt(KEY_EDGE_WIDTH, prefs.getInt(p + "edge_width", edgeWidthDp).coerceIn(MIN_EDGE_WIDTH, MAX_EDGE_WIDTH))
            .putInt(KEY_EDGE_LENGTH, prefs.getInt(p + "edge_length", edgeLengthDp).coerceIn(MIN_EDGE_LENGTH, MAX_EDGE_LENGTH))
            .putInt(KEY_EDGE_MARGIN, prefs.getInt(p + "edge_margin", edgeMarginDp).coerceIn(MIN_EDGE_MARGIN, MAX_EDGE_MARGIN))
            .putInt(KEY_CORNER_PCT, prefs.getInt(p + "corner_pct", cornerRadiusPct).coerceIn(MIN_CORNER_PCT, MAX_CORNER_PCT))
            .putInt(KEY_ALPHA_PCT, prefs.getInt(p + "alpha_pct", pillAlphaPct).coerceIn(MIN_ALPHA_PCT, MAX_ALPHA_PCT))
            .putInt(KEY_PILL_HEIGHT, prefs.getInt(p + "pill_height", pillHeightDp).coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT))
            .putInt(KEY_PILL_SCALE, prefs.getInt(p + "pill_scale", pillScalePct).coerceIn(MIN_PILL_SCALE, MAX_PILL_SCALE))
            .putInt(KEY_OFFSET_X, prefs.getInt(p + "offset_x", offsetXDp).coerceIn(MIN_OFFSET_X, MAX_OFFSET_X))
            .putInt(KEY_OFFSET_Y, prefs.getInt(p + "offset_y", offsetYDp).coerceIn(MIN_OFFSET_Y, MAX_OFFSET_Y))
            .putString(KEY_IDLE_CHARACTER, prefs.getString(p + "idle_character", idleCharacter) ?: idleCharacter)
            .putString(KEY_CHAR_ACCENT, prefs.getString(p + "char_accent", characterAccentHex) ?: characterAccentHex)
            .putBoolean(KEY_IDLE_FRAMELESS, prefs.getBoolean(p + "frameless", idleFramelessIcon))
            .putInt(KEY_IDLE_ICON_SIZE, prefs.getInt(p + "icon_size", idleIconSizeDp).coerceIn(MIN_IDLE_ICON_SIZE, MAX_IDLE_ICON_SIZE))
            .putBoolean(KEY_IDLE_ICON_SHADOW, prefs.getBoolean(p + "icon_shadow", idleIconShadow))
            .putString(KEY_PILL_SHAPE, prefs.getString(p + "pill_shape", pillShapeStyle.key))
            .putFloat(KEY_PILL_BORDER, prefs.getFloat(p + "pill_border", pillBorderWidthDp))
            .putString(KEY_EXPAND_ANIM, prefs.getString(p + "expand_anim", expandAnimStyle.key))
            // v1.3.7: 알림창 높이·폭
            .putFloat(KEY_NOTIF_HEIGHT, prefs.getFloat(p + "notif_height", notifCardHeightDp))
                .putInt(KEY_NOTIF_WIDTH, prefs.getInt(p + "notif_width", notifCardWidthPct))
            .apply()
        return true
    }

    /** v1.3.1: 엣지 패널 자유 조절 값 + 유휴 반투명·테두리 글로우를 기본값으로 복원 */
    fun resetAppearanceDefaults() {
        prefs.edit()
            .remove(KEY_EDGE_WIDTH)
            .remove(KEY_EDGE_LENGTH)
            .remove(KEY_EDGE_MARGIN)
            .remove(KEY_CORNER_PCT)
            .remove(KEY_ALPHA_PCT)
            // v1.3.7: 알림창 높이·폭·테두리도 기본값으로
            .remove(KEY_NOTIF_HEIGHT)
            .remove(KEY_NOTIF_WIDTH)
            .remove(KEY_PILL_BORDER)
            .putBoolean(KEY_IDLE_AUTO_DIM, false)
            .putBoolean(KEY_BORDER_GLOW, false)
            .apply()
    }

    // ---------------------------------------------------------------- v1.3.0 영상 자동 숨김

    /** 영상 재생 중 자동 숨김 (기본 ON) */
    var autoHideInVideo: Boolean
        get() = prefs.getBoolean(KEY_AUTO_HIDE_IN_VIDEO, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_HIDE_IN_VIDEO, value).apply()

    /** 가로 모드에서 자동 숨김 (기본 ON, 음악 전용 앱만 재생 중일 때는 예외) */
    var autoHideInLandscape: Boolean
        get() = prefs.getBoolean(KEY_AUTO_HIDE_LANDSCAPE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_HIDE_LANDSCAPE, value).apply()

    /** 영상 시청 중 알림도 함께 숨기기 (기본 ON) */
    var videoHideNotifications: Boolean
        get() = prefs.getBoolean(KEY_VIDEO_HIDE_NOTIFS, true)
        set(value) = prefs.edit().putBoolean(KEY_VIDEO_HIDE_NOTIFS, value).apply()

    // ---------------------------------------------------------------- v1.3.5 영상 숨김 완벽화

    /** v1.3.5: 사용자가 직접 '항상 숨김'으로 지정한 앱 패키지 */
    val videoHideForcePackages: Set<String>
        get() = prefs.getStringSet(KEY_VIDEO_FORCE_PKGS, emptySet())?.toSet() ?: emptySet()

    /** v1.3.5: 사용자가 직접 '숨김 제외(항상 표시)'로 지정한 앱 패키지 */
    val videoHideExcludePackages: Set<String>
        get() = prefs.getStringSet(KEY_VIDEO_EXCLUDE_PKGS, emptySet())?.toSet() ?: emptySet()

    fun setVideoHideForcePackage(pkg: String, force: Boolean) {
        val cur = videoHideForcePackages.toMutableSet()
        if (force) cur.add(pkg) else cur.remove(pkg)
        prefs.edit().putStringSet(KEY_VIDEO_FORCE_PKGS, cur).apply()
    }

    fun setVideoHideExcludePackage(pkg: String, exclude: Boolean) {
        val cur = videoHideExcludePackages.toMutableSet()
        if (exclude) cur.add(pkg) else cur.remove(pkg)
        prefs.edit().putStringSet(KEY_VIDEO_EXCLUDE_PKGS, cur).apply()
    }

    /** v1.3.5: '사용 정보 접근'(UsageStats) 권한이 있을 때 포그라운드 영상 전용 앱도 숨김 (기본 ON, 권한 없으면 자동 무시) */
    var videoUsageDetect: Boolean
        get() = prefs.getBoolean(KEY_VIDEO_USAGE_DETECT, true)
        set(value) = prefs.edit().putBoolean(KEY_VIDEO_USAGE_DETECT, value).apply()

    /** 재생·알림·충전이 없을 때(대기 중) 알약을 숨길지 여부 */
    var hideWhenIdle: Boolean
        get() = prefs.getBoolean(KEY_HIDE_WHEN_IDLE, DEFAULT_HIDE_WHEN_IDLE)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_WHEN_IDLE, value).apply()

    /**
     * 스크린샷·화면 녹화에서 아일랜드를 가릴지 여부 (v1.1.1, 기본 OFF)
     */
    var hideInCapture: Boolean
        get() = prefs.getBoolean(KEY_HIDE_IN_CAPTURE, DEFAULT_HIDE_IN_CAPTURE)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_IN_CAPTURE, value).apply()

    /** 모든 일반 앱 알림을 받을지 여부 (v1.1.0, 기본 ON) */
    var notifAppsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_APPS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_APPS_ENABLED, value).apply()

    /** 알림을 끈 앱 패키지 목록. 비어 있으면 모든 일반 앱 알림을 받습니다. */
    val excludedNotificationPackages: Set<String>
        get() = prefs.getStringSet(KEY_EXCLUDED_NOTIF_PKGS, emptySet())?.toSet() ?: emptySet()

    /** 이 패키지의 알림을 다이나믹 아일랜드에 보여 줄지 여부 */
    fun isNotificationAllowed(pkg: String): Boolean =
        notifAppsEnabled && pkg !in excludedNotificationPackages

    /** 앱 하나의 알림을 켜거나 끕니다. (excluded = true 이면 끔) */
    fun setNotificationExcluded(pkg: String, excluded: Boolean) {
        setNotificationExcludedPackages(listOf(pkg), excluded)
    }

    /** 여러 앱의 알림을 한 번에 켜거나 끕니다. (excluded = true 이면 모두 끔) */
    fun setNotificationExcludedPackages(pkgs: Collection<String>, excluded: Boolean) {
        val current = excludedNotificationPackages.toMutableSet()
        if (excluded) current.addAll(pkgs) else current.removeAll(pkgs.toSet())
        prefs.edit().putStringSet(KEY_EXCLUDED_NOTIF_PKGS, current).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "island_prefs"
        private const val KEY_OFFSET_X = "offset_x"
        private const val KEY_OFFSET_Y = "offset_y"
        private const val KEY_PILL_WIDTH = "pill_width"
        private const val KEY_PILL_HEIGHT = "pill_height"
        private const val KEY_PILL_SCALE = "pill_scale_pct"
        private const val KEY_HIDE_WHEN_IDLE = "hide_when_idle"
        private const val KEY_NOTIF_APPS_ENABLED = "notif_apps_enabled"
        private const val KEY_EXCLUDED_NOTIF_PKGS = "excluded_notif_pkgs"
        const val KEY_HIDE_IN_CAPTURE = "hide_in_capture"
        private const val KEY_PLACEMENT = "placement"
        private const val KEY_POS_X = "pos_x_ratio"
        private const val KEY_POS_Y = "pos_y_ratio"
        private const val KEY_DRAG_TO_MOVE = "drag_to_move"
        private const val KEY_SNAP_TO_EDGE = "snap_to_edge"
        private const val KEY_PANEL_ORIENTATION = "panel_orientation"
        private const val KEY_AUTO_HIDE_IN_VIDEO = "auto_hide_in_video"
        private const val KEY_AUTO_HIDE_LANDSCAPE = "auto_hide_in_landscape"
        private const val KEY_VIDEO_HIDE_NOTIFS = "video_hide_notifications"
        const val KEY_AUTO_HIDE_IN_VIDEO_NAME = "auto_hide_in_video"
        // v1.3.5
        private const val KEY_VIDEO_FORCE_PKGS = "video_hide_force_pkgs"
        private const val KEY_VIDEO_EXCLUDE_PKGS = "video_hide_exclude_pkgs"
        private const val KEY_VIDEO_USAGE_DETECT = "video_usage_detect"
        const val KEY_VIDEO_FORCE_PKGS_NAME = "video_hide_force_pkgs"
        const val KEY_VIDEO_EXCLUDE_PKGS_NAME = "video_hide_exclude_pkgs"
        const val KEY_VIDEO_USAGE_DETECT_NAME = "video_usage_detect"
        // v1.3.1
        private const val KEY_EDGE_WIDTH = "edge_width_dp"
        private const val KEY_EDGE_LENGTH = "edge_height_dp"
        private const val KEY_EDGE_MARGIN = "edge_margin_dp"
        private const val KEY_CORNER_PCT = "corner_radius_pct"
        // v1.3.6
        private const val KEY_PILL_SHAPE = "pill_shape_style"
        private const val KEY_PILL_BORDER = "pill_border_width_dp"
        private const val KEY_EXPAND_ANIM = "expand_anim_style"
        const val KEY_PILL_SHAPE_NAME = "pill_shape_style"
        const val KEY_EXPAND_ANIM_NAME = "expand_anim_style"
        // v1.3.7
        private const val KEY_NOTIF_HEIGHT = "notif_card_height_dp"
        private const val KEY_NOTIF_WIDTH = "notif_card_width_pct"
        const val KEY_NOTIF_HEIGHT_NAME = "notif_card_height_dp"
        const val KEY_NOTIF_WIDTH_NAME = "notif_card_width_pct"
        // v1.3.9 인앱 언어 선택
        private const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_APP_LANGUAGE_NAME = "app_language"
        // v1.3.8 스마트 감지 센서 (Auto-Peek)
        private const val KEY_AUTO_PEEK_ENABLED = "auto_peek_enabled"
        private const val KEY_AUTO_PEEK_TIMEOUT = "auto_peek_timeout_sec"
        private const val KEY_FULL_CHARGE_PCT = "full_charge_pct"
        private const val KEY_AUTO_PEEK_APP_SWITCH = "auto_peek_on_app_switch"
        private const val KEY_AUTO_PEEK_MUSIC = "auto_peek_music_events"
        private const val KEY_AUTO_PEEK_CHARGE = "auto_peek_charge_events"
        private const val KEY_AUTO_PEEK_TIMER_ALWAYS = "auto_peek_timer_always_show"
        private const val KEY_AUTO_PEEK_WAKE_ZONE = "auto_peek_wake_zone"
        const val KEY_AUTO_PEEK_ENABLED_NAME = "auto_peek_enabled"
        private const val KEY_ALPHA_PCT = "pill_alpha_pct"
        private const val KEY_IDLE_AUTO_DIM = "idle_auto_dim"
        private const val KEY_BORDER_GLOW = "border_glow"
        // v1.3.2
        private const val KEY_SHOW_IDLE_DOT = "show_idle_dot"
        private const val KEY_IDLE_CHARACTER = "idle_character"
        private const val KEY_CHAR_ACCENT = "character_accent"
        private const val KEY_CHAR_ANIM = "character_anim"
        private const val KEY_CHAR_SPEED = "character_speed"
        private const val KEY_CHAR_LOW_POWER = "character_low_power"
        // v1.3.3
        private const val KEY_IDLE_FRAMELESS = "idle_frameless_icon"
        private const val KEY_IDLE_ICON_SIZE = "idle_icon_size_dp"
        private const val KEY_IDLE_ICON_SHADOW = "idle_icon_shadow"
        const val DEFAULT_IDLE_ICON_SIZE = 34
        const val MIN_IDLE_ICON_SIZE = 22
        const val MAX_IDLE_ICON_SIZE = 56
        const val DEFAULT_IDLE_CHARACTER = "PILL"
        const val DEFAULT_CHAR_ACCENT = "#FFFFFF"

        const val PLACEMENT_CAMERA = 0
        const val PLACEMENT_FREE = 1
        const val PLACEMENT_EDGE_LEFT = 2
        const val PLACEMENT_EDGE_RIGHT = 3

        const val ORIENT_AUTO = 0
        const val ORIENT_HORIZONTAL = 1
        const val ORIENT_VERTICAL = 2

        const val DEFAULT_OFFSET_X = 0
        const val DEFAULT_OFFSET_Y = 8
        const val DEFAULT_PILL_WIDTH = 132
        // v1.3.0: 36dp → 27dp 로 슬림화 (요청 26~28dp)
        const val DEFAULT_PILL_HEIGHT = 27
        const val DEFAULT_PILL_SCALE = 100
        const val DEFAULT_POS_X = 0.5f
        const val DEFAULT_POS_Y = 0.62f
        const val DEFAULT_HIDE_WHEN_IDLE = false
        const val DEFAULT_HIDE_IN_CAPTURE = false

        const val MIN_OFFSET_X = -80
        const val MAX_OFFSET_X = 80
        const val MIN_OFFSET_Y = 0
        const val MAX_OFFSET_Y = 80
        const val MIN_PILL_WIDTH = 72
        const val MAX_PILL_WIDTH = 220
        const val MIN_PILL_HEIGHT = 20
        const val MAX_PILL_HEIGHT = 64
        const val MIN_PILL_SCALE = 70
        const val MAX_PILL_SCALE = 150
        const val MIN_EFFECTIVE_PILL_WIDTH = 48
        const val MAX_EFFECTIVE_PILL_WIDTH = 330

        // v1.3.1: 세로 엣지 패널 자유 조절 기본값·범위
        const val DEFAULT_EDGE_WIDTH = 24
        const val MIN_EDGE_WIDTH = 12
        const val MAX_EDGE_WIDTH = 56
        const val DEFAULT_EDGE_LENGTH = 104
        const val MIN_EDGE_LENGTH = 60
        const val MAX_EDGE_LENGTH = 260
        const val DEFAULT_EDGE_MARGIN = 0
        const val MIN_EDGE_MARGIN = 0
        const val MAX_EDGE_MARGIN = 24
        const val DEFAULT_CORNER_PCT = 100
        const val MIN_CORNER_PCT = 0
        const val MAX_CORNER_PCT = 100
        const val DEFAULT_ALPHA_PCT = 100
        const val MIN_ALPHA_PCT = 35
        const val MAX_ALPHA_PCT = 100
    }
}
