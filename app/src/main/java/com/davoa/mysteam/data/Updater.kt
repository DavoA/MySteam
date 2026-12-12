package com.davoa.mysteam.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Checks GitHub Releases for a newer APK and installs it. */
object Updater {
    private const val REPO = "DavoA/MySteam"

    data class Release(
        val code: Int,
        val tag: String,
        val notes: String,
        val assetApiUrl: String?,
        val downloadUrl: String?,
        val sizeBytes: Long,
    )

    /** A newer release the app has found, shown as a banner. */
    val available = MutableStateFlow<Release?>(null)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun codeOf(tag: String): Int = tag.substringAfterLast('.').filter { it.isDigit() }.toIntOrNull() ?: 0

    suspend fun latest(token: String): Release = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "MySteam")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .build()
        client.newCall(request).execute().use { r ->
            if (r.code == 404 || r.code == 401) {
                throw IOException(
                    if (token.isBlank()) "Репозиторий приватный — добавь GitHub токен в настройках" else "GitHub не принял токен",
                )
            }
            if (!r.isSuccessful) throw IOException("GitHub ответил ошибкой ${r.code}")
            val o = JSONObject(r.body?.string().orEmpty())
            val asset = o.optJSONArray("assets")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") }
            }
            val tag = o.optString("tag_name")
            Release(
                code = codeOf(tag),
                tag = tag,
                notes = o.optString("body").trim(),
                assetApiUrl = asset?.optString("url"),
                downloadUrl = asset?.optString("browser_download_url"),
                sizeBytes = asset?.optLong("size") ?: 0L,
            )
        }
    }

    /** Checks quietly and fills [available] if there is something newer. */
    suspend fun check(currentCode: Int, token: String): Release? {
        val r = runCatching { latest(token) }.onFailure { AppLog.warn("Updater", it.message.orEmpty()) }.getOrNull() ?: return null
        val newer = r.takeIf { it.code > currentCode && (it.assetApiUrl != null || it.downloadUrl != null) }
        available.value = newer
        return newer
    }

    suspend fun download(context: Context, release: Release, token: String, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val usePrivate = token.isNotBlank() && release.assetApiUrl != null
            val url = if (usePrivate) release.assetApiUrl!! else release.downloadUrl ?: throw IOException("Нет файла в релизе")
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "MySteam")
                .apply {
                    if (usePrivate) {
                        header("Accept", "application/octet-stream")
                        header("Authorization", "Bearer $token")
                    }
                }
                .build()
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "MySteam-${release.tag}.apk")
            client.newCall(request).execute().use { r ->
                if (!r.isSuccessful) throw IOException("Не удалось скачать (${r.code})")
                val body = r.body ?: throw IOException("Пустой файл")
                val total = body.contentLength().takeIf { it > 0 } ?: release.sizeBytes
                body.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            file
        }

    /** True if Android lets us start the installer; otherwise opens the "install unknown apps" switch. */
    fun ensureCanInstall(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 26) return true
        if (context.packageManager.canRequestPackageInstalls()) return true
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
        return false
    }

    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
