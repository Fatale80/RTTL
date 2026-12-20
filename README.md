# RTTL – Real-Time Translator Link

Offline, multi-phone live voice translator for Android. One phone hosts a room, others join; everyone speaks their own language and reads / hears everyone else in theirs. No internet needed once set up.

## Features
- **Rooms without internet** – phones connect directly over Bluetooth / Wi-Fi (Google Nearby). One host, several guests.
- **Join** by tapping a nearby room, scanning the host's **QR code**, or entering the **6-digit PIN**. Rooms are remembered: tap **Rejoin** later, no PIN needed. The host keeps the same PIN.
- **Offline speech recognition** (choose in Setup):
  - **Parakeet v3** (NVIDIA, ~670 MB) – accurate, 25 European languages, recommended.
  - **Whisper base** (~160 MB) – smaller and faster, less accurate for Czech/Hungarian.
  - Google / phone recognisers as an online alternative.
- **Hands-free or push-to-talk** – speech is detected automatically (VAD) and each sentence is kept whole (up to ~25 s); or hold the mic to talk.
- **Voice lock** – record 3 sample sentences once; afterwards only the owner's voice is processed, other voices are ignored as noise. Sample can be re-recorded or deleted.
- **Offline translation** (Google ML Kit) – every phone translates incoming messages into **its own language** and reads them aloud in order.
- **No feedback loop** – while any phone in the room is speaking a translation, all microphones are muted.
- **Reliable delivery** – messages are queued while disconnected and resent; late joiners receive the conversation so far. Tap a bubble to replay it, or replay all.
- **Clear room header** – every participant with language and link type (host / Wi-Fi / Bluetooth).
- **Interface** in English, Hungarian and Czech (follows the chosen language).
- **25 languages**: English, Hungarian, Czech, Slovak, Polish, German, French, Spanish, Italian, Portuguese, Dutch, Romanian, Croatian, Slovenian, Bulgarian, Greek, Ukrainian, Russian, Danish, Swedish, Finnish, Estonian, Latvian, Lithuanian, Maltese.
- **Avatars & flags**, captions view for two people, chat view for groups.
- **Privacy** – conversations are never saved; they are deleted when you leave, close the app, or after 24 h. The voice sample stays on the phone.
- **Sharing & updates** – share the app via Quick Share or a QR download from your phone; in-app update check from GitHub Releases.
- **Debug log** – Setup › Debug log (share log, export last recorded audio).

## Install (no Play Store)
1. Download the latest `RTTL.apk` from [Releases](../../releases/latest) on the phone.
2. Allow *Install unknown apps* for the browser/Files app, install, accept the Play Protect warning.
3. Later updates: Setup › **Check for updates** (installs over the existing app).

## First-time setup (once per phone, on Wi-Fi)
Open the app – Setup starts automatically – or tap **Set up everything**:
1. Permissions (microphone, nearby devices, location); Bluetooth, Wi-Fi and Location on.
2. Translation pack for your language.
3. **Offline speech model** – pick Parakeet v3 and tap Download.
4. **Voice lock** – read the 3 sentences shown.
5. Voice for your language (text-to-speech data); no battery limits.
6. Use **Test** and **Test translation** to confirm.

Tip: on Samsung, switch off Samsung's extra AI voice features and use Google as voice input.

## Using it
- **Host a session** → others see it under *Nearby sessions* (search runs once per minute, ↻ to search now), or scan the QR from the session header.
- Mic: **tap** = listening on/off, **hold** = push-to-talk; *Hands-free* switch under the mic.
- Keyboard button to type a message.

## Build
GitHub Actions builds on every push to `main` and publishes a release (`RTTL.apk`). The workflow downloads the sherpa-onnx native libraries (v2.0.4) and the Silero VAD model; the signing key comes from repository secrets `KEYSTORE_B64` / `KEYSTORE_PASS`.

Local: JDK 17, Android SDK 35, Gradle 8.11 – run the "Fetch sherpa-onnx" step of `.github/workflows/build.yml` once, then `gradle assembleRelease`.

**Stack:** Kotlin, Jetpack Compose (Material 3), Google Nearby Connections, sherpa-onnx (Parakeet / Whisper / Silero VAD / CAM++ speaker embedding), ML Kit on-device Translation, Android TextToSpeech, ZXing.

## Known limits
- Parakeet detects the spoken language itself (no language lock); short phrases may be misheard as a related language.
- Recognition takes ~1–3 s per sentence on mid-range phones.
- Earbuds give the best results in noisy rooms.

## Licenses
sherpa-onnx (Apache-2.0, files in `app/src/main/java/com/k2fsa/`), Parakeet v3 (CC-BY-4.0, NVIDIA), Whisper (MIT, OpenAI), ZXing (Apache-2.0).
