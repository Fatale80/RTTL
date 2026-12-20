package com.rttl

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.UUID
import kotlin.random.Random

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("rttl", 0)

    var name by mutableStateOf(prefs.getString("name", null) ?: Build.MODEL ?: "Me")
    var lang by mutableStateOf(Lang.of(prefs.getString("lang", "en")))
    var screen by mutableStateOf(Screen.SETUP)
    var pin by mutableStateOf("")
    var isHost by mutableStateOf(false)
    var status by mutableStateOf<Txt?>(null)
    var packsReady by mutableStateOf(false)
    var downloading by mutableStateOf(false)
    var packStatus by mutableStateOf<Txt>({ it.packsChecking })
    var micOn by mutableStateOf(false)
    var listening by mutableStateOf(false)
    var voiceOn by mutableStateOf(true)
    var warning by mutableStateOf<Txt?>(null)
    val s: Str get() = strings(lang)
    val messages = mutableStateListOf<Msg>()
    val roster = mutableStateListOf<String>()

    private val deviceId = UUID.randomUUID().toString().take(6)
    private var seq = 0
    private var currentId: String? = null
    private var lastPartialSent = 0L

    private val translator = TextTranslator()
    private val voice = Voice(app)
    private val mesh = Mesh(app,
        onStatus = { status = it },
        onRoster = { roster.clear(); roster.addAll(it) },
        onMessage = ::onRemote,
    )
    private val speech = Speech(app,
        onPartial = { local(it, final = false) },
        onFinal = { local(it, final = true) },
        onListening = { listening = it },
        onProblem = { warning = it },
    )

    init { checkPacks() }

    // ---------- setup ----------

    fun selectLang(l: Lang) { lang = l; save() }
    fun updateName(n: String) { name = n.take(24); save() }
    private fun save() = prefs.edit().putString("name", name).putString("lang", lang.code).apply()

    // English is built into ML Kit; only HU and CS packs are downloaded.
    private val packLangs = Lang.entries.filter { it != Lang.EN }

    private fun checkPacks() = viewModelScope.launch {
        runCatching {
            val have = withTimeout(15_000) {
                RemoteModelManager.getInstance()
                    .getDownloadedModels(TranslateRemoteModel::class.java).await()
                    .map { it.language }.toSet()
            }
            packsReady = packLangs.all { it.mlkit in have }
            packStatus = { s -> if (packsReady) s.packsReady else s.packsMissing }
        }.onFailure { packStatus = { s -> s.packsMissing } }
    }

    fun downloadPacks() {
        if (downloading) return
        downloading = true
        viewModelScope.launch {
            try {
                packLangs.forEachIndexed { i, l ->
                    packStatus = { s -> s.downloading(l.label, i + 1, packLangs.size) }
                    val client = Translation.getClient(
                        TranslatorOptions.Builder()
                            .setSourceLanguage(Lang.EN.mlkit).setTargetLanguage(l.mlkit).build()
                    )
                    try {
                        withTimeout(240_000) {
                            client.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                        }
                    } finally { client.close() }
                }
                packsReady = true
                packStatus = { s -> s.packsReady }
            } catch (e: TimeoutCancellationException) {
                packStatus = { s -> s.downloadTimeout }
            } catch (e: Exception) {
                val m = "${e.javaClass.simpleName} ${e.message ?: ""}".trim(); packStatus = { s -> s.downloadFailed(m) }
            } finally {
                downloading = false
            }
        }
    }

    fun host() {
        pin = Random.nextInt(1000, 10000).toString()
        isHost = true
        start { mesh.host(pin, name, lang) }
    }

    fun join(code: String) {
        pin = code.trim()
        isHost = false
        start { mesh.join(pin, name, lang) }
    }

    private fun start(connect: () -> Unit) {
        messages.clear(); roster.clear(); warning = null
        if (!voice.supports(lang)) warning = { s -> s.noVoice(lang.label) }
        screen = Screen.SESSION
        connect()
    }

    fun leave() {
        speech.stop(); voice.stop(); mesh.stop()
        micOn = false; screen = Screen.SETUP; status = null
    }

    // ---------- session ----------

    fun toggleMic() {
        micOn = !micOn
        if (micOn) speech.start(lang) else speech.stop()
    }

    fun toggleVoice() {
        voiceOn = !voiceOn
        if (!voiceOn) { voice.stop(); if (micOn) speech.resume() }
    }

    private fun local(text: String, final: Boolean) {
        val id = currentId ?: "$deviceId-${seq++}".also { currentId = it }
        upsert(Msg(id, name, lang, text, null, final, mine = true))
        val now = System.currentTimeMillis()
        if (final || now - lastPartialSent > 300) {
            lastPartialSent = now
            mesh.broadcast(JSONObject().put("type", "msg").put("id", id).put("name", name)
                .put("lang", lang.code).put("text", text).put("final", final))
        }
        if (final) currentId = null
    }

    private fun onRemote(j: JSONObject) {
        if (j.optString("type") != "msg") return
        val id = j.optString("id")
        val from = Lang.of(j.optString("lang"))
        val text = j.optString("text")
        val final = j.optBoolean("final")
        upsert(Msg(id, j.optString("name"), from, text, null, final, mine = false))
        if (!final) return
        viewModelScope.launch {
            val out = runCatching { translator.translate(text, from, lang) }
                .getOrElse { e -> warning = { s -> s.translationFailed(e.message ?: "") }; text }
            update(id) { it.copy(translated = out) }
            if (voiceOn) speak(out)
        }
    }

    private fun speak(text: String) {
        speech.pause() // avoid the mic hearing the phone's own voice
        val ok = voice.speak(text, lang) { if (micOn) speech.resume() }
        if (!ok) { warning = { s -> s.noVoice(lang.label) }; if (micOn) speech.resume() }
    }

    private fun upsert(m: Msg) {
        val i = messages.indexOfFirst { it.id == m.id }
        if (i >= 0) messages[i] = m.copy(translated = messages[i].translated) else messages.add(m)
        if (messages.size > 300) messages.removeAt(0)
    }

    private fun update(id: String, f: (Msg) -> Msg) {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0) messages[i] = f(messages[i])
    }

    override fun onCleared() {
        mesh.stop(); speech.destroy(); voice.shutdown(); translator.close()
    }
}
