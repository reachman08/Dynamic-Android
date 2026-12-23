package com.jihoon.dynamicisland

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.min

/**
 * v1.3.2: GitHub 원격 캐릭터 팩 매니저.
 *
 * https://raw.githubusercontent.com/reachman08/Dynamic-Android/main/releases/characters.json
 * 을 내려받아 filesDir/characters.json 에 캐시하고, 실패하면 내장 16종 + 마지막 캐시로 안전 동작합니다.
 * 모든 도형은 순수 데이터(SVG pathData + 간단 도형)이며 SvgPathParser 로 안전하게 파싱합니다.
 */
object RemoteCharacterManager {

    const val UPDATE_URL =
        "https://raw.githubusercontent.com/reachman08/Dynamic-Android/main/releases/characters.json"
    private const val CACHE_NAME = "characters.json"
    private const val MAX_BYTES = 512 * 1024

    data class RemotePack(
        val version: Int,
        val updatedAt: String,
        val characters: List<RemoteCharacter>
    )

    fun cacheFile(context: Context): File =
        File(context.applicationContext.filesDir, CACHE_NAME)

    /** 마지막으로 받아 둔 원격 캐릭터 팩 (없거나 깨졌으면 null) */
    fun loadCached(context: Context): RemotePack? {
        return try {
            val f = cacheFile(context)
            if (!f.exists() || f.length() > MAX_BYTES) null
            else parsePack(f.readText(Charsets.UTF_8))
        } catch (_: Throwable) {
            null
        }
    }

    fun parsePack(json: String): RemotePack? {
        return try {
            val root = JSONObject(json)
            val version = root.optInt("version", 0)
            val updatedAt = root.optString("updatedAt", "")
            val arr = root.optJSONArray("characters") ?: return null
            val list = ArrayList<RemoteCharacter>()
            val seen = HashSet<String>()
            for (i in 0 until min(arr.length(), 40)) {
                val c = arr.optJSONObject(i) ?: continue
                val id = c.optString("id", "").trim().uppercase()
                if (!id.matches(Regex("[A-Z0-9_]{2,24}"))) continue
                if (IslandCharacters.isBuiltin(id)) continue
                if (!seen.add(id)) continue
                val shapesArr = c.optJSONArray("shapes") ?: continue
                val shapes = ArrayList<RemoteShape>()
                for (j in 0 until min(shapesArr.length(), 64)) {
                    val sh = shapesArr.optJSONObject(j) ?: continue
                    parseShape(sh)?.let { shapes.add(it) }
                }
                if (shapes.isEmpty()) continue
                list.add(
                    RemoteCharacter(
                        id = id,
                        nameKo = c.optString("name_ko", "").trim().take(24),
                        nameEn = c.optString("name_en", "").trim().take(24),
                        nameJa = c.optString("name_ja", "").trim().take(24),
                        category = c.optString("category", "bonus").trim().take(24),
                        accentHex = c.optString("accent_hex", "#FFFFFF").trim().take(9),
                        anim = c.optString("anim", "breathe").trim().lowercase().take(12),
                        viewBox = c.optDouble("viewBox", 100.0).toFloat().takeIf { it.isFinite() }
                            ?.coerceIn(20f, 200f) ?: 100f,
                        shapes = shapes
                    )
                )
            }
            RemotePack(version, updatedAt, list)
        } catch (_: Throwable) {
            null
        }
    }

    private fun num(o: JSONObject, k: String, def: Float = 0f): Float {
        val v = o.optDouble(k, def.toDouble()).toFloat()
        return if (v.isNaN() || v.isInfinite()) def else v.coerceIn(-1000f, 1000f)
    }

    private fun optStr(o: JSONObject, k: String): String? {
        val s = o.optString(k, "").trim()
        return s.ifEmpty { null }
    }

    private fun parseShape(o: JSONObject): RemoteShape? {
        val type = o.optString("type", "").trim().lowercase()
        val fill = optStr(o, "fill")
        val stroke = optStr(o, "stroke")
        var sw = num(o, "strokeWidth", 0f).coerceIn(0f, 30f)
        if (stroke != null && sw <= 0f) sw = 3f
        val alpha = num(o, "alpha", 1f).coerceIn(0f, 1f)
        if (fill == null && stroke == null) return null
        return when (type) {
            "path" -> {
                val d = o.optString("d", "").ifBlank { o.optString("pathData", "") }
                val p = SvgPathParser.parse(d) ?: return null
                RemoteShape(type = "path", path = p, fill = fill, stroke = stroke, strokeWidth = sw, alpha = alpha)
            }
            "circle" -> RemoteShape(
                type = "circle", cx = num(o, "cx"), cy = num(o, "cy"), r = num(o, "r").coerceIn(0f, 500f),
                fill = fill, stroke = stroke, strokeWidth = sw, alpha = alpha
            )
            "oval" -> RemoteShape(
                type = "oval", cx = num(o, "cx"), cy = num(o, "cy"),
                rx = num(o, "rx").coerceIn(0f, 500f), ry = num(o, "ry").coerceIn(0f, 500f),
                fill = fill, stroke = stroke, strokeWidth = sw, alpha = alpha
            )
            "roundrect" -> RemoteShape(
                type = "roundrect", x = num(o, "x"), y = num(o, "y"),
                w = num(o, "w").coerceIn(0f, 500f), h = num(o, "h").coerceIn(0f, 500f),
                corner = num(o, "rx", num(o, "corner", 0f)).coerceAtLeast(0f),
                fill = fill, stroke = stroke, strokeWidth = sw, alpha = alpha
            )
            "rect" -> RemoteShape(
                type = "rect", x = num(o, "x"), y = num(o, "y"),
                w = num(o, "w").coerceIn(0f, 500f), h = num(o, "h").coerceIn(0f, 500f),
                fill = fill, stroke = stroke, strokeWidth = sw, alpha = alpha
            )
            "line" -> RemoteShape(
                type = "line", x1 = num(o, "x1"), y1 = num(o, "y1"), x2 = num(o, "x2"), y2 = num(o, "y2"),
                fill = fill, stroke = stroke ?: fill, strokeWidth = sw, alpha = alpha
            )
            else -> null
        }
    }

    /** 백그라운드로 characters.json 을 받아 캐시에 저장하고 메인 스레드 콜백으로 결과를 알립니다. */
    fun fetch(context: Context, callback: (RemotePack?, String?) -> Unit) {
        val app = context.applicationContext
        Thread {
            var pack: RemotePack? = null
            var err: String? = null
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(UPDATE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "DynamicAndroid/1.3.2")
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
}
