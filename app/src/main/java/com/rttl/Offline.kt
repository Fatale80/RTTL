package com.rttl

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.sqrt

const val SAMPLE_RATE = 16000

/** Offline model files, downloaded once into app storage. */
object ModelStore {
    data class Item(val name: String, val url: String, val minBytes: Long)

    private const val HF = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/"
    val whisper = listOf(
        Item("base-encoder.int8.onnx", HF + "base-encoder.int8.onnx", 20_000_000),
        Item("base-decoder.int8.onnx", HF + "base-decoder.int8.onnx", 100_000_000),
        Item("base-tokens.txt", HF + "base-tokens.txt", 500_000),
    )
    val speaker = Item(
        "speaker-campplus.onnx",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx",
        5_000_000,
    )

    fun dir(ctx: Context) = File(ctx.filesDir, "models").apply { mkdirs() }
    fun file(ctx: Context, i: Item) = File(dir(ctx), i.name)
    fun has(ctx: Context, items: List<Item>) = items.all { file(ctx, it).length() >= it.minBytes }

    /** Downloads missing files; [onProgress] gets 0..100 over all files. */
    suspend fun download(ctx: Context, items: List<Item>, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val todo = items.filter { file(ctx, it).length() < it.minBytes }
        val totalGuess = todo.sumOf { it.minBytes * 13 / 10 }.coerceAtLeast(1)
        var doneAll = 0L
        for (i in todo) {
            DebugLog.d("MODEL", "download ${i.name}")
            val part = File(dir(ctx), i.name + ".part")
            var attempt = 0
            while (true) {
                try {
                    val c = (URL(i.url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000; readTimeout = 60_000; instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "RTTL-Android")
                    }
                    check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
                    var got = 0L
                    c.inputStream.use { inp ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(128 * 1024)
                            var last = -1
                            while (true) {
                                val n = inp.read(buf); if (n < 0) break
                                out.write(buf, 0, n); got += n
                                val p = ((doneAll + got) * 100 / totalGuess).toInt().coerceAtMost(99)
                                if (p != last) { last = p; withContext(Dispatchers.Main) { onProgress(p) } }
                            }
                        }
                    }
                    check(got >= i.minBytes) { "file too small ($got bytes)" }
                    part.renameTo(file(ctx, i))
                    doneAll += got
                    DebugLog.d("MODEL", "${i.name} ok ${got / 1_000_000} MB")
                    break
                } catch (e: Exception) {
                    DebugLog.d("MODEL", "${i.name} FAILED attempt ${attempt + 1}: ${e.message}")
                    if (++attempt >= 3) throw e
                }
            }
        }
        withContext(Dispatchers.Main) { onProgress(100) }
    }
}

/** Whisper base (offline, multilingual) via sherpa-onnx. Thread-safe by being used from one worker. */
class OfflineAsr(private val ctx: Context) {
    private var rec: OfflineRecognizer? = null
    private var loadedLang: String? = null

    val ready get() = rec != null

    /** language: "en"/"hu"/"cs", or "" for auto-detect. Call from a background thread. */
    fun load(language: String): Boolean {
        if (rec != null && loadedLang == language) return true
        if (!ModelStore.has(ctx, ModelStore.whisper)) return false
        val f = { name: String -> File(ModelStore.dir(ctx), name).absolutePath }
        val t0 = System.currentTimeMillis()
        rec = runCatching {
            OfflineRecognizer(
                null,
                OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = OfflineModelConfig(
                        whisper = OfflineWhisperModelConfig(
                            encoder = f("base-encoder.int8.onnx"),
                            decoder = f("base-decoder.int8.onnx"),
                            language = language,
                            task = "transcribe",
                            tailPaddings = 1000,
                        ),
                        tokens = f("base-tokens.txt"),
                        numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
                        modelType = "whisper",
                    ),
                ),
            )
        }.onFailure { DebugLog.d("ASR", "Whisper load FAILED: ${it.message}") }.getOrNull()
        loadedLang = if (rec != null) language else null
        DebugLog.d("ASR", "Whisper loaded lang='$language' in ${System.currentTimeMillis() - t0} ms: ${rec != null}")
        return rec != null
    }

    /** Returns text and detected language code (may be empty). */
    fun transcribe(samples: FloatArray): Pair<String, String> {
        val r = rec ?: return "" to ""
        val s = r.createStream()
        return try {
            s.acceptWaveform(samples, SAMPLE_RATE)
            r.decode(s)
            val res = r.getResult(s)
            res.text.trim() to res.lang.trim('<', '>', '|', ' ')
        } finally { s.release() }
    }
}

/** Owner voice lock: compares each utterance's voice embedding with the enrolled owner. */
class SpeakerLock(private val ctx: Context) {
    private var ex: SpeakerEmbeddingExtractor? = null

