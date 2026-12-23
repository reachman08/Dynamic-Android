package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.10: LINE 한국어 우선 단위 테스트 (순수 Kotlin).
 * - 번역봇 판별 (LINE韓国語通訳 / 한국어통역 / Korean Interpreter)
 * - 일본어 보류 → 1.5초 안 한국어 도착 시 즉시 교체 (일본어 표시 0)
 * - 1.5초 만료 시 보류한 일본어 원문 표시
 * - 한글 일반 메시지 즉시 표시 / 한국어 우선(뒤늦은 일본어 억제)
 */
class LineKoreanPriorityTest {

    private val room = "HITOMI"
    private val key = "jp.naver.line.android|1|"

    // ---------- 분류 · 봇 판별 ----------

    @Test
    fun translationBot_detectedByAllMarkers() {
        assertTrue(LineKoreanBook.isTranslationBot("LINE韓国語通訳", "안녕하세요 번역문"))
        assertTrue(LineKoreanBook.isTranslationBot("한국어통역", "번역"))
        assertTrue(LineKoreanBook.isTranslationBot("Korean Interpreter", "hello"))
        assertTrue(LineKoreanBook.isTranslationBot("koreaninterpreter", ""))
        assertTrue(LineKoreanBook.isTranslationBot("", "LINE韓国語通訳: 안녕"))
        assertFalse(LineKoreanBook.isTranslationBot("HITOMI", "こんにちは"))
    }

    @Test
    fun classify_japaneseKoreanBotOther() {
        assertEquals(LineMessageKind.JAPANESE, LineKoreanBook.classify("HITOMI", "こんにちは、元気？"))
        assertEquals(LineMessageKind.JAPANESE, LineKoreanBook.classify("HITOMI", "東京駅に着いた"))
        assertEquals(LineMessageKind.KOREAN, LineKoreanBook.classify("HITOMI", "안녕하세요"))
        assertEquals(LineMessageKind.TRANSLATION, LineKoreanBook.classify("LINE韓国語通訳", "안녕하세요, 잘 지내?"))
        assertEquals(LineMessageKind.TRANSLATION, LineKoreanBook.classify("LINE韓国語通訳", "こんにちは"))
        assertEquals(LineMessageKind.OTHER, LineKoreanBook.classify("HITOMI", "😀"))
        // 한글이 섞이면 일본어 문자가 있어도 한국어로 본다
        assertEquals(LineMessageKind.KOREAN, LineKoreanBook.classify("HITOMI", "東京(도쿄) 도착"))
    }

    @Test
    fun japaneseOnly_helper() {
        assertTrue(LineKoreanBook.isJapaneseOnly("こんにちは"))
        assertTrue(LineKoreanBook.isJapaneseOnly("カタカナ"))
        assertTrue(LineKoreanBook.isJapaneseOnly("東京駅"))
        assertFalse(LineKoreanBook.isJapaneseOnly("안녕하세요"))
        assertFalse(LineKoreanBook.isJapaneseOnly("東京 도착"))
        assertFalse(LineKoreanBook.isJapaneseOnly("hello"))
        assertFalse(LineKoreanBook.isJapaneseOnly(""))
    }

    @Test
    fun linePackages_match() {
        assertTrue(LineKoreanBook.isLinePackage("jp.naver.line.android"))
        assertTrue(LineKoreanBook.isLinePackage("jp.naver.line.android.lite"))
        assertFalse(LineKoreanBook.isLinePackage("com.kakao.talk"))
        assertFalse(LineKoreanBook.isLinePackage(null))
    }

    // ---------- 보류 → 한국어 교체 / 만료 → 원문 ----------

    @Test
    fun japanese_isHeld_thenKoreanReplacesImmediately() {
        val gate = LineKoreanPriorityGate()
        val t0 = 1000L
        val d1 = gate.evaluate(room, key, LineMessageKind.JAPANESE, t0)
        assertTrue(d1.hold)
        assertFalse(d1.suppress)
        assertEquals(1, gate.pendingCount())
        assertEquals(t0 + 1500L, gate.pendingFor(room, key)!!.deadlineAt)
        // 아직 한국어가 오지 않았으므로 타이머(만료 전)는 아무것도 표시하지 않음
        assertNull(gate.onTimeout(room, key, t0 + 1000L))

        // 1.5초 안에 번역봇 한국어 도착 → 보류 취소, 즉시 표시
        val d2 = gate.evaluate(room, key, LineMessageKind.TRANSLATION, t0 + 800L)
        assertFalse(d2.hold)
        assertTrue(d2.cancelAllPending)
        assertEquals(0, gate.pendingCount())
        // 이후 옛 타이머가 울려도 표시할 보류가 없음 (일본어 깜빡임 0)
        assertNull(gate.onTimeout(room, key, t0 + 1500L))
    }

