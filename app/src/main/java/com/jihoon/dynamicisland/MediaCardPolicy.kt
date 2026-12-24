package com.jihoon.dynamicisland

import kotlin.math.max
import kotlin.math.min

/**
 * v1.3.9: 음악 플레이어 카드(확장 창) 정책 — 순수 Kotlin(JVM 단위 테스트 대상, Android import 없음).
 *
 * 확장 알림창(v1.3.7)과 완전히 같은 두께·폭·모서리·테두리 설정을 그대로 따르고,
 * 높이에 따라 내부 레이아웃을 반응형으로 바꿉니다.
 *  - heightDp ≤ 86dp (초슬림 58 · 기본 80) → 1줄 가로 미니 플레이어 바
 *      v1.3.13 왼손잡이 배치: [⏮] [⏸] [⏭]  제목·아티스트(가변폭, end ellipsize)  [앨범아트]
 *  - heightDp > 86dp (큼직 98~112) → 2줄 카드(위: 제목/아티스트+진행바 → 오른쪽 아트 / 아래: ⏮ ⏸ ⏭ 왼쪽 정렬)
 * 글자 높이는 includeFontPadding=false 기준 한 줄 = 1.171em (NotifContentMetrics.TIGHT_LINE_EM)로 계산하고,
 * 공간이 부족하면 알림창처럼 글자 sp 만 이진 탐색으로 0.6~1.0 배율 축소해 잘림·겹침을 막습니다.
 */
enum class MediaCardBand { SLIM_ROW, DEFAULT_ROW, COMPACT_TWO, LARGE_TWO }

data class MediaCardMetrics(
    val heightDp: Float,
    val widthDp: Float,
    val oneRow: Boolean,
    val band: MediaCardBand,
    val paddingH: Float,
    val paddingV: Float,
    val artDp: Float,
    val artGapDp: Float,
    val titleSp: Float,
    val artistSp: Float,
    val lineGapDp: Float,
    val progressVisible: Boolean,
    val progressHeightDp: Float,
    val progressTopDp: Float,
    /** 1줄: 정사각 버튼 한 변 / 2줄: 버튼 줄 높이(44dp) */
    val buttonDp: Float,
    val buttonIconDp: Float,
    val prevWidthDp: Float,
    val playWidthDp: Float,
    val nextWidthDp: Float,
    val controlGapDp: Float,
    val controlsRowDp: Float,
    /** v1.3.13: 1줄에서 컨트롤 블록과 텍스트 사이 간격(dp) — 컨트롤 marginEnd / 텍스트 marginStart */
    val controlsGapDp: Float,
    /** v1.3.13: 왼손잡이 배치 — 컨트롤 블록이 왼쪽 먼저, 아트가 오른쪽 끝 */
    val leftHanded: Boolean,
    /** v1.3.13: 2줄에서 컨트롤 줄을 왼쪽 정렬(START)할지 여부 */
    val controlsAlignStart: Boolean,
    /** v1.3.13: 앨범아트가 텍스트 열 뒤(오른쪽 끝)에 오는지 여부 */
    val artLast: Boolean,
    val rowGapDp: Float,
    val narrow: Boolean,
    val textMinWidthDp: Float,
    val shrink: Float,
    val textColumnHeightDp: Float,
    val requiredHeightDp: Float,
    val requiredWidthDp: Float
)

object MediaCardBook {
    /** 이 높이 이하이면 1줄 가로 미니 플레이어 (초슬림 58 · 기본 80 포함) */
    const val ONE_ROW_MAX_DP: Float = 86f
    /** 1줄 안에서 초슬림(52~64) / 기본(65~86) 경계 */
    const val SLIM_ROW_MAX_DP: Float = 64f
    /** 2줄 안에서 컴팩트(87~95) / 큼직(96~112) 경계 */
    const val COMPACT_TWO_MAX_DP: Float = 95f
    /** 이 폭 미만이면 좁은 폭 모드(아트·버튼·패딩 축소) */
    const val NARROW_WIDTH_DP: Float = 260f

    /** 알림창(카톡 MESSAGING) 확장 카드의 기본 모서리 반지름(dp) — Cat.NOTIF와 1:1 */
    const val MESSAGING_RADIUS_DP: Float = 28f

    const val MIN_SHRINK: Float = 0.6f
    /** 2줄에서 진행바를 유지하려면 이 배율 이상이어야 함(미만이면 진행바 먼저 숨김) */
    const val PROGRESS_MIN_SHRINK: Float = 0.75f

