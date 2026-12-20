package com.rttl

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Crash log: written on a crash, shown in the debug log at the next start.
        val crash = java.io.File(filesDir, "crash.txt")
        if (crash.exists()) { DebugLog.d("CRASH", "previous run crashed:\n" + crash.readText().take(4000)); crash.delete() }
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            runCatching { crash.writeText("RTTL ${BuildConfig.VERSION_NAME}\n" + android.util.Log.getStackTraceString(e)) }
            prev?.uncaughtException(th, e)
        }
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val vm: AppViewModel = viewModel()
            LaunchedEffect(Unit) { vm.handleJoinLink(intent?.data) }
            DisposableEffect(Unit) {
                val l = androidx.core.util.Consumer<Intent> { vm.handleJoinLink(it.data) }
                addOnNewIntentListener(l)
                onDispose { removeOnNewIntentListener(l) }
            }
            AppTheme { App(vm) }
        }
    }
}

private val Accent = Color(0xFF7CC4FF)
private val Bg = Color(0xFF0E1014)
private val Card = Color(0xFF181B22)
private val Mine = Color(0xFF1F3A55)
private val Muted = Color(0xFFA9B0BE)
private val Good = Color(0xFF8BE9A8)
private val Warn = Color(0xFFFFB86B)
private val NameColors = listOf(
    Color(0xFFFFB86B), Color(0xFF8BE9A8), Color(0xFFFF8FB1), Color(0xFFC3A6FF), Color(0xFF6BE3E3),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Accent, onPrimary = Color(0xFF00243D), background = Bg,
        surface = Card, surfaceVariant = Color(0xFF232733), onSurface = Color(0xFFEDEFF4),
    ),
    content = content,
)

private fun Context.go(vararg intents: Intent) {
    for (i in intents) {
        if (runCatching { startActivity(i) }.isSuccess) return
    }
}

private fun Context.appSettings() = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)
)

