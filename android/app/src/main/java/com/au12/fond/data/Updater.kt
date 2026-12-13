package com.au12.fond.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.au12.fond.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * The app isn't in the Play Store: each Fond release ("v<version>", the version in the repository's
 * VERSION file) carries the APK as Fond-<version>.apk. This checks for the newest release with an APK
 * (at most once a day by itself, or when asked in Settings), and hands a newer version to the system
 * installer. Testing builds on the "android-latest" prerelease are never offered.
 */
class Updater(private val context: Context, private val http: OkHttpClient) {
    data class Update(val version: String, val code: Int, val url: String, val notes: String)

    private val _available = MutableStateFlow<Update?>(null)
    val available = _available.asStateFlow()
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    suspend fun check(force: Boolean = false): Update? = withContext(Dispatchers.IO) {
        if (!force && System.currentTimeMillis() - prefs.getLong("checked", 0) < 20 * 3600 * 1000) return@withContext _available.value
        val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases?per_page=30")
            .header("Accept", "application/vnd.github+json").build()
        val body = runCatching { http.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null } }.getOrNull() ?: return@withContext null
        prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
        // Newest first: the first published release "v…" with an APK is the current version.
        val (o, asset) = json.parseToJsonElement(body).arrOrNull()?.mapNotNull { it.objOrNull() }
            ?.filter { it.str("tag_name").startsWith("v") && !it.bool("draft") && !it.bool("prerelease") }
            ?.firstNotNullOfOrNull { r -> r.arr("assets").mapNotNull { it.objOrNull() }.firstOrNull { it.str("name").endsWith(".apk") }?.let { r to it } }
            ?: return@withContext null
        // Fond-3.4.0.apk. A version is newer when its number is: builds of the same version (the
        // testing builds) aren't offered again.
        val m = Regex("""Fond-(\d+)\.(\d+)\.(\d+)\.apk""").find(asset.str("name")) ?: return@withContext null
        val (a, b, c) = m.destructured
        val code = (a.toInt() * 10_000 + b.toInt() * 100 + c.toInt()) * 1000
        val u = Update("$a.$b.$c", code, asset.str("browser_download_url"), o.str("body"))
        val installed = BuildConfig.VERSION_CODE / 1000 * 1000
        _available.value = if (code > installed) u else null
        _available.value
    }

    /** Downloads the APK and opens the system installer. */
    suspend fun install(u: Update, progress: (Float) -> Unit = {}) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, "Fond-${u.version}.apk")
        withContext(Dispatchers.IO) {
            http.newCall(Request.Builder().url(u.url).build()).execute().use { res ->
                if (!res.isSuccessful) throw ApiException(res.code, "The update couldn’t be downloaded (${res.code}).")
                val total = res.body.contentLength().toFloat()
                res.body.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) progress(read / total)
                        }
                    }
                }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    companion object {
        const val REPO = "au12/Fond"
    }
}
