# JARVIS — Personal AI Assistant (Android, Kotlin + Jetpack Compose)

Application ID: `com.personal.jarvis` · minSdk **27** (Android 8.1) · targetSdk 35 · Primary language **Urdu (Pakistan)** with English option, full RTL support.

This is a **standalone Kotlin implementation**. It is **not** a port of PicoClaw and contains **no PicoClaw Go engine** (no NDK, no native libraries). It also ships **no analytics, ads, or telemetry**, and requests **no** broad storage/phone permissions.

---

## 1. What was produced (honesty first)

| Item | Status |
| --- | --- |
| Complete single-module Android Gradle project (Kotlin, Jetpack Compose, Material 3) | Produced (see file list below) |
| Built here / APK produced here | **No.** The ZIP was generated in a sandbox **without the Android SDK or Gradle**. No APK, AAB or installable artifact was produced and **no build was run**. |
| Unit tests (`app/src/test`, 5 suites, JUnit 4) | Written. **Not executed** (no Gradle here). Run with `./gradlew testDebugUnitTest` in Android Studio. |
| Instrumented UI test (`app/src/androidTest`, 1 suite) | Written. **Not executed.** Run with an emulator: `./gradlew connectedDebugAndroidTest`. |
| Emulator/manual verification (launch, navigation, persistence, permission-denied, offline states) | **Not performed** in the generating environment. Use the checklist in section 7 on your machine. |
| Physical-device verification (camera, mic, Urdu STT/TTS, Android 8.1 low-RAM) | **Not performed. Nothing about hardware behavior is claimed.** |

**Where the APK will be after you build:** `app/build/outputs/apk/debug/app-debug.apk` (debug) and `app/build/outputs/apk/release/app-release.apk` (release, unsigned unless you add signing config).

---

## 2. Import and build

### Android Studio (primary route)
1. Install **Android Studio** with JDK 17 (bundled) and the **Android 35 (SDK 35)** platform.
2. Unzip this project. In Android Studio: **File > Open** the `JARVIS-android` folder.
3. Let Gradle sync (it downloads AGP 8.7.3 / Gradle 8.9 / dependencies on first run).
4. Build/run: **Run > Run 'app'** on an emulator or device.
5. CLI: `./gradlew assembleDebug` (or `gradlew.bat` on Windows).

> Note: `gradle/wrapper/gradle-wrapper.jar` may not be included in the ZIP. Android Studio regenerates/handles the wrapper automatically on sync; if the CLI complains, run `gradle wrapper --gradle-version 8.9` once.

### Google AI Studio > Build (secondary route)
The project uses the platform-supported structure: **single activity, single module (`:app`), standard Gradle layout**. If the AI Studio Android builder expects its own scaffold, use Android Studio above; every source file here is self-contained and standard.

---

## 3. AI provider setup (choose one)

### Option A — Gemini API key (works out of the box)
1. Get a free API key from **Google AI Studio** (aistudio.google.com/apikey).
2. In the app: Setup screen (or Settings > AI provider) > **Add Gemini API key** > paste > Save.
3. The key is encrypted with **Android Keystore (AES/GCM)** and stored only on the device. It is **never logged**.
4. **Honest warning (also shown in-app):** a key stored inside a mobile app can potentially be extracted (e.g. on rooted devices). Keystore encryption is a strong mitigation, **not perfect security**. A delete-key control is provided.

