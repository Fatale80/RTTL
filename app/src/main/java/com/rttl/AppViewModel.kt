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
    // Declared early: used by init blocks below.
    var autoUpdate by mutableStateOf(prefs.getBoolean("autoUpdate", true))
    val versions = mutableStateListOf<Int>()
    var updateDownloaded by mutableStateOf(false)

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
    val peers = mutableStateListOf<Peer>()

    // ---------- remembered rooms: rejoin without PIN or QR ----------
    private fun rooms(): org.json.JSONObject = runCatching { org.json.JSONObject(prefs.getString("rooms", "{}")!!) }.getOrDefault(org.json.JSONObject())
    fun savedPin(host: String): String? = rooms().optString(host).takeIf { it.isNotEmpty() }
    private fun rememberRoom() {
        if (isHost) return
        val h = peers.firstOrNull { it.host }?.name ?: return
        if (pin.isEmpty() || savedPin(h) == pin) return
        prefs.edit().putString("rooms", rooms().put(h, pin).toString()).apply()
        DebugLog.d("APP", "room remembered: $h")
    }
    fun rejoin(ses: Session) {
        val p = savedPin(ses.host) ?: run { joinTarget = ses; return }
        joinTarget = ses; join(p)
    }
    fun forgetRoom(host: String) { prefs.edit().putString("rooms", rooms().apply { remove(host) }.toString()).apply() }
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
    /** Engine or model changed: the old test result no longer applies. */
    fun resetSpeechTest() {
        testText = null; testEngine = ""
        prefs.edit().apply { Lang.entries.forEach { remove("speechOk_${it.code}") } }.apply()
        speechOk = null
        refreshChecks()
    }
    var testEngine by mutableStateOf("")

    fun chooseEngine(e: Int) {
        engineChoice = e; prefs.edit().putInt("engine", e).apply()
        resetSpeechTest()
        if (micOn) { stopListening(); startListening() }
    }
    var checkTick by mutableStateOf(0)
    fun markSamsungDone() { samsungDone = true; prefs.edit().putBoolean("samsungDone", true).apply() }
    val essentialsOk get() = permsOk && btOn && (wifiOn || btOnly) && locOn
    private val checkList get() = listOf(permsOk, btOn, wifiOn || btOnly, locOn, packsReady, speechOk != false || whisperReady, voiceOk, batteryOk) +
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
        onLinks = { links.clear(); links.addAll(it); if (it.isNotEmpty()) flushPending() },
        onPeerJoined = ::sendHistory,
        onPeers = { p -> peers.clear(); peers.addAll(p); rememberRoom() },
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
        refreshVersions()
        viewModelScope.launch { while (true) { delay(6 * 3600_000L); if (autoUpdate) checkUpdate(false) } }
        DebugLog.d("APP", "RTTL ${BuildConfig.VERSION_NAME} on ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), lang=${lang.code}")
        runCatching {
            val svcs = ctx.packageManager.queryIntentServices(android.content.Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0)
            DebugLog.d("APP", "speech services: " + svcs.joinToString { it.serviceInfo.packageName })
        }
        checkPacks(); refreshChecks(); checkUpdate(manual = false)
        viewModelScope.launch {
            while (true) {
                delay(60_000) // search for sessions once per minute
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

    fun changeAutoUpdate(on: Boolean) { autoUpdate = on; prefs.edit().putBoolean("autoUpdate", on).apply(); if (on) checkUpdate(false) }
    private fun refreshVersions() { versions.clear(); versions.addAll(Versions.list(ctx)) }

    fun checkUpdate(manual: Boolean) = viewModelScope.launch {
        if (manual) updateStatus = { s -> s.checking }
        val r = Updater.latest()
        when {
            r == null -> if (manual) updateStatus = { s -> s.updateFailed }
            r.build > Updater.current -> {
                update = r; updateStatus = null
                updateDownloaded = Versions.file(ctx, r.build).exists()
                if (autoUpdate) { downloadUpdate(); if (updateDownloaded && screen != Screen.SESSION) installUpdate() }
            }
            else -> { update = null; if (manual) updateStatus = { s -> s.upToDate } }
        }
        refreshVersions()
    }

    /** Downloads the new build into the versions store (keeps the installed one as backup, newest 3). */
    private suspend fun downloadUpdate() {
        val r = update ?: return
        val f = Versions.file(ctx, r.build)
        if (f.exists()) { updateDownloaded = true; return }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Versions.backupCurrent(ctx) }
        updateProgress = 0
        val part = java.io.File(f.path + ".part")
        runCatching { Updater.download(ctx, r.url, { updateProgress = it }, part) }
            .onSuccess { part.renameTo(f); updateDownloaded = true; DebugLog.d("UPDATE", "build ${r.build} downloaded") }
            .onFailure { e -> part.delete(); val m = e.message ?: ""; updateStatus = { s -> s.error(m) } }
        updateProgress = null
        Versions.prune(ctx); refreshVersions()
    }

    fun installUpdate() {
        val r = update ?: return
        if (updateProgress != null) return
        viewModelScope.launch {
            downloadUpdate()
            val f = Versions.file(ctx, r.build)
            if (f.exists() && !Versions.install(ctx, f)) updateStatus = { s -> s.allowInstall }
        }
    }

    /** Re-installs a kept build. Newer: installs. Older: Android only allows it after uninstalling, so save it to Downloads. */
    fun useVersion(build: Int) {
        if (build > Updater.current) { Versions.install(ctx, Versions.file(ctx, build)); return }
        val ok = Versions.saveToDownloads(ctx, build)
        updateStatus = if (ok) { s -> s.savedOlder(build) } else { s -> s.error("save") }
    }

    private fun refreshVoice() { voiceOk = voice.supports(lang) }

    // ---------- setup ----------

    fun selectLang(l: Lang) { lang = l; save(); refreshChecks(); checkPacks() }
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
    // Only the own language pack is needed up front; others download on demand when someone speaks them.
    private val packLangs get() = listOf(lang).filter { it != Lang.EN }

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
        // Same PIN every time this phone hosts, so others can rejoin without typing it.
        pin = prefs.getString("myPin", null) ?: Random.nextInt(100000, 1000000).toString().also { prefs.edit().putString("myPin", it).apply() }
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
        val pairs = Lang.primary.filter { it != lang }.flatMap { o -> listOf(lang to o, o to lang) }
        for ((from, to) in pairs) {
            val src = samples[from] ?: runCatching { translator.translate(samples.getValue(Lang.EN), Lang.EN, from) }.getOrDefault("Hello")
            val r = try { translator.translate(src, from, to) }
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
        // The test always listens hands-free (VAD), whatever the session's hands-free switch says.
        if (!micOn) { micOn = true; startListening() }
        capture.handsFree = true
        viewModelScope.launch { delay(15_000); if (screen != Screen.SESSION && micOn) { stopListening(); micOn = false } }
    }

    fun sendText(text: String) { if (text.isNotBlank()) { currentId = null; local(text.trim(), final = true) } }

    fun rescan() { status = null; mesh.restartScan(who, lang) }

    fun leave() {
        stopListening(); voice.stop(); mesh.stop(); pendingOut.clear(); capture.muted = false
        messages.clear(); talking.clear()
        micOn = false; status = null
        open(Screen.HOME)
        if (autoUpdate && updateDownloaded) installUpdate()
    }

    // ---------- session ----------

    fun toggleMic() {
        micOn = !micOn
        if (micOn) startListening() else stopListening()
    }

    // ---------- offline pipeline (Whisper + VAD + voice lock) ----------

    private val mainH = android.os.Handler(android.os.Looper.getMainLooper())
    var asrKind by mutableStateOf(prefs.getString("asrModel", "parakeet") ?: "parakeet")
    private fun modelItems(k: String = asrKind) = ModelStore.asrItems(k) + ModelStore.speaker
    var whisperReady by mutableStateOf(ModelStore.has(app, ModelStore.asrItems(prefs.getString("asrModel", "parakeet") ?: "parakeet") + ModelStore.speaker))
    fun chooseModel(k: String) {
        asrKind = k; prefs.edit().putString("asrModel", k).apply()
        whisperReady = ModelStore.has(ctx, modelItems(k))
        resetSpeechTest()
    }
    fun modelInstalled(k: String) = ModelStore.has(ctx, modelItems(k))
    var modelDl by mutableStateOf<Int?>(null)
    var modelError by mutableStateOf<String?>(null)
    var processing by mutableStateOf(0)
    var handsFree by mutableStateOf(prefs.getBoolean("handsFree", true))
    var autoLang by mutableStateOf(prefs.getBoolean("autoLang", false))
    var voiceLock by mutableStateOf(prefs.getBoolean("voiceLock", false))
    private var owner: FloatArray? = SpeakerLock.decode(prefs.getString("ownerVoice", null))
    var ownerEnrolled by mutableStateOf(owner != null)
    var enrollStep by mutableStateOf<Int?>(null)
    private val enrollBuf = mutableListOf<FloatArray>()
    var ptt by mutableStateOf(false)

    val useWhisper get() = engineChoice == 3 || (engineChoice == -1 && whisperReady)
    private val asr = OfflineAsr(app)
    private val lock = SpeakerLock(app)
    private val segments = kotlinx.coroutines.channels.Channel<FloatArray>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private val capture = VoiceCapture(app,
        onSegment = { seg -> segments.trySend(seg); mainH.post { processing++ } },
        onLevel = { l -> mainH.post { micLevel = l } },
        onSpeaking = { sp -> mainH.post {
            speechDebug = if (sp) "hearing…" else "ready"
            if (screen == Screen.SESSION) mesh.broadcast(JSONObject().put("type", "act").put("name", who).put("on", sp))
        } },
    )

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) { for (seg in segments) runCatching { process(seg) }
            .onFailure { DebugLog.d("ASR", "segment FAILED ${it.message}") }.also { mainH.post { processing = (processing - 1).coerceAtLeast(0) } } }
    }

    fun downloadModels() {
        if (modelDl != null) return
        modelDl = 0; modelError = null
        viewModelScope.launch {
            runCatching { ModelStore.download(ctx, modelItems()) { modelDl = it } }
                .onSuccess { whisperReady = true }
                .onFailure { modelError = it.message ?: it.javaClass.simpleName }
            modelDl = null
        }
    }

    fun changeHandsFree(on: Boolean) { handsFree = on; capture.handsFree = on; prefs.edit().putBoolean("handsFree", on).apply() }
    fun changeAutoLang(on: Boolean) { autoLang = on; prefs.edit().putBoolean("autoLang", on).apply() }
    fun deleteVoice() {
        owner = null; ownerEnrolled = false; voiceLock = false; enrollStep = null
        prefs.edit().remove("ownerVoice").putBoolean("voiceLock", false).apply()
        DebugLog.d("VOICE", "owner voice sample deleted")
    }
    fun cancelEnroll() { enrollStep = null; enrollBuf.clear(); if (screen != Screen.SESSION) { capture.stop(); micOn = false } }
    fun changeVoiceLock(on: Boolean) { voiceLock = on; prefs.edit().putBoolean("voiceLock", on).apply() }

    private fun startListening() {
        if (engineChoice == 3 && !whisperReady) { micOn = false; warning = { s -> s.modelMissing }; return }
        if (useWhisper) {
            capture.handsFree = handsFree
            if (!capture.start()) {
                micOn = false; warning = { s -> s.micError("capture") }
                if (screen != Screen.SESSION) testText = "⚠ microphone could not start (see Debug log)"
                return
            }
            engine = "offline"
        } else speech.start(lang, engineChoice)
    }

    private fun stopListening() { capture.stop(); speech.stop() }

    /** Mic button: short tap toggles listening; holding it talks (push-to-talk). */
    private var pressJob: kotlinx.coroutines.Job? = null
    fun pressStart() {
        pressJob = viewModelScope.launch {
            delay(350)
            if (!useWhisper) return@launch
            if (!micOn) { micOn = true; capture.handsFree = false; startListening() }
            ptt = true; capture.startPtt()
        }
    }
    fun pressEnd() {
        pressJob?.cancel()
        if (ptt) { ptt = false; capture.stopPtt(); capture.handsFree = handsFree } else toggleMic()
    }

    fun enrollVoice() {
        if (!whisperReady) return
        enrollBuf.clear(); enrollStep = 1
        speech.stop(); capture.handsFree = true
        if (!capture.start()) { enrollStep = null; warning = { s -> s.micError("capture") }; return }
        micOn = true
    }

    private val junk = Regex("""^[\p{Punct}\s…]*$""")
    private val hallucinations = listOf("thank you", "thanks for watching", "titulky", "feliratok", "köszönöm a figyelmet", "děkuji za pozornost", "subtitles")

    private suspend fun process(seg: FloatArray) {
        val secs = seg.size / SAMPLE_RATE.toFloat()
        // Voice enrolment for the owner lock
        if (enrollStep != null) {
            if (secs < 1.2f || !lock.load()) return
            val e = lock.embed(seg) ?: return
            enrollBuf += e
            mainH.post {
                if (enrollBuf.size >= 3) {
                    owner = SpeakerLock.average(enrollBuf)
                    prefs.edit().putString("ownerVoice", SpeakerLock.encode(owner!!)).apply()
                    ownerEnrolled = true; enrollStep = null; voiceLock = true
                    prefs.edit().putBoolean("voiceLock", true).apply()
                    if (screen != Screen.SESSION) { capture.stop(); micOn = false }
                    DebugLog.d("VOICE", "owner voice enrolled")
                } else enrollStep = enrollBuf.size + 1
            }
            return
        }
        // Owner voice lock: other voices are treated as noise
        val o = owner
        if (voiceLock && o != null && lock.load()) {
            if (secs < 0.8f) { DebugLog.d("VOICE", "too short for voice check, ignored"); return }
            val e = lock.embed(seg)
            val sim = if (e != null) SpeakerLock.cosine(e, o) else 0f
            if (sim < 0.42f) { DebugLog.d("VOICE", "other voice ignored (similarity %.2f)".format(sim)); return }
            DebugLog.d("VOICE", "owner voice (similarity %.2f)".format(sim))
        }
        val myLang = lang
        val id = "$deviceId-${seq++}"
        val inSession = screen == Screen.SESSION
        if (inSession) mainH.post { upsert(Msg(id, who, myLang, "…", null, false, mine = true)) }
        else mainH.post { testText = "… %.1f s".format(secs) } // Setup test: show that audio arrived
        val t0 = System.currentTimeMillis()
        runCatching { saveWav(java.io.File(ctx.cacheDir, "last-utterance.wav"), seg) }
        if (!asr.load(asrKind, if (autoLang) "" else myLang.code)) {
            DebugLog.d("ASR", "offline model not available/failed to load ($asrKind)")
            mainH.post { messages.removeAll { it.id == id }; warning = { s -> s.error("offline model") }
                if (!inSession) { testText = "⚠ model $asrKind failed to load (see Debug log)"; capture.stop(); micOn = false } }
            return
        }
        val (raw, det) = asr.transcribe(seg)
        val text = raw.trim()
        DebugLog.d("ASR", "$asrKind %.1fs audio -> %d ms lang=%s: \"%s\"".format(secs, System.currentTimeMillis() - t0, det, text.take(80)))
        val bad = text.isEmpty() || junk.matches(text) || hallucinations.any { text.lowercase().trim('.', '!', ' ') == it }
        val spoken = if (autoLang) Lang.entries.firstOrNull { it.code == det } ?: myLang else myLang
        mainH.post {
            if (!inSession) {
                if (bad) { testText = "⚠ ${if (text.isEmpty()) "nothing recognised" else text}"; return@post }
                if (!bad) {
                    testText = text; testEngine = if (asrKind == "parakeet") "Parakeet" else "Whisper"
                    prefs.edit().putBoolean("speechOk_${myLang.code}", true).apply(); speechOk = true
                    if (screen != Screen.SESSION) { capture.stop(); micOn = false }
                }
                return@post
            }
            if (bad) { messages.removeAll { it.id == id }; return@post }
            sendFinal(id, text, spoken)
        }
    }

    /** Own finished utterance: show, send (or queue until connected). */
    private val pendingOut = mutableListOf<JSONObject>()
    private fun sendFinal(id: String, text: String, l: Lang) {
        val j = JSONObject().put("type", "msg").put("id", id).put("name", who)
            .put("lang", l.code).put("text", text).put("final", true)
        val n = mesh.peerCount
        if (n == 0) pendingOut += j else mesh.broadcast(j)
        upsert(Msg(id, who, l, text, null, true, mine = true, sentTo = n))
    }

    private fun flushPending() {
        if (pendingOut.isEmpty()) return
        DebugLog.d("NET", "resending ${pendingOut.size} queued messages")
        pendingOut.forEach { mesh.broadcast(it) }
        val ids = pendingOut.map { it.optString("id") }.toSet()
        pendingOut.clear()
        ids.forEach { id -> update(id) { it.copy(sentTo = mesh.peerCount) } }
    }

    /** Host: give a (re)joining phone the conversation so far. */
    private fun sendHistory(endpointId: String) {
        val arr = org.json.JSONArray()
        messages.filter { it.final && it.original != "…" }.takeLast(60).forEach { m ->
            arr.put(JSONObject().put("type", "msg").put("id", m.id).put("name", m.from)
                .put("lang", m.lang.code).put("text", m.original).put("final", true))
        }
        if (arr.length() > 0) mesh.sendOne(endpointId, JSONObject().put("type", "hist").put("list", arr))
    }

    fun replay(m: Msg) {
        if (!m.final) return
        val t = if (m.mine || m.lang == lang) m.original else m.translated ?: return
        speak(t)
    }

    fun replayAll() = messages.filter { !it.mine && it.final }.forEach { replay(it) }

    fun toggleVoice() {
        voiceOn = !voiceOn
        if (!voiceOn) { voice.stop(); if (micOn) speech.resume() }
    }

    private fun local(text: String, final: Boolean) {
        if (screen != Screen.SESSION) { // speech test in Setup
            testText = text; testEngine = engine
            if (final) {
                speech.stop(); micOn = false
                prefs.edit().putBoolean("speechOk_${lang.code}", true).apply()
                speechOk = true; speechNote = null
            }
            return
        }
        val id = currentId ?: "$deviceId-${seq++}".also { currentId = it }
        if (final) { currentId = null; sendFinal(id, text, lang); return }
        upsert(Msg(id, who, lang, text, null, false, mine = true))
        val now = System.currentTimeMillis()
        if (final || now - lastPartialSent > 300) {
            lastPartialSent = now
            mesh.broadcast(JSONObject().put("type", "msg").put("id", id).put("name", who)
                .put("lang", lang.code).put("text", text).put("final", final))
        }
        if (final) currentId = null
    }

    private fun onRemote(j: JSONObject) {
        if (j.optString("type") == "tts") {
            val n = j.optString("name")
            if (j.optBoolean("on")) { peersPlaying[n] = System.currentTimeMillis(); updateMute() }
            else { peersPlaying.remove(n); mainH.postDelayed({ updateMute() }, 600) }
            return
        }
        if (j.optString("type") == "act") {
            val n = j.optString("name")
            if (j.optBoolean("on")) { if (n !in talking) talking.add(n) } else talking.remove(n)
            return
        }
        if (j.optString("type") == "hist") {
            val a = j.optJSONArray("list") ?: return
            DebugLog.d("NET", "history: ${a.length()} messages")
            for (i in 0 until a.length()) onRemote(a.getJSONObject(i).put("hist", true))
            return
        }
        if (j.optString("type") != "msg") return
        if (j.optBoolean("final")) talking.remove(j.optString("name"))
        val id = j.optString("id")
        val have = messages.firstOrNull { it.id == id }
        if (have != null && have.final && (have.translated != null || have.mine)) return // duplicate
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
            if (voiceOn && !j.optBoolean("hist")) speak(out)
        }
    }

    // Anti-feedback: while ANY phone in the room is reading a translation aloud, every mic is muted,
    // so phones never transcribe each other's loudspeaker.
    private var selfPlaying = false
    private val peersPlaying = mutableMapOf<String, Long>()
    private fun updateMute() {
        val now = System.currentTimeMillis()
        peersPlaying.values.removeAll { now - it > 30_000 }
        val m = selfPlaying || peersPlaying.isNotEmpty()
        if (capture.muted != m) DebugLog.d("MIC", if (m) "muted (someone is playing)" else "unmuted")
        capture.muted = m
        if (m) speech.pause() else if (micOn) speech.resume()
    }
    private fun broadcastTts(on: Boolean) = mesh.broadcast(JSONObject().put("type", "tts").put("name", who).put("on", on))

    private fun speak(text: String) {
        DebugLog.d("TTS", "speak ${lang.tag} voiceAvailable=${voice.supports(lang)}: \"${text.take(60)}\"")
        if (!selfPlaying) { selfPlaying = true; broadcastTts(true); updateMute() }
        val ok = voice.speak(text, lang) {
            selfPlaying = false; broadcastTts(false)
            mainH.postDelayed({ updateMute() }, 600) // let the room echo die down
        }
        if (!ok) { warning = { s -> s.noVoice(lang.label) }; selfPlaying = false; broadcastTts(false); updateMute() }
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
        mesh.stop(); speech.destroy(); capture.stop(); voice.shutdown(); translator.close(); segments.close()
    }
}
