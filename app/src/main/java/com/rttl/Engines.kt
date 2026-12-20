package com.rttl

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

fun speechIntent(lang: Lang, preferOffline: Boolean = true): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag)
    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
}

/** Offline text translation (ML Kit on-device models, ~30 MB per language). */
class TextTranslator {
    private val cache = mutableMapOf<String, Translator>()

    suspend fun translate(text: String, from: Lang, to: Lang): String {
        if (from == to || text.isBlank()) return text
        val t = cache.getOrPut("${from.code}>${to.code}") {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(from.mlkit).setTargetLanguage(to.mlkit).build()
            )
        }
        val t0 = System.currentTimeMillis()
        DebugLog.d("MT", "${from.code}->${to.code} start \"${text.take(60)}\"")
        return try {
            kotlinx.coroutines.withTimeout(120_000) { // first use of a language downloads its pack (~30 MB)
                t.downloadModelIfNeeded().await()
                DebugLog.d("MT", "${from.code}->${to.code} models ready (${System.currentTimeMillis() - t0} ms)")
                t.translate(text).await()
            }.also { DebugLog.d("MT", "${from.code}->${to.code} ok ${System.currentTimeMillis() - t0} ms: \"${it.take(60)}\"") }
        } catch (e: Exception) {
            DebugLog.d("MT", "${from.code}->${to.code} FAILED ${e.javaClass.simpleName}: ${e.message}")
            throw e
        }
    }

    fun close() { cache.values.forEach { it.close() }; cache.clear() }
}

/** Generic system voice (Android TTS). Reports when its queue is empty. */
class Voice(context: Context, private val onReady: () -> Unit = {}) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var pending = 0
    private var onIdle: (() -> Unit)? = null
    private val tts = TextToSpeech(context) { ready = it == TextToSpeech.SUCCESS; main.post(onReady) }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { DebugLog.d("TTS", "playing") }
            override fun onDone(utteranceId: String?) { DebugLog.d("TTS", "done"); main.post { finished() } }
            @Deprecated("Required override")
            override fun onError(utteranceId: String?) { DebugLog.d("TTS", "ERROR"); main.post { finished() } }
            override fun onError(utteranceId: String?, errorCode: Int) { DebugLog.d("TTS", "ERROR $errorCode"); main.post { finished() } }
        })
    }

    fun supports(lang: Lang): Boolean =
        ready && tts.isLanguageAvailable(lang.locale) >= TextToSpeech.LANG_AVAILABLE

    /** Returns false if no voice is installed for [lang]. */
    fun speak(text: String, lang: Lang, idle: () -> Unit): Boolean {
        if (!ready || tts.setLanguage(lang.locale) < 0) return false
        pending++
        onIdle = idle
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, "u${System.nanoTime()}")
        return true
    }

    fun stop() { tts.stop(); pending = 0 }

    fun shutdown() = tts.shutdown()

    private fun finished() {
        pending = (pending - 1).coerceAtLeast(0)
        if (pending == 0) onIdle?.invoke()
    }
}

/**
 * Continuous speech recognition with automatic engine fallback:
 * 1. phone's on-device recognizer, 2. Google's recognition service, 3. default service.
 * Reports mic level, speaking activity and which engine is in use.
 */
