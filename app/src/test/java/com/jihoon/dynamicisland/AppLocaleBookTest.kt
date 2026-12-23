package com.jihoon.dynamicisland

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.9: 인앱 언어 선택 정책 단위 테스트 (순수 Kotlin).
 * - APK 내장: 시스템 자동 + 8개 언어(ko·en·ja·fil·my·vi·ru·es), zh 는 내장 아님
 * - 원격 언어 팩 코드(zh, th 등)는 resolveTag 에서 유지
 * - 태그 정규화(대소문자·지역 변형·미지원 → system)와 Locale 매핑
 */
class AppLocaleBookTest {

    @Test
    fun supportedTags_areSystemPlusEightBuiltinLanguages_withoutChinese() {
        assertEquals(9, AppLocaleBook.supportedTags.size)
        assertEquals(
            listOf("system", "ko", "en", "ja", "fil", "my", "vi", "ru", "es"),
            AppLocaleBook.supportedTags
        )
        assertFalse(AppLocaleBook.supportedTags.contains("zh"))
        assertFalse(AppLocaleBook.localeFolderSuffixes.contains("zh"))
        assertEquals(8, AppLocaleBook.localeFolderSuffixes.size)
    }

    @Test
    fun normalize_handlesRegionAndAliasVariants() {
        assertEquals("ko", AppLocaleBook.normalize("ko-KR"))
        assertEquals("en", AppLocaleBook.normalize("en_US"))
        assertEquals("ja", AppLocaleBook.normalize("ja-JP"))
        assertEquals("fil", AppLocaleBook.normalize("fil-PH"))
        assertEquals("fil", AppLocaleBook.normalize("tl"))
        assertEquals("fil", AppLocaleBook.normalize("PH"))
        assertEquals("my", AppLocaleBook.normalize("my-MM"))
        assertEquals("my", AppLocaleBook.normalize("bur"))
        assertEquals("vi", AppLocaleBook.normalize("vi-VN"))
        assertEquals("ru", AppLocaleBook.normalize("ru-RU"))
        assertEquals("es", AppLocaleBook.normalize("es-MX"))
        assertEquals("ko", AppLocaleBook.normalize("KO"))
    }

    @Test
    fun normalize_unknownBlankAndChineseFallBackToSystem() {
        assertEquals("system", AppLocaleBook.normalize(null))
        assertEquals("system", AppLocaleBook.normalize(""))
        assertEquals("system", AppLocaleBook.normalize("   "))
        assertEquals("system", AppLocaleBook.normalize("zh"))
        assertEquals("system", AppLocaleBook.normalize("zh-CN"))
        assertEquals("system", AppLocaleBook.normalize("zh-TW"))
        assertEquals("system", AppLocaleBook.normalize("fr"))
        assertEquals("system", AppLocaleBook.normalize("system"))
        assertEquals("system", AppLocaleBook.normalize("auto"))
    }

    @Test
    fun resolveTag_keepsRemoteCodes_includingChineseFromGithubPack() {
        assertEquals("ko", AppLocaleBook.resolveTag("ko-KR"))
        assertEquals("system", AppLocaleBook.resolveTag("system"))
        assertEquals("system", AppLocaleBook.resolveTag(null))
        assertEquals("system", AppLocaleBook.resolveTag("hello world"))
        assertEquals("system", AppLocaleBook.resolveTag("!!"))
        // zh 는 APK 내장이 아니지만 GitHub 원격 언어 팩에서 올 수 있으므로 유지
        assertEquals("zh", AppLocaleBook.resolveTag("zh"))
        assertEquals("zh", AppLocaleBook.resolveTag("zh-CN"))
        // 원격 언어 팩이 추가할 수 있는 다른 코드
        assertEquals("th", AppLocaleBook.resolveTag("th"))
        assertEquals("pt-br", AppLocaleBook.resolveTag("PT-BR"))
        assertTrue(AppLocaleBook.isWellFormedTag("th"))
        assertTrue(AppLocaleBook.isWellFormedTag("zh"))
        assertTrue(AppLocaleBook.isWellFormedTag("pt-br"))
        assertFalse(AppLocaleBook.isWellFormedTag("not a tag"))
        assertFalse(AppLocaleBook.isWellFormedTag(""))
    }

    @Test
    fun builtinAndSupported_excludeChinese() {
        for (t in AppLocaleBook.supportedTags) assertTrue(AppLocaleBook.isSupported(t))
        assertTrue(AppLocaleBook.isSupported("fil-PH"))
        assertFalse("zh 는 내장 지원 아님", AppLocaleBook.isSupported("zh"))
        assertFalse(AppLocaleBook.isSupported("fr"))
        assertTrue(AppLocaleBook.isBuiltin("ko"))
        assertFalse(AppLocaleBook.isBuiltin("zh"))
        assertFalse(AppLocaleBook.isBuiltin("th"))
        assertFalse(AppLocaleBook.isBuiltin("system"))
        assertTrue(AppLocaleBook.isSystem("system"))
        assertTrue(AppLocaleBook.isSystem(null))
        assertFalse(AppLocaleBook.isSystem("ko"))
        assertFalse(AppLocaleBook.isSystem("zh"))
        assertFalse(AppLocaleBook.isSystem("th"))
    }

    @Test
    fun localeFor_mapsEachLanguage() {
        assertNull("system 은 기기 언어 유지", AppLocaleBook.localeFor("system"))
        assertEquals(Locale.KOREAN, AppLocaleBook.localeFor("ko"))
        assertEquals(Locale.ENGLISH, AppLocaleBook.localeFor("en"))
        assertEquals(Locale.JAPANESE, AppLocaleBook.localeFor("ja"))
        assertEquals("fil", AppLocaleBook.localeFor("fil")!!.language)
        assertEquals("my", AppLocaleBook.localeFor("my")!!.language)
        assertEquals("vi", AppLocaleBook.localeFor("vi")!!.language)
        assertEquals("ru", AppLocaleBook.localeFor("ru")!!.language)
        assertEquals("es", AppLocaleBook.localeFor("es")!!.language)
        // 원격(zh) · 신규 코드는 Locale 로 변환
        assertEquals(Locale.SIMPLIFIED_CHINESE, AppLocaleBook.localeFor("zh"))
        assertEquals("th", AppLocaleBook.localeFor("th")!!.language)
    }
}
