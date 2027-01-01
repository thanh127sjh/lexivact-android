# LexiVACT Android Native Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a 100% offline-capable Native Android APK (**LexiVACT**, `com.lexivact.app`) providing a 90-day standalone V-ACT English Phase 1 curriculum (25+/30 target) and a Phase 2 THPTQG 2027 QĐ 764 bridge (8.5–9.0+ target), with diagnostic onboarding, typed contextual SRS vocabulary, 5-minute grammar micro-lessons + 6-column trap matrices, tap-to-save reading studio, 1–3–7 error notebook, timed mocks, CSV/JSON import/backup, and optional BYOK Gemini AI tutoring.

**Architecture:** Single-module Native Android MVVM app in Kotlin + Jetpack Compose (Material 3) + Room SQLite (KSP) + lightweight manual DI (`AppContainer` in `LexiVactApp` to keep ARM64 on-device compilation fast and low-RAM). Pure Kotlin domain engines (`Sm2Scheduler`, `TypingDiffGrader`, `DiagnosticEngine`, `ErrorLogScheduler`, `ExamScoringEngine`, `SimpleLemmatizer`, `CsvVocabParser`) are completely decoupled from Android for fast JVM unit tests; a single `@Serializable` `LexiVactPackV1` contract powers bundled `assets/seed/` packs, SAF JSON imports, and BYOK Gemini structured outputs.

**Tech Stack:** Kotlin `2.1.0`, AGP `8.7.3`, Gradle Wrapper `8.10.2`, KSP `2.1.0-1.0.29`, Jetpack Compose BOM `2024.12.01`, Navigation Compose `2.8.5`, Room `2.6.1`, WorkManager `2.10.0`, `kotlinx-serialization-json` `1.7.3`, OkHttp `4.12.0`, Android `TextToSpeech`, Android Keystore AES-GCM, JUnit 4 + Kotlin Coroutines Test, Python 3 (build-time seed QA & open-licensed glossary pipeline).

**Spec:** `/data/user/0/com.agy/files/.gemini/antigravity-app/brain/b3b50557-736f-49cf-b2b6-18be417d3a14/2027-01-01-vact-english-app-design.md` (mirrored to `docs/superpowers/specs/2027-01-01-vact-english-app-design.md` in Task 1).

**Target Repository Directory:** `/data/user/0/com.agy/files/.gemini/antigravity-app/scratch/lexivact-android`

---

## Global Constraints

- **Package & App Name:** `com.lexivact.app`, display name `LexiVACT`, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, `buildToolsVersion = "34.0.0"`.
- **On-Device ARM64 Toolchain:** Use JDK 17 (`JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk`), `sdk.dir=/data/user/0/com.agy/files/android-sdk`, `android.aapt2FromMavenOverride=/data/user/0/com.agy/files/usr/bin/aapt2`, `org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m`, `org.gradle.workers.max=2`. Use KSP (never `kapt`) and manual DI (no Hilt).
- **Calm Study Palette (`dynamicColor = false`):** Light bg `#F8FAFC`, surface `#FFFFFF`, primary text `#0F172A`, secondary text `#475569`, accent `#2563EB`; Dark bg `#0F172A`, surface `#1E293B`, primary text `#F1F5F9`, secondary text `#94A3B8`, accent `#60A5FA`; Grading green `#16A34A`/`#4ADE80`, amber `#D97706`/`#FBBF24`, red `#DC2626`/`#F87171`.
- **Strict Offline Core & Zero Unsolicited Network:** Zero background network calls when no BYOK Gemini API key is configured; API key encrypted via Android Keystore AES-GCM and transmitted only over HTTPS to `generativelanguage.googleapis.com`.
- **Data Safety on Upgrade:** Seed loading uses `seedVersion` upsert semantics on content tables only and MUST NEVER overwrite or delete `user_profile`, `vocab_srs_state`, `error_logs`, `mock_attempts`, `daily_study_logs`, or `source != "SEED"` records.
- **Exam Authenticity (2025–2027):** No isolated phonetics/word-stress drills; Phase 1 V-ACT mock = 30 Qs (5 word choice + 5 error ID + 5 closest meaning + 7-Q passage + 8-Q passage); Phase 2 THPTQG QĐ 764 mock = 40 Qs / 50 min (all 4-choice A/B/C/D including `THPT_ORDERING`: 6 ad + 6 leaflet + 5 ordering + 5 clause insertion + 8-Q reading + 10-Q reading).
- **Original Content & Open-Glossary Licensing:** All lessons, examples, passages, and exam items are 100% newly authored; `offline_glossary_v1.json` (~2,500–3,000 lemmas) is built from open-licensed lexical datasets (CC-BY-SA Wiktionary/Kaikki + open IPA) with an in-app Attribution screen.
- **Deliverable Output:** Signed installable APK exported to `/storage/emulated/0/Download/LexiVACT-v1.0.apk`.

## Review Focus

1. **Typing input whitespace, smart punctuation, and case normalization:** Typing `" Measures "`, `"ACHIEVEMENT"`, or Gboard curly apostrophe `"don’t"` against `"measures"`, `"achievement"`, `"don't"` must grade as an exact match, not a spelling mistake -> pinned in **Task 3 (`TypingDiffGraderTest`)**.
2. **Multi-day absence / overdue SRS backlog avalanche:** Missing 5+ consecutive days when 180 cards are overdue must never dump 180 cards into one session or permanently stall daily flow — the daily review cap (default 40) serves the most overdue/highest-priority cards first and spreads the backlog smoothly across subsequent days -> pinned in **Task 3 (`Sm2SchedulerTest`)**.
3. **Seed upgrade preserving user progress & custom cards:** Upgrading from `seedVersion = 1` to `seedVersion = 2` must add/update seed rows while keeping 100% of existing `vocab_srs_state`, `error_logs`, `mock_attempts`, `daily_study_logs`, and `CUSTOM`/`READING`/`AI` entries intact -> pinned in **Task 7 (`SeedLoaderTest`)**.
4. **Malformed or hostile CSV, JSON packs, and Gemini markdown-fenced responses:** Importing UTF-8 BOM CSV with quoted commas, invalid `correctIndex` out of `0..3`, duplicate IDs, or Gemini responses wrapped in ```` ```json ... ``` ```` fences must sanitize valid wrappers cleanly and reject invalid packs atomically with a clear Vietnamese error message without corrupting Room -> pinned in **Task 2 (`PackSchemaV1Test`)**, **Task 6 (`CsvVocabParserTest`)**, and **Task 9 (`GeminiTutorClientTest`)**.
5. **Inflected and punctuated words tapped in Reading passages:** Tapping `"mitigating,"`, `"cities."`, `"children's"`, or `"written"` in a passage must strip punctuation/possessive `'s` and lemmatize to `"mitigate"`, `"city"`, `"child"`, `"write"` for offline glossary lookup -> pinned in **Task 5 (`SimpleLemmatizerTest`)**.

---

## File Structure Overview

