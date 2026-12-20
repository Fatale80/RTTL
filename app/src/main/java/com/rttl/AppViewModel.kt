package com.rttl

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.SpeechRecognizer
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID
import kotlin.random.Random

fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= 31) {
        add(Manifest.permission.BLUETOOTH_SCAN)
        add(Manifest.permission.BLUETOOTH_ADVERTISE)
        add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
}.toTypedArray()

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app
    private val prefs = app.getSharedPreferences("rttl", 0)

    var name by mutableStateOf(prefs.getString("name", null) ?: Build.MODEL ?: "Me")
    var lang by mutableStateOf(Lang.of(prefs.getString("lang", "en")))
    var screen by mutableStateOf(Screen.HOME)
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
    var micLevel by mutableStateOf(0f)
    var engine by mutableStateOf("")
    var speechDebug by mutableStateOf("")
    var speechDl by mutableStateOf<Int?>(null)      // download %, -1 = scheduled
    var speechNote by mutableStateOf<Txt?>(null)
    var testText by mutableStateOf<String?>(null)
    var translateTest by mutableStateOf<String?>(null)
    val talking = mutableStateListOf<String>()
    val links = mutableStateListOf<Pair<String, Int>>()
    val s: Str get() = strings(lang)
    val messages = mutableStateListOf<Msg>()
    val roster = mutableStateListOf<String>()
    val sessions = mutableStateListOf<Session>()
    var joinTarget by mutableStateOf<Session?>(null)

    // Updates
    var update by mutableStateOf<Release?>(null)
    var updateProgress by mutableStateOf<Int?>(null)
    var updateStatus by mutableStateOf<Txt?>(null)
    val versionName: String = BuildConfig.VERSION_NAME

    // Setup checklist
    var permsOk by mutableStateOf(false)
    var btOn by mutableStateOf(false)
    var wifiOn by mutableStateOf(false)
    var locOn by mutableStateOf(false)
    var speechOk by mutableStateOf<Boolean?>(null) // null = can't check on this phone
    var voiceOk by mutableStateOf(false)
    var batteryOk by mutableStateOf(false)
    val isSamsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    var samsungDone by mutableStateOf(prefs.getBoolean("samsungDone", false))
    var autoSetup by mutableStateOf(false)
    var chatView by mutableStateOf(true) // chat bubbles by default; captions optional
    var avatar by mutableStateOf(prefs.getString("avatar", null) ?: AVATARS.first())
    val who: String get() = "$avatar $name"
    fun chooseAvatar(a: String) { avatar = a; prefs.edit().putString("avatar", a).apply() }
    var btOnly by mutableStateOf(prefs.getBoolean("keepWifi", true)) // default: never drop internet Wi-Fi
    fun changeBtOnly(on: Boolean) { btOnly = on; mesh.btOnly = on; prefs.edit().putBoolean("keepWifi", on).apply(); refreshChecks() }
    fun markSpeechOk() { prefs.edit().putBoolean("speechOk_${lang.code}", true).apply(); speechOk = true; speechNote = null }
    var showPinJoin by mutableStateOf(false)
    private var pendingJoin: Pair<String, String>? = null

    /** rttl://join?h=<host>&p=<pin> from a QR code or link. */
    fun handleJoinLink(uri: android.net.Uri?) {
        if (uri == null || uri.scheme != "rttl") return
        val h = uri.getQueryParameter("h") ?: return
        val p = uri.getQueryParameter("p") ?: return
        DebugLog.d("APP", "join link host=$h")
        if (screen == Screen.SESSION) leave()
        pendingJoin = h to p
        open(Screen.HOME)
        tryPendingJoin()
        viewModelScope.launch { delay(25_000); if (pendingJoin != null) { pendingJoin = null; status = { s -> s.notFound } } }
    }

    private fun tryPendingJoin() {
        val (h, p) = pendingJoin ?: return
        val ses = sessions.firstOrNull { it.host == h } ?: return
        pendingJoin = null
        joinTarget = ses; join(p)
    }

    fun joinByPin(code: String) {
        showPinJoin = false
        val list = sessions.toList()
        if (list.isEmpty()) { status = { s -> s.noSessions }; return }
        pin = code.trim(); isHost = false
        start { mesh.joinAny(list, pin, who, lang) }
    }

    fun joinQr(): String = "rttl://join?h=" + android.net.Uri.encode(who) + "&p=" + pin
    var engineChoice by mutableStateOf(prefs.getInt("engine", -1))
    fun chooseEngine(e: Int) {
        engineChoice = e; prefs.edit().putInt("engine", e).apply()
        if (micOn) { speech.stop(); speech.start(lang, e) }
    }
    var checkTick by mutableStateOf(0)
    fun markSamsungDone() { samsungDone = true; prefs.edit().putBoolean("samsungDone", true).apply() }
    val essentialsOk get() = permsOk && btOn && (wifiOn || btOnly) && locOn
    private val checkList get() = listOf(permsOk, btOn, wifiOn, locOn, packsReady, speechOk != false, voiceOk, batteryOk) +
        (if (isSamsung) listOf(samsungDone) else emptyList())
    val readyCount get() = checkList.count { it }
    val totalChecks get() = checkList.size

    private val deviceId = UUID.randomUUID().toString().take(6)
    private var seq = 0
    private var currentId: String? = null
    private var lastPartialSent = 0L

    private val translator = TextTranslator()
    private val voice: Voice = Voice(app) { refreshVoice() }
    private val mesh = Mesh(app,
        onStatusRaw = { status = it },
        onRoster = { roster.clear(); roster.addAll(it) },
        onMessage = ::onRemote,
        onSessions = { sessions.clear(); sessions.addAll(it); tryPendingJoin() },
        onLinks = { links.clear(); links.addAll(it) },
    )
    private val speech = Speech(app,
        onPartial = { local(it, final = false) },
        onFinal = { local(it, final = true) },
        onListening = { listening = it },
        onProblem = { warning = it },
        onLevel = { micLevel = it },
        onSpeaking = { sp -> mesh.broadcast(JSONObject().put("type", "act").put("name", who).put("on", sp)) },
        onEngine = { engine = it },
        onDebug = { speechDebug = it },
    )

    init {
        mesh.btOnly = btOnly
        DebugLog.d("APP", "RTTL ${BuildConfig.VERSION_NAME} on ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), lang=${lang.code}")
        runCatching {
            val svcs = ctx.packageManager.queryIntentServices(android.content.Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0)
            DebugLog.d("APP", "speech services: " + svcs.joinToString { it.serviceInfo.packageName })
        }
        checkPacks(); refreshChecks(); checkUpdate(manual = false)
        viewModelScope.launch {
            while (true) {
                delay(20_000)
                // Conversations are never saved; drop anything older than 24 h.
                val cutoff = System.currentTimeMillis() - 24 * 3600_000L
                messages.removeAll { it.time < cutoff }
                // Restart discovery if nothing found yet (some phones miss the first scan).
                if (screen == Screen.HOME && essentialsOk && sessions.isEmpty()) mesh.restartScan(who, lang)
            }
        }
        // First launch: open Setup and run it automatically.
        if (!prefs.getBoolean("setupShown", false)) {
            prefs.edit().putBoolean("setupShown", true).apply()
            screen = Screen.CHECKS; autoSetup = true
        }
    }

    fun checkUpdate(manual: Boolean) = viewModelScope.launch {
        if (manual) updateStatus = { s -> s.checking }
        val r = Updater.latest()
        when {
            r == null -> if (manual) updateStatus = { s -> s.updateFailed }
            r.build > Updater.current -> { update = r; updateStatus = null }
            else -> { update = null; if (manual) updateStatus = { s -> s.upToDate } }
        }
    }

    fun installUpdate() {
        val r = update ?: return
        if (updateProgress != null) return
        viewModelScope.launch {
            updateProgress = 0
            runCatching { Updater.download(ctx, r.url) { updateProgress = it } }
                .onSuccess { f -> if (!Updater.install(ctx, f)) updateStatus = { s -> s.allowInstall } }
                .onFailure { e -> val m = e.message ?: ""; updateStatus = { s -> s.error(m) } }
            updateProgress = null
        }
    }

    private fun refreshVoice() { voiceOk = voice.supports(lang) }

    // ---------- setup ----------

    fun selectLang(l: Lang) { lang = l; save(); refreshChecks() }
    fun updateName(n: String) { name = n.take(24); save() }
    private fun save() = prefs.edit().putString("name", name).putString("lang", lang.code).apply()

    fun open(sc: Screen) { if (sc == Screen.HOME) refreshChecks(); screen = sc }

    fun refreshChecks() {
        permsOk = requiredPermissions().all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        btOn = runCatching { ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true }.getOrDefault(false)
        wifiOn = runCatching { ctx.getSystemService(WifiManager::class.java)?.isWifiEnabled == true }.getOrDefault(false)
        locOn = runCatching {
            val lm = ctx.getSystemService(LocationManager::class.java)
            if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
            else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
        voiceOk = voice.supports(lang)
        batteryOk = runCatching {
            ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
        }.getOrDefault(false)
        checkSpeech()
        checkTick++
        if (screen == Screen.HOME && essentialsOk) mesh.scan(who, lang)
    }

    private fun checkSpeech() {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) {
            speechOk = if (prefs.getBoolean("speechOk_${lang.code}", false)) true else null; return
        }
        val r = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) }.getOrNull()
            ?: run { speechOk = null; return }
        val l = lang
        runCatching { r.checkRecognitionSupport(speechIntent(l), ctx.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                val has = { list: List<String> -> list.any { it.startsWith(l.code, ignoreCase = true) } }
                DebugLog.d("ASR", "on-device support ${l.tag}: installed=${support.installedOnDeviceLanguages} pending=${support.pendingOnDeviceLanguages} supported=${support.supportedOnDeviceLanguages} online=${support.onlineLanguages.size}")
                when {
                    has(support.installedOnDeviceLanguages) || prefs.getBoolean("speechOk_${l.code}", false) -> { speechOk = true; speechNote = null }
                    has(support.pendingOnDeviceLanguages) -> { speechOk = false; speechNote = { s -> s.speechScheduled } }
                    has(support.supportedOnDeviceLanguages) -> { speechOk = false; speechNote = null }
                    else -> { speechOk = null; speechNote = { s -> s.speechNotOnDevice } } // online Google is used
                }
                r.destroy()
            }
            override fun onError(error: Int) { speechOk = null; r.destroy() }
        }) }.onFailure { speechOk = null; r.destroy() }
    }

    /** Starts the system download of the offline speech model. False = not possible here. */
    fun installSpeech(): Boolean {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) return false
        return runCatching {
            val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            if (Build.VERSION.SDK_INT >= 34) {
                speechDl = 0
                r.triggerModelDownload(speechIntent(lang), ctx.mainExecutor, object : android.speech.ModelDownloadListener {
                    override fun onProgress(completedPercent: Int) { speechDl = completedPercent }
                    override fun onSuccess() { speechDl = null; r.destroy(); refreshChecks() }
                    override fun onScheduled() { speechDl = null; speechNote = { s -> s.speechScheduled }; r.destroy() }
                    override fun onError(error: Int) {
                        speechDl = null; r.destroy()
                        speechNote = if (error == 12 || error == 13) { s -> s.speechNotOnDevice } else { s -> s.error("speech $error") }
                        refreshChecks()
                    }
                })
            } else {
                r.triggerModelDownload(speechIntent(lang))
                speechDl = -1
                viewModelScope.launch { delay(8000); r.destroy(); speechDl = null; refreshChecks() }
            }
        }.isSuccess
    }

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
            DebugLog.d("MT", "downloaded translation models: $have")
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
                        withTimeout(180_000) {
                            // Some phones never complete the task although the model is in place: poll too.
                            val task = client.downloadModelIfNeeded(DownloadConditions.Builder().build())
                            val model = TranslateRemoteModel.Builder(l.mlkit).build()
                            val mgr = RemoteModelManager.getInstance()
                            while (!task.isComplete) {
                                if (runCatching { mgr.isModelDownloaded(model).await() }.getOrDefault(false)) break
                                delay(2000)
                            }
                            if (task.isComplete && !task.isSuccessful) throw task.exception ?: Exception("download failed")
                        }
                    } finally { client.close() }
                }
                packsReady = true
                packStatus = { s -> s.packsReady }
            } catch (e: TimeoutCancellationException) {
                packStatus = { s -> s.downloadTimeout }
            } catch (e: Exception) {
                val m = "${e.javaClass.simpleName} ${e.message ?: ""}".trim()
                packStatus = { s -> s.downloadFailed(m) }
            } finally {
                downloading = false
            }
        }
    }

    // ---------- connect ----------

    fun host() {
        pin = Random.nextInt(100000, 1000000).toString()
        isHost = true
        start { mesh.host(pin, who, lang) }
    }

    fun join(code: String) {
        val t = joinTarget ?: return
        joinTarget = null
        pin = code.trim()
        isHost = false
        start { mesh.join(t, pin, who, lang) }
    }

    private fun start(connect: () -> Unit) {
        messages.clear(); roster.clear(); warning = null; status = null
        if (!voice.supports(lang)) warning = { s -> s.noVoice(lang.label) }
        screen = Screen.SESSION
        talking.clear()
        connect()
        if (permsOk && !micOn) toggleMic() // start listening straight away
    }

    /** Setup screen: translate sample sentences between all three languages. */
    fun testTranslate() = viewModelScope.launch {
        translateTest = "…"
        val samples = mapOf(Lang.EN to "Good morning, how are you?", Lang.HU to "Jó reggelt, hogy vagy?", Lang.CS to "Dobré ráno, jak se máš?")
        val lines = mutableListOf<String>()
        // Both directions: what you send to others, and what others send to you.
        val pairs = Lang.entries.filter { it != lang }.flatMap { o -> listOf(lang to o, o to lang) }
        for ((from, to) in pairs) {
            val r = try { translator.translate(samples.getValue(from), from, to) }
                catch (e: TimeoutCancellationException) { "⚠ timeout" }
                catch (e: Exception) { "⚠ " + (e.message ?: e.javaClass.simpleName) }
            lines += "${from.code.uppercase()}→${to.code.uppercase()}: $r"
        }
        val out = lines.joinToString("\n")
        translateTest = out
    }

    /** Setup screen: listen once and show what was recognised. */
    fun testSpeech() {
        testText = ""
        if (!micOn) { micOn = true; speech.start(lang, engineChoice) }
        viewModelScope.launch { delay(12_000); if (screen != Screen.SESSION && micOn) { speech.stop(); micOn = false } }
    }

    fun sendText(text: String) { if (text.isNotBlank()) { currentId = null; local(text.trim(), final = true) } }

    fun rescan() { status = null; mesh.restartScan(who, lang) }

    fun leave() {
        speech.stop(); voice.stop(); mesh.stop()
        messages.clear(); talking.clear()
        micOn = false; status = null
        open(Screen.HOME)
    }

    // ---------- session ----------

    fun toggleMic() {
        micOn = !micOn
        if (micOn) speech.start(lang, engineChoice) else speech.stop()
    }

    fun toggleVoice() {
        voiceOn = !voiceOn
        if (!voiceOn) { voice.stop(); if (micOn) speech.resume() }
    }

    private fun local(text: String, final: Boolean) {
        if (screen != Screen.SESSION) { // speech test in Setup
            testText = text
            if (final) {
                speech.stop(); micOn = false
                prefs.edit().putBoolean("speechOk_${lang.code}", true).apply()
                speechOk = true; speechNote = null
            }
            return
        }
        val id = currentId ?: "$deviceId-${seq++}".also { currentId = it }
        upsert(Msg(id, who, lang, text, null, final, mine = true, sentTo = if (final) mesh.peerCount else -1))
        val now = System.currentTimeMillis()
        if (final || now - lastPartialSent > 300) {
            lastPartialSent = now
            mesh.broadcast(JSONObject().put("type", "msg").put("id", id).put("name", who)
                .put("lang", lang.code).put("text", text).put("final", final))
        }
        if (final) currentId = null
    }

    private fun onRemote(j: JSONObject) {
        if (j.optString("type") == "act") {
            val n = j.optString("name")
            if (j.optBoolean("on")) { if (n !in talking) talking.add(n) } else talking.remove(n)
            return
        }
        if (j.optString("type") != "msg") return
        if (j.optBoolean("final")) talking.remove(j.optString("name"))
        val id = j.optString("id")
        val from = Lang.of(j.optString("lang"))
        val text = j.optString("text")
        val final = j.optBoolean("final")
        upsert(Msg(id, j.optString("name"), from, text, null, final, mine = false))
        if (final) DebugLog.d("APP", "msg from ${j.optString("name")} (${from.code}) -> translate to ${lang.code}")
        if (!final) return
        viewModelScope.launch {
            val out = runCatching { translator.translate(text, from, lang) }
                .getOrElse { e -> warning = { s -> s.translationFailed(e.message ?: "") }; text }
            update(id) { it.copy(translated = out) }
            if (voiceOn) speak(out)
        }
    }

    private fun speak(text: String) {
        DebugLog.d("TTS", "speak ${lang.tag} voiceAvailable=${voice.supports(lang)}")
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
        messages.clear()
        mesh.stop(); speech.destroy(); voice.shutdown(); translator.close()
    }
}
