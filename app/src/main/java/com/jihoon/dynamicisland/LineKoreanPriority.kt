package com.jihoon.dynamicisland

/**
 * v1.3.10: LINE 알림 한국어 우선 표시 정책 (순수 Kotlin, Android API 없음).
 *
 * 일본어 LINE 메시지가 오면 1500ms(번역봇이 있는 방은 v1.3.14부터 3000ms) 동안 잠깐 보류해 두고,
 * 그 사이 같은 대화방에 번역봇(LINE韓国語通訳 등)의 한국어 번역 알림이 오면
 * 일본어를 띄우지 않고 한국어를 곧바로 표시합니다.
 * 보류 시간 안에 번역이 오지 않으면(봇이 없는 1:1 방 등) 보류해 둔 일본어를 그대로 표시합니다.
 *
 * v1.3.14: 단톡방 제목은 'ひとみ,LINE韓国語通訳' 처럼 번역봇 이름을 포함하므로, 방 제목만으로
 * TRANSLATION 으로 분류하면 히토미의 일본어 메시지가 보류 없이 즉시 표시되고 한국어 우선 창까지
 * 기록되는 버그가 있었습니다. 이제는 본문(과 '보낸 사람: 내용' 접두)을 먼저 보고,
 * 일본어만 있는 본문은 방 제목에 봇 이름이 있어도 JAPANESE 로 분류합니다.
 */
enum class LineMessageKind {
    /** 번역봇(LINE韓国語通訳 등)이 보낸 번역 메시지 */
    TRANSLATION,
    /** 한글이 포함된 한국어 메시지 */
    KOREAN,
    /** 히라가나·가타카나·한자가 있고 한글이 없는 일본어 메시지 */
    JAPANESE,
    /** 그 밖의 메시지(영문·이모지·스티커 등) */
    OTHER
}

/** 보류 중인 일본어 LINE 알림 */
data class LinePending(
    val room: String,
    val notificationKey: String,
    val since: Long,
    val deadlineAt: Long
)

/** LINE 알림 하나에 대한 게이트 판정 결과 */
data class LineGateDecision(
    /** true 면 아직 표시하지 말고 보류 */
    val hold: Boolean = false,
    /** true 면 뒤늦게 온 일본어 알림이므로 표시하지 않고 버림 (한국어 우선) */
    val suppress: Boolean = false,
    /** true 면 리스너가 보류 중인 모든 타이머를 취소해야 함 (한국어/번역 도착) */
    val cancelAllPending: Boolean = false,
    /** true 면 같은 방의 기존 보류를 새 알림으로 교체함 */
    val replacedPending: Boolean = false,
    val kind: LineMessageKind = LineMessageKind.OTHER,
    /** 이 보류에 적용된 보류 시간 (ms) — 리스너 타이머에 그대로 사용 */
    val holdMs: Long = 0L
)

object LineKoreanBook {
    /** 일본어 원문을 보류하는 시간 (ms) — 번역봇이 없는 방 */
    const val HOLD_MS = 1500L

    /** v1.3.14: 번역봇이 있는 방(방 제목에 봇 표시)에서 일본어 원문을 보류하는 시간 (ms). 봇 번역은 보통 1~3초 뒤에 온다 */
    const val BOT_ROOM_HOLD_MS = 3000L

    /** 한국어가 표시된 직후 같은 방의 뒤늦은 일본어 알림을 억제하는 시간 (ms) */
    const val KOREAN_PRIORITY_WINDOW_MS = 1500L

    val LINE_PACKAGES: Set<String> = setOf("jp.naver.line.android", "jp.naver.line.android.lite")

    /** 번역봇 판별 표시 (공백 제거·소문자 비교) */
    private val BOT_MARKERS = listOf(
        "line韓国語通訳",
        "韓国語通訳",
        "한국어통역",
        "koreaninterpreter",
        "한국어번역"
    )

    private val HANGUL = Regex("[가-힣]")

