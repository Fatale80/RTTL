package com.rttl

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Shares this installed app's own APK with other phones. */
object ApkShare {
    fun apkFile(ctx: Context): File {
        val src = File(ctx.applicationInfo.sourceDir)
        val dst = File(ctx.cacheDir, "share/RTTL.apk")
        dst.parentFile?.mkdirs()
        if (!dst.exists() || dst.length() != src.length()) src.copyTo(dst, overwrite = true)
        return dst
    }

    /** Opens the share sheet (Quick Share, Bluetooth, messaging…). */
    fun send(ctx: Context) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apkFile(ctx))
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/vnd.android.package-archive")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "RTTL"))
    }

    /** First private IPv4 address (Wi-Fi or hotspot), or null. */
    fun localIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()

    fun qr(text: String, size: Int = 640): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val px = IntArray(size * size) { i -> if (m[i % size, i / size]) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }
}

/** Tiny HTTP server so another phone on the same Wi-Fi/hotspot can download the APK by QR. */
class ApkServer(private val file: File) {
    @Volatile private var socket: ServerSocket? = null
    var port = 0
        private set

    fun start(): Int {
        socket?.let { return port }
        val ss = (8765..8775).firstNotNullOfOrNull { p -> runCatching { ServerSocket(p) }.getOrNull() }
            ?: ServerSocket(0)
        socket = ss
        port = ss.localPort
        thread(isDaemon = true, name = "apk-server") {
            while (!ss.isClosed) {
                val c = runCatching { ss.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { serve(c) }
            }
        }
        return port
    }

    fun stop() {
        runCatching { socket?.close() }
        socket = null
    }

    private fun serve(c: Socket) {
        runCatching {
            c.use { s ->
                s.soTimeout = 15_000
                val reader = s.getInputStream().bufferedReader()
                val line = reader.readLine() ?: return@use
                while (true) { val h = reader.readLine() ?: break; if (h.isEmpty()) break }
                val out = s.getOutputStream()
                if (line.startsWith("GET /RTTL.apk")) {
                    out.write(("HTTP/1.1 200 OK\r\n" +
                        "Content-Type: application/vnd.android.package-archive\r\n" +
                        "Content-Length: ${file.length()}\r\n" +
                        "Content-Disposition: attachment; filename=\"RTTL.apk\"\r\n" +
                        "Connection: close\r\n\r\n").toByteArray())
                    file.inputStream().use { it.copyTo(out, 64 * 1024) }
                } else {
                    val body = "<html><body style='font-family:sans-serif;font-size:22px;padding:24px'>" +
                        "<h2>RTTL</h2><p><a href='/RTTL.apk'>Download RTTL.apk</a></p></body></html>"
                    val bytes = body.toByteArray()
                    out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                        "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                    out.write(bytes)
                }
                out.flush()
            }
        }
    }
}
