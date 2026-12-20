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
}

fun strings(lang: Lang): Str = when (lang) {
    Lang.EN -> En
    Lang.HU -> Hu
    Lang.CS -> Cs
}

object En : Str {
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