@Composable
fun App(vm: AppViewModel) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshChecks() }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refreshChecks() }
    val askPerms = { launcher.launch(requiredPermissions()) }

    Surface(Modifier.fillMaxSize(), color = Bg) {
        when (vm.screen) {
            Screen.HOME -> HomeScreen(vm, askPerms)
            Screen.CHECKS -> { BackHandler { vm.open(Screen.HOME) }; ChecksScreen(vm, askPerms) }
            Screen.SHARE -> { BackHandler { vm.open(Screen.HOME) }; ShareScreen(vm) }
            Screen.SESSION -> { BackHandler { vm.leave() }; SessionScreen(vm) }
            Screen.LOG -> { BackHandler { vm.screen = Screen.CHECKS }; LogScreen(vm) }
        }
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit, back: String) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, back) }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------- Home ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: AppViewModel, askPerms: () -> Unit) {
    val s = vm.s
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("RTTL", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Accent,
                modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.open(Screen.SHARE) }) { Icon(Icons.Filled.Share, s.shareApp) }
            IconButton(onClick = { vm.open(Screen.CHECKS) }) { Icon(Icons.Filled.Settings, s.setup) }
        }
        Text(s.tagline, color = Muted)

        vm.update?.let { u ->
            Surface(shape = RoundedCornerShape(16.dp), color = Mine, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.updateAvailable(u.build), fontWeight = FontWeight.SemiBold)
                        vm.updateProgress?.let { Text(s.downloadingUpdate(it), color = Muted, fontSize = 12.sp) }
                        vm.updateStatus?.let { Text(it(s), color = Warn, fontSize = 12.sp) }
                    }
                    if (vm.updateProgress == null) Button(onClick = { vm.installUpdate() }) { Text(s.installUpdate) }
                    else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                }
            }
        }

        // When everything is set up, profile and setup collapse into one compact row.
        val allOk = vm.readyCount == vm.totalChecks
        var editProfile by remember { mutableStateOf(false) }
        val showProfile = editProfile || !allOk || vm.name.isBlank()
        if (!showProfile) {
            Surface(shape = RoundedCornerShape(16.dp), color = Card,
                modifier = Modifier.fillMaxWidth().clickable { editProfile = true }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(vm.avatar, fontSize = 26.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(vm.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text(vm.lang.label, color = Muted, fontSize = 13.sp)
                    }
                    Icon(Icons.Filled.CheckCircle, null, tint = Good)
                    Spacer(Modifier.width(6.dp))
                    Text("✎", fontSize = 20.sp, color = Muted)
                }
            }
        } else {
            OutlinedTextField(vm.name, vm::updateName, label = { Text(s.yourName) },
                leadingIcon = { Text(vm.avatar, fontSize = 22.sp) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(s.avatar, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AVATARS.forEach { a ->
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(if (a == vm.avatar) Accent.copy(alpha = 0.35f) else Card)
                            .clickable { vm.chooseAvatar(a) },
                        contentAlignment = Alignment.Center,
                    ) { Text(a, fontSize = 22.sp) }
                }
            }

            var moreLangs by remember { mutableStateOf(false) }
            Text(s.iSpeak, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                (if (moreLangs || vm.lang !in Lang.primary) Lang.entries else Lang.primary).forEach { l ->
                    FilterChip(selected = vm.lang == l, onClick = { vm.selectLang(l) },
                        label = { Text(l.label, fontSize = 16.sp) })
                }
            }
            if (vm.lang in Lang.primary) TextButton(onClick = { moreLangs = !moreLangs }) { Text(if (moreLangs) "−" else "+ ${Lang.entries.size - 3}") }
            if (allOk) TextButton(onClick = { editProfile = false }) { Text("OK") }
        }
        if (!allOk) {
            Surface(
                shape = RoundedCornerShape(16.dp), color = Card,
                modifier = Modifier.fillMaxWidth().clickable { vm.open(Screen.CHECKS) },
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (allOk) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline, null,
                        tint = if (allOk) Good else Warn)
                    Spacer(Modifier.width(12.dp))
                    Text(s.setupReady(vm.readyCount, vm.totalChecks), Modifier.weight(1f),
                        color = if (allOk) Good else Warn, fontWeight = FontWeight.SemiBold)
                    Text("›", fontSize = 24.sp, color = Muted)
                }
            }
        }

        Button(
            onClick = { if (vm.essentialsOk) vm.host() else { askPerms(); vm.open(Screen.CHECKS) } },
            modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(16.dp),
        ) { Text(s.host, fontSize = 18.sp) }

        val scan = rememberLauncherForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { r ->
            r.contents?.let { vm.handleJoinLink(Uri.parse(it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(
                onClick = { scan.launch(com.journeyapps.barcodescanner.ScanOptions().setPrompt(s.scanQr).setBeepEnabled(false).setOrientationLocked(false)) },
                enabled = vm.essentialsOk, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
            ) { Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(8.dp)); Text(s.scanQr) }
            FilledTonalButton(
                onClick = { vm.showPinJoin = true }, enabled = vm.essentialsOk,
                modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
            ) { Icon(Icons.Filled.Dialpad, null); Spacer(Modifier.width(8.dp)); Text(s.joinPin) }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.nearby, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (vm.essentialsOk) IconButton(onClick = { vm.rescan() }) { Icon(Icons.Filled.Refresh, s.searching, tint = Accent) }
        }
        if (!vm.essentialsOk) {
            Text(s.needSetup, color = Warn)
        } else if (vm.sessions.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(s.searching, color = Muted)
            }
        }
        vm.sessions.forEach { ses ->
            Surface(
                shape = RoundedCornerShape(16.dp), color = Card,
                modifier = Modifier.fillMaxWidth().clickable { vm.rejoin(ses) },
            ) {
                val known = vm.savedPin(ses.host) != null
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Wifi, null, tint = Accent)
                    Spacer(Modifier.width(12.dp))
                    Text(ses.host, Modifier.weight(1f), fontSize = 18.sp)
                    Text(if (known) s.rejoin else s.join, color = if (known) Good else Accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        vm.status?.let { Text(it(s), color = Color(0xFFFF8F8F)) }
    }

    vm.joinTarget?.let { t -> PinDialog(s, t.host, onCancel = { vm.joinTarget = null }, onJoin = vm::join) }
    if (vm.showPinJoin) PinDialog(s, s.joinPin, onCancel = { vm.showPinJoin = false }, onJoin = vm::joinByPin)
}

@Composable
private fun PinDialog(s: Str, host: String, onCancel: () -> Unit, onJoin: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(host) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.enterPin(host), color = Muted)
                OutlinedTextField(
                    code, { code = it.filter(Char::isDigit).take(6) }, label = { Text(s.pin) },
                    singleLine = true, textStyle = LocalTextStyle.current.copy(fontSize = 26.sp, letterSpacing = 6.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
            }
        },
        confirmButton = { Button(onClick = { onJoin(code) }, enabled = code.length == 6) { Text(s.join) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(s.cancel) } },
    )
}