- `tools/validate_seed.py` — Build-time JSON validator for `manifest.json`, `LexiVactPackV1` packs, and `offline_glossary_v1.json`.
- `tools/build_open_glossary.py` — Fetches/filters open-licensed EN–VI + IPA lexical entries into `app/src/main/assets/seed/offline_glossary_v1.json`.
- `app/src/main/java/com/lexivact/app/domain/model/PackSchemaV1.kt` — Canonical `@Serializable` DTOs (`LexiVactPackV1`, `VocabSeedDto`, `GrammarModuleSeedDto`, `TrapRowDto`, `ReadingPassageSeedDto`, `QuestionSeedDto`, `MockExamSeedDto`, `GlossaryEntryDto`, `SeedManifestDto`) + validator.
- `app/src/main/java/com/lexivact/app/domain/srs/Sm2Scheduler.kt` — SM-2+ card scheduler + daily cap & overdue backlog smoother.
- `app/src/main/java/com/lexivact/app/domain/srs/TypingDiffGrader.kt` — Normalization, Levenshtein char-diff alignment, 3-step hint ladder, rating suggestion.
- `app/src/main/java/com/lexivact/app/domain/diagnostic/DiagnosticEngine.kt` — 3-tier grammar classification (`SOLID`/`RUSTY`/`GAP`), Vocab/Reading tier init, 12-week adaptive roadmap generator.
- `app/src/main/java/com/lexivact/app/domain/exam/ExamScoringEngine.kt` — V-ACT `/30` & weighted `/300`, THPTQG `/10`, predicted score trend, per-type speed telemetry.
- `app/src/main/java/com/lexivact/app/domain/errorlog/ErrorLogScheduler.kt` — 1–3–7 day spaced re-drill progression (3 clean consecutive passes -> resolved).
- `app/src/main/java/com/lexivact/app/domain/reading/SimpleLemmatizer.kt` — Offline punctuation stripper + suffix/irregular English lemmatizer.
- `app/src/main/java/com/lexivact/app/domain/io/CsvVocabParser.kt` — RFC-4180 CSV parser/exporter supporting 2-column & 7-column formats with UTF-8 BOM handling.
- `app/src/main/java/com/lexivact/app/data/local/` — `Entities.kt`, `Daos.kt`, `LexiVactDatabase.kt`, `SeedLoader.kt`, `BackupManager.kt`, `SecureKeyStore.kt`.
- `app/src/main/java/com/lexivact/app/data/remote/GeminiTutorClient.kt` — BYOK Gemini REST client (explain mistake, analyze passage, generate validated `LexiVactPackV1`).
- `app/src/main/java/com/lexivact/app/data/repository/StudyRepository.kt` — Single source of truth coordinating Room, daily 3-block checklist, streak, imports, and mock attempts.
- `app/src/main/java/com/lexivact/app/service/` — `OfflineTtsManager.kt`, `DailyReminderWorker.kt`.
- `app/src/main/java/com/lexivact/app/ui/` — `theme/Theme.kt`, `navigation/LexiVactNavHost.kt`, `onboarding/`, `home/`, `vocab/`, `grammar/`, `reading/`, `errorlog/`, `mock/`, `library/`.

---

## Milestone 1: Toolchain Smoke-Test & Pure Kotlin Domain Engines

### Task 1: Project Scaffold, ARM64 Gradle Smoke-Test APK & Repo Init

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties`
- Create: `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar`, `gradlew`
- Create: `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/values/strings.xml`, `app/src/main/res/values/themes.xml`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
- Create: `app/src/main/java/com/lexivact/app/LexiVactApp.kt`, `app/src/main/java/com/lexivact/app/MainActivity.kt`
- Create: `docs/superpowers/specs/2027-01-01-vact-english-app-design.md`, `docs/superpowers/plans/2027-01-01-lexivact-implementation-plan.md`
- Test: `app/src/test/java/com/lexivact/app/BuildSmokeTest.kt`

**Interfaces:**
- Consumes: Pre-installed JDK 17, Android SDK 35 (`build-tools/34.0.0`), ARM64 `aapt2` at `/data/user/0/com.agy/files/usr/bin/aapt2`.
- Produces: Compiling Gradle project (`./gradlew testDebugUnitTest` and `./gradlew assembleDebug` produce a valid signed debug `.apk` on ARM64 Android).

- [ ] **Step 1: Initialize project directory, git repo, and mirror spec + plan docs**

Create `/data/user/0/com.agy/files/.gemini/antigravity-app/scratch/lexivact-android`, initialize git with `.gitignore` (ignoring `local.properties`, `.gradle/`, `build/`, `app/build/`, `*.keystore`, `*.jks`), and copy the approved design spec and this plan into `docs/superpowers/specs/` and `docs/superpowers/plans/`.

- [ ] **Step 2: Create Gradle 8.10.2 wrapper and ARM64-safe root build configuration**

Configure:
- `gradle.properties`: `org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m`, `org.gradle.workers.max=2`, `android.useAndroidX=true`, `android.aapt2FromMavenOverride=/data/user/0/com.agy/files/usr/bin/aapt2`.
- `local.properties`: `sdk.dir=/data/user/0/com.agy/files/android-sdk`.
- Root `build.gradle.kts` plugins: `com.android.application` `8.7.3`, `org.jetbrains.kotlin.android` `2.1.0`, `org.jetbrains.kotlin.plugin.compose` `2.1.0`, `org.jetbrains.kotlin.plugin.serialization` `2.1.0`, `com.google.devtools.ksp` `2.1.0-1.0.29`.
- `app/build.gradle.kts`: `namespace = "com.lexivact.app"`, `compileSdk = 35`, `buildToolsVersion = "34.0.0"`, `minSdk = 26`, `targetSdk = 35`, `jvmTarget = "17"`, dependencies for Compose BOM `2024.12.01`, Material3, Material Icons Extended, Navigation Compose `2.8.5`, Room `2.6.1` (`room-runtime`, `room-ktx`, `ksp(room-compiler)`), WorkManager `2.10.0`, `kotlinx-serialization-json:1.7.3`, `okhttp:4.12.0`, JUnit 4, `kotlinx-coroutines-test:1.9.0`.
- Generate `gradlew` + `gradle-wrapper.jar` (or bootstrap wrapper for Gradle `8.10.2`).

- [ ] **Step 3: Write minimal `LexiVactApp.kt`, `MainActivity.kt`, manifest, adaptive vector icon, and `BuildSmokeTest.kt`**

`BuildSmokeTest.kt` asserts `appNamespace == "com.lexivact.app"` and `BuildConfig.APPLICATION_ID == "com.lexivact.app"`. `MainActivity.kt` renders a minimal Compose `Surface` displaying `"LexiVACT"`.

- [ ] **Step 4: Run ARM64 smoke-test unit test and debug APK build**

Run (with `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk`):
```bash
JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest assembleDebug --no-daemon
```
Expected: `BUILD SUCCESSFUL` and `app/build/outputs/apk/debug/app-debug.apk` exists (non-zero bytes). *(If KSP/Room hits any ARM64 native issue here, stop and diagnose immediately before proceeding).*

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "chore: scaffold LexiVACT Android native project and verify ARM64 APK build"
```

---

### Task 2: Canonical `LexiVactPackV1` Schema Contract & Build-Time Seed Validator

**Files:**
- Create: `app/src/main/java/com/lexivact/app/domain/model/PackSchemaV1.kt`
- Create: `tools/validate_seed.py`
- Test: `app/src/test/java/com/lexivact/app/domain/model/PackSchemaV1Test.kt`

**Interfaces:**
- Consumes: `kotlinx.serialization.json.Json` (Task 1).
- Produces:
  - `@Serializable data class LexiVactPackV1(val schemaVersion: Int = 1, val packId: String, val title: String, val phase: ExamPhase, val vocab: List<VocabSeedDto> = emptyList(), val grammarModules: List<GrammarModuleSeedDto> = emptyList(), val passages: List<ReadingPassageSeedDto> = emptyList(), val questions: List<QuestionSeedDto> = emptyList(), val mockExams: List<MockExamSeedDto> = emptyList())`
  - `enum class ExamPhase { VACT, THPTQG, SHARED }`
  - `enum class QuestionType { VACT_WORD_CHOICE, VACT_ERROR_ID, VACT_CLOSEST_MEANING, VACT_READING, THPT_AD_CLOZE, THPT_LEAFLET_CLOZE, THPT_ORDERING, THPT_CLAUSE_INSERT, THPT_READING }`
  - `object PackValidator { fun parseAndValidate(rawJson: String): Result<LexiVactPackV1>; fun stripMarkdownFences(raw: String): String; fun generateSamplePackJson(): String }`

- [ ] **Step 1: Write failing unit tests in `PackSchemaV1Test.kt`**