    const val TWO_ROW_CONTROLS_DP: Float = 44f
    const val TWO_ROW_ICON_DP: Float = 24f
    const val TWO_ROW_PREV_WIDTH_DP: Float = 44f
    const val TWO_ROW_PLAY_WIDTH_DP: Float = 52f
    const val TWO_ROW_NEXT_WIDTH_DP: Float = 44f
    const val TWO_ROW_CONTROL_GAP_DP: Float = 12f
    const val MIN_TOUCH_DP: Float = 36f
    /** v1.3.13: 1줄에서 버튼 블록 ↔ 제목 사이 간격(dp) — 3자 점검 권장값 8dp */
    const val ONE_ROW_CONTROLS_GAP_DP: Float = 8f

    /** includeFontPadding=false 한 줄 박스 높이(em) — NotifCardBook과 동일 기준 */
    const val LINE_EM: Float = NotifContentMetrics.TIGHT_LINE_EM

    fun isOneRow(heightDp: Float): Boolean = NotifCardBook.clampHeight(heightDp) <= ONE_ROW_MAX_DP

    fun bandFor(heightDp: Float): MediaCardBand {
        val h = NotifCardBook.clampHeight(heightDp)
        return when {
            h <= SLIM_ROW_MAX_DP -> MediaCardBand.SLIM_ROW
            h <= ONE_ROW_MAX_DP -> MediaCardBand.DEFAULT_ROW
            h <= COMPACT_TWO_MAX_DP -> MediaCardBand.COMPACT_TWO
            else -> MediaCardBand.LARGE_TWO
        }
    }

    // ------------------------------------------------------------ 알림창과 1:1 연동

    /** 카드 높이(dp) — 알림창과 동일하게 52~112dp로 클램프 */
    fun cardHeightDp(heightDp: Float): Float = NotifCardBook.clampHeight(heightDp)

    /** 카드 폭(px) — 알림창과 동일한 NotifCardBook.cardWidthPx 규칙 */
    fun cardWidthPx(screenWidthPx: Float, widthPct: Int, expandedMaxPx: Float): Float =
        NotifCardBook.cardWidthPx(screenWidthPx, widthPct, expandedMaxPx)

    /** 모서리 반지름(dp) — 알림창(카톡 28dp)과 같은 공식·클램프 */
    fun radiusDp(heightDp: Float, cornerPct: Int, baseRadiusDp: Float = MESSAGING_RADIUS_DP): Float =
        NotifCardBook.effectiveRadiusDp(
            heightDp,
            baseRadiusDp.coerceAtLeast(0f) * cornerPct.coerceIn(0, 100) / 100f
        )

    /** 테두리 두께(dp) — 모든 카드 공통 1:1 */
    fun borderDp(borderDp: Float): Float = PillBorderBook.strokeDp(borderDp)

    // ------------------------------------------------------------ 반응형 내부 레이아웃

    fun metrics(heightDp: Float, widthDp: Float, fontScale: Float = 1f): MediaCardMetrics {
        val h = NotifCardBook.clampHeight(heightDp)
        val w = if (widthDp.isNaN() || widthDp <= 0f) Float.MAX_VALUE else widthDp
        val k = fontScale.coerceIn(0.85f, 1.6f)
        return if (h <= ONE_ROW_MAX_DP) oneRowMetrics(h, w, k) else twoRowMetrics(h, w, k)
    }

    private fun oneRowMetrics(h: Float, w: Float, k: Float): MediaCardMetrics {
        val slim = h <= SLIM_ROW_MAX_DP
        val band = if (slim) MediaCardBand.SLIM_ROW else MediaCardBand.DEFAULT_ROW
        val padV = if (slim) 5f else 6f
        var padH = if (slim) 8f else 10f
        var art = if (slim) 32f else 44f
        var artGap = if (slim) 6f else 10f
        val titleBase = if (slim) 12.5f else 14f
        val artistBase = if (slim) 10.5f else 12f
        val lineGap = if (slim) 1f else 2f
        var button = if (slim) 36f else 40f
        var icon = if (slim) 18f else 22f
        val controlGap = 2f

        val narrow = w < NARROW_WIDTH_DP
        if (narrow) {
            padH = 8f
            art = if (slim) 28f else 30f
            artGap = 6f
            button = MIN_TOUCH_DP
            icon = min(icon, 18f)
        }
        val textMin = if (narrow) 44f else 56f

        val innerH = (h - padV * 2f).coerceAtLeast(0f)
        art = min(art, innerH)
        button = min(button, innerH).coerceAtLeast(0f)

        val baseText = (titleBase + artistBase) * LINE_EM * k
        var shrink = 1f
        if (baseText + lineGap > innerH && baseText > 0f) {
            shrink = ((innerH - lineGap) / baseText).coerceIn(MIN_SHRINK, 1f)
        }
        val titleSp = titleBase * shrink
        val artistSp = artistBase * shrink
        val textColumn = (titleSp + artistSp) * LINE_EM * k + lineGap

        val controlsGap = ONE_ROW_CONTROLS_GAP_DP
        val requiredHeight = padV * 2f + max(max(art, button), textColumn)
        // v1.3.13 왼손 배치: [버튼 3개+간격] + controlsGap + [텍스트 최소폭] + artGap + [아트]
        val requiredWidth = padH * 2f + (button * 3f + controlGap * 2f) + controlsGap + textMin + artGap + art

        return MediaCardMetrics(
            heightDp = h, widthDp = w, oneRow = true, band = band,
            paddingH = padH, paddingV = padV,
            artDp = art, artGapDp = artGap,
            titleSp = titleSp, artistSp = artistSp, lineGapDp = lineGap,
            progressVisible = false, progressHeightDp = 0f, progressTopDp = 0f,
            buttonDp = button, buttonIconDp = icon,
            prevWidthDp = button, playWidthDp = button, nextWidthDp = button,
            controlGapDp = controlGap,
            controlsRowDp = button,
            controlsGapDp = controlsGap,
            leftHanded = true,
            controlsAlignStart = true,
            artLast = true,
            rowGapDp = 0f,
            narrow = narrow,
            textMinWidthDp = textMin,
            shrink = shrink,
            textColumnHeightDp = textColumn,
            requiredHeightDp = requiredHeight,
            requiredWidthDp = requiredWidth
        )
    }