// ---------------- Setup checklist ----------------

@Composable
fun ChecksScreen(vm: AppViewModel, askPerms: () -> Unit) {
    val s = vm.s
    val ctx = LocalContext.current
    val openSpeech = { ctx.go(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_SETTINGS)) }

    // Each step: id, done?, action. "Set up everything" runs them one after another.
    val steps: List<Triple<String, Boolean, () -> Unit>> = buildList {
        add(Triple("perms", vm.permsOk, askPerms))
        add(Triple("bt", vm.btOn, { ctx.go(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }))
        add(Triple("wifi", vm.wifiOn, {
            if (Build.VERSION.SDK_INT >= 29) ctx.go(Intent(Settings.Panel.ACTION_WIFI), Intent(Settings.ACTION_WIFI_SETTINGS))
            else ctx.go(Intent(Settings.ACTION_WIFI_SETTINGS))
        }))
        add(Triple("loc", vm.locOn, { ctx.go(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }))
        add(Triple("packs", vm.packsReady || vm.downloading, { vm.downloadPacks(); vm.checkTick++ }))
        add(Triple("speech", vm.speechOk != false, { if (vm.installSpeech()) vm.checkTick++ else openSpeech() }))
        add(Triple("voice", vm.voiceOk, { ctx.go(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA), Intent("com.android.settings.TTS_SETTINGS")) }))
        add(Triple("battery", vm.batteryOk, {
            ctx.go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }))
        if (vm.whisperReady) add(Triple("voicelock", vm.ownerEnrolled || vm.enrollStep != null, { vm.enrollVoice() }))
        if (vm.isSamsung) add(Triple("samsung", vm.samsungDone, { openSpeech() }))
    }
    val tried = remember { mutableStateListOf<String>() }
    LaunchedEffect(vm.autoSetup, vm.checkTick) {
        if (!vm.autoSetup) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        val next = steps.firstOrNull { !it.second && it.first !in tried }
        if (next == null) { vm.autoSetup = false; tried.clear(); return@LaunchedEffect }
        tried += next.first
        next.third()
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(s.setup, { vm.autoSetup = false; vm.open(Screen.HOME) }, s.back)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (vm.readyCount < vm.totalChecks) {
                Button(
                    onClick = { tried.clear(); vm.autoSetup = true; vm.checkTick++ },
                    enabled = !vm.autoSetup,
                    modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp),
                ) { Text(s.setupAll, fontSize = 17.sp) }
            }
            CheckRow(s.permissions, vm.permsOk, s.allow, askPerms, s.openSettings, onAction2 = { ctx.go(ctx.appSettings()) })
            CheckRow(s.bluetooth, vm.btOn, s.turnOn, steps[1].third)
            Surface(shape = RoundedCornerShape(16.dp), color = Card, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.btOnlyLabel, fontWeight = FontWeight.SemiBold)
                        Text(s.btOnlyHint, color = Muted, fontSize = 12.sp)
                    }
                    Switch(checked = vm.btOnly, onCheckedChange = { vm.changeBtOnly(it) })
                }
            }
            if (!vm.btOnly) CheckRow(s.wifi, vm.wifiOn, s.turnOn, steps[2].third)
            CheckRow(s.location, vm.locOn, s.turnOn, steps[3].third)
            CheckRow(s.packs, vm.packsReady, s.install, { vm.downloadPacks() },
                busy = vm.downloading, detail = vm.packStatus(s))
            CheckRow(s.testTranslation, vm.translateTest?.let { !it.contains("⚠") && it != "…" }?.takeIf { vm.translateTest != "…" },
                s.testSpeech, { vm.testTranslate() }, s.testSpeech, { vm.testTranslate() }, busy = vm.translateTest == "…",
                detail = vm.translateTest?.takeIf { it != "…" })
            CheckRow(s.speech(vm.lang.label), vm.speechOk, s.install, {
                if (!vm.installSpeech()) openSpeech()
            }, s.installedManual, { vm.markSpeechOk() }, busy = vm.speechDl != null,
                detail = vm.speechDl?.let { s.speechDownloading(it) } ?: vm.speechNote?.invoke(s)
                    ?: if (vm.speechOk == null) s.cantCheck else null)
            Surface(shape = RoundedCornerShape(16.dp), color = Card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(s.modelChoice, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    listOf("parakeet" to s.modelParakeet, "whisper" to s.modelWhisper).forEach { (k, label) ->
                        Row(Modifier.fillMaxWidth().clickable { vm.chooseModel(k) }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = vm.asrKind == k, onClick = { vm.chooseModel(k) })
                            Text(label, Modifier.weight(1f), fontSize = 14.sp)
                            if (vm.modelInstalled(k)) Icon(Icons.Filled.CheckCircle, null, tint = Good)
                        }
                    }
                }
            }
            CheckRow(s.offlineTitle, vm.whisperReady, s.download, { vm.downloadModels() },
                busy = vm.modelDl != null,
                detail = vm.modelDl?.let { s.speechDownloading(it) } ?: vm.modelError?.let { s.error(it) } ?: s.offlineHint)
            if (vm.whisperReady) Surface(shape = RoundedCornerShape(16.dp), color = Card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.voiceLockLabel, fontWeight = FontWeight.SemiBold)
                            Text(if (vm.ownerEnrolled) s.enrolledTxt else s.voiceLockHint, color = Muted, fontSize = 12.sp)
                        }
                        Switch(checked = vm.voiceLock && vm.ownerEnrolled, enabled = vm.ownerEnrolled,
                            onCheckedChange = { vm.changeVoiceLock(it) })
                    }
                    vm.enrollStep?.let { n ->
                        Surface(shape = RoundedCornerShape(12.dp), color = Mine, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${s.readAloud} ($n/3)", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("“${s.enrollSentence(n)}”", fontSize = 19.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                                    LinearProgressIndicator(progress = { vm.micLevel }, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { vm.cancelEnroll() }) { Text(s.cancel) }
                                }
                            }
                        }
                    }
                    if (vm.enrollStep == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { vm.enrollVoice() }) { Text(if (vm.ownerEnrolled) s.reRecord else s.enrollBtn) }
                        if (vm.ownerEnrolled) OutlinedButton(onClick = { vm.deleteVoice() }) { Text(s.deleteVoice, fontSize = 13.sp) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.autoLangLabel, Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = vm.autoLang, onCheckedChange = { vm.changeAutoLang(it) })
                    }
                }
            }
            Surface(shape = RoundedCornerShape(16.dp), color = Card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(s.engineLabel, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        listOf(-1, 3, 1, 0, 2).forEach { e ->
                            FilterChip(selected = vm.engineChoice == e, onClick = { vm.chooseEngine(e) },
                                label = { Text(s.engineName(e)) })
                        }
                    }
                }
            }
            CheckRow(s.testSpeech + " · " + vm.lang.label + " · " + s.engineName(vm.engineChoice),
                if (vm.testText.isNullOrBlank()) null else true,
                s.testSpeech, { vm.testSpeech() }, s.resetTest, { vm.resetSpeechTest() }, busy = vm.micOn,
                detail = vm.testText?.takeIf { it.isNotBlank() }?.let { "${vm.testEngine}: “$it”" }
                    ?: if (vm.micOn) vm.engine + " · " + vm.speechDebug else s.testHint)
            CheckRow(s.voiceItem(vm.lang.label), vm.voiceOk, s.install, steps[6].third)
            CheckRow(s.battery, vm.batteryOk, s.allow, steps[7].third)
            if (vm.isSamsung) {
                CheckRow(s.samsungAi, vm.samsungDone, s.openSettings, openSpeech, s.markDone,
                    { vm.markSamsungDone() }, detail = s.samsungHint)
            }
            Surface(shape = RoundedCornerShape(16.dp), color = Card, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.version(vm.versionName), fontWeight = FontWeight.SemiBold)
                        vm.update?.let { Text(s.updateAvailable(it.build), color = Accent, fontSize = 12.sp) }
                        vm.updateProgress?.let { Text(s.downloadingUpdate(it), color = Muted, fontSize = 12.sp) }
                        vm.updateStatus?.let { Text(it(s), color = Muted, fontSize = 12.sp) }
                    }
                    if (vm.update != null) FilledTonalButton(onClick = { vm.installUpdate() }) { Text(s.installUpdate) }
                    else FilledTonalButton(onClick = { vm.checkUpdate(manual = true) }) { Text(s.checkUpdates) }
                }
            }
            Surface(shape = RoundedCornerShape(16.dp), color = Card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.autoUpdateLabel, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Switch(checked = vm.autoUpdate, onCheckedChange = { vm.changeAutoUpdate(it) })
                    }
                    if (vm.versions.isNotEmpty()) {
                        Text(s.versionsLabel, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                        vm.versions.forEach { b ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Build $b" + if (b == Updater.current) " · ${s.installedTag}" else "", Modifier.weight(1f), fontSize = 14.sp)
                                if (b > Updater.current) TextButton(onClick = { vm.useVersion(b) }) { Text(s.installUpdate) }
                                else if (b < Updater.current) TextButton(onClick = { vm.useVersion(b) }) { Text("↓ Downloads", fontSize = 13.sp) }
                            }
                        }
                    }
                }
            }
            OutlinedButton(onClick = { vm.screen = Screen.LOG }, modifier = Modifier.fillMaxWidth()) { Text("Debug log") }
            Spacer(Modifier.height(8.dp))
            Text(s.helpBody, color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CheckRow(
    label: String, ok: Boolean?, action: String, onAction: () -> Unit,
    action2: String? = null, onAction2: (() -> Unit)? = null,
    busy: Boolean = false, detail: String? = null,
) {
    val icon: ImageVector; val tint: Color
    when (ok) {
        true -> { icon = Icons.Filled.CheckCircle; tint = Good }
        false -> { icon = Icons.Filled.ErrorOutline; tint = Warn }
        null -> { icon = Icons.Filled.HelpOutline; tint = Muted }
    }
    Surface(shape = RoundedCornerShape(16.dp), color = Card, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontWeight = FontWeight.SemiBold)
                detail?.let { Text(it, color = Muted, fontSize = 12.sp) }
            }
            when {
                busy -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                ok != true -> Column(horizontalAlignment = Alignment.End) {
                    FilledTonalButton(onClick = onAction) { Text(action) }
                    if (action2 != null && onAction2 != null) TextButton(onClick = onAction2) { Text(action2, fontSize = 12.sp) }
                }
                action2 != null && onAction2 != null -> TextButton(onClick = onAction2) { Text(action2, fontSize = 12.sp) }
            }
        }
    }
}