    /** 히라가나·가타카나·한자(과거 한글 영역 제외: 가-힣 로 한글을 먼저 걸러 냄) */
    private val JAPANESE = Regex("[\\u3040-\\u30FF\\u31F0-\\u31FF\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uFF66-\\uFF9D]")

    /** 본문 맨 앞의 '보낸 사람: 내용' 접두 (LINE 단톡방). '10:30'·'東京 10:30' 같은 시각, 'http://' 도 제외 */
    private val SENDER_PREFIX = Regex("^\\s*([^0-9:：\\n]{1,30}?)\\s*[:：]\\s*(?!//)(.*)$", RegexOption.DOT_MATCHES_ALL)

    /** 단체방 제목 구분자 (예: 'ひとみ,LINE韓国語通訳') — 이 안에 있으면 봇 하나만의 1:1 방이 아님 */
    private val ROOM_SEPARATORS = charArrayOf(',', '、', '&', '＆', '+', '/')

    private fun norm(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        val sb = StringBuilder(s.length)
        for (ch in s) {
            if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\u3000' || ch == '_' || ch == '-' || ch == ':' || ch == '.' || ch == '(' || ch == ')' || ch == '[' || ch == ']') continue
            sb.append(ch.lowercaseChar())
        }
        return sb.toString()
    }

    fun isLinePackage(pkg: String?): Boolean = pkg != null && pkg in LINE_PACKAGES

    /** 보낸 사람·제목·본문 중 하나에 번역봇 표시가 있으면 true */
    fun isTranslationBot(vararg fields: String?): Boolean {
        for (f in fields) {
            val n = norm(f)
            if (n.isEmpty()) continue
            for (m in BOT_MARKERS) if (n.contains(m)) return true
        }
        return false
    }

    fun hasHangul(text: String?): Boolean = !text.isNullOrEmpty() && HANGUL.containsMatchIn(text)

    fun hasJapanese(text: String?): Boolean = !text.isNullOrEmpty() && JAPANESE.containsMatchIn(text)

    /** 한글이 없고 일본어(히라가나·가타카나·한자)만 있는가 */
    fun isJapaneseOnly(text: String?): Boolean = hasJapanese(text) && !hasHangul(text)

    /** body 맨 앞의 '보낸 사람: ' 접두에서 보낸 사람을 꺼냅니다. 없으면 null */
    fun senderPrefixOf(body: String?): String? {
        if (body.isNullOrEmpty()) return null
        val m = SENDER_PREFIX.matchEntire(body) ?: return null
        return m.groupValues[1].trim().ifEmpty { null }
    }

    /** '보낸 사람: ' 접두를 뗀 실제 메시지 내용 */
    fun textAfterSenderPrefix(body: String?): String {
        if (body.isNullOrEmpty()) return ""
        val m = SENDER_PREFIX.matchEntire(body) ?: return body
        return m.groupValues[2].trim()
    }

    /**
     * 제목이 번역봇 이름 하나뿐인 1:1 봇 방인가 (예: 'LINE韓国語通訳').
     * 'ひとみ,LINE韓国語通訳' 같은 단체방 제목은 false — 방 제목만으로 TRANSLATION 이 되지 않게 한다.
     */
    fun isBotOnlyTitle(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        if (!isTranslationBot(title)) return false
        if (title.any { it in ROOM_SEPARATORS }) return false
        val n = norm(title)
        return BOT_MARKERS.any { n == it }
    }

    /** 방 제목에 번역봇 표시가 있는 방(단톡방 포함)인가 */
    fun roomHasTranslationBot(room: String?): Boolean = isTranslationBot(room)

    /** 방에 따른 일본어 보류 시간 (ms) — 봇이 있는 방은 3000ms, 아니면 1500ms */
    fun holdFor(room: String?): Long = if (roomHasTranslationBot(room)) BOT_ROOM_HOLD_MS else HOLD_MS