    private fun twoRowMetrics(h: Float, w: Float, k: Float): MediaCardMetrics {
        val compact = h <= COMPACT_TWO_MAX_DP
        val band = if (compact) MediaCardBand.COMPACT_TWO else MediaCardBand.LARGE_TWO
        val padV = if (compact) 5f else (6f + (h - 96f) * 2f / 16f).coerceIn(6f, 8f)
        val padH = if (compact) 10f else 12f
        val artBase = if (compact) 40f else 52f
        val artGap = if (compact) 8f else 10f
        val titleBase = if (compact) 13f else 15f
        val artistBase = if (compact) 11f else 12.5f
        val lineGap = if (compact) 1f else 2f
        val rowGap = if (compact) 2f else 4f
        val progressH = if (compact) 2f else 3f
        val progressTop = if (compact) 3f else 4f

        val innerH = (h - padV * 2f).coerceAtLeast(0f)
        val topAvail = (innerH - TWO_ROW_CONTROLS_DP - rowGap).coerceAtLeast(0f)
        val art = min(artBase, topAvail)

        val baseText = (titleBase + artistBase) * LINE_EM * k
        val extra = progressTop + progressH
        val fWith = if (baseText > 0f) (topAvail - lineGap - extra) / baseText else 1f
        val progressVisible: Boolean
        val shrink: Float
        if (fWith >= PROGRESS_MIN_SHRINK) {
            progressVisible = true
            shrink = fWith.coerceIn(MIN_SHRINK, 1f)
        } else {
            progressVisible = false
            val fNo = if (baseText > 0f) (topAvail - lineGap) / baseText else 1f
            shrink = fNo.coerceIn(MIN_SHRINK, 1f)
        }
        val titleSp = titleBase * shrink
        val artistSp = artistBase * shrink
        val textColumn = (titleSp + artistSp) * LINE_EM * k + lineGap + (if (progressVisible) extra else 0f)

        val requiredHeight = padV * 2f + max(art, textColumn) + rowGap + TWO_ROW_CONTROLS_DP
        val controlsWidth = TWO_ROW_PREV_WIDTH_DP + TWO_ROW_PLAY_WIDTH_DP + TWO_ROW_NEXT_WIDTH_DP +
            TWO_ROW_CONTROL_GAP_DP * 2f
        val textMin = 56f
        val requiredWidth = max(padH * 2f + art + artGap + textMin, padH * 2f + controlsWidth)

        return MediaCardMetrics(
            heightDp = h, widthDp = w, oneRow = false, band = band,
            paddingH = padH, paddingV = padV,
            artDp = art, artGapDp = artGap,
            titleSp = titleSp, artistSp = artistSp, lineGapDp = lineGap,
            progressVisible = progressVisible, progressHeightDp = progressH, progressTopDp = progressTop,
            buttonDp = TWO_ROW_CONTROLS_DP, buttonIconDp = TWO_ROW_ICON_DP,
            prevWidthDp = TWO_ROW_PREV_WIDTH_DP, playWidthDp = TWO_ROW_PLAY_WIDTH_DP, nextWidthDp = TWO_ROW_NEXT_WIDTH_DP,
            controlGapDp = TWO_ROW_CONTROL_GAP_DP,
            controlsRowDp = TWO_ROW_CONTROLS_DP,
            controlsGapDp = 0f,
            leftHanded = true,
            controlsAlignStart = true,
            artLast = true,
            rowGapDp = rowGap,
            narrow = false,
            textMinWidthDp = textMin,
            shrink = shrink,
            textColumnHeightDp = textColumn,
            requiredHeightDp = requiredHeight,
            requiredWidthDp = requiredWidth
        )
    }
}