    fun load(): Boolean {
        if (ex != null) return true
        if (!ModelStore.has(ctx, listOf(ModelStore.speaker))) return false
        ex = runCatching {
            SpeakerEmbeddingExtractor(config = SpeakerEmbeddingExtractorConfig(
                model = ModelStore.file(ctx, ModelStore.speaker).absolutePath, numThreads = 2))
        }.onFailure { DebugLog.d("VOICE", "speaker model load FAILED: ${it.message}") }.getOrNull()
        return ex != null
    }

    fun embed(samples: FloatArray): FloatArray? {
        val e = ex ?: return null
        val s = e.createStream()
        return try {
            s.acceptWaveform(samples, SAMPLE_RATE)
            s.inputFinished()
            if (e.isReady(s)) e.compute(s) else null
        } finally { s.release() }
    }

    companion object {
        fun cosine(a: FloatArray, b: FloatArray): Float {
            var d = 0f; var na = 0f; var nb = 0f
            for (i in a.indices) { d += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
            return if (na == 0f || nb == 0f) 0f else d / (sqrt(na) * sqrt(nb))
        }

        fun average(list: List<FloatArray>): FloatArray {
            val out = FloatArray(list.first().size)
            list.forEach { v -> for (i in v.indices) out[i] += v[i] / list.size }
            return out
        }

        fun encode(v: FloatArray) = v.joinToString(",")
        fun decode(s: String?): FloatArray? = s?.split(",")?.mapNotNull { it.toFloatOrNull() }?.toFloatArray()?.takeIf { it.isNotEmpty() }
    }
}

/**
 * Microphone capture with voice-activity detection. Hands-free: every utterance
 * (up to ~25 s, short pauses allowed) is emitted whole. Push-to-talk: everything
 * between press and release is emitted as one utterance.
 */
class VoiceCapture(
    private val ctx: Context,
    private val onSegment: (FloatArray) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onSpeaking: (Boolean) -> Unit,
) {
    @Volatile private var running = false
    @Volatile var muted = false          // true while the phone itself is talking
    @Volatile var handsFree = true
    @Volatile private var pttActive = false
    private val ptt = ArrayList<FloatArray>()
    private var worker: Thread? = null

    fun startPtt() { synchronized(ptt) { ptt.clear() }; pttActive = true; onSpeaking(true) }

    fun stopPtt() {
        if (!pttActive) return
        pttActive = false; onSpeaking(false)
        val all = synchronized(ptt) { val n = ptt.sumOf { it.size }; FloatArray(n).also { o -> var p = 0; ptt.forEach { it.copyInto(o, p); p += it.size }; ptt.clear() } }
        if (all.size > SAMPLE_RATE / 3) onSegment(all)
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val vad = runCatching {
            Vad(ctx.assets, VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = "silero_vad.onnx", threshold = 0.5f,
                    minSilenceDuration = 0.8f, minSpeechDuration = 0.3f,
                    windowSize = 512, maxSpeechDuration = 25f,
                ),
                sampleRate = SAMPLE_RATE, numThreads = 1,
            ))
        }.onFailure { DebugLog.d("MIC", "VAD load FAILED: ${it.message}") }.getOrNull() ?: return false
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, 512 * 2 * 8))
        }.getOrNull()
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) { DebugLog.d("MIC", "AudioRecord init FAILED"); return false }
        if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(rec.audioSessionId)?.enabled = true }
        running = true
        rec.startRecording()
        DebugLog.d("MIC", "capture started handsFree=$handsFree")
        worker = thread(name = "rttl-mic", isDaemon = true) {
            val buf = ShortArray(512)
            var wasSpeech = false
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                val f = FloatArray(n) { buf[it] / 32768f }
                var sum = 0f; for (x in f) sum += x * x
                onLevel((sqrt(sum / n) * 12f).coerceIn(0f, 1f))
                if (muted) { if (wasSpeech) { vad.reset(); wasSpeech = false; onSpeaking(false) }; continue }
                if (pttActive) { synchronized(ptt) { ptt.add(f) }; continue }
                if (!handsFree) continue
                vad.acceptWaveform(f)
                val sp = vad.isSpeechDetected()
                if (sp != wasSpeech) { wasSpeech = sp; onSpeaking(sp) }
                while (!vad.empty()) {
                    val seg = vad.front(); vad.pop()
                    if (seg.samples.size > SAMPLE_RATE / 3) onSegment(seg.samples)
                }
            }
            runCatching { rec.stop() }; rec.release(); vad.release()
            DebugLog.d("MIC", "capture stopped")
        }
        return true
    }

    fun stop() { running = false; pttActive = false; onSpeaking(false); onLevel(0f) }
}