Assert:
1. Valid `LexiVactPackV1` JSON (covering vocab, grammar module with 6-column `TrapRowDto`, passage, V-ACT Error-ID question, `THPT_ORDERING` 4-choice question with `segments`, and mock exam) parses cleanly.
2. **Review Focus #4:** Markdown-fenced JSON (```` ```json\n{...}\n``` ````) parses via `PackValidator.parseAndValidate`.
3. **Review Focus #4:** Rejects with Vietnamese error message when `schemaVersion != 1`, `correctIndex !in 0..3`, `options.size != 4`, `optionExplanations.size != 4`, duplicate `question.id` or `vocab.id`, `evidenceSentenceIdx` out of bounds for linked `passageId`, or `clozeSentence` missing `"____"` placeholder.
4. `generateSamplePackJson()` round-trips through `parseAndValidate` as `Result.isSuccess`.

- [ ] **Step 2: Run test to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.model.PackSchemaV1Test" --no-daemon`
Expected: FAIL (unresolved `PackSchemaV1` / `PackValidator`).

- [ ] **Step 3: Implement `PackSchemaV1.kt` and mirror validation rules in `tools/validate_seed.py`**

Implement all `@Serializable` DTOs (including `SeedManifestDto`, `GlossaryEntryDto`), `PackValidator` with strict structural & referential checks returning human-readable Vietnamese errors, and `tools/validate_seed.py` (CLI taking `--seed-dir app/src/main/assets/seed` and exiting non-zero on any schema, duplicate-ID, answer-bound, cloze-blank, or evidence-index violation).

- [ ] **Step 4: Run JVM test and Python self-test**

Run:
```bash
JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.model.PackSchemaV1Test" --no-daemon && python3 tools/validate_seed.py --self-test
```
Expected: PASS on both.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/domain/model/PackSchemaV1.kt app/src/test/java/com/lexivact/app/domain/model/PackSchemaV1Test.kt tools/validate_seed.py
git commit -m "feat: define canonical LexiVactPackV1 schema and validator"
```

---

### Task 3: Deep Typed Vocabulary Engines (`Sm2Scheduler` & `TypingDiffGrader`)

**Files:**
- Create: `app/src/main/java/com/lexivact/app/domain/srs/Sm2Scheduler.kt`
- Create: `app/src/main/java/com/lexivact/app/domain/srs/TypingDiffGrader.kt`
- Test: `app/src/test/java/com/lexivact/app/domain/srs/Sm2SchedulerTest.kt`
- Test: `app/src/test/java/com/lexivact/app/domain/srs/TypingDiffGraderTest.kt`

**Interfaces:**
- Consumes: Standard Kotlin stdlib only.
- Produces:
  - `enum class SrsGrade { AGAIN, HARD, GOOD, EASY }`
  - `data class SrsCardState(val vocabId: String, val easeFactor: Double = 2.5, val intervalDays: Int = 0, val repetitions: Int = 0, val lapses: Int = 0, val dueEpochDay: Long = 0L)`
  - `object Sm2Scheduler { fun nextState(current: SrsCardState, grade: SrsGrade, todayEpochDay: Long): SrsCardState; fun buildDailyQueue(dueCards: List<SrsCardState>, newVocabIds: List<String>, todayEpochDay: Long, newCap: Int = 17, reviewCap: Int = 40): DailyVocabPlan }`
  - `enum class DiffOp { MATCH, SUBSTITUTE, INSERT, DELETE }`
  - `data class CharDiffToken(val char: Char, val op: DiffOp, val expectedChar: Char? = null)`
  - `data class TypingGradeResult(val isExactMatch: Boolean, val editDistance: Int, val accuracy: Float, val tokens: List<CharDiffToken>, val suggestedGrade: SrsGrade)`
  - `object TypingDiffGrader { fun normalize(input: String): String; fun grade(userInput: String, expected: String, hintLevelUsed: Int, priorWrongAttempts: Int): TypingGradeResult; fun hintMask(expected: String, level: Int, ipa: String): String }`

- [ ] **Step 1: Write failing unit tests in `Sm2SchedulerTest.kt` and `TypingDiffGraderTest.kt`**

`Sm2SchedulerTest.kt` asserts:
1. First `GOOD` -> `intervalDays = 1, repetitions = 1`; second `GOOD` -> `intervalDays = 6, repetitions = 2`; third `GOOD` -> `round(6 * easeFactor)`.
2. `AGAIN` resets `repetitions = 0, intervalDays = 1`, increments `lapses`, clamps `easeFactor >= 1.3`.
3. **Review Focus #2 (Backlog Avalanche):** Given 180 overdue cards (`dueEpochDay = today - 5..today`) and 30 unseen new words with `reviewCap = 40, newCap = 17`, `buildDailyQueue` returns exactly 40 reviews (sorted most-overdue / highest-lapse first), throttles new words smoothly when overdue > 80 (e.g., caps new words to `min(newCap, 5)` so total session stays <= 45 cards instead of 197), and reports `deferredOverdueCount = 140`.

`TypingDiffGraderTest.kt` asserts:
1. **Review Focus #1 (Normalization):** `" Measures "` vs `"measures"`, `"ACHIEVEMENT"` vs `"achievement"`, and `"don’t"` (curly apostrophe) vs `"don't"` all return `isExactMatch = true, editDistance = 0, suggestedGrade = SrsGrade.GOOD`.
2. `"acheivement"` vs `"achievement"` flags exact `i/e` discrepancy (`editDistance = 2`), returns `isExactMatch = false`, and produces `CharDiffToken` highlighting the wrong letters.
3. `hintMask("measures", level = 1, ipa = "/ˈmeʒ.əz/")` returns `"m _ _ _ _ _ _ s"`; `level = 2` reveals IPA + alternating letters; `level = 3` reveals `"measures"` and grading with `hintLevelUsed = 3` forces `suggestedGrade = SrsGrade.AGAIN`.

- [ ] **Step 2: Run tests to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.srs.*" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement `Sm2Scheduler.kt` and `TypingDiffGrader.kt`**

Implement SM-2+ scheduling + anti-burnout smoothing in `Sm2Scheduler.kt`, and Unicode smart-quote/whitespace normalization + dynamic-programming Levenshtein alignment backtrace + 3-level hint ladder in `TypingDiffGrader.kt`.

- [ ] **Step 4: Run tests to verify pass**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.srs.*" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/domain/srs/ app/src/test/java/com/lexivact/app/domain/srs/
git commit -m "feat: add SM-2+ anti-burnout scheduler and Levenshtein typing diff grader"
```

---

### Task 4: Diagnostic Engine, 12-Week Adaptive Roadmap & Exam Scoring Engine

**Files:**
- Create: `app/src/main/java/com/lexivact/app/domain/diagnostic/DiagnosticEngine.kt`
- Create: `app/src/main/java/com/lexivact/app/domain/exam/ExamScoringEngine.kt`
- Test: `app/src/test/java/com/lexivact/app/domain/diagnostic/DiagnosticEngineTest.kt`
- Test: `app/src/test/java/com/lexivact/app/domain/exam/ExamScoringEngineTest.kt`

**Interfaces:**
- Consumes: `ExamPhase`, `QuestionType` (Task 2).
- Produces:
  - `enum class MasteryTier { SOLID, RUSTY, GAP }`
  - `enum class Confidence { SURE, UNSURE }`
  - `enum class CefrStartBand { B1_CORE, B1_PLUS_MIXED, B2_C1_FASTTRACK }`
  - `enum class ReadingStartTier { WARMUP_B1, STANDARD_VACT_B2 }`
  - `data class DiagnosticAnswer(val questionId: String, val moduleId: String?, val section: DiagnosticSection, val isCorrect: Boolean, val confidence: Confidence, val elapsedSeconds: Int)`
  - `data class DiagnosticReport(val grammarTiers: Map<String, MasteryTier>, val vocabStartBand: CefrStartBand, val readingStartTier: ReadingStartTier, val orderedModuleIds: List<String>, val estimatedBaselineOutOf30: Int)`
  - `object DiagnosticEngine { fun evaluate(answers: List<DiagnosticAnswer>, allModuleIdsInDefaultOrder: List<String>): DiagnosticReport; fun isModuleMastered(drillCorrect: Int, drillTotal: Int): Boolean }`
  - `data class MockScoreReport(val phase: ExamPhase, val rawCorrect: Int, val totalQuestions: Int, val scaledScore: Double, val maxScaledScore: Double, val sectionAccuracy: Map<QuestionType, Pair<Int, Int>>, val avgSecondsByType: Map<QuestionType, Int>)`
  - `object ExamScoringEngine { fun scoreMock(phase: ExamPhase, responses: List<MockQuestionResponse>): MockScoreReport; fun predictVactScore(diagnosticBaseline: Int?, recentMockRaws: List<Int>, recentDrillAccuracy: Float, masteredVocabCount: Int): Int }`

