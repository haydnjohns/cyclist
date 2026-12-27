# Cyclist

A calm, minimalist, voice-first to-do app. Tasks are just titles — no notes, due dates, tags, or clutter. Completed tasks cross out in place, glide to the bottom, and move your little cyclist across layered cut-paper rolling hills under a continuous 24-hour sky.

> **Target device:** Built and tuned strictly for **Google Pixel 9 Pro** (`arm64-v8a`, Android 14+, 120Hz LTPO OLED). See [Porting to Another Phone](#porting-to-another-phone-guide-for-ai-agents--developers) below to adapt it for other Android phones or iOS.

---

## Features

- **Minimal task list:** Task titles only with clean divider lines and a bottom fade mask.
- **Natural voice input:** Speak naturally — including mid-sentence corrections, fuzzy references, and multi-task requests.
- **Smooth interactions:**
  - Tap the blue **Mic** button to record (live 48-bar right-to-left scrolling waveform, screen stays awake).
  - Tap **+** to insert a task inline; blank deletes it.
  - Hold **×** to clear completed tasks (with Undo).
  - Tap a circle to tick off (even while editing); tap text to rename in place; swipe to reveal delete; drag to reorder active or completed items.
- **Dynamic 24-hour sky & cyclist:** Background sky, sun/moon, stars, and contrast shift continuously with local time, with subtle matte cut-paper hills.
- **Zero splash screen & tiny footprint:** `2.2 MB` R8-minified release APK (`arm64-v8a`, English only).
- **Local persistence:** Tasks and lifetime completed count are stored strictly on-device in SQLite / SharedPreferences. No accounts, ads, or analytics.

---

## Powered by Groq (Free Tier — Bring Your Own API Key)

Voice runs entirely through your own **free Groq API key** (no credit card required, \$0 cost) using a fast 2-stage pipeline (~0.7s end-to-end):

1. **Speech-to-Text:** `whisper-large-v3-turbo` transcribes the 16kHz mono `.m4a` clip (`POST https://api.groq.com/openai/v1/audio/transcriptions`).
2. **Task Interpreter:** `openai/gpt-oss-20b` (fallback `openai/gpt-oss-120b`) maps the transcript + current tasks to strict JSON (`POST https://api.groq.com/openai/v1/chat/completions`), validated client-side against an allowlist of actions (`add`, `rename`, `complete`, `uncomplete`, `delete`, `delete_completed`) and existing `taskId`s.

No API keys are bundled in this repository or the APK.

### How to Set Up Your Free API Key

1. Open [console.groq.com/keys](https://console.groq.com/keys) and sign in (free, no credit card needed).
2. Tap **Create API Key** and give it any name (e.g., *Cyclist*).
3. Copy the key (starts with `gsk_`).
4. In Cyclist, open **`⋮` → Voice setup**, paste your key, and tap **Save**.

Your key is stored only on your phone and sent only to Groq when you finish a voice recording.

### Example Voice Commands

- *"Buy oat milk and call Sam — wait no, soy milk"*
- *"Tick off going to the gym and rename dentist to 3pm"*
- *"Add groceries, laundry, and fill the car — actually make it two loads of laundry"*
- *"Clear everything I've finished"*

---

## Repository Contents

- `deployed/release/cyclist-v1.0.0-pixel9pro.apk` — Ready-to-sideload signed release APK (`2.2 MB`, `arm64-v8a`, Android 14+).
- `deployed/` — Clean Android (Kotlin + Jetpack Compose + Room) source project used to build the release APK.

*(Development prototypes and scratch files are intentionally excluded via `.gitignore`.)*

---

## Installing & Building (Pixel 9 Pro)

### Sideload the Pre-Built APK
```bash
adb install -r deployed/release/cyclist-v1.0.0-pixel9pro.apk
```
*(Or copy the APK to your phone and open it with Files.)*

### Build from Source
Requires **JDK 21** and **Android SDK 35**. Create `deployed/local.properties` pointing to your SDK (`sdk.dir=/path/to/Android/Sdk`), then run:

```bash
cd deployed
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The output APK is written to `deployed/app/build/outputs/apk/release/app-release.apk`.

---

## Porting to Another Phone (Guide for AI Agents & Developers)

This app was intentionally stripped down for a single personal device: **Google Pixel 9 Pro**. Specifically, `deployed/app/build.gradle.kts` hardcodes:

- `minSdk = 34` (Android 14+) and `targetSdk = 35` / `compileSdk = 35`
- `ndk { abiFilters += "arm64-v8a" }`
- `resourceConfigurations += listOf("en")`
- `release` build signed with `signingConfigs.getByName("debug")` (fine for personal sideloading, not for Play Store)
- Animation timing and Compose rendering tuned for a 120Hz LTPO OLED display

### Porting to Another Android Device

1. **Gradle configuration (`deployed/app/build.gradle.kts`):**
   - Lower `minSdk` if targeting older Android versions (e.g., `26`–`33`).
   - Expand or remove `abiFilters` if targeting non-`arm64-v8a` devices or emulators (`x86_64`, `armeabi-v7a`).
   - Expand or remove `resourceConfigurations` if additional system locales are needed.
   - Replace `signingConfigs.getByName("debug")` with a proper release keystore before public distribution.
2. **Android API-level guards (if `minSdk < 31`):**
   - `deployed/app/src/main/java/com/todoapp/voice/MainActivity.kt`: guard `splashScreen.setOnExitAnimationListener { ... }` behind `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)`.
   - `deployed/app/src/main/java/com/todoapp/voice/voice/AudioClipRecorder.kt`: guard `MediaRecorder(context)` behind `Build.VERSION.SDK_INT >= Build.VERSION_CODES.S`, falling back to `MediaRecorder()` on older versions.
   - `deployed/app/src/main/res/values/themes.xml`: move `android:windowSplashScreen*` items into `res/values-v31/themes.xml` so pre-Android 12 resource merging succeeds.
3. **Display / frame rate notes:** All animations use time-based specs (no hardcoded frame counts), so 60Hz/90Hz screens work automatically. Verify the bottom fade mask and cyclist hill crest spacing across different aspect ratios and gesture navigation bar heights.
4. **Update app metadata:** In `deployed/app/src/main/java/com/todoapp/voice/ui/TasksDialogs.kt` (`AppInfoDialog`), update the version/date if you fork or rebuild.

### Porting to iOS (SwiftUI)

Use the existing Android files in `deployed/app/src/main/` as the exact behavioral and visual spec:

| Android Source File | iOS (SwiftUI) Equivalent | Notes |
| --- | --- | --- |
| `ui/SkyPalette.kt` | `SkyPalette.swift` | Port the 24-hour keyframe palette & linear RGB interpolation directly to keep identical colors and contrast. |
| `ui/TinyWingsScene.kt` | `TinyWingsScene.swift` (`Canvas` / `TimelineView`) | Port hill bezier paths, smooth sky (no texture behind text), light-only matte paper tooth tiled inside hills only (no white edge lines), sun/moon/stars, and cyclist pedaling + finish-line celebration. |
| `ui/TasksScreen.kt`, `ui/TaskRowItem.kt` | `TasksView.swift`, `TaskRowView.swift` | Flat divider list, bottom linear-gradient mask, inline create/rename (blank deletes), tap circle to tick (500ms batch settle delay before sorting to bottom), swipe-to-delete reveal, drag-to-reorder within active/completed groups, and 3 equal `56pt` circular buttons (`×`, `+`, Mic). |
| `ui/TasksDialogs.kt` | `DialogsView.swift` | Keep the 4-item menu (**How to use**, **Voice setup**, **Delete all tasks**, **App info**). Add `NSUserTrackingUsageDescription`-free copy; keep `AppInfo` strictly to Version, Published, App size, and lifetime Tasks completed. |
| `ui/VoiceRecordingSheet.kt` | `VoiceRecordingOverlay.swift` | Keep screen awake during recording via `UIApplication.shared.isIdleTimerDisabled = true`. Render the 48-bar right-to-left scrolling waveform with left-edge fade. |
| `voice/AudioClipRecorder.kt` | `AudioClipRecorder.swift` (`AVAudioRecorder`) | Record 16kHz mono AAC `.m4a` (`kAudioFormatMPEG4AAC`, 24kbps, 1 channel), poll `averagePower(forChannel: 0)` mapped to `[0.08, 1.0]` into the same 48-bar ring buffer. Add `NSMicrophoneUsageDescription` to `Info.plist`. |
| `ai/GroqAudioTaskInterpreter.kt` | `GroqAudioTaskInterpreter.swift` (`URLSession`) | Reuse the exact same Groq endpoints, `whisper-large-v3-turbo`, `openai/gpt-oss-20b` → `openai/gpt-oss-120b` fallback, `SYSTEM_INSTRUCTIONS`, and explicit `User-Agent` header. |
| `contract/TaskContract.kt` | `TaskContract.swift` (`Codable`) | Keep the strict client-side allowlist validator (`add`, `rename`, `complete`, `uncomplete`, `delete`, `delete_completed`) so invalid model output or invented IDs can never corrupt tasks. |
| `data/TaskDatabase.kt`, `TaskRepository.kt` | SwiftData or GRDB/SQLite | Minimal schema: `id`, `title`, `completed`, `sortOrder`, with an in-memory pre-mutation undo snapshot. |
| `data/VoiceSettingsStore.kt` | Keychain (API key) + `UserDefaults` (lifetime completed count) | Keep the API key off backups if desired (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`). |
| `res/drawable/ic_launcher_*.xml` | Xcode Asset Catalog (`AppIcon`) | Convert the two vector drawables (background sky/hills + centered red bike foreground) into a `1024×1024` PNG app icon. |

---

## License

Personal project — feel free to learn from it, fork it, or adapt it for your own phone.
