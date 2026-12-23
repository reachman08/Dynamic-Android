package com.jihoon.dynamicisland

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.min

/**
 * v1.3.9: GitHub 원격 언어 팩 매니저.
 *
 * https://raw.githubusercontent.com/reachman08/Dynamic-Android/main/releases/languages.json
 * (schema 1)을 내려받아 filesDir/languages.json 에 캐시합니다.
 * 선택된 언어 코드가 원격 팩에 있으면 그 문자열을, 없으면 내장 strings.xml 리소스를 폴백으로 사용합니다.
 *
 * APK 기본 내장에는 zh(중국어)가 없지만 GitHub 원격 팩에는 zh(中文)가 들어 있어,
 * '언어 목록 업데이트' 후에는 중국어를 포함한 새 언어를 APK 재빌드 없이 선택·사용할 수 있습니다.
 */
object RemoteLanguageManager {

    const val UPDATE_URL =
        "https://raw.githubusercontent.com/reachman08/Dynamic-Android/main/releases/languages.json"
    const val SCHEMA_VERSION = 1
    private const val CACHE_NAME = "languages.json"
    private const val MAX_BYTES = 1024 * 1024
    private const val MAX_LANGUAGES = 40
    private const val MAX_STRINGS = 1500
    private const val MAX_VALUE_LEN = 2000
    private val KEY_RE = Regex("^[a-z0-9_]{1,64}$")

    data class LangEntry(
        val code: String,
        val name: String,
        val version: Int,
        val strings: Map<String, String>
    )

    data class Pack(
        val version: Int,
        val updatedAt: String,
        val languages: List<LangEntry>
    ) {
        fun byCode(code: String): LangEntry? =
            languages.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }

    @Volatile private var memPack: Pack? = null
    @Volatile private var memLoaded: Boolean = false

    fun cacheFile(context: Context): File = File(context.applicationContext.filesDir, CACHE_NAME)

    fun invalidate() {
        memLoaded = false
        memPack = null
    }

    /** 마지막으로 받아 둔 원격 언어 팩 (메모리 캐시 → 파일 캐시 순, 없거나 깨졌으면 null) */
    fun loadCached(context: Context): Pack? {
        if (memLoaded) return memPack
        val p = try {
            val f = cacheFile(context)
            if (!f.exists() || f.length() > MAX_BYTES) null
            else parsePack(f.readText(Charsets.UTF_8))
        } catch (_: Throwable) {
            null
        }
        memPack = p
        memLoaded = true
        return p
    }

    fun parsePack(json: String): Pack? {
        return try {
            val root = JSONObject(json)
            val schema = root.optInt("schema", 1)
            if (schema > SCHEMA_VERSION) return null
            val version = root.optInt("version", 0)
            val updatedAt = root.optString("updatedAt", "")
            val arr = root.optJSONArray("languages") ?: return null
            val list = ArrayList<LangEntry>()
            val seen = HashSet<String>()
            for (i in 0 until min(arr.length(), MAX_LANGUAGES)) {
                val o = arr.optJSONObject(i) ?: continue
                val code = o.optString("code", "").trim().lowercase(Locale.ROOT)
                if (!AppLocaleBook.isWellFormedTag(code)) continue
                if (!seen.add(code)) continue
                val name = o.optString("name", "").trim().take(32).ifEmpty { code }
                val strsObj = o.optJSONObject("strings") ?: continue
                val map = HashMap<String, String>()
                val keys = strsObj.keys()
                while (keys.hasNext() && map.size < MAX_STRINGS) {
                    val k = keys.next()
                    if (!KEY_RE.matches(k)) continue
                    val v = strsObj.optString(k, "")
                    if (v.isEmpty() || v.length > MAX_VALUE_LEN) continue
                    map[k] = v
                }
                if (map.isEmpty()) continue
                list.add(LangEntry(code, name, o.optInt("version", version), map))
            }
            if (list.isEmpty()) null else Pack(version, updatedAt, list)
        } catch (_: Throwable) {
            null
        }
    }