- [ ] **Step 1: Write failing unit tests in `DiagnosticEngineTest.kt` and `ExamScoringEngineTest.kt`**

`DiagnosticEngineTest.kt` asserts:
1. Grammar 3-tier classification: `(isCorrect=true, SURE, 25s) -> SOLID`; `(isCorrect=true, UNSURE, 20s) -> RUSTY`; `(isCorrect=true, SURE, 45s) -> RUSTY`; `(isCorrect=false, SURE, 15s) -> GAP`.
2. `orderedModuleIds` places all `GAP` modules first, then `RUSTY`, then `SOLID` (preserving curriculum order within each tier).
3. Vocab 6-Q band: `0..2 -> B1_CORE`, `3..4 -> B1_PLUS_MIXED`, `5..6 -> B2_C1_FASTTRACK`; Reading 6-Q tier: `0..3 -> WARMUP_B1`, `4..6 -> STANDARD_VACT_B2`.
4. `isModuleMastered(10, 12) == true` (83.3% >= 80%) and `isModuleMastered(9, 12) == false`.

`ExamScoringEngineTest.kt` asserts:
1. V-ACT 30-Q scoring computes `rawCorrect / 30`, weighted `/300` estimate (reading & closest-meaning slightly higher weight than simple word-choice, bounded `[0.0, 300.0]`), and per-`QuestionType` accuracy + avg seconds.
2. THPTQG 40-Q scoring computes `rawCorrect * 0.25` out of `10.0`.
3. `predictVactScore` returns bounded `[0, 30]` reflecting mock history weighted with recent drill accuracy & vocab mastery.

- [ ] **Step 2: Run tests to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.diagnostic.*" --tests "com.lexivact.app.domain.exam.*" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement `DiagnosticEngine.kt` and `ExamScoringEngine.kt`**

Implement exact spec rules in both files.

- [ ] **Step 4: Run tests to verify pass**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.diagnostic.*" --tests "com.lexivact.app.domain.exam.*" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/domain/diagnostic/ app/src/main/java/com/lexivact/app/domain/exam/ app/src/test/java/com/lexivact/app/domain/diagnostic/ app/src/test/java/com/lexivact/app/domain/exam/
git commit -m "feat: add 3-tier diagnostic engine and V-ACT/THPTQG exam scoring engine"
```

---

### Task 5: Error Notebook 1–3–7 Scheduler & Offline Reading Lemmatizer

**Files:**
- Create: `app/src/main/java/com/lexivact/app/domain/errorlog/ErrorLogScheduler.kt`
- Create: `app/src/main/java/com/lexivact/app/domain/reading/SimpleLemmatizer.kt`
- Test: `app/src/test/java/com/lexivact/app/domain/errorlog/ErrorLogSchedulerTest.kt`
- Test: `app/src/test/java/com/lexivact/app/domain/reading/SimpleLemmatizerTest.kt`

**Interfaces:**
- Consumes: Standard Kotlin stdlib only.
- Produces:
  - `data class ErrorLogState(val questionId: String, val trapTag: String, val stage: Int = 0, val nextReviewEpochDay: Long, val resolved: Boolean = false)`
  - `object ErrorLogScheduler { fun recordMistake(questionId: String, trapTag: String, todayEpochDay: Long): ErrorLogState; fun recordReviewResult(current: ErrorLogState, isCorrect: Boolean, todayEpochDay: Long): ErrorLogState }`
  - `object SimpleLemmatizer { fun candidateLemmas(rawToken: String): List<String> }`

- [ ] **Step 1: Write failing unit tests in `ErrorLogSchedulerTest.kt` and `SimpleLemmatizerTest.kt`**

`ErrorLogSchedulerTest.kt` asserts:
1. New mistake starts at `stage = 0`, `nextReviewEpochDay = today + 1`, `resolved = false`.
2. Pass #1 -> `stage = 1, nextReviewEpochDay = today + 3, resolved = false`; Pass #2 -> `stage = 2, nextReviewEpochDay = today + 7, resolved = false`; Pass #3 -> `stage = 3, resolved = true`.
3. Failing at `stage = 2` resets to `stage = 0, nextReviewEpochDay = today + 1, resolved = false`.

`SimpleLemmatizerTest.kt` asserts (**Review Focus #5**):
1. `candidateLemmas("mitigating,")` contains `"mitigate"`.
2. `candidateLemmas("cities.")` contains `"city"`.
3. `candidateLemmas("children's")` and `candidateLemmas("children’s")` contain `"child"`.
4. `candidateLemmas("written")` contains `"write"`; `candidateLemmas("benefitted")` contains `"benefit"`; `candidateLemmas("studies")` contains `"study"`.

- [ ] **Step 2: Run tests to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.errorlog.*" --tests "com.lexivact.app.domain.reading.*" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement `ErrorLogScheduler.kt` and `SimpleLemmatizer.kt`**

`SimpleLemmatizer` strips surrounding punctuation + possessive `'s`/`’s`, checks a built-in map of ~150 common irregular English verbs/nouns (`written->write`, `children->child`, `took->take`, `led->lead`, etc.), and yields ordered suffix-stripped candidates (`-ing` with e-restoration and doubled-consonant stripping, `-ed`, `-ies->-y`, `-es`, `-s`, `-er/-est`) so the glossary DAO hits the right headword cleanly.

- [ ] **Step 4: Run tests to verify pass**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.errorlog.*" --tests "com.lexivact.app.domain.reading.*" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/domain/errorlog/ app/src/main/java/com/lexivact/app/domain/reading/ app/src/test/java/com/lexivact/app/domain/errorlog/ app/src/test/java/com/lexivact/app/domain/reading/
git commit -m "feat: add 1-3-7 error log scheduler and offline reading lemmatizer"
```

---

### Task 6: RFC-4180 CSV Vocabulary Importer & Exporter

**Files:**
- Create: `app/src/main/java/com/lexivact/app/domain/io/CsvVocabParser.kt`
- Test: `app/src/test/java/com/lexivact/app/domain/io/CsvVocabParserTest.kt`

**Interfaces:**
- Consumes: `VocabSeedDto` (Task 2).
- Produces:
  - `data class CsvImportResult(val items: List<VocabSeedDto>, val skippedRows: List<Pair<Int, String>>)`
  - `object CsvVocabParser { fun parse(rawCsv: String): CsvImportResult; fun export(items: List<VocabSeedDto>): String }`

- [ ] **Step 1: Write failing unit tests in `CsvVocabParserTest.kt`**

Assert:
1. Parses 2-column Quizlet/Anki CSV (`word,meaning`) with auto-generated cloze sentence fallback (`"Type the word for 'meaning': ____"`).
2. Parses 7-column full CSV (`word,pos,meaning,ipa,clozeSentence,collocation,theme`) with optional header row auto-detection.
3. **Review Focus #4:** Handles UTF-8 BOM (`\uFEFF`), CRLF line endings, quoted commas (`"reduce, mitigate"`), escaped double quotes (`""`), and skips blank/malformed rows while reporting exact 1-based line numbers in `skippedRows` without throwing.
4. `export` -> `parse` round-trips cleanly.

- [ ] **Step 2: Run test to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.io.CsvVocabParserTest" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement `CsvVocabParser.kt`**

Implement RFC-4180 state-machine CSV row parser, BOM stripper, 2-col/7-col header detector, deterministic ID generator (`custom_csv_<slug>`), and CSV exporter.

- [ ] **Step 4: Run test to verify pass**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.domain.io.CsvVocabParserTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/domain/io/ app/src/test/java/com/lexivact/app/domain/io/
git commit -m "feat: add UTF-8 BOM safe 2-column and 7-column CSV vocab parser"
```

