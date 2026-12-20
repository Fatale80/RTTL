package com.rttl

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val vm: AppViewModel = viewModel()
            AppTheme { App(vm) }
        }
    }
}

private val Accent = Color(0xFF7CC4FF)
private val Bg = Color(0xFF0E1014)
private val Card = Color(0xFF181B22)
private val Mine = Color(0xFF1F3A55)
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

private fun permissions(): Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= 31) {
        add(Manifest.permission.BLUETOOTH_SCAN)
        add(Manifest.permission.BLUETOOTH_ADVERTISE)
        add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
    if (Build.VERSION.SDK_INT <= 32) add(Manifest.permission.ACCESS_FINE_LOCATION)
}.toTypedArray()

@Composable
fun App(vm: AppViewModel) {
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res.values.all { it }) pending?.invoke()
        else vm.status = "Microphone and Nearby devices permissions are required"
        pending = null
    }
    val withPerms: (() -> Unit) -> Unit = { action -> pending = action; launcher.launch(permissions()) }

    Surface(Modifier.fillMaxSize(), color = Bg) {
        when (vm.screen) {
            Screen.SETUP -> SetupScreen(vm, withPerms)
            Screen.SESSION -> {
                BackHandler { vm.leave() }
                SessionScreen(vm)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(vm: AppViewModel, withPerms: (() -> Unit) -> Unit) {
    var code by remember { mutableStateOf("") }
    var help by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("RTTL", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Accent)
        Text("Talk in your language. Everyone hears theirs. Works offline.",
            color = Color(0xFFA9B0BE))

        OutlinedTextField(vm.name, vm::updateName, label = { Text("Your name") },
            singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("I speak", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lang.entries.forEach { l ->
                FilterChip(selected = vm.lang == l, onClick = { vm.selectLang(l) },
                    label = { Text(l.label, fontSize = 16.sp) })
            }
        }

        Surface(shape = RoundedCornerShape(16.dp), color = Card) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(vm.packStatus, Modifier.weight(1f),
                    color = if (vm.packsReady) Color(0xFF8BE9A8) else Color(0xFFFFB86B))
                when {
                    vm.downloading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    !vm.packsReady -> TextButton(onClick = { vm.downloadPacks() }) { Text("Download") }
                }
            }
        }

        Button(
            onClick = { withPerms { vm.host() } },
            modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(16.dp),
        ) { Text("Host a session", fontSize = 18.sp) }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                code, { code = it.filter(Char::isDigit).take(4) }, label = { Text("Session PIN") },
                singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            )
            FilledTonalButton(
                onClick = { withPerms { vm.join(code) } }, enabled = code.length == 4,
                modifier = Modifier.height(56.dp), shape = RoundedCornerShape(16.dp),
            ) { Text("Join", fontSize = 18.sp) }
        }

        if (vm.status.isNotEmpty()) Text(vm.status, color = Color(0xFFFF8F8F))
        TextButton(onClick = { help = !help }) { Text(if (help) "Hide help" else "Help: offline setup") }
        if (help) HelpText()
    }
}

@Composable
private fun HelpText() {
    Text(
        """
        One-time setup on each phone (needs internet once):
        1. Tap Download above (translation packs).
        2. Offline speech: Google app › Settings › Voice › Offline speech recognition › add English, Magyar, Čeština.
        3. Voices: Settings › Accessibility › Text-to-speech › Speech Services by Google › Install voice data › add Hungarian and Czech.
        4. Use earbuds for best results.
        Then everything works without internet. Phones connect over Bluetooth / Wi-Fi Direct.
        """.trimIndent(),
        color = Color(0xFFA9B0BE), fontSize = 14.sp,
    )
}

@Composable
fun SessionScreen(vm: AppViewModel) {
    val list = rememberLazyListState()
    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) list.animateScrollToItem(vm.messages.lastIndex)
    }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        // Header
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (vm.isHost) "PIN ${vm.pin}" else "Session ${vm.pin}",
                    fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Accent)
                Text(vm.roster.joinToString("   ").ifEmpty { vm.status },
                    color = Color(0xFFA9B0BE), fontSize = 13.sp, maxLines = 2)
            }
            IconButton(onClick = { vm.leave() }) { Icon(Icons.Filled.Close, "Leave") }
        }
        HorizontalDivider(color = Color(0xFF232733))

        // Conversation
        Box(Modifier.weight(1f)) {
            if (vm.messages.isEmpty()) {
                Text("Tap the mic and speak.\nOthers read and hear you in their language.",
                    Modifier.align(Alignment.Center).padding(32.dp),
                    color = Color(0xFF6E7687), fontSize = 16.sp)
            }
            LazyColumn(
                state = list, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { items(vm.messages, key = { it.id }) { Bubble(it, vm.lang) } }
        }

        vm.warning?.let {
            Text(it, Modifier.fillMaxWidth().background(Color(0xFF3A2A12)).padding(10.dp),
                color = Color(0xFFFFCC88), fontSize = 13.sp)
        }

        // Controls
        Row(
            Modifier.fillMaxWidth().padding(20.dp, 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = { vm.toggleVoice() }, Modifier.size(56.dp)) {
                Icon(
                    if (vm.voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    "Voice", tint = if (vm.voiceOn) Accent else Color(0xFF6E7687),
                )
            }
            val micColor by animateColorAsState(
                when { !vm.micOn -> Color(0xFF2A2F3B); vm.listening -> Color(0xFFE5484D); else -> Color(0xFF8A3A3D) },
                label = "mic",
            )
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(micColor),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(onClick = { vm.toggleMic() }, Modifier.fillMaxSize()) {
                    Icon(if (vm.micOn) Icons.Filled.Mic else Icons.Filled.MicOff, "Microphone",
                        Modifier.size(38.dp), tint = Color.White)
                }
            }
            Text(vm.lang.code.uppercase(), Modifier.width(56.dp), fontSize = 18.sp,
                fontWeight = FontWeight.Bold, color = Color(0xFFA9B0BE))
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
            color = NameColors[(m.from.hashCode() and 0x7fffffff) % NameColors.size])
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
            }
        }
    }
}