    @Test
    fun japanese_expiresWithoutTranslation_showsOriginal() {
        val gate = LineKoreanPriorityGate()
        val t0 = 5000L
        assertTrue(gate.evaluate(room, key, LineMessageKind.JAPANESE, t0).hold)
        // 만료 전
        assertNull(gate.onTimeout(room, key, t0 + 1499L))
        // 1500ms 만료 → 보류 항목 반환 → 원문 표시
        val fired = gate.onTimeout(room, key, t0 + 1500L)
        assertNotNull(fired)
        assertEquals(room, fired!!.room)
        assertEquals(0, gate.pendingCount())
        // 한 번 표시한 보류는 다시 반환하지 않음
        assertNull(gate.onTimeout(room, key, t0 + 1500L))
    }

    @Test
    fun koreanMessage_showsImmediately_withoutWaiting() {
        val gate = LineKoreanPriorityGate()
        val d = gate.evaluate(room, key, LineMessageKind.KOREAN, 100L)
        assertFalse(d.hold)
        assertFalse(d.suppress)
        assertFalse(d.cancelAllPending)
        assertEquals(0, gate.pendingCount())
    }

    @Test
    fun koreanWithoutPending_thenJapanese_isSuppressed() {
        val gate = LineKoreanPriorityGate()
        val t0 = 100L
        assertFalse(gate.evaluate(room, key, LineMessageKind.KOREAN, t0).hold)
        // 같은 방에 직후 도착한 일본어 원문은 억제 (한국어 우선)
        val d = gate.evaluate(room, key, LineMessageKind.JAPANESE, t0 + 500L)
        assertTrue(d.suppress)
        assertFalse(d.hold)
        assertEquals(0, gate.pendingCount())
        // 창(1500ms)이 지나면 다시 정상 보류
        val d2 = gate.evaluate(room, key, LineMessageKind.JAPANESE, t0 + 2500L)
        assertTrue(d2.hold)
        assertFalse(d2.suppress)
    }

    @Test
    fun otherRoomKorean_cancelsAllPending_koreanFirst() {
        val gate = LineKoreanPriorityGate()
        assertTrue(gate.evaluate("ROOM_A", "kA", LineMessageKind.JAPANESE, 100L).hold)
        val d = gate.evaluate("ROOM_B", "kB", LineMessageKind.TRANSLATION, 300L)
        assertFalse(d.hold)
        assertTrue(d.cancelAllPending)
        assertEquals(0, gate.pendingCount())
    }

    @Test
    fun secondJapaneseReplacesPending_resetsDeadline() {
        val gate = LineKoreanPriorityGate()
        assertTrue(gate.evaluate(room, key, LineMessageKind.JAPANESE, 100L).hold)
        val d2 = gate.evaluate(room, key, LineMessageKind.JAPANESE, 900L)
        assertTrue(d2.hold)
        assertTrue(d2.replacedPending)
        assertEquals(1, gate.pendingCount())
        assertEquals(900L + 1500L, gate.pendingFor(room, key)!!.deadlineAt)
        // 옛 타이머 시각(1600ms)에는 새 기한 전이므로 null
        assertNull(gate.onTimeout(room, key, 1600L))
        assertNotNull(gate.onTimeout(room, key, 2400L))
    }

    @Test
    fun removal_cancelsPending() {
        val gate = LineKoreanPriorityGate()
        assertTrue(gate.evaluate(room, key, LineMessageKind.JAPANESE, 100L).hold)
        assertTrue(gate.onRemoved(key))
        assertFalse(gate.onRemoved("other|1|"))
        assertEquals(0, gate.pendingCount())
        assertNull(gate.onTimeout(room, key, 5000L))
    }

    @Test
    fun sameRoomMatchedByRoomOrKey() {
        val gate = LineKoreanPriorityGate()
        assertTrue(gate.evaluate(room, "jp.naver.line.android|1|", LineMessageKind.JAPANESE, 100L).hold)
        // 알림 키가 달라도 같은 방 이름이면 한국어가 보류를 취소
        val d = gate.evaluate(room, "jp.naver.line.android|2|", LineMessageKind.KOREAN, 400L)
        assertTrue(d.cancelAllPending)
        assertEquals(0, gate.pendingCount())
    }

    @Test
    fun clear_emptiesEverything() {
        val gate = LineKoreanPriorityGate()
        assertTrue(gate.evaluate(room, key, LineMessageKind.JAPANESE, 100L).hold)
        gate.clear()
        assertEquals(0, gate.pendingCount())
        assertFalse(gate.isPending(room, key))
    }

    @Test
    fun shouldReplaceWithKorean() {
        assertTrue(LineKoreanBook.shouldReplaceWithKorean(LineMessageKind.JAPANESE, LineMessageKind.TRANSLATION))
        assertTrue(LineKoreanBook.shouldReplaceWithKorean(LineMessageKind.JAPANESE, LineMessageKind.KOREAN))
        assertFalse(LineKoreanBook.shouldReplaceWithKorean(LineMessageKind.JAPANESE, LineMessageKind.JAPANESE))
        assertFalse(LineKoreanBook.shouldReplaceWithKorean(LineMessageKind.KOREAN, LineMessageKind.TRANSLATION))
    }
}
