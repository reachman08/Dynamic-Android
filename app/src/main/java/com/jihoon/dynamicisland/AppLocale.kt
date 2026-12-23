package com.jihoon.dynamicisland

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/**
 * v1.3.9: 인앱 언어 선택을 실제 리소스에 적용하는 Android 헬퍼.
 * AppCompat 없이(외부 라이브러리 0) Activity·Service·NotificationListenerService 의
 * attachBaseContext 에서 base 를 감싼 Context 로 교체합니다.
 */
object AppLocale {
    const val PREFS_NAME = "island_prefs"
    const val KEY_APP_LANGUAGE = "app_language"

    /** 저장된 원문 값 (정규화 전) — 원격 언어 팩 코드(zh, th 등)를 보존하기 위해 사용 */
    fun rawSavedTag(base: Context): String = try {
        val sp = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.getString(KEY_APP_LANGUAGE, AppLocaleBook.TAG_SYSTEM) ?: AppLocaleBook.TAG_SYSTEM
    } catch (_: Exception) {
        AppLocaleBook.TAG_SYSTEM
    }

    /** 해석된 태그: 내장 대표 태그 또는 원격 언어 코드, 아니면 system */
    fun savedTag(base: Context): String = AppLocaleBook.resolveTag(rawSavedTag(base))

    /** system 이면 원본 base 그대로, 아니면 선택 언어 Locale 로 감싼 Context 를 돌려줍니다. */
    fun wrap(base: Context, tag: String = savedTag(base)): Context {
        val locale = AppLocaleBook.localeFor(tag)
        val systemLocale = try {
            Resources.getSystem().configuration.locales[0]
        } catch (_: Exception) {
            Locale.getDefault()
        }
        return try {
            Locale.setDefault(locale ?: systemLocale)
            if (locale == null) {
                base
            } else {
                val config = Configuration(base.resources.configuration)
                config.setLocale(locale)
                config.setLayoutDirection(locale)
                base.createConfigurationContext(config)
            }
        } catch (_: Exception) {
            base
        }
    }

    /** 이미 만들어진 컴포넌트(알림 리스너 등)에서 최신 설정 언어로 리소스를 읽을 때 사용 */
    fun localized(base: Context): Context = wrap(base, savedTag(base))
}
