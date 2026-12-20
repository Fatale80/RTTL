# Babel Link (prototype 0.1)

Offline multi-phone live translator: EN / HU / CS. One phone hosts, others join with a 4-digit PIN over Bluetooth / Wi-Fi Direct (Google Nearby). Each phone recognises its owner's speech, sends text, and every receiver translates it into its own language and reads it aloud with a generic voice.

## Build
Push to `main` → GitHub Actions builds the APK → download it from **Releases** (or the run's artifact).
Local: Android Studio → open folder → Run. Requires Gradle 8.11+, JDK 17.

## Install (no Play Store)
1. Open the Release page on the phone and download `BabelLink-N.apk`.
2. Allow "Install unknown apps" for the browser, then install. Accept the Play Protect warning.
3. New CI builds use a new debug key: uninstall the old version before installing a new one.

## One-time phone setup (internet needed once)
1. In the app: tap **Download** (translation packs, ~90 MB).
2. Offline speech: Google app › Settings › Voice › Offline speech recognition › add English, Magyar, Čeština.
3. Voices: Settings › Accessibility › Text-to-speech › Speech Services by Google › Install voice data › Hungarian, Czech.
4. Use earbuds to stop the mics picking up each other.

## Stack
Kotlin, Jetpack Compose (Material 3), Nearby Connections `P2P_STAR`, Android SpeechRecognizer (on-device first), ML Kit on-device Translation, Android TTS.

## Known limits
- Recognition quality and offline availability depend on the phone's speech service (Honor/Xiaomi may differ).
- Speech pauses while the phone is speaking (prevents echo loops).
- Debug-signed builds; add a real keystore before wider distribution.
