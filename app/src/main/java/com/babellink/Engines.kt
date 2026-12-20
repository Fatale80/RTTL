package com.babellink

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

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
        t.downloadModelIfNeeded().await()
        return t.translate(text).await()
    }

    fun close() { cache.values.forEach { it.close() }; cache.clear() }
}

/** Generic system voice (Android TTS). Reports when its queue is empty. */
class Voice(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var pending = 0
    private var onIdle: (() -> Unit)? = null
    private val tts = TextToSpeech(context) { ready = it == TextToSpeech.SUCCESS }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { main.post { finished() } }
            @Deprecated("Required override")
            override fun onError(utteranceId: String?) { main.post { finished() } }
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
 * Continuous speech recognition. Prefers the on-device recognizer, falls back
 * to the default service with PREFER_OFFLINE. Restarts itself after each phrase.
 */
class Speech(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onListening: (Boolean) -> Unit,
    private val onProblem: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var active = false
    private var paused = false
    private var useOnDevice = true
    private var lang = Lang.EN

    fun start(l: Lang) {
        lang = l; active = true; paused = false; useOnDevice = true
        recreate(); listen()
    }

    fun stop() {
        active = false
        main.removeCallbacksAndMessages(null)
        rec?.cancel()
        onListening(false)
    }

    fun pause() {
        if (!active) return
        paused = true
        main.removeCallbacksAndMessages(null)
        rec?.cancel()
        onListening(false)
    }

    fun resume() {
        if (active && paused) { paused = false; listen() }
    }

    fun destroy() { stop(); rec?.destroy(); rec = null }

    private fun recreate() {
        rec?.destroy()
        val onDevice = useOnDevice && Build.VERSION.SDK_INT >= 31 &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        rec = if (onDevice) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            useOnDevice = false
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        rec?.setRecognitionListener(listener)
    }

    private fun listen() {
        if (!active || paused) return
        if (!useOnDevice && !SpeechRecognizer.isRecognitionAvailable(context)) {
            onProblem("No speech recognition service on this phone"); return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { rec?.startListening(intent) }
            .onFailure { onProblem("Mic error: ${it.message}"); again(1000) }
    }

    private fun again(delay: Long = 150) {
        main.postDelayed({ listen() }, delay)
    }

    private fun first(b: Bundle?): String? =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { onListening(true) }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            first(partialResults)?.takeIf { it.isNotBlank() }?.let(onPartial)
        }

        override fun onResults(results: Bundle?) {
            first(results)?.takeIf { it.isNotBlank() }?.let(onFinal)
            again()
        }

        override fun onError(error: Int) {
            if (!active || paused) return
            when (error) {
                // 12 = language not supported, 13 = language unavailable (API 31+)
                12, 13 -> if (useOnDevice) {
                    useOnDevice = false; recreate(); again()
                } else {
                    onProblem("Install offline ${lang.label} speech pack (see Help)"); again(3000)
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    onProblem("Microphone permission denied")
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    onProblem("Needs offline ${lang.label} speech pack (see Help)"); again(2000)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, 11 -> {
                    recreate(); again(400)
                }
                else -> again(200)
            }
        }
    }
}
