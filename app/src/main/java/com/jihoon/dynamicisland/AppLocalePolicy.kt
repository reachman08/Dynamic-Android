package com.jihoon.dynamicisland

import java.util.Locale

/**
 * v1.3.9: 인앱 언어 선택 정책 — 순수 Kotlin(JVM 단위 테스트 대상, Android import 없음).
 *
 * 최종 확정 (2026-12-23 18:19 JST):
 *  - APK 기본 내장: 시스템 자동(system) + 8개 언어
 *      한국어(ko) · English(en) · 日本語(ja) · Filipino(fil) · မြန်မာ(my) · Tiếng Việt(vi) · Русский(ru) · Español(es)
 *    → 중국어(zh)는 APK에 내장하지 않음(values-zh 없음).
 *  - GitHub 원격 언어 팩(releases/languages.json)에는 zh(中文) 포함 — '언어 목록 업데이트' 후 선택 가능.
 * 원격 언어 팩으로 새 언어 코드(예: zh, th)가 추가될 수 있으므로 resolveTag() 는 형식이 올바른
 * 미지원 코드를 그대로 유지합니다.
 */
object AppLocaleBook {
    const val TAG_SYSTEM = "system"
    const val TAG_KO = "ko"
    const val TAG_EN = "en"
    const val TAG_JA = "ja"
    const val TAG_FIL = "fil"
    const val TAG_MY = "my"
    const val TAG_VI = "vi"
    const val TAG_RU = "ru"
    const val TAG_ES = "es"
    /** 원격 언어 팩 전용(APK 비내장) — 중국어 */
    const val TAG_ZH_REMOTE = "zh"

    /** 다이얼로그에 표시할 내장 언어 순서 */
    val supportedTags: List<String> = listOf(
        TAG_SYSTEM, TAG_KO, TAG_EN, TAG_JA, TAG_FIL, TAG_MY, TAG_VI, TAG_RU, TAG_ES
    )

    /** 리소스 로케일 폴더(values-*) 접미사 — system 은 없음. zh 는 원격 전용이라 내장 폴더가 없습니다. */
    val localeFolderSuffixes: List<String> = listOf(
        TAG_KO, TAG_EN, TAG_JA, TAG_FIL, TAG_MY, TAG_VI, TAG_RU, TAG_ES
    )

    private val TAG_RE = Regex("^[a-z]{2,3}(-[a-z0-9]{2,4})?$")

    /** 원격 언어 팩이 추가할 수 있는 형식의 언어 코드인지 (예: zh, th, pt-br) */
    fun isWellFormedTag(tag: String?): Boolean {
        val t = tag?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (t.isEmpty()) return false
        return TAG_RE.matches(t)
    }

    /** APK 내장 언어인지 (zh 는 원격 전용이라 내장이 아님) */
    fun isBuiltin(tag: String?): Boolean {
        val n = normalize(tag)
        return n != TAG_SYSTEM && n in supportedTags
    }

    /** 알 수 없는/비어 있는 값은 system 으로 정규화하고, "ko-KR"·"tl"·"fil-PH" 같은 변형도 대표 태그로 접습니다.
     *  zh 는 내장 언어가 아니므로 normalize 결과는 system 이고, resolveTag 에서 원격 코드로 유지됩니다. */
    fun normalize(tag: String?): String {
        val t = tag?.trim()?.lowercase(Locale.ROOT) ?: return TAG_SYSTEM
        if (t.isEmpty()) return TAG_SYSTEM
        return when {
            t == TAG_SYSTEM || t == "auto" -> TAG_SYSTEM
            t == TAG_FIL || t == "tl" || t == "ph" || t.startsWith("fil-") || t.startsWith("tl-") -> TAG_FIL
            t == TAG_MY || t == "bur" || t == "mm" || t.startsWith("my-") -> TAG_MY
            t.startsWith(TAG_KO) -> TAG_KO
            t.startsWith(TAG_EN) -> TAG_EN
            t.startsWith(TAG_JA) -> TAG_JA
            t.startsWith(TAG_VI) -> TAG_VI
            t.startsWith(TAG_RU) -> TAG_RU
            t.startsWith(TAG_ES) -> TAG_ES
            else -> TAG_SYSTEM
        }
    }

    /**
     * 저장/선택 값 해석: 내장 언어면 대표 태그, 아니면 원격 언어 팩이 추가했을 수 있는
     * 올바른 형식의 코드(예: "zh", "th")를 그대로 유지, 그 밖에는 system.
     */
    fun resolveTag(tag: String?): String {
        val n = normalize(tag)
        if (n != TAG_SYSTEM) return n
        val t = tag?.trim()?.lowercase(Locale.ROOT) ?: return TAG_SYSTEM
        if (t == TAG_SYSTEM || t == "auto" || t.isEmpty()) return TAG_SYSTEM
        // 원격 팩의 중국어는 zh 하나로 표기 — zh-CN/zh-TW 등도 zh 로 접음
        if (t == TAG_ZH_REMOTE || t.startsWith("zh-")) return TAG_ZH_REMOTE
        return if (isWellFormedTag(t)) t else TAG_SYSTEM
    }

    fun isSupported(tag: String?): Boolean {
        val raw = tag?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (raw.isEmpty()) return false
        if (raw == TAG_SYSTEM || raw == "auto") return true
        return normalize(raw) != TAG_SYSTEM
    }

    fun isSystem(tag: String?): Boolean = resolveTag(tag) == TAG_SYSTEM

    /** system 이면 null (기기 언어 그대로), 아니면 적용할 Locale. 원격 코드는 BCP-47 태그로 변환. */
    fun localeFor(tag: String?): Locale? {
        val r = resolveTag(tag)
        return when (r) {
            TAG_SYSTEM -> null
            TAG_KO -> Locale.KOREAN
            TAG_EN -> Locale.ENGLISH
            TAG_JA -> Locale.JAPANESE
            TAG_ZH_REMOTE -> Locale.SIMPLIFIED_CHINESE
            TAG_FIL -> Locale("fil", "PH")
            TAG_MY -> Locale("my", "MM")
            TAG_VI -> Locale("vi", "VN")
            TAG_RU -> Locale("ru", "RU")
            TAG_ES -> Locale("es", "ES")
            else -> if (isWellFormedTag(r)) Locale.forLanguageTag(r) else null
        }
    }
}
