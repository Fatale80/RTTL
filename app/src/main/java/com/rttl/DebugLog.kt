package com.rttl

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-app log (last 800 lines, memory only) that the user can share for troubleshooting. */
object DebugLog {
    val lines = mutableStateListOf<String>()
    private val main = Handler(Looper.getMainLooper())
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun d(tag: String, msg: String) {
        val line = "${fmt.format(Date())} [$tag] $msg"
        android.util.Log.d("RTTL", line)
        main.post {
            lines.add(line)
            if (lines.size > 800) lines.removeRange(0, lines.size - 800)
        }
    }

    fun text(): String = lines.joinToString("\n")

    fun share(ctx: Context) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "RTTL debug log")
            .putExtra(Intent.EXTRA_TEXT, text())
        ctx.startActivity(Intent.createChooser(i, "RTTL log"))
    }

    fun speechError(code: Int): String = when (code) {
        1 -> "1 NETWORK_TIMEOUT"; 2 -> "2 NETWORK"; 3 -> "3 AUDIO"; 4 -> "4 SERVER"; 5 -> "5 CLIENT"
        6 -> "6 SPEECH_TIMEOUT"; 7 -> "7 NO_MATCH"; 8 -> "8 BUSY"; 9 -> "9 NO_PERMISSION"
        10 -> "10 TOO_MANY_REQUESTS"; 11 -> "11 SERVER_DISCONNECTED"; 12 -> "12 LANGUAGE_NOT_SUPPORTED"
        13 -> "13 LANGUAGE_UNAVAILABLE"; 14 -> "14 CANNOT_CHECK_SUPPORT"; 15 -> "15 CANNOT_LISTEN_TO_DOWNLOAD"
        else -> "$code"
    }
}
