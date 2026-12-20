package com.rttl

/** UI text resolved at display time, so switching language updates everything live. */
typealias Txt = (Str) -> String

interface Str {
    val tagline: String
    val yourName: String
    val iSpeak: String
    val packsChecking: String
    val packsReady: String
    val packsMissing: String
    fun downloading(lang: String, i: Int, n: Int): String
    val downloadTimeout: String
    fun downloadFailed(msg: String): String
    val download: String
    val host: String
    val pin: String
    val join: String
    val permsNeeded: String
    val help: String
    val hideHelp: String
    val helpBody: String
    fun hostPin(pin: String): String
    fun session(pin: String): String
    val empty: String
    val leave: String
    fun noVoice(lang: String): String
    fun translationFailed(msg: String): String
    fun installSpeech(lang: String): String
    val noRecognizer: String
    val micDenied: String
    fun micError(msg: String): String
    val hosting: String
    fun hostingJoined(n: Int): String
    fun lookingFor(pin: String): String
    val connecting: String
    val connectRetry: String
    fun connectedTo(name: String): String
    val refused: String
    val lostHost: String
    fun cantHost(msg: String): String
    fun cantSearch(msg: String): String
    val radioOff: String
    val permsMissing: String
    val wrongPin: String
    fun error(msg: String): String
    val setup: String
    fun setupReady(n: Int, total: Int): String
    val permissions: String
    val bluetooth: String
    val wifi: String
    val location: String
    val packs: String
    fun speech(lang: String): String
    fun voiceItem(lang: String): String
    val allow: String
    val turnOn: String
    val install: String
    val openSettings: String
    val cantCheck: String
    val nearby: String
    val searching: String
    val needSetup: String
    fun enterPin(host: String): String
    val cancel: String
    val shareApp: String
    val shareSend: String
    val shareQr: String
    val qrHint: String
    val noIp: String
    val back: String
    fun updateAvailable(build: Int): String
    val installUpdate: String
    val checkUpdates: String
    val checking: String
    val upToDate: String
    val updateFailed: String
    val allowInstall: String
    fun version(v: String): String
    fun downloadingUpdate(p: Int): String
    fun speakingNow(names: String): String
    fun listeningVia(engine: String): String
    val micOffHint: String
    val typeMessage: String
    val send: String
    val setupAll: String
    val battery: String
    val samsungAi: String
    val samsungHint: String
    val markDone: String
    val testSpeech: String
    val testHint: String
    fun speechDownloading(p: Int): String
    val speechScheduled: String
    val speechNotOnDevice: String
    fun link(q: Int): String
    val engineLabel: String
    fun engineName(e: Int): String
    val testTranslation: String
    val avatar: String
    val scanQr: String
    val joinPin: String
    val showQr: String
    val qrJoinHint: String
    val btOnlyLabel: String
    val btOnlyHint: String
    val installedManual: String
    val notSent: String
    val notFound: String
    val noSessions: String
    fun engineNoLang(engine: String, lang: String): String
    fun needsInternet(lang: String): String
    val offlineTitle: String
    val offlineHint: String
    val modelMissing: String
    val handsFreeLabel: String
    val pttHint: String
    val voiceLockLabel: String
    val voiceLockHint: String
    val enrollBtn: String
    fun enrollStepTxt(n: Int): String
    val enrolledTxt: String
    val autoLangLabel: String
    val replayAll: String
    fun processingTxt(n: Int): String
    val modelChoice: String
    val modelParakeet: String
    val modelWhisper: String
    val rejoin: String
    val you: String
    val hostBadge: String
    val participants: String
    val readAloud: String
    fun enrollSentence(n: Int): String
    val deleteVoice: String
    val reRecord: String
    val resetTest: String
    val autoUpdateLabel: String
    val versionsLabel: String
    val installedTag: String
    fun savedOlder(build: Int): String
    val updateReadyTxt: String
}

fun strings(lang: Lang): Str = when (lang) {
    Lang.EN -> En
    Lang.HU -> Hu
    Lang.CS -> Cs
    else -> En // interface in English for the other languages
}