---

## Milestone 2: Data Layer, Persistence & Native Android Services

### Task 7: Room SQLite Database, DAOs, Versioned `SeedLoader` & Full JSON `BackupManager`

**Files:**
- Create: `app/src/main/java/com/lexivact/app/data/local/Entities.kt`
- Create: `app/src/main/java/com/lexivact/app/data/local/Daos.kt`
- Create: `app/src/main/java/com/lexivact/app/data/local/LexiVactDatabase.kt`
- Create: `app/src/main/java/com/lexivact/app/data/local/SeedLoader.kt`
- Create: `app/src/main/java/com/lexivact/app/data/local/BackupManager.kt`
- Test: `app/src/test/java/com/lexivact/app/data/local/SeedLoaderTest.kt`
- Test: `app/src/test/java/com/lexivact/app/data/local/BackupManagerTest.kt`

**Interfaces:**
- Consumes: `PackSchemaV1`, `PackValidator` (Task 2), `Sm2Scheduler` types (Task 3), `DiagnosticEngine` enums (Task 4).
- Produces:
  - Room `@Database` `LexiVactDatabase` with all 10 tables: `user_profile`, `vocab_items`, `vocab_srs_state`, `offline_glossary`, `grammar_modules`, `reading_passages`, `questions`, `error_logs`, `mock_exams`, `mock_attempts`, `daily_study_logs` (11 entities including `mock_exams` + `mock_attempts` separated cleanly).
  - DAOs with `@Index` on `vocab_srs_state(dueEpochDay)`, `error_logs(resolved, nextReviewEpochDay)`, `questions(moduleId, type)`, `offline_glossary(lemma)`.
  - `class SeedLoader(private val store: SeedPersistencePort)` with `suspend fun syncIfNeeded(manifestJson: String, assetReader: (String) -> String): SeedSyncResult`
  - `class BackupManager` with `@Serializable data class FullBackupV1(...)`, `fun serialize(backup: FullBackupV1): String`, `fun deserialize(raw: String): Result<FullBackupV1>`.

- [ ] **Step 1: Write failing unit tests in `SeedLoaderTest.kt` and `BackupManagerTest.kt`**

`SeedLoaderTest.kt` (using an in-memory fake implementing `SeedPersistencePort`) asserts:
1. Initial load at `seedVersion = 1` populates vocab, grammar, passages, questions, mockExams, and glossary, and sets `appliedSeedVersion = 1`.
2. Re-running with same `seedVersion = 1` is a no-op (`skipped = true`).
3. **Review Focus #3 (Upgrade Safety):** Upgrading from `seedVersion = 1` to `seedVersion = 2` inserts/updates `source = "SEED"` rows while leaving existing `vocab_srs_state`, `error_logs`, `mock_attempts`, `daily_study_logs`, `user_profile`, and `source = "CUSTOM"` / `"READING"` / `"AI"` rows 100% untouched.

`BackupManagerTest.kt` asserts full round-trip serialization/deserialization of all user progress + custom vocab/exams and clean rejection of corrupted JSON.

- [ ] **Step 2: Run tests to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.data.local.*" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement Room Entities, DAOs, `LexiVactDatabase`, `SeedLoader`, and `BackupManager`**

Ensure Room KSP compiles cleanly and `SeedLoader` runs inside `db.withTransaction { ... }` for atomic seed sync.

- [ ] **Step 4: Run tests and verify Room KSP codegen compiles**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon`
Expected: PASS and Room generated `_Impl` classes compile cleanly.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/data/local/ app/src/test/java/com/lexivact/app/data/local/
git commit -m "feat: add Room SQLite schema, versioned SeedLoader, and JSON BackupManager"
```

---

### Task 8: Native Android Services (`OfflineTtsManager`, `DailyReminderWorker`, `SecureKeyStore`)