    /** 백그라운드로 languages.json 을 받아 캐시에 저장하고 메인 스레드 콜백으로 결과를 알립니다. */
    fun fetch(context: Context, callback: (Pack?, String?) -> Unit) {
        val app = context.applicationContext
        Thread {
            var pack: Pack? = null
            var err: String? = null
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(UPDATE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "DynamicAndroid/1.3.9")
                }
                val code = conn.responseCode
                if (code != 200) {
                    err = "HTTP $code"
                } else {
                    val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    if (text.length > MAX_BYTES) {
                        err = "too large"
                    } else {
                        val parsed = parsePack(text)
                        if (parsed == null) {
                            err = "parse error"
                        } else {
                            try {
                                val f = cacheFile(app)
                                val tmp = File(f.parentFile, f.name + ".tmp")
                                tmp.writeText(text, Charsets.UTF_8)
                                if (f.exists()) f.delete()
                                if (!tmp.renameTo(f)) {
                                    tmp.copyTo(f, overwrite = true)
                                    tmp.delete()
                                }
                            } catch (_: Throwable) {
                            }
                            invalidate()
                            memPack = parsed
                            memLoaded = true
                            pack = parsed
                        }
                    }
                }
            } catch (e: Exception) {
                err = e.javaClass.simpleName
            } finally {
                try {
                    conn?.disconnect()
                } catch (_: Throwable) {
                }
            }
            Handler(Looper.getMainLooper()).post { callback(pack, err) }
        }.start()
    }

    // ------------------------------------------------------------ 조회

    /** 현재 선택된 언어 코드(내장 또는 원격). system 이면 null */
    fun activeCode(context: Context): String? {
        val t = AppLocale.savedTag(context)
        return if (t == AppLocaleBook.TAG_SYSTEM) null else t
    }

    fun entry(context: Context, code: String?): LangEntry? {
        if (code == null) return null
        return loadCached(context)?.byCode(code)
    }

    /** 선택된 언어가 원격 팩에 있는지 (내장 언어도 팩에 번역이 있으면 true) */
    fun hasActiveRemote(context: Context): Boolean = entry(context, activeCode(context)) != null

    /**
     * 언어 선택 다이얼로그 목록 (code, 원격 팩 표시 이름).
     * 내장 언어(시스템 자동 + 8개) 뒤에, 원격 팩에만 있는 언어(예: zh)를 덧붙입니다.
     */
    fun dialogLanguages(context: Context): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (t in AppLocaleBook.supportedTags) out.add(t to "")
        val pack = loadCached(context)
        if (pack != null) {
            for (e in pack.languages) {
                if (e.code == AppLocaleBook.TAG_SYSTEM) continue
                if (AppLocaleBook.isBuiltin(e.code)) continue
                out.add(e.code to e.name)
            }
        }
        return out
    }

    fun remoteName(context: Context, code: String?): String? = entry(context, code)?.name

    /** 선택된 언어의 원격 문자열 (없으면 null) */
    fun remoteString(context: Context, code: String?, key: String): String? {
        if (code == null) return null
        return entry(context, code)?.strings?.get(key)
    }

    /**
     * 앱과 오버레이의 문자열 조회 진입점.
     * 선택된 언어 코드가 원격 언어 팩에 있으면 그 번역을, 없으면 내장 strings.xml 리소스를 돌려줍니다.
     */
    fun tr(context: Context, resId: Int, vararg args: Any): String {
        val active = activeCode(context)
        if (active != null) {
            val key = try {
                context.resources.getResourceEntryName(resId)
            } catch (_: Exception) {
                null
            }
            if (key != null) {
                val remote = remoteString(context, active, key)
                if (remote != null) {
                    return if (args.isEmpty()) remote else try {
                        String.format(Locale.getDefault(), remote, *args)
                    } catch (_: Exception) {
                        remote
                    }
                }
            }
        }
        return if (args.isEmpty()) context.getString(resId) else context.getString(resId, *args)
    }

    /**
     * XML 에서 @string/... 으로 정적으로 붙은 TextView 텍스트도 원격 팩 번역으로 바꿔 줍니다.
     * (형식 인자가 있는 문자열은 코드의 tr() 가 처리하므로 건너뜁니다.)
     */
    fun applyToViews(context: Context, root: View?) {
        root ?: return
        val active = activeCode(context) ?: return
        val entry = entry(context, active) ?: return
        val res = context.resources
        val overrides = HashMap<String, String>()
        for ((key, remote) in entry.strings) {
            if (remote.contains("%")) continue
            val id = try {
                res.getIdentifier(key, "string", context.packageName)
            } catch (_: Exception) {
                0
            }
            if (id == 0) continue
            val builtin = try {
                res.getString(id)
            } catch (_: Exception) {
                null
            } ?: continue
            if (builtin != remote) overrides[builtin] = remote
        }
        if (overrides.isEmpty()) return
        walkViews(root) { v ->
            if (v is TextView) {
                val t = v.text?.toString()
                if (t != null) overrides[t]?.let { v.text = it }
                val cd = v.contentDescription?.toString()
                if (cd != null) overrides[cd]?.let { v.contentDescription = it }
            }
        }
    }

    private fun walkViews(v: View, visit: (View) -> Unit) {
        visit(v)
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) walkViews(v.getChildAt(i), visit)
        }
    }
}