// ---------------- Debug log ----------------

@Composable
fun LogScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val list = rememberLazyListState()
    LaunchedEffect(DebugLog.lines.size) { if (DebugLog.lines.isNotEmpty()) list.scrollToItem(DebugLog.lines.lastIndex) }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopBar("Debug log", { vm.screen = Screen.CHECKS }, vm.s.back)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { runCatching { DebugLog.share(ctx) } }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text("Share log") }
            OutlinedButton(onClick = { DebugLog.lines.clear() }) { Text("Clear") }
            OutlinedButton(onClick = {
                val f = java.io.File(ctx.cacheDir, "last-utterance.wav")
                if (f.exists()) runCatching {
                    val dst = java.io.File(ctx.cacheDir, "share/last-utterance.wav").apply { parentFile?.mkdirs() }
                    f.copyTo(dst, overwrite = true)
                    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", dst)
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("audio/wav")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "WAV"))
                }
            }) { Text("Last audio") }
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(12.dp)) {
            items(DebugLog.lines) { l ->
                Text(l, fontSize = 11.sp, lineHeight = 14.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    color = when { "FAIL" in l || "error" in l -> Warn; "[ASR]" in l -> Accent; else -> Muted })
            }
        }
    }
}

// ---------------- Share ----------------

@Composable
fun ShareScreen(vm: AppViewModel) {
    val s = vm.s
    val ctx = LocalContext.current
    val ip = remember { ApkShare.localIp() }
    val server = remember { ApkServer(ApkShare.apkFile(ctx)) }
    var url by remember { mutableStateOf<String?>(null) }
    DisposableEffect(ip) {
        if (ip != null) url = "http://$ip:${server.start()}/RTTL.apk"
        onDispose { server.stop() }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(s.shareApp, { vm.open(Screen.HOME) }, s.back)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Button(
                onClick = { runCatching { ApkShare.send(ctx) } },
                modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp),
            ) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(10.dp)); Text(s.shareSend) }

            Text(s.shareQr, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            val u = url
            if (u == null) {
                Text(s.noIp, color = Warn)
            } else {
                val bmp = remember(u) { ApkShare.qr(u).asImageBitmap() }
                Image(bmp, u, Modifier.size(280.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(8.dp))
                Text(u, color = Muted, fontSize = 13.sp)
                Text(s.qrHint, color = Muted, fontSize = 14.sp)
            }
        }
    }
}