**Files:**
- Create: `app/src/main/java/com/lexivact/app/service/OfflineTtsManager.kt`
- Create: `app/src/main/java/com/lexivact/app/service/DailyReminderWorker.kt`
- Create: `app/src/main/java/com/lexivact/app/data/local/SecureKeyStore.kt`
- Modify: `app/src/main/AndroidManifest.xml` (declare `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `INTERNET`, and `BootReminderReceiver`)
- Test: `app/src/test/java/com/lexivact/app/service/ReminderTimeCalculatorTest.kt`

**Interfaces:**
- Consumes: `LexiVactDatabase` (Task 7).
- Produces:
  - `class OfflineTtsManager(context: Context)` with `val status: StateFlow<TtsStatus>`, `fun speak(text: String, slow: Boolean = false)`, `fun openTtsSettings(context: Context)`, `fun shutdown()`.
  - `object ReminderScheduler { fun computeInitialDelayMillis(nowMillis: Long, targetHour: Int, targetMinute: Int, zoneId: ZoneId): Long; fun scheduleDaily(context: Context, hour: Int, minute: Int); fun cancel(context: Context) }`
  - `class DailyReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker` + `class BootReminderReceiver : BroadcastReceiver`
  - `class SecureKeyStore(context: Context)` using Android Keystore AES-256-GCM to store/retrieve/clear the optional BYOK Gemini API key (`fun saveApiKey(key: String)`, `fun loadApiKey(): String?`, `fun clearApiKey()`).

- [ ] **Step 1: Write failing unit test in `ReminderTimeCalculatorTest.kt`**

Assert `computeInitialDelayMillis` schedules same day when target hour/minute is in the future, rolls cleanly to tomorrow when target time has passed, and handles midnight boundary (`23:55 -> 00:10`).

- [ ] **Step 2: Run test to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.service.ReminderTimeCalculatorTest" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement `OfflineTtsManager.kt`, `DailyReminderWorker.kt`, `SecureKeyStore.kt`, and update `AndroidManifest.xml`**

- `OfflineTtsManager` prefers `Locale.US`, falls back to `Locale.UK`, sets speech rate `1.0f` or `0.75f`, and exposes `TtsStatus.MISSING_VOICE` if `isLanguageAvailable` reports missing data.
- `DailyReminderWorker` queries pending SRS due count + Error Notebook due count from Room and posts a notification on channel `"lexivact_daily_study"` (respecting `POST_NOTIFICATIONS` on API 33+).
- `SecureKeyStore` uses `KeyGenParameterSpec` (`AES/GCM/NoPadding`, `AndroidKeyStore`) + base64 IV+ciphertext in private `SharedPreferences`.

- [ ] **Step 4: Run tests and verify compilation**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/service/ app/src/main/java/com/lexivact/app/data/local/SecureKeyStore.kt app/src/main/AndroidManifest.xml app/src/test/java/com/lexivact/app/service/
git commit -m "feat: add offline TTS manager, WorkManager daily reminder, and Keystore encryption"
```

---

### Task 9: BYOK Gemini AI Tutor Client & `StudyRepository`

**Files:**
- Create: `app/src/main/java/com/lexivact/app/data/remote/GeminiTutorClient.kt`
- Create: `app/src/main/java/com/lexivact/app/data/repository/StudyRepository.kt`
- Modify: `app/src/main/java/com/lexivact/app/LexiVactApp.kt` (wire `AppContainer`)
- Test: `app/src/test/java/com/lexivact/app/data/remote/GeminiTutorClientTest.kt`
- Test: `app/src/test/java/com/lexivact/app/data/repository/StudyRepositoryTest.kt`

**Interfaces:**
- Consumes: `PackSchemaV1`, `PackValidator` (Task 2), `Sm2Scheduler`, `TypingDiffGrader` (Task 3), `DiagnosticEngine`, `ExamScoringEngine` (Task 4), `ErrorLogScheduler`, `SimpleLemmatizer` (Task 5), `CsvVocabParser` (Task 6), `LexiVactDatabase`, `SeedLoader`, `BackupManager`, `SecureKeyStore` (Tasks 7–8).
- Produces:
  - `class GeminiTutorClient(private val httpTransport: GeminiHttpTransport)` with:
    - `suspend fun explainMistake(apiKey: String, questionPrompt: String, options: List<String>, correctIndex: Int, chosenIndex: Int, trapTag: String): Result<String>`
    - `suspend fun analyzeExternalText(apiKey: String, pastedText: String): Result<ExternalTextAnalysis>` (structured sentence breakdown + extractable `List<VocabSeedDto>`).
    - `suspend fun generateMistakeDrill(apiKey: String, topTrapTags: List<String>, phase: ExamPhase, count: Int = 6): Result<LexiVactPackV1>`
  - `class StudyRepository(...)` exposing reactive `Flow`s for dashboard state, daily 3-block checklist, SRS queue, grammar modules, reading passages, error notebook, mock exams, `suspend fun buildSyntheticMiniMock(count: Int = 15): MockExamSeedDto` (assembles Weeks 5–8 mixed 15-Q mini-mock prioritizing unresolved Error Notebook items + drill bank), and transactional write methods for grading, tap-to-save vocab, CSV/JSON import, backup/restore, and BYOK AI persistence.

- [ ] **Step 1: Write failing unit tests in `GeminiTutorClientTest.kt` and `StudyRepositoryTest.kt`**

In `GeminiTutorClientTest.kt` (using a mocked `GeminiHttpTransport` — no live network calls in unit tests!), assert:
1. Empty/blank API key fails fast with Vietnamese error `"Chưa nhập Gemini API key"` without invoking HTTP transport.
2. `generateMistakeDrill` sends `responseMimeType: "application/json"`, parses Gemini `candidates[0].content.parts[0].text` (including **Review Focus #4** markdown-fenced JSON), validates via `PackValidator.parseAndValidate`, and returns `Result.success(LexiVactPackV1)`.
3. Invalid JSON or out-of-bounds `correctIndex` returned by Gemini fails cleanly with Vietnamese validation error instead of crashing.
4. `analyzeExternalText` extracts Vietnamese explanation + structured vocab candidates ready for 1-tap SRS saving.

In `StudyRepositoryTest.kt`, assert `buildSyntheticMiniMock(15)` prioritizes unresolved `error_logs` items before topping up to 15 unique questions from the drill bank, and daily 3-block completion increments `streak` once per epoch day.

- [ ] **Step 2: Run test to verify failure**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest --tests "com.lexivact.app.data.remote.*" --tests "com.lexivact.app.data.repository.*" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement `GeminiTutorClient.kt`, `StudyRepository.kt`, and wire `AppContainer` in `LexiVactApp.kt`**

Default Gemini model configurable (default `gemini-2.5-flash` via `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`).

- [ ] **Step 4: Run tests and verify compilation**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/lexivact/app/data/remote/ app/src/main/java/com/lexivact/app/data/repository/ app/src/main/java/com/lexivact/app/LexiVactApp.kt app/src/test/java/com/lexivact/app/data/remote/
git commit -m "feat: add BYOK Gemini tutor client, StudyRepository, and AppContainer DI"
```

---

## Milestone 3: Native Jetpack Compose UI (Material 3 Calm Study Experience)

### Task 10: Calm Theme, Navigation Host, Onboarding/Diagnostic Flow & Home Dashboard

**Files:**
- Create: `app/src/main/java/com/lexivact/app/ui/theme/Theme.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/onboarding/OnboardingAndDiagnosticScreen.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/home/HomeDashboardScreen.kt`
- Modify: `app/src/main/java/com/lexivact/app/MainActivity.kt`

**Interfaces:**
- Consumes: `StudyRepository` (Task 9), `DiagnosticEngine` (Task 4), `ReminderScheduler` (Task 8).
- Produces:
  - `LexiVactTheme(darkTheme: Boolean, content: @Composable () -> Unit)` (`dynamicColor = false`, exact hex palette from Global Constraints).
  - 4-tab Bottom Navigation (`Hôm nay`, `Lộ trình`, `Thi thử`, `Kho & AI`) + onboarding/diagnostic flow + modal routes to Block 1/2/3/ErrorLog/Mock screens.
  - `HomeDashboardScreen` featuring: V-ACT & THPTQG editable countdown chips, Phase switcher (`Pha 1: V-ACT` / `Pha 2: THPTQG`), Light/Dark toggle, Streak badge, Canvas predicted-score sparkline (`/30`), and Today's 3-Block Checklist (`~75–90 phút`) with live completion progress.
  - `OnboardingAndDiagnosticScreen`: Setup card (exam dates, daily reminder time, new vocab/day cap 10–30, skip-test option) -> 28-Q Diagnostic UI with 1-tap `Chắc chắn / Phân vân` confidence selector on grammar items and hidden per-item timer -> Diagnostic Map result screen (`Vững` / `Gỉ nền` / `Hổng ưu tiên` + Vocab/Reading start tier).

- [ ] **Step 1: Implement `Theme.kt` and `LexiVactNavHost.kt` (with placeholder stubs for screens in Tasks 11–13)**
- [ ] **Step 2: Implement `OnboardingAndDiagnosticScreen.kt` and `HomeDashboardScreen.kt` + update `MainActivity.kt`**
- [ ] **Step 3: Compile debug APK and run full unit test suite**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/lexivact/app/ui/theme/ app/src/main/java/com/lexivact/app/ui/navigation/ app/src/main/java/com/lexivact/app/ui/onboarding/ app/src/main/java/com/lexivact/app/ui/home/ app/src/main/java/com/lexivact/app/MainActivity.kt
git commit -m "feat(ui): implement calm Material 3 theme, diagnostic onboarding, and Home dashboard"
```

---

### Task 11: Block 1 (`VocabTypingScreen`) & Block 2 (Roadmap, 5-Min Micro-Lesson, Trap Matrix & Drill Renderers)

**Files:**
- Create: `app/src/main/java/com/lexivact/app/ui/vocab/VocabTypingScreen.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/grammar/GrammarAndDrillScreens.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt` (wire real routes)

**Interfaces:**
- Consumes: `StudyRepository` (Task 9), `TypingDiffGrader`, `Sm2Scheduler` (Task 3), `OfflineTtsManager` (Task 8).
- Produces:
  - `VocabTypingScreen`: Intro flash preview for unseen words -> Cloze sentence typing input (`ImeAction.Done`) -> Offline TTS buttons (`1.0x` & `0.75x`) -> 3-level Hint Ladder button -> Annotated character-level diff display (green match, red wrong/extra, underlined missing) + spelling trap note + Word Family/Collocations/Synonyms card + SM-2+ rating confirm bar (`Quên / Khó / Tốt / Dễ`) with auto-suggested highlight.
  - `GrammarRoadmapScreen`: 12-week Phase 1 timeline + 16 ordered modules showing `Vững / Gỉ nền / Hổng ưu tiên` badges & mastery `%` (plus Phase 2 THPTQG drill hub when toggled).
  - `GrammarMicroLessonScreen`: Plain-Vietnamese core rule -> Formula & Signals -> Swipeable/expandable 6-column Trap Matrix cards -> "Luyện ngay" CTA.
  - `QuestionDrillScreen`: Unified renderer for V-ACT Word Choice, V-ACT Error Identification (tappable underlined A/B/C/D spans inside sentence!), V-ACT Closest Meaning (logic-flip highlight on review), THPTQG Ad/Leaflet Cloze, THPTQG Discourse Ordering (clean `a–e` sentence cards + authentic 4-choice A/B/C/D options), and THPTQG Clause Insertion, showing 4-option distractor explanations & optional "Hỏi Gia sư AI" button if key is set.

- [ ] **Step 1: Implement `VocabTypingScreen.kt` with full typing-diff & TTS integration**
- [ ] **Step 2: Implement `GrammarAndDrillScreens.kt` covering roadmap, micro-lesson + 6-column trap cards, and all V-ACT + THPTQG drill renderers**
- [ ] **Step 3: Wire screens into `LexiVactNavHost.kt` and verify build**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/lexivact/app/ui/vocab/ app/src/main/java/com/lexivact/app/ui/grammar/ app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt
git commit -m "feat(ui): implement deep typed SRS vocab screen and grammar/drill studio"
```

---

### Task 12: Block 3 (`ReadingStudioScreen` with Tap-to-Save & Evidence Highlighting) & `ErrorNotebookScreen`

**Files:**
- Create: `app/src/main/java/com/lexivact/app/ui/reading/ReadingStudioScreen.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/errorlog/ErrorNotebookScreen.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt`

**Interfaces:**
- Consumes: `StudyRepository` (Task 9), `SimpleLemmatizer` (Task 5), `ErrorLogScheduler` (Task 5), `OfflineTtsManager` (Task 8).
- Produces:
  - `ReadingStudioScreen`: Split/collapsible mobile vertical layout (passage top with numbered `[1] [2] ...` paragraphs, `A- / A+` font-size buttons `14sp–22sp`, `1.6x` line height; question carousel bottom), **tap-any-word** (`AnnotatedString` + `LinkAnnotation`/pointer hit-testing) opening bottom sheet with offline glossary match (lemma, POS, IPA, Vietnamese meaning, TTS play) + 1-tap **"Lưu vào hàng đợi gõ SRS"** (automatically captures the current sentence as cloze context!), manual fallback meaning input (or AI lookup when BYOK enabled), and post-submit **"Xem bằng chứng"** scrolling & yellow-highlighting the exact proof sentence + absolute-word trap warning (`only/all/always/never`).
  - `ErrorNotebookScreen`: Due-today counter (`1–3–7 ngày`), trap-category filter chips, active re-drill flow tracking stage `0/3 -> 3/3` until resolved, and 1-tap "Sinh bài luyện từ Top 3 bẫy hay sai" CTA (visible when BYOK Gemini key configured).

- [ ] **Step 1: Implement `ReadingStudioScreen.kt` with clickable word tokens, bottom sheet lookup/save, and proof highlighting**
- [ ] **Step 2: Implement `ErrorNotebookScreen.kt` with trap filters and 1–3–7 re-drill flow**
- [ ] **Step 3: Wire routes in `LexiVactNavHost.kt` and verify compilation**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/lexivact/app/ui/reading/ app/src/main/java/com/lexivact/app/ui/errorlog/ app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt
git commit -m "feat(ui): implement tap-to-save Reading Studio and 1-3-7 Error Notebook"
```

---

### Task 13: Timed `MockExamScreen` & `LibraryAndAiScreen` (SAF Import/Backup, BYOK Gemini & Attribution)

**Files:**
- Create: `app/src/main/java/com/lexivact/app/ui/mock/MockExamScreen.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/library/LibraryAndAiScreen.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt`

**Interfaces:**
- Consumes: `StudyRepository`, `GeminiTutorClient` (Task 9), `ExamScoringEngine` (Task 4), `ReminderScheduler`, `OfflineTtsManager` (Task 8).
- Produces:
  - `MockExamScreen`: List of bundled + imported V-ACT (30 Qs, selectable 35/40m timer), THPTQG (40 Qs, 50m timer) mocks, plus a **"Mini-Mock 15 câu (Sổ lỗi & Tổng hợp)"** launcher for Weeks 5–8; live exam runner with countdown timer, question navigator bottom sheet (answered / unanswered / flagged), pause confirmation dialog, full score report (`/30` + `/300` or `/10`, per-section breakdown, avg time per type, auto-push all mistakes to Error Notebook, review mode with proof highlights).
  - `LibraryAndAiScreen`:
    1. Settings card (Exam dates, daily reminder time + API 33+ `POST_NOTIFICATIONS` request, daily new vocab cap, Dark Mode, reading font default, TTS test/settings).
    2. Import/Export card via Android SAF (`OpenDocument` / `CreateDocument`): Import CSV vocab (with preview & skipped-row summary), Import `LexiVactPackV1` JSON (with validation preview before commit), Export sample `LexiVactPackV1` JSON & copyable AI Prompt template, Full Backup/Restore JSON.
    3. BYOK Gemini AI Tutor card: Secure key save/clear/test, Paste External Passage/Question Analyzer (with checkboxes to save extracted B2–C1 words into SRS), Generate Mistake Drill from Error Notebook.
    4. Open-Source Licenses & Attribution dialog (explicitly crediting open-licensed glossary source CC-BY-SA + libraries).

- [ ] **Step 1: Implement `MockExamScreen.kt` (exam list, timed runner, navigator sheet, score breakdown & review)**
- [ ] **Step 2: Implement `LibraryAndAiScreen.kt` (settings, SAF import/export, BYOK Gemini tools, open-source attribution)**
- [ ] **Step 3: Wire routes in `LexiVactNavHost.kt` and verify debug APK build**

Run: `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest assembleDebug --no-daemon`
Expected: `BUILD SUCCESSFUL` and `app/build/outputs/apk/debug/app-debug.apk` built cleanly.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/lexivact/app/ui/mock/ app/src/main/java/com/lexivact/app/ui/library/ app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt
git commit -m "feat(ui): implement timed Mock Exam room, SAF import/backup, and BYOK Gemini tutor"
```

---

## Milestone 4: 90-Day Standalone Offline Content Vault & Release APK

### Task 14: Open-Licensed `offline_glossary_v1.json` + Diagnostic Pack (28 Qs) + 16 Grammar Modules (~320 Drills)

**Files:**
- Create: `tools/build_open_glossary.py`
- Create: `app/src/main/assets/seed/offline_glossary_v1.json` (~2,500–3,000 open-licensed Grade 6–12 & V-ACT lemmas with POS, IPA, Vietnamese gloss + license metadata)
- Create: `app/src/main/assets/seed/diagnostic_v1.json` (28 calibrated items: 16 grammar covering all 16 modules, 6 vocab B1–B2, 1 short 220-word passage with 6 reading Qs)
- Create: `app/src/main/assets/seed/grammar_v1.json` (all 16 micro-lessons, 3–4 rows of 6-column Trap Matrix per module, and 320 original V-ACT drill items — 20/module: 12 starter + 8 advanced across Word Choice, Error-ID, Closest Meaning with 4-option distractor explanations)
- Create: `app/src/main/assets/seed/manifest.json` (initial manifest listing completed packs)

**Interfaces:**
- Consumes: `LexiVactPackV1` & `tools/validate_seed.py` (Task 2).
- Produces: Validated seed packs loaded automatically by `SeedLoader`.

- [ ] **Step 1: Implement and run `tools/build_open_glossary.py` to produce `offline_glossary_v1.json`**

Fetch/filter open-licensed lexical data (e.g., open Wiktionary/Kaikki CC-BY-SA English–Vietnamese + IPA entries filtered to high-frequency Grade 6–12 & academic lemmas, targeting 2,500–3,000 clean entries with zero empty IPA/meaning fields and embedded license attribution).

- [ ] **Step 2: Author `diagnostic_v1.json` (28 items) and `grammar_v1.json` (16 micro-lessons + 320 original V-ACT drills)**

Every item must be 100% newly authored, include exact `moduleId`, `trapTag`, 4 options, valid `correctIndex`, and 4 distinct Vietnamese explanations (`optionExplanations[0..3]`).

- [ ] **Step 3: Validate all packs with `tools/validate_seed.py` and JVM `PackValidator` test**

Run:
```bash
python3 tools/validate_seed.py --seed-dir app/src/main/assets/seed --expect-glossary-min 2500 --expect-grammar-modules 16 --expect-grammar-questions-min 320
```
Expected: `OK: 0 errors` and all count assertions pass.

- [ ] **Step 4: Commit**

```bash
git add tools/build_open_glossary.py app/src/main/assets/seed/
git commit -m "content: add open-licensed glossary, 28-Q diagnostic, and 16 grammar modules (320 drills)"
```

---

### Task 15: 90-Day Curated SRS Vocabulary & Collocation Vault (~1,500 Entries)

**Files:**
- Create: `app/src/main/assets/seed/vocab_core_01.json` (~375 items: Education, Technology & AI)
- Create: `app/src/main/assets/seed/vocab_core_02.json` (~375 items: Environment & Climate, Health & Lifestyle)
- Create: `app/src/main/assets/seed/vocab_core_03.json` (~375 items: Society & Culture, Work & Economy)
- Create: `app/src/main/assets/seed/vocab_core_04.json` (~375 items: Science & Research, Communication & Media + Collocations, Phrasal Verbs, Synonyms/Antonyms, Confusable Words)
- Modify: `app/src/main/assets/seed/manifest.json`

**Interfaces:**
- Consumes: `LexiVactPackV1` & `tools/validate_seed.py` (Task 2).
- Produces: ~1,500 unique typed-SRS entries evenly stratified across `B1`, `B1+`, `B2`, `C1` covering all 8 V-ACT themes + 4 skill packs; every entry includes `word`, `pos`, `ipa`, `meaningVi`, `theme`, `cefrLevel`, `wordFamily`, `collocations`, `synonyms`, `antonyms`, `clozeSentence` (with `____`), `clozeAnswer`, `exampleVi`, and `spellingTrapNote`.

- [ ] **Step 1: Author `vocab_core_01.json` and `vocab_core_02.json` (~750 entries)**
- [ ] **Step 2: Author `vocab_core_03.json` and `vocab_core_04.json` (~750 entries) and register in `manifest.json`**
- [ ] **Step 3: Validate ~1,500 unique vocab items via `tools/validate_seed.py`**

Run:
```bash
python3 tools/validate_seed.py --seed-dir app/src/main/assets/seed --expect-vocab-min 1500
```
Expected: `OK: 0 errors` (verifying zero duplicate words/IDs, 100% valid `____` cloze blanks, non-empty IPA/meaning/theme/CEFR).

- [ ] **Step 4: Commit**

```bash
git add app/src/main/assets/seed/vocab_core_*.json app/src/main/assets/seed/manifest.json
git commit -m "content: add 1500 curated B1-C1 SRS vocabulary and collocation entries across 4 packs"
```

---

### Task 16: Reading Passages (30 V-ACT Passages) & Full Mock Exam Vault (8 V-ACT + 2 THPTQG Mocks)

**Files:**
- Create: `app/src/main/assets/seed/reading_vact_01.json` (10 passages: 8 B1–B1+ warm-up 220–260w + 2 B2 standard 320–355w)
- Create: `app/src/main/assets/seed/reading_vact_02.json` (10 B2 standard passages 320–355w, 7–8 Qs each)
- Create: `app/src/main/assets/seed/reading_vact_03.json` (10 B2–C1 challenging passages 320–355w with 30–45w complex sentences, 7–8 Qs each)
- Create: `app/src/main/assets/seed/mocks_vact_01.json` (V-ACT Mock #1–#4: 4 × 30 = 120 unique exam questions strictly following 5+5+5+7+8 blueprint)
- Create: `app/src/main/assets/seed/mocks_vact_02.json` (V-ACT Mock #5–#8: 4 × 30 = 120 unique exam questions strictly following 5+5+5+7+8 blueprint)
- Create: `app/src/main/assets/seed/thptqg_starter_v1.json` (2 full 40-Q QĐ 764 THPTQG mocks = 80 items + 4 targeted starter drills for Ad/Leaflet Cloze, Discourse Ordering, Clause Insertion, and 10-Q Reading)
- Modify: `app/src/main/assets/seed/manifest.json`

**Interfaces:**
- Consumes: `LexiVactPackV1` & `tools/validate_seed.py` (Task 2).
- Produces: Complete 90-day offline V-ACT reading & mock vault + Phase 2 THPTQG starter vault with verified evidence sentence indices and 0 overlap between drills and mock exams.

- [ ] **Step 1: Author `reading_vact_01..03.json` (30 original passages, ~225 questions spanning all 8 empirical V-ACT reading question types with `evidenceSentenceIdx`)**
- [ ] **Step 2: Author `mocks_vact_01..02.json` (8 full 30-Q V-ACT mocks = 240 unique items, exact 5–5–5–7–8 structure)**
- [ ] **Step 3: Author `thptqg_starter_v1.json` (2 full 40-Q QĐ 764 mocks = 80 unique items + 4 starter drills) and register all packs in `manifest.json`**
- [ ] **Step 4: Run full build-time content QA validation**

Run:
```bash
python3 tools/validate_seed.py --seed-dir app/src/main/assets/seed \
  --expect-glossary-min 2500 \
  --expect-grammar-modules 16 \
  --expect-grammar-questions-min 320 \
  --expect-vocab-min 1500 \
  --expect-vact-passages-min 30 \
  --expect-vact-mocks 8 \
  --expect-thpt-mocks 2
```
Expected: `OK: 0 errors` (zero duplicate IDs across entire seed directory, exact 30-Q 5+5+5+7+8 counts on all 8 V-ACT mocks, exact 40-Q counts on both THPTQG mocks, every reading question has valid `evidenceSentenceIdx` and 4-option explanations).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/assets/seed/
git commit -m "content: add 30 V-ACT reading passages, 8 V-ACT mocks, and 2 THPTQG starter mocks"
```

---

### Task 17: Seed Integration Verification, Signed Release APK Build & Export to Downloads

**Files:**
- Create: `app/src/test/java/com/lexivact/app/SeedAssetsIntegrityTest.kt` (reads real `app/src/main/assets/seed/` files through Kotlin `PackValidator` to guarantee 100% JVM/Kotlin deserialization parity with Python validator!)
- Create: `README.md` (concise project documentation: architecture, ARM64 build steps, seed validator command, APK install instructions)
- Modify: `app/build.gradle.kts` (configure release signing keystore generated locally outside git + R8 rules keeping `@Serializable` DTOs and Room entities)

**Interfaces:**
- Consumes: All code and seed assets from Tasks 1–16.
- Produces: Verified passing JVM test suite + signed, aligned release APK at `/storage/emulated/0/Download/LexiVACT-v1.0.apk`.

- [ ] **Step 1: Write `SeedAssetsIntegrityTest.kt` validating every real JSON asset in `app/src/main/assets/seed/` through `PackValidator`**
- [ ] **Step 2: Configure release signing & ProGuard/R8 keep rules for `kotlinx.serialization` and Room, and write concise `README.md`**
- [ ] **Step 3: Run full verification suite (Python validator + Gradle JVM tests + signed release APK build + `apksigner verify`)**

Run:
```bash
python3 tools/validate_seed.py --seed-dir app/src/main/assets/seed && \
JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew testDebugUnitTest assembleRelease --no-daemon && \
apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
```
Expected: `OK: 0 errors`, all JVM unit tests PASS, `BUILD SUCCESSFUL`, and `apksigner verify` outputs `Verifies`.

- [ ] **Step 4: Copy verified signed APK to Android Downloads folder**

Run:
```bash
cp app/build/outputs/apk/release/app-release.apk /storage/emulated/0/Download/LexiVACT-v1.0.apk && ls -lh /storage/emulated/0/Download/LexiVACT-v1.0.apk
```
Expected: File exists in `/storage/emulated/0/Download/LexiVACT-v1.0.apk` ready for 1-tap installation on Android.

- [ ] **Step 5: Final Commit**

```bash
git add app/src/test/java/com/lexivact/app/SeedAssetsIntegrityTest.kt app/build.gradle.kts app/proguard-rules.pro README.md
git commit -m "chore: add seed integration tests, release signing, and project docs"
```
