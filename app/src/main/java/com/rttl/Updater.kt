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

    suspend fun download(ctx: Context, url: String, onProgress: (Int) -> Unit, dest: File? = null): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
            val out = dest ?: File(dir, "RTTL-update.apk")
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

/** Downloaded / backed-up app versions (newest 3 kept) and silent installs via PackageInstaller. */
object Versions {
    fun dir(ctx: Context) = File(ctx.filesDir, "updates").apply { mkdirs() }
    fun file(ctx: Context, build: Int) = File(dir(ctx), "RTTL-$build.apk")

    /** Kept builds, newest first. */
    fun list(ctx: Context): List<Int> = dir(ctx).listFiles().orEmpty()
        .mapNotNull { Regex("""RTTL-(\d+)\.apk""").matchEntire(it.name)?.groupValues?.get(1)?.toIntOrNull() }
        .sortedDescending()

    /** Keeps a copy of the installed version so there is always something to go back to. */
    fun backupCurrent(ctx: Context) = runCatching {
        val f = file(ctx, Updater.current)
        if (!f.exists()) File(ctx.applicationInfo.sourceDir).copyTo(f)
    }

    fun prune(ctx: Context, keep: Int = 3) =
        list(ctx).drop(keep).forEach { file(ctx, it).delete() }

    /** Installs with PackageInstaller: no prompt where Android allows it (Android 12+, after the first self-update). */
    fun install(ctx: Context, f: File): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return false
        }
        val pi = ctx.packageManager.packageInstaller
        val params = android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (android.os.Build.VERSION.SDK_INT >= 31)
            params.setRequireUserAction(android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("rttl", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                (if (android.os.Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0)
            val pending = android.app.PendingIntent.getBroadcast(ctx, id,
                Intent(ctx, InstallReceiver::class.java).setPackage(ctx.packageName), flags)
            s.commit(pending.intentSender)
        }
        DebugLog.d("UPDATE", "install session committed: ${f.name}")
        return true
    }

    /** Copies an APK to Downloads so it can be installed by hand (e.g. after uninstalling to go back). */
    fun saveToDownloads(ctx: Context, build: Int): Boolean = runCatching {
        val src = file(ctx, build)
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val v = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "RTTL-$build.apk")
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            }
            val uri = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
            ctx.contentResolver.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
        } else {
            val d = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
            src.copyTo(File(d, "RTTL-$build.apk"), overwrite = true)
        }
        true
    }.getOrDefault(false)
}

/** Result of a PackageInstaller session: shows the confirmation screen when Android needs one. */
class InstallReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val status = i.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999)
        DebugLog.d("UPDATE", "install status $status ${i.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""}")
        if (status == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