object En : Str {
    override val autoUpdateLabel = "Automatic updates (download and install)"
    override val versionsLabel = "Kept versions"
    override val installedTag = "installed"
    override fun savedOlder(build: Int) = "Build $build saved to Downloads. To go back: uninstall RTTL, then open that file."
    override val updateReadyTxt = "Update downloaded"
    override val resetTest = "Reset test"
    override val readAloud = "Read this sentence aloud"
    override fun enrollSentence(n: Int) = listOf("The quick brown fox jumps over the lazy dog near the river bank.", "I am recording my voice so this phone can recognise me.", "Today is a good day to talk with friends in different languages.").getOrElse(n - 1) { "" }
    override val deleteVoice = "Delete my voice sample"
    override val reRecord = "Record again"
    override val rejoin = "Rejoin"
    override val you = "you"
    override val hostBadge = "host"
    override val participants = "People"
    override val modelChoice = "Offline speech model"
    override val modelParakeet = "Parakeet v3 – accurate (~670 MB, recommended)"
    override val modelWhisper = "Whisper base – small, less accurate (~160 MB)"
    override val offlineTitle = "Download offline speech model"
    override val offlineHint = "Works without internet in English, Hungarian and Czech. Download once on Wi-Fi."
    override val modelMissing = "Offline speech model not downloaded (Setup)"
    override val handsFreeLabel = "Hands-free"
    override val pttHint = "Tap: on/off · Hold: talk"
    override val voiceLockLabel = "Voice lock: only my voice"
    override val voiceLockHint = "Other voices are ignored as noise"
    override val enrollBtn = "Record my voice"
    override fun enrollStepTxt(n: Int) = "Say a full sentence ($n/3)…"
    override val enrolledTxt = "Your voice is saved"
    override val autoLangLabel = "Detect spoken language automatically"
    override val replayAll = "Replay all"
    override fun processingTxt(n: Int) = "Recognising $n…"
    override fun needsInternet(lang: String) = "No internet: $lang speech recognition on this phone works online only"
    override fun engineNoLang(engine: String, lang: String) = "The $engine engine can't recognise $lang. Choose Auto or Google in Setup, or tap Install there."
    override val avatar = "Avatar"
    override val scanQr = "Scan QR"
    override val joinPin = "Join with PIN"
    override val showQr = "Join QR"
    override val qrJoinHint = "Scan with RTTL (Scan QR) or the phone camera to join"
    override val btOnlyLabel = "Keep Wi-Fi/internet connected (recommended)"
    override val btOnlyHint = "Phones link over Bluetooth or the existing Wi-Fi and never take over Wi-Fi for speed, so online speech recognition keeps working."
    override val installedManual = "It's installed"
    override val notSent = "not sent – nobody connected"
    override val notFound = "Session not found nearby"
    override val noSessions = "No sessions found nearby yet"
    override val testTranslation = "Test translation"
    override val engineLabel = "Speech engine (if your language isn't recognised, try another)"
    override fun engineName(e: Int) = when (e) { 0 -> "Phone"; 1 -> "Google"; 2 -> "System"; 3 -> "Offline"; else -> "Auto" }
    override fun link(q: Int) = when (q) { 1 -> "Bluetooth LE"; 2 -> "Bluetooth"; 3 -> "Wi-Fi"; else -> "connecting…" }
    override val testSpeech = "Test"
    override val testHint = "Tap Test and say a sentence"
    override fun speechDownloading(p: Int) = if (p < 0) "Downloading…" else "Downloading… $p%"
    override val speechScheduled = "Download queued by the system (may wait for Wi-Fi/charging)"
    override val speechNotOnDevice = "Can't see an offline pack for this phone's built-in engine. If you installed it in the Google app, tap Test to confirm."
    override val setupAll = "Set up everything"
    override val battery = "No battery limits for RTTL"
    override val samsungAi = "Samsung: turn off extra AI features"
    override val samsungHint = "Turn off Samsung's AI voice/translation enhancements and choose Google as voice input. Then tap Done."
    override val markDone = "Done"
    override fun speakingNow(names: String) = "$names speaking…"
    override fun listeningVia(engine: String) = "Listening · $engine"
    override val micOffHint = "Mic off · tap to talk"
    override val typeMessage = "Type a message"
    override val send = "Send"
    override fun updateAvailable(build: Int) = "Update available (build $build)"
    override val installUpdate = "Update"
    override val checkUpdates = "Check for updates"
    override val checking = "Checking for updates…"
    override val upToDate = "You have the latest version"
    override val updateFailed = "Can't reach the update server (offline?)"
    override val allowInstall = "Allow RTTL to install updates, then tap Update again"
    override fun version(v: String) = "Version $v"
    override fun downloadingUpdate(p: Int) = "Downloading update… $p%"
    override val radioOff = "Turn on Bluetooth, Wi-Fi and Location (see Setup)"
    override val permsMissing = "Missing permissions (see Setup)"
    override val wrongPin = "Wrong PIN or the host refused"
    override fun error(msg: String) = "Error: $msg"
    override val setup = "Setup"
    override fun setupReady(n: Int, total: Int) = "Setup: $n/$total ready"
    override val permissions = "Permissions (mic, nearby devices, location)"
    override val bluetooth = "Bluetooth on"
    override val wifi = "Wi-Fi on (no network needed)"
    override val location = "Location on"
    override val packs = "Translation packs"
    override fun speech(lang: String) = "Offline speech recognition: $lang"
    override fun voiceItem(lang: String) = "Voice: $lang"
    override val allow = "Allow"
    override val turnOn = "Turn on"
    override val install = "Install"
    override val openSettings = "Settings"
    override val cantCheck = "Can't check on this phone"
    override val nearby = "Nearby sessions"
    override val searching = "Searching for sessions…"
    override val needSetup = "Finish Setup to find sessions"
    override fun enterPin(host: String) = "Enter the 6-digit PIN shown on $host"
    override val cancel = "Cancel"
    override val shareApp = "Share app"
    override val shareSend = "Send app (Quick Share, Bluetooth…)"
    override val shareQr = "Download by QR code"
    override val qrHint = "Both phones on the same Wi-Fi or this phone's hotspot. Scan with the camera, download, install. Keep this screen open."
    override val noIp = "Connect to Wi-Fi or turn on hotspot to show the QR code"
    override val back = "Back"
    override val tagline = "Talk in your language. Everyone hears theirs. Works offline."
    override val yourName = "Your name"
    override val iSpeak = "I speak"
    override val packsChecking = "Checking offline packs…"
    override val packsReady = "Offline packs ready"
    override val packsMissing = "Offline packs not downloaded"
    override fun downloading(lang: String, i: Int, n: Int) = "Downloading $lang ($i/$n, ~30 MB)…"
    override val downloadTimeout = "Download timed out. Check internet and Google Play services, then retry."
    override fun downloadFailed(msg: String) = "Download failed: $msg"
    override val download = "Download"
    override val host = "Host a session"
    override val pin = "Session PIN"
    override val join = "Join"
    override val permsNeeded = "Microphone and Nearby devices permissions are required"
    override val help = "Help: offline setup"
    override val hideHelp = "Hide help"
    override val helpBody = """
        One-time setup on each phone (needs internet once):
        1. Tap Download above (translation packs).
        2. Offline speech: Google app › Settings › Voice › Offline speech recognition › add English, Magyar, Čeština.
        3. Voices: Settings › Accessibility › Text-to-speech › Speech Services by Google › Install voice data › add Hungarian and Czech.
        4. Use earbuds for best results.
        Then everything works without internet. Phones connect over Bluetooth / Wi-Fi Direct.
    """.trimIndent()
    override fun hostPin(pin: String) = "PIN $pin"
    override fun session(pin: String) = "Session $pin"
    override val empty = "Tap the mic and speak.\nOthers read and hear you in their language."
    override val leave = "Leave"
    override fun noVoice(lang: String) = "No $lang voice installed (see Help)"
    override fun translationFailed(msg: String) = "Translation failed: $msg"
    override fun installSpeech(lang: String) = "Install the offline $lang speech pack (see Help)"
    override val noRecognizer = "No speech recognition service on this phone"
    override val micDenied = "Microphone permission denied"
    override fun micError(msg: String) = "Mic error: $msg"
    override val hosting = "Hosting · waiting for others"
    override fun hostingJoined(n: Int) = "Hosting · $n joined"
    override fun lookingFor(pin: String) = "Looking for session $pin…"
    override val connecting = "Connecting…"
    override val connectRetry = "Connect failed, retrying…"
    override fun connectedTo(name: String) = "Connected to $name"
    override val refused = "Connection refused"
    override val lostHost = "Lost host, searching again…"
    override fun cantHost(msg: String) = "Could not host: $msg"
    override fun cantSearch(msg: String) = "Could not search: $msg"
}