// ---------------- Session ----------------

@Composable
fun SessionScreen(vm: AppViewModel) {
    val s = vm.s
    val list = rememberLazyListState()
    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) list.animateScrollToItem(vm.messages.lastIndex)
    }
    var showQr by remember { mutableStateOf(false) }
    if (showQr) AlertDialog(
        onDismissRequest = { showQr = false },
        confirmButton = { TextButton(onClick = { showQr = false }) { Text("OK") } },
        title = { Text(s.hostPin(vm.pin)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val bmp = remember(vm.pin) { ApkShare.qr(vm.joinQr()).asImageBitmap() }
                Image(bmp, null, Modifier.size(240.dp).background(Color.White).padding(8.dp))
                Text(s.qrJoinHint, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
    )
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        // Header: room name + actions, then one clear row per person
        val hostPeer = vm.peers.firstOrNull { it.host }
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hostPeer?.name ?: (if (vm.isHost) vm.who else "RTTL"), fontSize = 22.sp,
                    fontWeight = FontWeight.Bold, color = Accent, maxLines = 1)
                if (vm.isHost) Text(s.hostPin(vm.pin), color = Muted, fontSize = 13.sp, letterSpacing = 2.sp)
                else if (vm.peers.isEmpty()) Text(vm.status?.invoke(s) ?: "", color = Muted, fontSize = 13.sp, maxLines = 1)
            }
            IconButton(onClick = { vm.replayAll() }) { Icon(Icons.Filled.Replay, s.replayAll, tint = Muted) }
            if (vm.isHost) IconButton(onClick = { showQr = true }) { Icon(Icons.Filled.QrCode, s.showQr, tint = Accent) }
            val group = vm.roster.size > 2
            if (!group) IconButton(onClick = { vm.chatView = !vm.chatView }) {
                Icon(if (vm.chatView) Icons.Filled.Subtitles else Icons.Filled.Forum, null, tint = Muted)
            }
            IconButton(onClick = { vm.leave() }) { Icon(Icons.Filled.Close, s.leave) }
        }
        if (vm.peers.isNotEmpty()) Surface(
            shape = RoundedCornerShape(14.dp), color = Card,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Column(Modifier.padding(10.dp, 6.dp)) {
                vm.peers.forEach { p ->
                    val me = p.name == vm.who
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name + if (me) " (${s.you})" else "", Modifier.weight(1f), fontSize = 15.sp,
                            fontWeight = if (me) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                        Text(p.lang, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
                        val (label, col) = when (p.link) {
                            -1 -> "★ " + s.hostBadge to Accent
                            3 -> "📶 " + s.link(3) to Good
                            1, 2 -> "ᛒ " + s.link(p.link) to Warn
                            else -> s.link(0) to Muted
                        }
                        Text(label, color = col, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        HorizontalDivider(color = Color(0xFF232733))

        // 2 people: big captions (toggle to chat). 3+ people: always chat with names.
        if (vm.roster.size <= 2 && !vm.chatView) Box(Modifier.weight(1f)) { Captions(vm, s) }
        else Box(Modifier.weight(1f)) {
            if (vm.messages.isEmpty()) {
                Text(s.empty, Modifier.align(Alignment.Center).padding(32.dp),
                    color = Color(0xFF6E7687), fontSize = 16.sp)
            }
            LazyColumn(
                state = list, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { items(vm.messages, key = { it.id }) { m -> Box(Modifier.clickable { vm.replay(m) }) { Bubble(m, vm.lang) } } }
        }

        if (vm.processing > 0) {
            Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Accent)
                Spacer(Modifier.width(8.dp))
                Text(s.processingTxt(vm.processing), color = Accent, fontSize = 14.sp)
            }
        }
        if (vm.talking.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Good)
                Spacer(Modifier.width(8.dp))
                Text(s.speakingNow(vm.talking.joinToString(", ")), color = Good, fontSize = 14.sp)
            }
        }

        var typing by remember { mutableStateOf(false) }
        var draft by remember { mutableStateOf("") }
        if (typing) {
            Row(Modifier.fillMaxWidth().padding(12.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text(s.typeMessage) }, singleLine = true)
                IconButton(onClick = { vm.sendText(draft); draft = "" }) { Icon(Icons.AutoMirrored.Filled.Send, s.send, tint = Accent) }
            }
        }

        val note = vm.warning ?: if (vm.roster.isNotEmpty()) vm.status else null
        note?.let {
            Text(it(s), Modifier.fillMaxWidth().background(Color(0xFF3A2A12)).padding(10.dp),
                color = Color(0xFFFFCC88), fontSize = 13.sp)
        }

        Row(
            Modifier.fillMaxWidth().padding(20.dp, 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = { vm.toggleVoice() }, Modifier.size(56.dp)) {
                Icon(
                    if (vm.voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    null, tint = if (vm.voiceOn) Accent else Color(0xFF6E7687),
                )
            }
            val micColor by animateColorAsState(
                when { !vm.micOn -> Color(0xFF2A2F3B); vm.listening -> Color(0xFFE5484D); else -> Color(0xFF8A3A3D) },
                label = "mic",
            )
            val ring = 84.dp + (vm.micLevel * 28).dp
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(ring).clip(CircleShape).background(micColor.copy(alpha = 0.35f)))
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(micColor),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures(onPress = { vm.pressStart(); tryAwaitRelease(); vm.pressEnd() })
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (vm.micOn) Icons.Filled.Mic else Icons.Filled.MicOff, null,
                        Modifier.size(38.dp), tint = if (vm.ptt) Good else Color.White)
                }
            }
            }
            IconButton(onClick = { typing = !typing }, Modifier.size(56.dp)) {
                Icon(Icons.Filled.Keyboard, s.typeMessage, tint = if (typing) Accent else Color(0xFF6E7687))
            }
        }
        if (vm.useWhisper) Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(s.handsFreeLabel, fontSize = 13.sp, color = Muted)
            Spacer(Modifier.width(8.dp))
            Switch(checked = vm.handsFree, onCheckedChange = { vm.changeHandsFree(it) })
            Spacer(Modifier.width(12.dp))
            Text(s.pttHint, fontSize = 12.sp, color = Muted)
        }
        Text(
            if (vm.micOn) s.listeningVia(vm.engine) + " · " + vm.lang.code.uppercase() + " · " + vm.speechDebug else s.micOffHint,
            Modifier.fillMaxWidth().padding(bottom = 10.dp), color = Muted, fontSize = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

private fun nameColor(n: String) = NameColors[(n.hashCode() and 0x7fffffff) % NameColors.size]

@Composable
fun Captions(vm: AppViewModel, s: Str) {
    val other = vm.messages.lastOrNull { !it.mine }
    val mine = vm.messages.lastOrNull { it.mine }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            if (other == null) {
                Text(s.empty, color = Color(0xFF6E7687), fontSize = 18.sp)
            } else {
                val needs = other.lang != vm.lang
                val pending = !other.final || (needs && other.translated == null)
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("${other.from} · ${other.lang.code.uppercase()}", color = nameColor(other.from), fontSize = 14.sp)
                    Text(if (needs) other.translated ?: other.original else other.original,
                        fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold,
                        color = if (pending) Color(0xFF8A92A3) else Color(0xFFEDEFF4),
                        modifier = Modifier.padding(top = 6.dp))
                    if (needs && other.translated != null)
                        Text(other.original, color = Color(0xFF7D8596), fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        mine?.let {
            HorizontalDivider(color = Color(0xFF232733))
            Text(it.original, color = if (it.final) Accent else Muted, fontSize = 18.sp,
                modifier = Modifier.padding(top = 12.dp), maxLines = 3)
        }
    }
}

@Composable
fun Bubble(m: Msg, my: Lang) {
    val needsTranslation = !m.mine && m.lang != my
    val main = if (needsTranslation) m.translated ?: m.original else m.original
    val pendingText = !m.final || (needsTranslation && m.translated == null)
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start,
    ) {
        Text("${m.from} · ${m.lang.code.uppercase()}", fontSize = 12.sp,
            color = nameColor(m.from))
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (m.mine) Mine else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(top = 4.dp).widthIn(max = 340.dp),
        ) {
            Column(Modifier.padding(14.dp, 10.dp)) {
                Text(main, fontSize = 20.sp, lineHeight = 26.sp,
                    color = if (pendingText) Color(0xFF8A92A3) else Color(0xFFEDEFF4))
                if (needsTranslation && m.translated != null) {
                    Text(m.original, fontSize = 13.sp, color = Color(0xFF7D8596),
                        modifier = Modifier.padding(top = 4.dp))
                }
                if (m.mine && m.final && m.sentTo >= 0) {
                    Text(if (m.sentTo > 0) "✓" else "⚠", fontSize = 12.sp,
                        color = if (m.sentTo > 0) Good else Warn, modifier = Modifier.align(Alignment.End))
                }
            }
        }
    }
}