    /**
     * 알림 제목(headline)·본문(body)·보낸 사람(sender)으로 메시지 종류를 판별합니다 (v1.3.14).
     * 판단 순서:
     * 1) 본문에 한글이 있으면 언제나 한국어 우선 — 보낸 사람이 봇이거나 방에 봇이 있으면 TRANSLATION, 아니면 KOREAN
     * 2) 보낸 사람 표시가 없고 제목이 봇 이름 하나뿐인 1:1 봇 방 → TRANSLATION
     * 3) 보낸 사람이 번역봇인데 한글이 없으면 — 일본어면 JAPANESE(봇 오류문), 아니면 TRANSLATION
     * 4) 본문이 일본어만 → 방 제목에 'LINE韓国語通訳' 가 있어도 JAPANESE (v1.3.14 버그 수정)
     * 5) 본문이 비었고 제목이 일본어 → JAPANESE
     * 6) 그 밖은 OTHER
     */
    fun classify(title: String?, body: String?, sender: String? = null): LineMessageKind {
        val bodyStr = body.orEmpty()
        val explicitSender = sender?.trim()?.takeIf { it.isNotEmpty() }
        val prefixSender = if (explicitSender == null) senderPrefixOf(bodyStr) else null
        val who = explicitSender ?: prefixSender
        val text = if (explicitSender == null && prefixSender != null) textAfterSenderPrefix(bodyStr) else bodyStr
        val senderIsBot = who != null && isTranslationBot(who)
        val roomHasBot = isTranslationBot(title)

        if (hasHangul(bodyStr)) {
            return if (senderIsBot || roomHasBot || isTranslationBot(bodyStr)) LineMessageKind.TRANSLATION
            else LineMessageKind.KOREAN
        }
        if (who == null && isBotOnlyTitle(title)) return LineMessageKind.TRANSLATION
        if (senderIsBot) {
            return if (isJapaneseOnly(text) || isJapaneseOnly(bodyStr)) LineMessageKind.JAPANESE
            else LineMessageKind.TRANSLATION
        }
        if (isJapaneseOnly(bodyStr)) return LineMessageKind.JAPANESE
        if (bodyStr.isBlank() && isJapaneseOnly(title)) return LineMessageKind.JAPANESE
        return LineMessageKind.OTHER
    }

    /** 이미 표시 중인 일본어 알림을 한국어가 대신할지 (한국어 우선) */
    fun shouldReplaceWithKorean(existingKind: LineMessageKind, incomingKind: LineMessageKind): Boolean =
        (incomingKind == LineMessageKind.TRANSLATION || incomingKind == LineMessageKind.KOREAN) &&
            existingKind == LineMessageKind.JAPANESE

    /** MessagingStyle 에서 읽은 메시지 한 줄 */
    data class ChatLine(val sender: String?, val text: String)

    /**
     * v1.3.14: LINE 알림에 묶여 온 MessagingStyle 메시지(오래된→최신) 중 표시할 최신 줄을 고릅니다.
     * 최신부터 거꾸로 읽다가 텍스트가 있는 첫 줄을 고르므로, 일본어 원문 바로 뒤에 번역봇의
     * 한국어 번역이 함께 묶여 들어온 알림에서는 한국어 줄이 그대로 선택됩니다.
     * (그 줄의 sender 가 번역봇이면 classify 가 TRANSLATION → 한국어 우선으로 즉시 표시)
     */
    fun latestBundledLine(lines: List<ChatLine>): ChatLine? {
        for (i in lines.indices.reversed()) {
            if (lines[i].text.isNotBlank()) return lines[i]
        }
        return null
    }
}

/**
 * LINE 일본어 알림 보류 상태 기계.
 * 리스너가 알림을 받을 때마다 [evaluate] 를 부르고, 타이머가 울리면 [onTimeout] 을 확인합니다.
 */