object Hu : Str {
    override val autoUpdateLabel = "Automatikus frissítés (letöltés és telepítés)"
    override val versionsLabel = "Megtartott verziók"
    override val installedTag = "telepítve"
    override fun savedOlder(build: Int) = "A(z) $build. build mentve a Letöltésekbe. Visszalépés: távolítsd el az RTTL-t, majd nyisd meg a fájlt."
    override val updateReadyTxt = "Frissítés letöltve"
    override val resetTest = "Teszt törlése"
    override val readAloud = "Olvasd fel hangosan ezt a mondatot"
    override fun enrollSentence(n: Int) = listOf("A gyors barna róka átugrik a lusta kutya fölött a folyóparton.", "Most felveszem a hangomat, hogy ez a telefon felismerjen engem.", "Ma jó nap van arra, hogy különböző nyelveken beszélgessünk a barátainkkal.").getOrElse(n - 1) { "" }
    override val deleteVoice = "Hangmintám törlése"
    override val reRecord = "Újra felvétel"
    override val rejoin = "Újracsatlakozás"
    override val you = "te"
    override val hostBadge = "gazda"
    override val participants = "Résztvevők"
    override val modelChoice = "Offline beszédmodell"
    override val modelParakeet = "Parakeet v3 – pontos (~670 MB, ajánlott)"
    override val modelWhisper = "Whisper base – kicsi, kevésbé pontos (~160 MB)"
    override val offlineTitle = "Offline beszédmodell letöltése"
    override val offlineHint = "Internet nélkül működik angolul, magyarul és csehül. Egyszer kell letölteni Wi-Fin."
    override val modelMissing = "Az offline beszédmodell nincs letöltve (Beállítás)"
    override val handsFreeLabel = "Kihangosított"
    override val pttHint = "Koppintás: be/ki · Nyomva tartás: beszéd"
    override val voiceLockLabel = "Hangzár: csak az én hangom"
    override val voiceLockHint = "Más hangokat zajként figyelmen kívül hagy"
    override val enrollBtn = "Hangom rögzítése"
    override fun enrollStepTxt(n: Int) = "Mondj egy teljes mondatot ($n/3)…"
    override val enrolledTxt = "A hangod el van mentve"
    override val autoLangLabel = "Beszélt nyelv automatikus felismerése"
    override val replayAll = "Összes lejátszása"
    override fun processingTxt(n: Int) = "Felismerés: $n…"
    override fun needsInternet(lang: String) = "Nincs internet: ezen a telefonon a(z) $lang beszédfelismerés csak online működik"
    override fun engineNoLang(engine: String, lang: String) = "A(z) $engine felismerő nem ismeri a(z) $lang nyelvet. Válaszd az Auto vagy Google opciót a Beállításban, vagy koppints a Telepítésre."
    override val avatar = "Avatar"
    override val scanQr = "QR beolvasása"
    override val joinPin = "Csatlakozás PIN-nel"
    override val showQr = "Csatlakozási QR"
    override val qrJoinHint = "Olvasd be RTTL-lel (QR beolvasása) vagy a telefon kamerájával"
    override val btOnlyLabel = "Wi-Fi/internet megtartása (ajánlott)"
    override val btOnlyHint = "A telefonok Bluetooth-on vagy a meglévő Wi-Fin kapcsolódnak, és nem veszik át a Wi-Fit, így az online beszédfelismerés működik."
    override val installedManual = "Telepítve van"
    override val notSent = "nem ment el – senki sem csatlakozik"
    override val notFound = "A munkamenet nem található a közelben"
    override val noSessions = "Még nincs munkamenet a közelben"
    override val testTranslation = "Fordítás tesztelése"
    override val engineLabel = "Beszédfelismerő (ha nem ismeri fel a nyelved, próbálj másikat)"
    override fun engineName(e: Int) = when (e) { 0 -> "Telefon"; 1 -> "Google"; 2 -> "Rendszer"; 3 -> "Offline"; else -> "Auto" }
    override fun link(q: Int) = when (q) { 1 -> "Bluetooth LE"; 2 -> "Bluetooth"; 3 -> "Wi-Fi"; else -> "kapcsolódás…" }
    override val testSpeech = "Teszt"
    override val testHint = "Koppints a Tesztre és mondj egy mondatot"
    override fun speechDownloading(p: Int) = if (p < 0) "Letöltés…" else "Letöltés… $p%"
    override val speechScheduled = "A rendszer sorba állította a letöltést (Wi-Fire/töltésre várhat)"
    override val speechNotOnDevice = "A beépített felismerőhöz nem látok offline csomagot. Ha a Google alkalmazásban telepítetted, koppints a Tesztre a megerősítéshez."
    override val setupAll = "Minden beállítása"
    override val battery = "Nincs akkumulátor-korlátozás az RTTL-nél"
    override val samsungAi = "Samsung: extra AI funkciók kikapcsolása"
    override val samsungHint = "Kapcsold ki a Samsung AI hang-/fordítási funkcióit, és válaszd a Google-t hangbevitelnek. Utána koppints a Kész gombra."
    override val markDone = "Kész"
    override fun speakingNow(names: String) = "$names beszél…"
    override fun listeningVia(engine: String) = "Figyel · $engine"
    override val micOffHint = "Mikrofon ki · koppints a beszédhez"
    override val typeMessage = "Írj üzenetet"
    override val send = "Küldés"
    override fun updateAvailable(build: Int) = "Frissítés érhető el ($build. build)"
    override val installUpdate = "Frissítés"
    override val checkUpdates = "Frissítések keresése"
    override val checking = "Frissítések keresése…"
    override val upToDate = "A legújabb verzió van telepítve"
    override val updateFailed = "A frissítési szerver nem érhető el (nincs internet?)"
    override val allowInstall = "Engedélyezd, hogy az RTTL frissítéseket telepítsen, majd koppints újra a Frissítésre"
    override fun version(v: String) = "Verzió: $v"
    override fun downloadingUpdate(p: Int) = "Frissítés letöltése… $p%"
    override val radioOff = "Kapcsold be a Bluetootht, a Wi-Fit és a helymeghatározást (lásd Beállítás)"
    override val permsMissing = "Hiányzó engedélyek (lásd Beállítás)"
    override val wrongPin = "Hibás PIN, vagy a gazda elutasította"
    override fun error(msg: String) = "Hiba: $msg"
    override val setup = "Beállítás"
    override fun setupReady(n: Int, total: Int) = "Beállítás: $n/$total kész"
    override val permissions = "Engedélyek (mikrofon, közeli eszközök, hely)"
    override val bluetooth = "Bluetooth bekapcsolva"
    override val wifi = "Wi-Fi bekapcsolva (hálózat nem kell)"
    override val location = "Helymeghatározás bekapcsolva"
    override val packs = "Fordítási csomagok"
    override fun speech(lang: String) = "Offline beszédfelismerés: $lang"
    override fun voiceItem(lang: String) = "Hang: $lang"
    override val allow = "Engedélyez"
    override val turnOn = "Bekapcsol"
    override val install = "Telepít"
    override val openSettings = "Beállítások"
    override val cantCheck = "Ezen a telefonon nem ellenőrizhető"
    override val nearby = "Közeli munkamenetek"
    override val searching = "Munkamenetek keresése…"
    override val needSetup = "A kereséshez fejezd be a Beállítást"
    override fun enterPin(host: String) = "Add meg a(z) $host által mutatott 6 jegyű PIN-t"
    override val cancel = "Mégse"
    override val shareApp = "Alkalmazás megosztása"
    override val shareSend = "Alkalmazás küldése (Quick Share, Bluetooth…)"
    override val shareQr = "Letöltés QR-kóddal"
    override val qrHint = "Mindkét telefon ugyanazon a Wi-Fin vagy ennek a telefonnak a hotspotján legyen. Olvasd be a kamerával, töltsd le, telepítsd. Ez a képernyő maradjon nyitva."
    override val noIp = "A QR-kódhoz csatlakozz Wi-Fihez vagy kapcsold be a hotspotot"
    override val back = "Vissza"
    override val tagline = "Beszélj a saját nyelveden. Mindenki a sajátján hallja. Internet nélkül is működik."
    override val yourName = "Neved"
    override val iSpeak = "Az én nyelvem"
    override val packsChecking = "Offline csomagok ellenőrzése…"
    override val packsReady = "Offline csomagok készen"
    override val packsMissing = "Offline csomagok nincsenek letöltve"
    override fun downloading(lang: String, i: Int, n: Int) = "$lang letöltése ($i/$n, ~30 MB)…"
    override val downloadTimeout = "A letöltés időtúllépés miatt leállt. Ellenőrizd az internetet és a Google Play-szolgáltatásokat, majd próbáld újra."
    override fun downloadFailed(msg: String) = "Sikertelen letöltés: $msg"
    override val download = "Letöltés"
    override val host = "Munkamenet indítása"
    override val pin = "Munkamenet PIN"
    override val join = "Csatlakozás"
    override val permsNeeded = "A mikrofon és a közeli eszközök engedélye szükséges"
    override val help = "Súgó: offline beállítás"
    override val hideHelp = "Súgó elrejtése"
    override val helpBody = """
        Egyszeri beállítás minden telefonon (egyszer internet kell):
        1. Koppints fent a Letöltés gombra (fordítási csomagok).
        2. Offline beszéd: Google alkalmazás › Beállítások › Hang › Offline beszédfelismerés › English, Magyar, Čeština hozzáadása.
        3. Hangok: Beállítások › Kisegítő lehetőségek › Szövegfelolvasás › Google beszédszolgáltatások › Hangadatok telepítése › magyar és cseh.
        4. A legjobb eredményhez használj fülhallgatót.
        Ezután minden internet nélkül működik. A telefonok Bluetooth / Wi-Fi Direct kapcsolaton csatlakoznak.
    """.trimIndent()
    override fun hostPin(pin: String) = "PIN $pin"
    override fun session(pin: String) = "Munkamenet $pin"
    override val empty = "Koppints a mikrofonra és beszélj.\nA többiek a saját nyelvükön olvassák és hallják."
    override val leave = "Kilépés"
    override fun noVoice(lang: String) = "Nincs telepítve $lang hang (lásd Súgó)"
    override fun translationFailed(msg: String) = "Sikertelen fordítás: $msg"
    override fun installSpeech(lang: String) = "Telepítsd az offline beszédcsomagot: $lang (lásd Súgó)"
    override val noRecognizer = "Nincs beszédfelismerő szolgáltatás ezen a telefonon"
    override val micDenied = "A mikrofon engedélye megtagadva"
    override fun micError(msg: String) = "Mikrofonhiba: $msg"
    override val hosting = "Munkamenet fut · várakozás a többiekre"
    override fun hostingJoined(n: Int) = "Munkamenet fut · $n csatlakozott"
    override fun lookingFor(pin: String) = "$pin munkamenet keresése…"
    override val connecting = "Csatlakozás…"
    override val connectRetry = "Sikertelen csatlakozás, újrapróbálás…"
    override fun connectedTo(name: String) = "Csatlakozva: $name"
    override val refused = "A kapcsolat elutasítva"
    override val lostHost = "Megszakadt a kapcsolat, újrakeresés…"
    override fun cantHost(msg: String) = "Nem sikerült elindítani: $msg"
    override fun cantSearch(msg: String) = "Nem sikerült keresni: $msg"
}

