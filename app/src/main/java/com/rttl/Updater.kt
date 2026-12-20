package com.rttl

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Release(val build: Int, val url: String)

/** Checks GitHub Releases (tag "build-N") and installs newer APKs signed with the same key. */
object Updater {
    val current: Int get() = BuildConfig.VERSION_CODE

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "RTTL-Android")
        }

    /** Latest release, or null if offline / repo not reachable. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val c = open("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest")
            if (c.responseCode != 200) return@runCatching null
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val build = j.optString("tag_name").removePrefix("build-").toIntOrNull() ?: return@runCatching null
            val assets = j.optJSONArray("assets") ?: return@runCatching null
            val url = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name") == "RTTL.apk" }
                ?.optString("browser_download_url") ?: return@runCatching null
            Release(build, url)
        }.getOrNull()
    }

    suspend fun download(ctx: Context, url: String, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
            val out = File(dir, "RTTL-update.apk")
            val c = open(url)
            c.setRequestProperty("Accept", "application/octet-stream")
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L; var last = -1
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (total > 0) {
                            val p = (done * 100 / total).toInt()
                            if (p != last) { last = p; withContext(Dispatchers.Main) { onProgress(p) } }
                        }
                    }
                }
            }
            out
        }

    /** False = user must first allow installs from RTTL (settings page opened). */
    fun install(ctx: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
