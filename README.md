# LexiVACT

**LexiVACT** (`com.lexivact.app`) is an offline-first Native Android study app for Vietnamese high school students preparing for:

- **Phase 1 — V-ACT English (90-day standalone track, 25+/30 target):** 30-question exam format (5 word choice, 5 error ID, 5 closest meaning, 7-question passage, 8-question passage).
- **Phase 2 — THPTQG 2027 Bridge (QĐ 764, 8.5–9.0+ target):** 40-question / 50-minute format (6 ad cloze, 6 leaflet cloze, 5 ordering, 5 clause insertion, 8-question reading, 10-question reading).

Core study features work 100% offline with zero unsolicited network calls: diagnostic onboarding & periodic Week 4 / Week 8 re-diagnostic (`diagnostic_snapshots` via Room migration `1 → 2`), SM-2+ typed contextual SRS vocabulary with **Quick Flashcard Flip & Hands-Free Passive TTS modes**, **Custom Drill Mixer** (practice by question type independently of grammar modules), 5-minute grammar micro-lessons with 6-column trap matrices, tap-to-save reading studio backed by an offline EN–VI glossary plus **persistent keyword highlights (`reading_highlights` via Room migration `2 → 3`) & target pacing timer (`8/10/12 min`)**, 1–3–7 error notebook, timed mock exams (**8 V-ACT + 8 THPTQG QĐ 764**), **90-day analytics heatmap & per-type pacing**, **Pomodoro 25/5 & 50/10 timer with anti-double-count automatic study-minute tracking**, **Android home-screen AppWidget (`RemoteViews`)**, manual **Vocab CRUD** (`+ Thêm / Sửa / Xóa`), targeted **CSV & A4 printable PDF exports** for leech vocab (`lapses >= 2`) and unresolved errors, **weekly backup reminder (7-day)**, CSV/JSON import & backup, daily reminders, and optional **BYOK Gemini** tutoring (API key encrypted via Android Keystore AES-GCM with transient `ProviderException` protection, quick-select model presets, **Interactions API** `/v1beta/interactions` toggle, and **paper-exam photo scanning via Gemini Vision**).

## Architecture

- **UI & Navigation:** Single-module Jetpack Compose (Material 3, Navigation Compose `2.8.5`), custom Calm Study light/dark palette (`dynamicColor = false`).
- **State & DI:** Lightweight MVVM with manual DI (`AppContainer` in `LexiVactApp`, no Hilt) to keep ARM64 on-device builds fast and low-memory.
- **Persistence:** Room SQLite `2.6.1` with KSP (`2.1.0-1.0.29`), versioned idempotent seed sync (`SeedLoader`), and full user-data JSON backup (`BackupManager`). Seed updates never overwrite `user_profile`, SRS states, error logs, mock attempts, daily logs, or non-`SEED` user entries.
- **Pure Kotlin Domain Engines:** Decoupled from Android for fast JVM unit tests (`Sm2Scheduler`, `TypingDiffGrader`, `DiagnosticEngine`, `ErrorLogScheduler`, `ExamScoringEngine`, `SimpleLemmatizer`, `CsvVocabParser`, `PackValidator`).
- **Shared Content Contract:** `@Serializable` `LexiVactPackV1` powers bundled `app/src/main/assets/seed/` packs, SAF JSON imports, and BYOK Gemini structured outputs.
- **Services:** Android `TextToSpeech` (`OfflineTtsManager`), `WorkManager 2.10.0` daily reminders (`DailyReminderWorker`, `BootReminderReceiver`), `OkHttp 4.12.0` (`GeminiTutorClient`, default model `gemini-3.5-flash-lite`, configurable in the **Gia sư AI** tab), `kotlinx-serialization-json 1.7.3`.

## Bundled Seed Dataset (`seedVersion = 2`)

- `1,536` curated B1–C1 vocabulary & collocation entries (`vocab_core_01..04.json`)
- `16` grammar micro-lesson modules (`grammar_v1.json`) with `320` drills
- `107` reading & cloze passages (`30` standalone V-ACT + `17` standalone THPTQG + mock/diagnostic passages) & `1,309` total questions
- `16` full mock exams (`8` V-ACT 30-question mocks + `8` THPTQG QĐ 764 40-question mocks)
- `2,980` offline EN–VI glossary lemmas (`offline_glossary_v1.json`)

**Glossary License & Attribution:** `CC-BY-SA-4.0` (compatible with MIT/TUFS CEFR-J attribution), derived from Skypedia English-Vietnamese Dictionary, `open-dict-data/ipa-dict`, CEFR-J Wordlist v1.5 (TUFS), Octanove C1/C2 v1.0, and `google-10000-english`, with core polysemous learner overrides authored for LexiVACT. Full attribution is displayed in-app.

## Build & Verification (ARM64 Android / JDK 17)

Toolchain targets `minSdk 26`, `compileSdk 35`, `targetSdk 35`, `buildToolsVersion "34.0.0"`, Kotlin `2.1.0`, AGP `8.7.3`, Gradle `8.10.2`, and `aapt2` override configured in `gradle.properties`.

### 1. Validate Seed Assets (Python 3)

```bash
python3 tools/validate_seed.py --seed-dir app/src/main/assets/seed \
  --expect-glossary-min 2500 --expect-grammar-modules 16 --expect-grammar-questions-min 320 \
  --expect-vocab-min 1500 --expect-vact-passages-min 30 --expect-vact-mocks 8 \
  --expect-thpt-mocks 8 --expect-thpt-passages-min 17
```

### 2. Configure Release Signing (Optional)

Provide release keystore credentials via gitignored `local.properties` or environment variables (never commit `.jks` files or passwords):

- `lexivact.storeFile` / `LEXIVACT_STORE_FILE`
- `lexivact.storePassword` / `LEXIVACT_STORE_PASSWORD`
- `lexivact.keyAlias` / `LEXIVACT_KEY_ALIAS`
- `lexivact.keyPassword` / `LEXIVACT_KEY_PASSWORD`

Fresh checkouts without these properties automatically fall back to debug signing so `assembleRelease` still succeeds locally.

### 3. Run JVM Tests & Build Signed Release APK (with R8)

```bash
JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk \
  ./gradlew testDebugUnitTest assembleRelease --no-daemon

PATH="/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk/bin:$PATH" \
  apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
```

Release builds enable `isMinifyEnabled = true` and `isShrinkResources = true` with keep rules for `kotlinx.serialization`, domain DTOs, Room entities/DAOs, remote models, `StoredMockResponse`, `DailyReminderWorker`, and `BootReminderReceiver` in `app/proguard-rules.pro`.

## Installing the APK

The verified signed APK is exported to:

```text
/storage/emulated/0/Download/LexiVACT-v1.1.0.apk
```

- **On-device:** Open the Android **Files / Downloads** app, tap `LexiVACT-v1.1.0.apk`, allow installs from unknown sources if prompted, and tap **Install**.
- **Via ADB:** `adb install -r /storage/emulated/0/Download/LexiVACT-v1.1.0.apk`