object Cs : Str {
    override val autoUpdateLabel = "Automatické aktualizace (stažení a instalace)"
    override val versionsLabel = "Uložené verze"
    override val installedTag = "nainstalováno"
    override fun savedOlder(build: Int) = "Sestavení $build uloženo do Stažených. Návrat: odinstalujte RTTL a otevřete tento soubor."
    override val updateReadyTxt = "Aktualizace stažena"
    override val resetTest = "Zrušit test"
    override val readAloud = "Přečtěte nahlas tuto větu"
    override fun enrollSentence(n: Int) = listOf("Příliš žluťoučký kůň úpěl ďábelské ódy u řeky.", "Teď nahrávám svůj hlas, aby mě tento telefon poznal.", "Dnes je dobrý den na rozhovor s přáteli v různých jazycích.").getOrElse(n - 1) { "" }
    override val deleteVoice = "Smazat můj hlasový vzorek"
    override val reRecord = "Nahrát znovu"
    override val rejoin = "Znovu připojit"
    override val you = "vy"
    override val hostBadge = "hostitel"
    override val participants = "Účastníci"
    override val modelChoice = "Offline model řeči"
    override val modelParakeet = "Parakeet v3 – přesný (~670 MB, doporučeno)"
    override val modelWhisper = "Whisper base – malý, méně přesný (~160 MB)"
    override val offlineTitle = "Stáhnout offline model řeči"
    override val offlineHint = "Funguje bez internetu v angličtině, maďarštině a češtině. Stáhněte jednou přes Wi-Fi."
    override val modelMissing = "Offline model řeči není stažen (Nastavení)"
    override val handsFreeLabel = "Hands-free"
    override val pttHint = "Klepnutí: zap/vyp · Podržení: mluvit"
    override val voiceLockLabel = "Zámek hlasu: jen můj hlas"
    override val voiceLockHint = "Jiné hlasy se ignorují jako šum"
    override val enrollBtn = "Nahrát můj hlas"
    override fun enrollStepTxt(n: Int) = "Řekněte celou větu ($n/3)…"
    override val enrolledTxt = "Váš hlas je uložen"
    override val autoLangLabel = "Automaticky rozpoznat mluvený jazyk"
    override val replayAll = "Přehrát vše"
    override fun processingTxt(n: Int) = "Rozpoznávám $n…"
    override fun needsInternet(lang: String) = "Bez internetu: rozpoznávání $lang na tomto telefonu funguje jen online"
    override fun engineNoLang(engine: String, lang: String) = "Rozpoznávání $engine neumí $lang. V Nastavení zvolte Auto nebo Google, nebo klepněte na Instalovat."
    override val avatar = "Avatar"
    override val scanQr = "Skenovat QR"
    override val joinPin = "Připojit PINem"
    override val showQr = "QR pro připojení"
    override val qrJoinHint = "Naskenujte v RTTL (Skenovat QR) nebo fotoaparátem telefonu"
    override val btOnlyLabel = "Zachovat Wi-Fi/internet (doporučeno)"
    override val btOnlyHint = "Telefony se propojí přes Bluetooth nebo stávající Wi-Fi a nepřeberou Wi-Fi, takže online rozpoznávání řeči funguje."
    override val installedManual = "Je nainstalováno"
    override val notSent = "neodesláno – nikdo není připojen"
    override val notFound = "Relace v okolí nenalezena"
    override val noSessions = "Zatím žádné relace v okolí"
    override val testTranslation = "Test překladu"
    override val engineLabel = "Rozpoznávání řeči (pokud nerozpozná váš jazyk, zkuste jiné)"
    override fun engineName(e: Int) = when (e) { 0 -> "Telefon"; 1 -> "Google"; 2 -> "Systém"; 3 -> "Offline"; else -> "Auto" }
    override fun link(q: Int) = when (q) { 1 -> "Bluetooth LE"; 2 -> "Bluetooth"; 3 -> "Wi-Fi"; else -> "připojování…" }
    override val testSpeech = "Test"
    override val testHint = "Klepněte na Test a řekněte větu"
    override fun speechDownloading(p: Int) = if (p < 0) "Stahování…" else "Stahování… $p%"
    override val speechScheduled = "Stahování zařazeno systémem (může čekat na Wi-Fi/nabíjení)"
    override val speechNotOnDevice = "Pro vestavěné rozpoznávání nevidím offline balíček. Pokud jste ho nainstalovali v aplikaci Google, potvrďte klepnutím na Test."
    override val setupAll = "Nastavit vše"
    override val battery = "Bez omezení baterie pro RTTL"
    override val samsungAi = "Samsung: vypnout doplňkové AI funkce"
    override val samsungHint = "Vypněte AI vylepšení hlasu/překladu od Samsungu a jako hlasový vstup zvolte Google. Pak klepněte na Hotovo."
    override val markDone = "Hotovo"
    override fun speakingNow(names: String) = "$names mluví…"
    override fun listeningVia(engine: String) = "Poslouchám · $engine"
    override val micOffHint = "Mikrofon vypnut · klepněte a mluvte"
    override val typeMessage = "Napište zprávu"
    override val send = "Odeslat"
    override fun updateAvailable(build: Int) = "K dispozici je aktualizace (sestavení $build)"
    override val installUpdate = "Aktualizovat"
    override val checkUpdates = "Zkontrolovat aktualizace"
    override val checking = "Kontrola aktualizací…"
    override val upToDate = "Máte nejnovější verzi"
    override val updateFailed = "Server aktualizací není dostupný (offline?)"
    override val allowInstall = "Povolte RTTL instalovat aktualizace a znovu klepněte na Aktualizovat"
    override fun version(v: String) = "Verze $v"
    override fun downloadingUpdate(p: Int) = "Stahování aktualizace… $p%"
    override val radioOff = "Zapněte Bluetooth, Wi-Fi a polohu (viz Nastavení)"
    override val permsMissing = "Chybí oprávnění (viz Nastavení)"
    override val wrongPin = "Špatný PIN nebo hostitel odmítl"
    override fun error(msg: String) = "Chyba: $msg"
    override val setup = "Nastavení"
    override fun setupReady(n: Int, total: Int) = "Nastavení: $n/$total hotovo"
    override val permissions = "Oprávnění (mikrofon, zařízení v okolí, poloha)"
    override val bluetooth = "Bluetooth zapnuto"
    override val wifi = "Wi-Fi zapnuto (síť není potřeba)"
    override val location = "Poloha zapnuta"
    override val packs = "Balíčky překladu"
    override fun speech(lang: String) = "Offline rozpoznávání řeči: $lang"
    override fun voiceItem(lang: String) = "Hlas: $lang"
    override val allow = "Povolit"
    override val turnOn = "Zapnout"
    override val install = "Instalovat"
    override val openSettings = "Nastavení"
    override val cantCheck = "Na tomto telefonu nelze ověřit"
    override val nearby = "Relace v okolí"
    override val searching = "Hledání relací…"
    override val needSetup = "Pro hledání dokončete Nastavení"
    override fun enterPin(host: String) = "Zadejte 6místný PIN zobrazený na zařízení $host"
    override val cancel = "Zrušit"
    override val shareApp = "Sdílet aplikaci"
    override val shareSend = "Odeslat aplikaci (Quick Share, Bluetooth…)"
    override val shareQr = "Stažení přes QR kód"
    override val qrHint = "Oba telefony ve stejné Wi-Fi nebo na hotspotu tohoto telefonu. Naskenujte fotoaparátem, stáhněte a nainstalujte. Nechte tuto obrazovku otevřenou."
    override val noIp = "Pro QR kód se připojte k Wi-Fi nebo zapněte hotspot"
    override val back = "Zpět"
    override val tagline = "Mluvte svým jazykem. Každý slyší ten svůj. Funguje i offline."
    override val yourName = "Vaše jméno"
    override val iSpeak = "Mluvím"
    override val packsChecking = "Kontrola offline balíčků…"
    override val packsReady = "Offline balíčky připraveny"
    override val packsMissing = "Offline balíčky nejsou staženy"
    override fun downloading(lang: String, i: Int, n: Int) = "Stahování: $lang ($i/$n, ~30 MB)…"
    override val downloadTimeout = "Stahování vypršelo. Zkontrolujte internet a služby Google Play a zkuste to znovu."
    override fun downloadFailed(msg: String) = "Stahování selhalo: $msg"
    override val download = "Stáhnout"
    override val host = "Založit relaci"
    override val pin = "PIN relace"
    override val join = "Připojit"
    override val permsNeeded = "Je potřeba povolit mikrofon a zařízení v okolí"
    override val help = "Nápověda: offline nastavení"
    override val hideHelp = "Skrýt nápovědu"
    override val helpBody = """
        Jednorázové nastavení na každém telefonu (jednou je potřeba internet):
        1. Klepněte nahoře na Stáhnout (balíčky překladu).
        2. Offline řeč: aplikace Google › Nastavení › Hlas › Offline rozpoznávání řeči › přidejte English, Magyar, Čeština.
        3. Hlasy: Nastavení › Přístupnost › Převod textu na řeč › Hlasové služby Google › Instalovat hlasová data › maďarština a čeština.
        4. Pro nejlepší výsledky používejte sluchátka.
        Poté vše funguje bez internetu. Telefony se propojí přes Bluetooth / Wi-Fi Direct.
    """.trimIndent()
    override fun hostPin(pin: String) = "PIN $pin"
    override fun session(pin: String) = "Relace $pin"
    override val empty = "Klepněte na mikrofon a mluvte.\nOstatní vás čtou a slyší ve svém jazyce."
    override val leave = "Odejít"
    override fun noVoice(lang: String) = "Není nainstalován hlas: $lang (viz Nápověda)"
    override fun translationFailed(msg: String) = "Překlad selhal: $msg"
    override fun installSpeech(lang: String) = "Nainstalujte offline balíček řeči: $lang (viz Nápověda)"
    override val noRecognizer = "Na tomto telefonu není služba rozpoznávání řeči"
    override val micDenied = "Přístup k mikrofonu byl zamítnut"
    override fun micError(msg: String) = "Chyba mikrofonu: $msg"
    override val hosting = "Relace běží · čekání na ostatní"
    override fun hostingJoined(n: Int) = "Relace běží · připojeno: $n"
    override fun lookingFor(pin: String) = "Hledání relace $pin…"
    override val connecting = "Připojování…"
    override val connectRetry = "Připojení selhalo, zkouším znovu…"
    override fun connectedTo(name: String) = "Připojeno k: $name"
    override val refused = "Připojení odmítnuto"
    override val lostHost = "Spojení ztraceno, hledám znovu…"
    override fun cantHost(msg: String) = "Relaci nelze založit: $msg"
    override fun cantSearch(msg: String) = "Nelze hledat: $msg"
}
