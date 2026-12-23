package com.jihoon.dynamicisland

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * v1.3.2: GitHub 릴리스 기반 인앱 앱 업데이트 매니저.
 *
 * releases/update.json 을 읽어 최신 versionCode/versionName·APK URL·SHA-256·변경 내역을 확인하고,
 * APK 를 cacheDir/apk/update.apk 로 내려받아 자체 ContentProvider(FileProvider 경로)로
 * 시스템 설치기에 안전하게 전달합니다.
 */
data class UpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val apkUrl: String,
    val sha256: String,
    val releasedAt: String,
    val notesKo: String,
    val notesEn: String,
    val notesJa: String
) {
    fun notes(lang: String): String = when (lang) {
        "ko" -> notesKo
        "ja" -> notesJa
        else -> notesEn
    }.ifBlank { notesEn.ifBlank { notesKo } }
}

object AppUpdateManager {

    const val UPDATE_URL =
        "https://raw.githubusercontent.com/reachman08/Dynamic-Android/main/releases/update.json"
    const val DEFAULT_APK_URL =
        "https://github.com/reachman08/Dynamic-Android/raw/main/releases/DynamicAndroid-app-debug.apk"
    private const val MAX_JSON_BYTES = 128 * 1024
    private const val MAX_APK_BYTES = 80L * 1024 * 1024

    fun currentVersionCode(context: Context): Int = try {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    } catch (_: Throwable) {
        0
    }

    fun currentVersionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.3.2"
    } catch (_: Throwable) {
        "1.3.2"
    }

    fun parse(json: String): UpdateInfo? {
        return try {
            val o = JSONObject(json)
            val code = o.optInt("latestVersionCode", 0)
            val name = o.optString("latestVersionName", "").trim()
            if (code <= 0 || name.isEmpty()) return null
            val apkUrl = o.optString("apkUrl", DEFAULT_APK_URL).trim().ifEmpty { DEFAULT_APK_URL }
            if (!apkUrl.startsWith("https://")) return null
            UpdateInfo(
                latestVersionCode = code,
                latestVersionName = name.take(24),
                apkUrl = apkUrl,
                sha256 = o.optString("sha256", "").trim().lowercase().take(64),
                releasedAt = o.optString("releasedAt", "").trim().take(40),
                notesKo = o.optString("notes_ko", "").trim().take(600),
                notesEn = o.optString("notes_en", "").trim().take(600),
                notesJa = o.optString("notes_ja", "").trim().take(600)
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun isNewer(context: Context, info: UpdateInfo): Boolean =
        info.latestVersionCode > currentVersionCode(context)

    /** update.json 확인 (백그라운드 → 메인 콜백) */
    fun check(callback: (UpdateInfo?, String?) -> Unit) {
        Thread {
            var info: UpdateInfo? = null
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
                    if (text.length > MAX_JSON_BYTES) err = "too large"
                    else {
                        val parsed = parse(text)
                        if (parsed == null) err = "parse error" else info = parsed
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
            Handler(Looper.getMainLooper()).post { callback(info, err) }
        }.start()
    }

    fun apkDir(context: Context): File =
        File(context.applicationContext.cacheDir, "apk").apply { mkdirs() }

    fun apkFile(context: Context): File = File(apkDir(context), "update.apk")

    fun sha256(file: File): String {
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Throwable) {
            ""
        }
    }

    /** APK 다운로드 + SHA-256 검증 (진행률 0~100, 메인 스레드 콜백) */
    fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
        onDone: (File?, String?) -> Unit
    ) {
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        Thread {
            var out: File? = null
            var err: String? = null
            var conn: HttpURLConnection? = null
            var fos: FileOutputStream? = null
            try {
                val dir = apkDir(app)
                val tmp = File(dir, "update.apk.part")
                val target = File(dir, "update.apk")
                if (tmp.exists()) tmp.delete()
                conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "DynamicAndroid/1.3.2")
                }
                val code = conn.responseCode
                if (code != 200) {
                    err = "HTTP $code"
                } else {
                    val total = conn.contentLengthLong
                    if (total > MAX_APK_BYTES) {
                        err = "too large"
                    } else {
                        fos = FileOutputStream(tmp)
                        conn.inputStream.use { input ->
                            val buf = ByteArray(64 * 1024)
                            var written = 0L
                            var lastPct = -1
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                written += n
                                if (written > MAX_APK_BYTES) throw IllegalStateException("too large")
                                fos.write(buf, 0, n)
                                if (total > 0) {
                                    val pct = ((written * 100) / total).toInt().coerceIn(0, 100)
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        main.post { onProgress(pct) }
                                    }
                                }
                            }
                        }
                        fos.flush()
                        fos.close()
                        fos = null
                        val size = tmp.length()
                        if (size < 100_000L) {
                            err = "download incomplete"
                        } else if (info.sha256.length == 64) {
                            val got = sha256(tmp)
                            if (!got.equals(info.sha256, ignoreCase = true)) {
                                err = "checksum mismatch"
                            }
                        }
                        if (err == null) {
                            if (target.exists()) target.delete()
                            if (!tmp.renameTo(target)) {
                                tmp.copyTo(target, overwrite = true)
                                tmp.delete()
                            }
                            out = target
                        } else {
                            tmp.delete()
                        }
                    }
                }
            } catch (e: Exception) {
                err = e.javaClass.simpleName
            } finally {
                try {
                    fos?.close()
                } catch (_: Throwable) {
                }
                try {
                    conn?.disconnect()
                } catch (_: Throwable) {
                }
            }
            main.post { onDone(out, err) }
        }.start()
    }

    fun canInstallPackages(context: Context): Boolean = try {
        context.packageManager.canRequestPackageInstalls()
    } catch (_: Throwable) {
        true
    }

    /** 알 수 없는 앱 설치 허용 설정 화면으로 이동 */
    fun openInstallPermissionSettings(context: Context) {
        try {
            val i = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * 다운로드한 APK 를 자체 FileProvider(content://<pkg>.fileprovider/apk/update.apk)로
     * 시스템 설치기에 전달합니다. 설치 권한이 없으면 설정 화면으로 안내하고 false 를 돌려줍니다.
     */
    fun install(context: Context, file: File): Boolean {
        if (!file.exists()) return false
        if (!canInstallPackages(context)) {
            openInstallPermissionSettings(context)
            return false
        }
        return try {
            val uri = Uri.parse("content://${context.packageName}.fileprovider/apk/${file.name}")
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = ClipData.newRawUri("apk", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