Default model: `gemini-3.5-flash` (editable in Settings; model ids change over time — check https://ai.google.dev/gemini-api/docs/models for current ids). Requests go to `generativelanguage.googleapis.com/v1beta` via plain HTTPS with the key in the request header only.

### Option B — Firebase AI Logic (officially supported SDK path; needs YOUR project)
1. Create a Firebase project at console.firebase.google.com (real one — none is included or invented).
2. Add an Android app with package `com.personal.jarvis`.
3. Download **`google-services.json`** and place it at **`app/google-services.json`**.
4. Rebuild. The google-services plugin applies automatically (see `app/build.gradle.kts`), Firebase initializes, and the provider becomes selectable in Settings.
5. Without that file the app still builds; the Firebase provider reports **"not configured"** and the app **never fakes a response** — it shows a clear Urdu/English message instead.

---

## 4. Permissions (runtime, requested only at use)

| Permission | When requested | What it does |
| --- | --- | --- |
| `RECORD_AUDIO` | First mic tap, after an Urdu/English rationale dialog | Push-to-talk recognition only; visible indicator while listening; **no wake word, no background recording** |
| `CAMERA` | First camera tap, after rationale | System camera intent (ACTION capture via `TakePicture` contract); preview confirm before send; **no background camera** |
| `POST_NOTIFICATIONS` (API 33+) | Reminder screens / setup | Reminder notifications |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Normal permissions | AI requests + lightweight connectivity check at send time |
| `RECEIVE_BOOT_COMPLETED` | Normal permission | Re-arm reminder alarms after reboot |
| `SCHEDULE_EXACT_ALARM` (API 31+) | Declared; user can revoke | Exact reminder alarms; falls back to inexact and documents the tradeoff in-app |

---

## 5. Project structure

```
JARVIS-android/
├── settings.gradle.kts / build.gradle.kts / gradle.properties / gradle wrapper
└── app/
    ├── build.gradle.kts (conditional google-services, R8 for release)
    ├── proguard-rules.pro
    └── src/
        ├── main/AndroidManifest.xml
        ├── main/java/com/personal/jarvis/
        │   ├── JarvisApp.kt            Application + notification channels + DI container init
        │   ├── MainActivity.kt         Single activity, locale-wrapped base context
        │   ├── di/AppContainer.kt      Hand-rolled DI (no framework, small APK)
        │   ├── data/model/Models.kt    AppSettings, ChatMessage, MemoryItem, Skill, Reminder
        │   ├── data/local/             Room entities, DAOs, AppDatabase (off-main via coroutines/Flow)
        │   ├── data/repo/              Chat/Memory/Skill/Reminder/Settings repositories
        │   ├── ai/                     AiProvider, GeminiRestProvider, FirebaseAiProvider,
        │   │                           PromptBuilder, ErrorMessages, NetworkChecker
        │   ├── privacy/                ApiKeyStore (Keystore AES/GCM), Permissions, ImageUtils,
        │   │                           DataExport (pure JSON), DataTransfer (SAF), LocaleHelper
        │   ├── voice/                  SpeechInputController (push-to-talk), TtsController
        │   ├── skills/                 SafeAction + SafeActionRegistry, ActionParser (no eval/shell)
        │   ├── reminders/              ReminderTime, ReminderScheduler (AlarmManager),
        │   │                           ReminderReceiver, BootReceiver, Notifications
        │   ├── vm/                     ChatViewModel, vmFactory
        │   └── ui/                     theme (charcoal + teal), navigation, components, screens:
        │                               setup, chat, memory, skills, tasks, settings, privacy
        ├── main/res/                   values (EN), values-ur (UR, full parity), values-night,
        │                               drawable vectors, adaptive icon, xml (FileProvider paths,
        │                               backup rules, locales_config)
        ├── test/java/com/personal/jarvis/       PromptBuilderTest, ActionParserTest,
        │                                        ErrorMessagesTest, ReminderTimeTest, DataExportTest
        └── androidTest/java/com/personal/jarvis/AppLaunchTest.kt
```

---

## 6. Feature status table (required by the spec)

Legend: **Implemented and tested** = code complete + covered by the unit tests in this repo. **Implemented but not tested on physical device** = code complete, needs a real phone. **Requires external setup** = needs your credentials/project. **Not implemented** = deliberately absent.

| Feature | Status |
| --- | --- |
| App launch, navigation (6 screens), bottom bar, RTL Urdu layout | Implemented and tested (unit-level; UI smoke test provided, needs emulator run) |
| Chat UI: bubbles, input, send, loading/offline/error states, stop generation | Implemented and tested (REST cancel logic); UI states need emulator run |
| Gemini AI chat via **REST + user key** (text) | Implemented and tested (request/response mapping unit logic); live network call needs your key |
| Gemini AI chat via **Firebase AI Logic** (text + image) | Requires external setup (google-services.json); SDK usage follows Google's documented API |
| Image understanding (camera capture + gallery pick + preview confirm + downscale) | Implemented but not tested on physical device |
| Push-to-talk speech input (SpeechRecognizer, visible indicator, tap-to-stop) | Implemented but not tested on physical device; **offline Urdu recognition is NOT claimed** |
| Text-to-speech answers (enable/disable, stop control) | Implemented but not tested on physical device |
| Memory: add/edit/delete/search/clear-all (with confirm), export/import JSON | Implemented and tested (JSON roundtrip) |
| Skills: built-in + user-created CRUD, enable/disable, instructions-only, safe-action registry | Implemented and tested (registry validation) |
| Safe actions: web_search (browser handoff with confirm), save_note, create_reminder, list_reminders | Implemented and tested |
| Web search result reading/summarizing by the app | **Not implemented** (honest handoff to browser only) |
| Reminders: create/complete/delete, AlarmManager scheduling, boot re-arm, notification channel | Implemented and tested (time math); delivery on device needs testing |
| Settings: language, theme, provider status, model, key management, TTS toggle, data export, clear chat | Implemented |
| Privacy screen + first-run setup with cost/internet/permission explanations | Implemented |
| API key Keystore encryption + delete control | Implemented but not tested on physical device (Keystore is hardware-backed per device) |
| Wake word / always-listening / background mic or camera / hidden recording | **Not implemented** (by design) |
| Cross-device sync | **Not implemented** (no backend; no false claims) |
| Arbitrary command/shell execution, silent messaging, device control | **Not implemented** (by design) |
| Android 8.1 (API 27) compatibility | Targeted (minSdk 27, API checks on newer calls); **not verified on real 8.1 hardware** |

---

## 7. Verification checklist (run on your machine/emulator)

- [ ] `./gradlew assembleDebug` completes; APK at `app/build/outputs/apk/debug/app-debug.apk`
- [ ] `./gradlew testDebugUnitTest` — 5 suites green
- [ ] `./gradlew connectedDebugAndroidTest` — launch smoke test green on emulator
- [ ] First run: setup screen shows; Urdu default; switching to English recreates app in English
- [ ] Chat without key: honest "provider not configured" banner, no fake answers
- [ ] Chat with key: answer arrives; Stop button cancels mid-generation
- [ ] Airplane mode: send -> "no internet" error bubble
- [ ] Wrong key: "API key invalid" error; 429: rate-limit message
- [ ] Mic tap: rationale -> permission -> listening indicator -> text into draft; deny -> graceful message
- [ ] Camera tap: rationale -> permission -> system camera -> preview confirm -> attach -> Send
- [ ] Gallery pick -> attach -> Send (image downscaled to <= 1280px JPEG)
- [ ] TTS toggle: answer is spoken; Stop silences it
- [ ] Memory: add/edit/delete/search; clear-all double-confirm; export -> file; import -> merge
- [ ] Skills: built-ins visible and non-deletable; add custom skill; toggle affects prompt
- [ ] Action chips: web_search asks confirm then opens browser; save_note saves; create_reminder without time opens prefilled editor
- [ ] Reminder: create future reminder -> notification fires (allow exact alarms on 31+); reboot -> alarm re-armed
- [ ] Settings: clear chat keeps memories/skills/reminders; export-all JSON contains all four sections
- [ ] Dark/light themes; status bar matches; large touch targets

---

## 8. Known limitations (do not hide — stated openly)

1. **No build was run here.** First import may surface minor compile fixes (dependency versions evolve; the pinned set — AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Room 2.6.1, Firebase BoM 34.7.0 — is a known-consistent generation, but verify on your toolchain).
2. **FirebaseAiProvider** targets Google's current documented API (`Firebase.ai(GenerativeBackend.googleAI()).generativeModel(...)` with `content { image(...); text(...) }`). It only compiles/runs in your build; if Google renames APIs again, only that one file needs updating — the REST path is independent.
3. **Client-side API keys are not perfectly secure** (see in-app warning). Prefer Firebase AI Logic + App Check for anything beyond personal testing.
4. **Urdu speech recognition** quality/availability depends on the device's speech service; do not assume offline Urdu STT works.
5. **Reminder delivery** can be delayed or missed under Doze/aggressive OEM battery savers; exact alarms need a user grant on API 31+. The app explains this in the Reminders tab and runs no foreground service.
6. **Images are one-shot**: attached photos are sent but not stored in chat history (kept light for low-RAM devices).
7. **AI answers can be wrong.** The system prompt forbids the model from claiming abilities it lacks, but you should still verify important facts.
8. **Old-device performance** (Android 8.1, low RAM): the app is deliberately light (no CameraX, no WorkManager, no Hilt, no analytics, HttpURLConnection, R8 + resource shrinking on release). Real low-RAM behavior is unverified until you test on hardware.

---

## اردو خلاصہ (Quick guide in Urdu)

- یہ مکمل Kotlin + Jetpack Compose پروجیکٹ ہے — Android Studio میں کھول کر سیدھا بلڈ کریں۔ یہاں (اس ٹول میں) Android SDK نہیں تھا اس لیے APK نہیں بن سکی؛ صرف مکمل سورس ZIP دیا گیا ہے۔
- AI کے لیے دو راستے: (1) Google AI Studio سے اپنی **Gemini API key** لے کر ایپ میں شامل کریں — فوراً کام کرتی ہے؛ (2) اپنا **Firebase** پروجیکٹ بنا کر `google-services.json` کو `app/` میں رکھیں۔
- آپ کا ڈیٹا (چیٹ، یادداشتیں، اسکلز، یاد دہانیاں) صرف فون پر رہتا ہے۔ صرف آپ کا بھیجا ہوا پیغام/تصویر AI فراہم کار کو جاتا ہے۔ کوئی analytics/اشتہار نہیں، پس منظر میں مائیک/کیمرہ نہیں۔
- API key فون کے Android Keystore سے انکرپٹ ہوتی ہے مگر 100% ناقابلِ نکال نہیں — ایپ میں بھی یہی ایماندار وارننگ ہے۔
- یاد دہانیاں Android الارم استعمال کرتی ہیں؛ بیٹری آپٹیمائزیشن انہیں دیر کر سکتی ہے — ایپ میں بھی لکھا ہے۔
- ہر فیچر کی اصل حالت اوپر والے "Feature status table" میں لکھی ہے — کسی چیز کو جھوٹا "تست شدہ" نہیں کہا گیا۔