class Speech(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onListening: (Boolean) -> Unit,
    private val onProblem: (Txt) -> Unit,
    private val onLevel: (Float) -> Unit = {},
    private val onSpeaking: (Boolean) -> Unit = {},
    private val onEngine: (String) -> Unit = {},
    private val onDebug: (String) -> Unit = {},
) {
    private var heard = false
    private var silentFails = 0
    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var active = false
    private var paused = false
    private var mode = 0
    private var failures = 0
    private var lang = Lang.EN

    private val googleService: ComponentName? by lazy {
        val svcs = context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        val prefs = listOf("com.google.android.tts", "com.google.android.googlequicksearchbox")
        (prefs.firstNotNullOfOrNull { p -> svcs.firstOrNull { it.serviceInfo.packageName == p } }
            ?: svcs.firstOrNull { it.serviceInfo.packageName.startsWith("com.google") })
            ?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
    }

    /** forced: -1 = auto (fallback chain), 0 = phone on-device, 1 = Google, 2 = system default. */
    private var forced = -1
    private var googleOffline = true // Google engine: try installed offline pack first, then online

    fun start(l: Lang, engine: Int = -1) {
        DebugLog.d("ASR", "start lang=${l.tag} engineChoice=$engine onDeviceAvail=${Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)} google=${googleService?.packageName} systemAvail=${SpeechRecognizer.isRecognitionAvailable(context)}")
        forced = engine
        lang = l; active = true; paused = false; mode = if (engine >= 0) engine else 0; failures = 0; silentFails = 0; googleOffline = true
        recreate(); listen()
    }

    fun stop() {
        active = false
        main.removeCallbacksAndMessages(null)
        rec?.cancel()
        onListening(false); onSpeaking(false); onLevel(0f)
    }

    fun pause() {
        if (!active) return
        paused = true
        main.removeCallbacksAndMessages(null)
        rec?.cancel()
        onListening(false); onSpeaking(false); onLevel(0f)
    }

    fun resume() {
        if (active && paused) { paused = false; listen() }
    }

    fun destroy() { stop(); rec?.destroy(); rec = null }

    private fun recreate() {
        rec?.destroy(); rec = null
        while (rec == null && mode <= 2) {
            rec = when (mode) {
                0 -> if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
                    runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() else null
                1 -> googleService?.let { c -> runCatching { SpeechRecognizer.createSpeechRecognizer(context, c) }.getOrNull() }
                else -> if (SpeechRecognizer.isRecognitionAvailable(context))
                    runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull() else null
            }
            if (rec == null) mode++
        }
        val r = rec
        if (r == null) { onProblem { it.noRecognizer }; onEngine("—"); return }
        onEngine(when (mode) { 0 -> "on-device"; 1 -> "Google"; else -> "system" })
        DebugLog.d("ASR", "engine mode=$mode (${when (mode) { 0 -> "on-device"; 1 -> googleService?.flattenToShortString(); else -> "system default" }}) preferOffline=${mode == 0 || (mode == 1 && googleOffline)}")
        r.setRecognitionListener(listener)
    }

    private fun nextEngine() {
        DebugLog.d("ASR", "switching engine from mode=$mode (forced=$forced)")
        failures = 0
        if (mode == 1 && googleOffline) {
            googleOffline = false
            DebugLog.d("ASR", "Google offline failed, trying Google online")
            recreate(); again(300); return
        }
        if (forced >= 0) {
            onProblem { s -> s.engineNoLang(s.engineName(forced), lang.label) }
            recreate(); again(10_000); return
        }
        if (mode < 2) { mode++; recreate(); again(300) }
        else { onProblem { s -> s.installSpeech(lang.label) }; mode = 0; recreate(); again(4000) }
    }

    private fun listen() {
        if (!active || paused) return
        val r = rec ?: return
        runCatching { heard = false; r.startListening(speechIntent(lang, preferOffline = mode == 0 || (mode == 1 && googleOffline))) }
            .onFailure { e -> onProblem { it.micError(e.message ?: "") }; again(1000) }
    }

    private fun again(delay: Long = 150) {
        main.postDelayed({ listen() }, delay)
    }

    private fun first(b: Bundle?): String? =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { onListening(true); onDebug("ready"); DebugLog.d("ASR", "ready") }
        override fun onBeginningOfSpeech() { heard = true; onSpeaking(true); onDebug("hearing…"); DebugLog.d("ASR", "speech begins") }
        override fun onRmsChanged(rmsdB: Float) {
            val lv = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            if (lv > 0.5f) heard = true
            onLevel(lv)
        }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { onSpeaking(false) }
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            first(partialResults)?.takeIf { it.isNotBlank() }?.let(onPartial)
        }

        override fun onResults(results: Bundle?) {
            failures = 0; silentFails = 0
            onSpeaking(false); onDebug("ok")
            DebugLog.d("ASR", "result: \"${first(results)?.take(80)}\"")
            first(results)?.takeIf { it.isNotBlank() }?.let(onFinal)
            again()
        }

        override fun onError(error: Int) {
            onSpeaking(false); onLevel(0f)
            onDebug("error $error")
            DebugLog.d("ASR", "error ${DebugLog.speechError(error)} heard=$heard mode=$mode fails=$failures")
            if (!active || paused) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    // Speech was heard but never recognised: this engine can't do the language.
                    if (heard && ++silentFails >= 3) { silentFails = 0; nextEngine() } else again(if (heard) 150 else 400)
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> onProblem { it.micDenied }
                // 12/13 = language not supported / not downloaded (API 31+), network = needs online
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    onProblem { s -> s.needsInternet(lang.label) }; nextEngine()
                }
                12, 13, SpeechRecognizer.ERROR_SERVER -> nextEngine()
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, 11 -> {
                    if (++failures >= 4) nextEngine() else { recreate(); again(400) }
                }
                // 10 = too many requests: the engine is throttling us, back off then switch.
                10 -> if (++failures >= 2) nextEngine() else again(2500)
                else -> if (++failures >= 6) nextEngine() else again(300)
            }
        }
    }
}