class LineKoreanPriorityGate(
    private val holdMs: Long = LineKoreanBook.HOLD_MS,
    private val koreanWindowMs: Long = LineKoreanBook.KOREAN_PRIORITY_WINDOW_MS,
    private val botRoomHoldMs: Long = LineKoreanBook.BOT_ROOM_HOLD_MS
) {
    private val pendings = ArrayList<LinePending>()
    private val recentKorean = HashMap<String, Long>()

    fun pendingCount(): Int = pendings.size

    /** 방에 번역봇이 있으면 더 긴 보류 시간(3000ms), 아니면 1500ms */
    private fun holdForRoom(room: String): Long =
        if (LineKoreanBook.roomHasTranslationBot(room)) botRoomHoldMs else holdMs

    fun isPending(room: String, notificationKey: String): Boolean = indexOf(room, notificationKey) >= 0

    fun pendingFor(room: String, notificationKey: String): LinePending? {
        val i = indexOf(room, notificationKey)
        return if (i >= 0) pendings[i] else null
    }

    private fun indexOf(room: String, notificationKey: String): Int =
        pendings.indexOfFirst { (notificationKey.isNotEmpty() && it.notificationKey == notificationKey) || (room.isNotEmpty() && it.room == room) }

    private fun prune(now: Long) {
        val it = recentKorean.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (now - e.value > koreanWindowMs) it.remove()
        }
    }

    private fun hasRecentKorean(room: String, notificationKey: String, now: Long): Boolean {
        prune(now)
        for ((k, t) in recentKorean) {
            if ((notificationKey.isNotEmpty() && k == notificationKey) || (room.isNotEmpty() && k == room)) {
                if (now - t <= koreanWindowMs) return true
            }
        }
        return false
    }

    fun evaluate(room: String, notificationKey: String, kind: LineMessageKind, now: Long): LineGateDecision {
        return when (kind) {
            LineMessageKind.JAPANESE -> {
                // 같은 방에 방금 한국어가 표시됐다면 뒤늦게 도착한 일본어 원문은 버린다 (한국어 우선)
                if (hasRecentKorean(room, notificationKey, now)) {
                    LineGateDecision(hold = false, suppress = true, kind = kind)
                } else {
                    val idx = indexOf(room, notificationKey)
                    val h = holdForRoom(room)
                    val p = LinePending(room, notificationKey, now, now + h)
                    if (idx >= 0) pendings[idx] = p else pendings.add(p)
                    LineGateDecision(hold = true, replacedPending = idx >= 0, kind = kind, holdMs = h)
                }
            }
            LineMessageKind.TRANSLATION, LineMessageKind.KOREAN -> {
                val hadPending = pendings.isNotEmpty()
                pendings.clear()
                if (room.isNotEmpty()) recentKorean[room] = now
                if (notificationKey.isNotEmpty()) recentKorean[notificationKey] = now
                prune(now)
                LineGateDecision(hold = false, cancelAllPending = hadPending, kind = kind)
            }
            else -> LineGateDecision(hold = false, kind = kind)
        }
    }

    /**
     * 타이머 만료 확인. 아직 유효한 보류 항목이면 제거하고 반환하며(→ 원문 표시),
     * 이미 한국어로 대체됐거나 새 보류로 교체돼 기한이 남아 있으면 null 을 돌려줍니다.
     */
    fun onTimeout(room: String, notificationKey: String, now: Long): LinePending? {
        val idx = indexOf(room, notificationKey)
        if (idx < 0) return null
        val p = pendings[idx]
        if (now < p.deadlineAt) return null
        pendings.removeAt(idx)
        return p
    }

    /** 알림이 사라지면 그 알림의 보류를 취소합니다. 취소할 보류가 있었으면 true */
    fun onRemoved(notificationKey: String): Boolean {
        if (notificationKey.isEmpty()) return false
        return pendings.removeAll { it.notificationKey == notificationKey }
    }

    fun clear() {
        pendings.clear()
        recentKorean.clear()
    }
}
