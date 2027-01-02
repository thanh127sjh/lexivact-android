# LexiVACT v1.1.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver all 11 remaining exam-prep features from Groups 1, 3, and 4 on top of `v1.0.2` (`09e725b`) and ship signed release `v1.1.0` (`versionCode = 4`).

**Architecture:** Keep the zero-Hilt `AppContainer` + Room + pure-JVM `StudyPersistencePort` architecture so all new domain logic, migrations, exports, and Gemini Vision/Interactions API protocols remain 100% unit-testable on JVM. Decompose new UI surfaces into focused companion files (`CustomDrillMixerScreen.kt`, `VocabStudyModes.kt`, `VocabEditorDialog.kt`, `PdfExportGenerator.kt`, `StudyExportFormatter.kt`, `ImageCompressionHelper.kt`) while extending existing screens cleanly.

**Tech Stack:** Kotlin 2.1.0, Jetpack Compose Material 3, Room 2.6.1 (schema `2 → 3`), OkHttp 4.12.0, Kotlinx Serialization 1.7.3, Android `TextToSpeech`, Android `PdfDocument`, Android `FileProvider`, JUnit 4 + Coroutines Test, Python 3 `validate_seed.py`.

**Spec:** `docs/superpowers/specs/2027-01-02-lexivact-v1-1-0-complete-features-design.md`

## Global Constraints

- App version: `versionCode = 4`, `versionName = "1.1.0"`, `applicationId = "com.lexivact.app"`, `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`.
- Zero new third-party Gradle dependencies (no ML Kit, no Play Services, no external PDF/image libs).
- Non-destructive Room migration `MIGRATION_2_3` only (no `fallbackToDestructiveMigration`); column names/types/defaults must match KSP-generated `LexiVactDatabase_Impl.java` verbatim.
- `FullBackupV1` must remain 100% backward-compatible with `v1.0.x` JSON backups (all new fields carry defaults).
- Never delete or commit `local.properties`, `/data/user/0/com.agy/files/.android/lexivact-release.jks`, or untracked `graphify-out/`.
- Offline-first discipline: zero unsolicited/background network calls; all Gemini calls strictly require explicit user tap + user-supplied BYOK key; all error messages must redact the API key.
- THPTQG QĐ 764 exam blueprint: 40 questions = `6 THPT_AD_CLOZE` + `6 THPT_LEAFLET_CLOZE` + `5 THPT_ORDERING` + `5 THPT_CLAUSE_INSERT` + `18 THPT_READING` (2 passages split `8 + 10`), zero isolated pronunciation/stress questions, 4 non-blank options & 4 Vietnamese explanations per question, valid `evidenceSentenceIdx`.
- Build & test environment on Android ARM64: run Gradle with `JAVA_HOME=/data/user/0/com.agy/files/usr/lib/jvm/java-17-openjdk ./gradlew ... --no-daemon`.

## Review Focus

1. **Upgrading from `v1.0.2` (`schemaVersion 2`, `seedVersion 1`) to `v1.1.0` (`schemaVersion 3`, `seedVersion 2`):** `MIGRATION_2_3` must preserve every existing table/row, and `SeedLoader` must upsert the 5 new THPTQG packs without touching existing SRS states, user-edited (`CUSTOM`) vocab, or `mastered = true` grammar modules. (Pinned in Task 1 & Task 4 tests.)
2. **Restoring a `v1.0.1` / `v1.0.2` backup JSON into `v1.1.0`:** JSON lacking `lastBackupEpochMs`, `backupReminderDismissedUntilEpochDay`, and `readingHighlights` must deserialize cleanly via defaults without throwing `SerializationException`. (Pinned in Task 1 `BackupManagerTest`.)
3. **Transient Keystore lock (`ProviderException`) vs corrupted ciphertext (`AEADBadTagException`):** `SecureKeyStore.loadApiKey()` must keep stored ciphertext intact on `ProviderException` and only call `clearApiKey()` on unrecoverable crypto/base64 corruption. (Pinned in Task 2 `SecureKeyStoreTest`.)
4. **Gemini Vision / Interactions API oversized image, empty/blocked response, or API key leak in HTTP error:** `ImageCompressionHelper` must downsample large images; `GeminiTutorClient` must handle both `steps[].content` and `outputs[]`, reject empty/missing cloze vocab, and redact `apiKey` from all returned errors. (Pinned in Task 2 `GeminiTutorClientTest`.)
5. **Custom Drill Mixer leaking mock/diagnostic questions or requesting more questions than available:** `StudyRepository.buildCustomMixedDrill` must strictly exclude `MOCK`/`DIAGNOSTIC`/mock-exam question IDs and gracefully return all matching items up to `count` (never crashing on empty or small pools). (Pinned in Task 5 `StudyRepositoryTest`.)

---

### Task 1: Room Migration `2 → 3`, `ReadingHighlightEntity`, Weekly Backup State & Backward-Compat `FullBackupV1`

**Files:**
- Modify: `app/src/main/java/com/lexivact/app/data/local/Entities.kt`
- Modify: `app/src/main/java/com/lexivact/app/data/local/Daos.kt`
- Modify: `app/src/main/java/com/lexivact/app/data/local/LexiVactDatabase.kt`
- Modify: `app/src/main/java/com/lexivact/app/data/local/BackupManager.kt`
- Modify: `app/src/main/java/com/lexivact/app/data/repository/StudyRepository.kt`
- Modify: `app/src/test/java/com/lexivact/app/data/local/DatabaseMigrationTest.kt`
- Modify: `app/src/test/java/com/lexivact/app/data/local/BackupManagerTest.kt`
- Modify: `app/src/test/java/com/lexivact/app/data/repository/StudyRepositoryTest.kt`
- Modify: `app/src/test/java/com/lexivact/app/SeedAssetsIntegrityTest.kt`

**Interfaces:**
- Produces:
  - `UserProfileEntity.lastBackupEpochMs: Long = 0L`, `UserProfileEntity.backupReminderDismissedUntilEpochDay: Long = 0L`
  - `ReadingHighlightEntity(passageId: String, tokenKeysJson: String = "[]", updatedAtEpochMs: Long = 0L)`
  - `ReadingHighlightDao`, `LexiVactDatabase.MIGRATION_2_3`, `FullBackupV1.readingHighlights: List<ReadingHighlightEntity> = emptyList()`
  - `StudyPersistencePort` methods: `deleteVocabById`, `deleteSrsByVocabId`, `observeReadingHighlight`, `getReadingHighlight`, `getAllReadingHighlights`, `upsertReadingHighlights`, `deleteReadingHighlightByPassageId`
  - `StudyRepository` methods: `observePassageHighlights(passageId)`, `togglePassageHighlight(passageId, tokenKey)`, `clearPassageHighlights(passageId)`, `recordBackupExported()`, `dismissBackupReminderForDays(days: Int = 7)`
  - `DashboardState.showWeeklyBackupReminder: Boolean`, `DashboardState.daysSinceLastBackup: Int?`

- [ ] **Step 1: Add failing unit tests for `MIGRATION_2_3`, `FullBackupV1` backward compatibility with `v1.0.x` JSON + `readingHighlights` round-trip, highlight toggle/clear persistence, and 7-day backup reminder logic.**
- [ ] **Step 2: Run `./gradlew testDebugUnitTest --tests "*.DatabaseMigrationTest" --tests "*.BackupManagerTest" --no-daemon` and confirm FAIL.**
- [ ] **Step 3: Implement `UserProfileEntity` fields, `ReadingHighlightEntity`, `ReadingHighlightDao`, `LexiVactDatabase` `version = 3` + `MIGRATION_2_3`, `FullBackupV1` extension, and `StudyRepository` highlight + weekly backup methods (updating `InMemorySeedPersistencePort` & `StudyRepositoryTest` fakes).**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest --no-daemon` and inspect KSP-generated `LexiVactDatabase_Impl.java` to verify exact column/default parity with `MIGRATION_2_3`. Expected: PASS.**
- [ ] **Step 5: Commit Task 1.**

---

### Task 2: `SecureKeyStore` Transient Error Protection + `GeminiTutorClient` Vision Multimodal, Model Presets & Interactions API

**Files:**
- Modify: `app/src/main/java/com/lexivact/app/data/local/SecureKeyStore.kt`
- Modify: `app/src/main/java/com/lexivact/app/data/remote/GeminiTutorClient.kt`
- Create: `app/src/main/java/com/lexivact/app/service/ImageCompressionHelper.kt`
- Modify: `app/src/main/java/com/lexivact/app/LexiVactApp.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/xml/file_paths.xml`
- Create: `app/src/test/java/com/lexivact/app/data/local/SecureKeyStoreTest.kt`
- Modify: `app/src/test/java/com/lexivact/app/data/remote/GeminiTutorClientTest.kt`

**Interfaces:**
- Produces:
  - `enum class GeminiApiMode { GENERATE_CONTENT, INTERACTIONS }`
  - `data class GeminiModelPreset(val id: String, val labelVi: String, val descriptionVi: String)`
  - `GeminiTutorClient.SUGGESTED_MODELS: List<GeminiModelPreset>`
  - `SecureKeyStore.shouldClearOnDecryptError(throwable: Throwable): Boolean` (internal/public static helper)
  - `SecureKeyStore.loadGeminiApiMode(): GeminiApiMode`, `SecureKeyStore.saveGeminiApiMode(mode: GeminiApiMode)`
  - `@Serializable data class ExamImageAnalysis(val transcribedExcerpt: String = "", val explanationVi: String, val keyTakeawayVi: String = "", val extractedVocab: List<VocabSeedDto> = emptyList())`
  - `GeminiTutorClient.analyzeExamImage(apiKey: String, imageBase64: String, mimeType: String = "image/jpeg", userNote: String = ""): Result<ExamImageAnalysis>`
  - `ImageCompressionHelper.compressUriToBase64Jpeg(context: Context, uri: Uri, maxDimensionPx: Int = 1600, maxBytes: Int = 1_200_000): Result<CompressedExamImage>`
  - `FileProvider` authority `${applicationId}.fileprovider` with `camera_scans` cache path.

- [ ] **Step 1: Write unit tests in `SecureKeyStoreTest` (testing `ProviderException` returns `false`, `AEADBadTagException`/`BadPaddingException`/`IllegalArgumentException`/`UnrecoverableKeyException` returns `true`) and `GeminiTutorClientTest` (testing `INTERACTIONS` endpoint URL, request payload format for text & image, `steps[].content` + `outputs[]` response parsing, `analyzeExamImage` validation + API key redaction).**
- [ ] **Step 2: Run targeted tests and verify FAIL.**
- [ ] **Step 3: Implement `SecureKeyStore` fixes + API mode prefs, `GeminiTutorClient` Interactions API + `analyzeExamImage` + `SUGGESTED_MODELS`, `ImageCompressionHelper`, `AppContainer` wiring (`apiModeProvider`), and `FileProvider` manifest/xml.**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest --tests "*.SecureKeyStoreTest" --tests "*.GeminiTutorClientTest" --no-daemon`. Expected: PASS.**
- [ ] **Step 5: Commit Task 2.**

---

### Task 3: Phase 2 THPTQG 2027 Full Mock Exams (+6 Full 40-Question Mocks: `mocks_thptqg_01..03.json`)

**Files:**
- Create: `app/src/main/assets/seed/mocks_thptqg_01.json` (THPTQG Mock 3 & Mock 4 — 80 Qs, 10 passages)
- Create: `app/src/main/assets/seed/mocks_thptqg_02.json` (THPTQG Mock 5 & Mock 6 — 80 Qs, 10 passages)
- Create: `app/src/main/assets/seed/mocks_thptqg_03.json` (THPTQG Mock 7 & Mock 8 — 80 Qs, 10 passages)

**Interfaces:**
- Follows `PackSchemaV1.kt` & `tools/validate_seed.py` exact schema (`schemaVersion = 1`, `phase = "THPTQG"`, `durationMinutes = 50`).
- Unique IDs with prefix `tm3_..tm8_` so zero collisions with existing `tm1_`/`tm2_` in `thptqg_starter_v1.json`.
- Each mock strictly obeys QĐ 764 blueprint: `6 THPT_AD_CLOZE` + `6 THPT_LEAFLET_CLOZE` + `5 THPT_ORDERING` + `5 THPT_CLAUSE_INSERT` + `18 THPT_READING` (2 passages of 8 and 10 questions), `difficulty = "MOCK"`, 4 non-blank options & 4 Vietnamese explanations, valid `evidenceSentenceIdx`.

- [ ] **Step 1: Author `mocks_thptqg_01.json` (Mocks 3 & 4), `mocks_thptqg_02.json` (Mocks 5 & 6), and `mocks_thptqg_03.json` (Mocks 7 & 8) with rich, original, grade-12 academic content across diverse topics.**
- [ ] **Step 2: Validate each pack JSON directly via Python validator check (strict schema + mock blueprint 6/6/5/5/18 + 8/10 reading split + valid `evidenceSentenceIdx`).**
- [ ] **Step 3: Commit Task 3 (temporary pre-manifest commit or together with Task 4 manifest update).**

---

### Task 4: Phase 2 THPTQG Dedicated Reading Passages (+16 Passages = 144 Qs), `manifest.json` (`seedVersion = 2`) & Seed Validator Updates

**Files:**
- Create: `app/src/main/assets/seed/reading_thptqg_01.json` (8 standalone THPTQG passages × 8 questions = 64 questions, `tr_p01..tr_p08`)
- Create: `app/src/main/assets/seed/reading_thptqg_02.json` (8 standalone THPTQG passages × 10 questions = 80 questions, `tr_p09..tr_p16`)
- Modify: `app/src/main/assets/seed/manifest.json` (bump `seedVersion = 2`, register all 5 new packs with exact SHA-256 hashes)
- Modify: `tools/validate_seed.py` (add `standalone_thpt_passages` stat + `--expect-thpt-passages-min` CLI option)
- Modify: `app/src/test/java/com/lexivact/app/SeedAssetsIntegrityTest.kt` (update counts: `16` mocks, `17` standalone THPTQG passages, `154` `THPT_READING` standalone Qs, plus test upgrade `seedVersion 1 → 2` preserves user progress!)

**Interfaces:**
- Produces: Complete `seedVersion = 2` offline vault: 8 V-ACT mocks + 8 THPTQG mocks (16 total), 30 standalone V-ACT passages + 17 standalone THPTQG passages (47 total standalone passages), 1536 vocab, 16 grammar modules, 2980 glossary entries.

- [ ] **Step 1: Author `reading_thptqg_01.json` (8×8 Qs) and `reading_thptqg_02.json` (8×10 Qs) with authentic QĐ 764 question stems and verified `evidenceSentenceIdx`.**
- [ ] **Step 2: Update `manifest.json` (`seedVersion = 2` + SHA-256 hashes for all 5 new packs) and `tools/validate_seed.py`.**
- [ ] **Step 3: Run `python3 tools/validate_seed.py --seed-dir app/src/main/assets/seed --expect-glossary-min 2500 --expect-grammar-modules 16 --expect-grammar-questions-min 320 --expect-vocab-min 1500 --expect-vact-passages-min 30 --expect-vact-mocks 8 --expect-thpt-mocks 8 --expect-thpt-passages-min 17` and confirm `OK: 0 errors`.**
- [ ] **Step 4: Update `SeedAssetsIntegrityTest.kt` and run `./gradlew testDebugUnitTest --tests "*.SeedAssetsIntegrityTest" --no-daemon`. Expected: PASS.**
- [ ] **Step 5: Commit Tasks 3 & 4.**

---

### Task 5: Custom Drill Mixer (Repository Engine + Mixer Screen + Runner Integration)

**Files:**
- Modify: `app/src/main/java/com/lexivact/app/data/repository/StudyRepository.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/drill/CustomDrillMixerScreen.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/grammar/GrammarAndDrillScreens.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/home/HomeDashboardScreen.kt`
- Modify: `app/src/test/java/com/lexivact/app/data/repository/StudyRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `enum class CustomDrillFilter { ALL, MISTAKES_ONLY, UNSEEN_FIRST }`
  - `StudyRepository.getStandaloneQuestionCountsAllTypes(): Map<QuestionType, Int>`
  - `StudyRepository.buildCustomMixedDrill(types: Set<QuestionType>, count: Int, filter: CustomDrillFilter, seed: Long = todayEpochDayProvider()): List<QuestionEntity>`
  - Routes `LexiVactRoutes.CUSTOM_DRILL_MIXER` and `LexiVactRoutes.customDrillRunner(typesCsv, count, filter)`
  - `QuestionDrillScreen` accepts optional `customTypesCsv: String? = null`, `customCount: Int = 10`, `customFilter: String = CustomDrillFilter.ALL.name` (or dedicated route handler reusing `QuestionDrillScreen`).

- [ ] **Step 1: Add unit tests in `StudyRepositoryTest` verifying `buildCustomMixedDrill` balances multiple selected types, filters `MISTAKES_ONLY` and `UNSEEN_FIRST`, excludes mock/diagnostic questions, and clamps gracefully when fewer than `count` exist.**
- [ ] **Step 2: Run targeted tests and verify FAIL.**
- [ ] **Step 3: Implement `StudyRepository` mixer methods, `CustomDrillMixerScreen` (presets + multi-select type chips with counts + count chips 5/10/15/20 + source filter + start CTA), wire into `QuestionDrillScreen`, `GrammarRoadmapScreen`, `HomeDashboardScreen`, and `LexiVactNavHost`.**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest --no-daemon`. Expected: PASS.**
- [ ] **Step 5: Commit Task 5.**

---

### Task 6: Vocab Quick Flashcard Flip & Hands-Free Passive TTS Modes

**Files:**
- Modify: `app/src/main/java/com/lexivact/app/service/OfflineTtsManager.kt`
- Modify: `app/src/main/java/com/lexivact/app/data/repository/StudyRepository.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/vocab/VocabStudyModes.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/vocab/VocabTypingScreen.kt`
- Modify: `app/src/test/java/com/lexivact/app/data/repository/StudyRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `OfflineTtsManager.vietnameseAvailable: StateFlow<Boolean>`
  - `OfflineTtsManager.speakAndAwait(text: String, locale: Locale = Locale.US, rate: Float = 1.0f): Boolean`
  - `OfflineTtsManager.stop()`
  - `StudyRepository.submitFlashcardReview(vocabId: String, quality: Int): VocabReviewOutcome`
  - `StudyRepository.recordPassiveListeningCard(vocabId: String)` (updates daily study log + streak safely without lowering SM-2 ease/interval)
  - `enum class VocabStudyMode { DEEP_TYPING, QUICK_FLASHCARD, HANDS_FREE_TTS }`

- [ ] **Step 1: Add unit tests in `StudyRepositoryTest` for `submitFlashcardReview` (SM-2 progression + daily block/streak updates) and `recordPassiveListeningCard` (streak/log update without mutating SM-2 card ease/interval).**
- [ ] **Step 2: Run targeted tests and verify FAIL.**
- [ ] **Step 3: Enhance `OfflineTtsManager` with `UtteranceProgressListener`, `speakAndAwait`, Vietnamese voice availability detection, and `stop()`; implement `VocabStudyModes.kt` (Flashcard flip UI + Hands-free auto-player with `FLAG_KEEP_SCREEN_ON`, speed/repeat/play-pause/skip, clean lifecycle stop) and wire the 3-mode segmented switcher into `VocabTypingScreen.kt`.**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest --no-daemon`. Expected: PASS.**
- [ ] **Step 5: Commit Task 6.**

---

### Task 7: Reading Studio Persistent Keyword Highlights, Pacing Timer & `BackHandler`

**Files:**
- Modify: `app/src/main/java/com/lexivact/app/ui/reading/ReadingStudioScreen.kt`
- Modify: `app/src/test/java/com/lexivact/app/ui/reading/ReadingStudioHelpersTest.kt`

**Interfaces:**
- Consumes: `StudyRepository.observePassageHighlights`, `togglePassageHighlight`, `clearPassageHighlights` (Task 1).
- Produces:
  - Pure testable pacing helpers: `enum class ReadingTimerAlertLevel { NORMAL, WARNING, OVERRUN }`, `computeReadingTimerAlert(elapsedSeconds: Int, targetMinutes: Int): ReadingTimerAlertLevel`, `formatReadingTimerLabel(elapsedSeconds: Int, targetMinutes: Int): String`
  - `ReadingStudioScreen` `Tra từ ↔ Tô sáng` toggle + clear highlights button + persistent amber token highlights + configurable 8/10/12-min pacing timer chip + `BackHandler(enabled = showPassagePicker && passage != null)`.

- [ ] **Step 1: Add unit tests in `ReadingStudioHelpersTest` for `computeReadingTimerAlert` (normal, <= 2 min warning, overrun) and `formatReadingTimerLabel`.**
- [ ] **Step 2: Run targeted tests and verify FAIL.**
- [ ] **Step 3: Implement highlight mode toggle, persistent highlight rendering across both modes, pacing timer bar (pausing during picker/summary), and `BackHandler` in `ReadingStudioScreen.kt`.**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest --tests "*.ReadingStudioHelpersTest" --no-daemon`. Expected: PASS.**
- [ ] **Step 5: Commit Task 7.**

---

### Task 8: Manual Vocab CRUD, Gemini Vision Scanner UI, Model Chips/Interactions API, CSV/PDF Exports, Weekly Backup Banner & `BackHandler` Quick Wins

**Files:**
- Modify: `app/src/main/java/com/lexivact/app/data/repository/StudyRepository.kt`
- Create: `app/src/main/java/com/lexivact/app/domain/io/StudyExportFormatter.kt`
- Create: `app/src/main/java/com/lexivact/app/service/PdfExportGenerator.kt`
- Create: `app/src/main/java/com/lexivact/app/ui/library/VocabEditorDialog.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/library/LibraryAndAiScreen.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/home/HomeDashboardScreen.kt`
- Modify: `app/src/main/java/com/lexivact/app/ui/navigation/LexiVactNavHost.kt`
- Create: `app/src/test/java/com/lexivact/app/domain/io/StudyExportFormatterTest.kt`
- Modify: `app/src/test/java/com/lexivact/app/data/repository/StudyRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1 (`recordBackupExported`, `dismissBackupReminderForDays`, `showWeeklyBackupReminder`), Task 2 (`analyzeExamImage`, `SUGGESTED_MODELS`, `GeminiApiMode`, `ImageCompressionHelper`).
- Produces:
  - `data class ManualVocabInput(...)`
  - `StudyRepository.saveManualVocab(input: ManualVocabInput): Result<VocabItemEntity>`, `StudyRepository.deleteVocabItem(vocabId: String): Boolean`
  - `StudyRepository.getWeakVocabForExport(minLapses: Int = 2): List<WeakVocabExportRow>`, `StudyRepository.getUnresolvedErrorsForExport(): List<UnresolvedErrorExportRow>`
  - `StudyExportFormatter.formatWeakVocabCsv(...)`, `formatUnresolvedErrorsCsv(...)`, `buildWeakVocabPrintSections(...)`, `buildUnresolvedErrorsPrintSections(...)`
  - `PdfExportGenerator.writeSectionsToOutputStream(title: String, subtitle: String, sections: List<PdfPrintSection>, outputStream: OutputStream)`
  - `LibraryAndAiScreen` initial tab argument (so Home's "Sao lưu ngay" jumps straight to `LibraryTab.IMPORT_BACKUP`), `+ Thêm từ` + Edit/Delete on Vocab items, Gemini Vision photo scanner card + suggested model chips + Interactions API toggle, targeted CSV/PDF export cards, and `BackHandler` inside `InlineAiDrillRunner`.

- [ ] **Step 1: Write unit tests in `StudyExportFormatterTest` (CSV escaping, weak-vocab filtering, error export formatting, print section generation) and `StudyRepositoryTest` (manual vocab create/edit promoting `SEED → CUSTOM`, auto-cloze fallback, delete vocab + SRS state, weak-vocab & unresolved-error export queries).**
- [ ] **Step 2: Run targeted tests and verify FAIL.**
- [ ] **Step 3: Implement `StudyRepository` CRUD/export queries, `StudyExportFormatter`, `PdfExportGenerator`, `VocabEditorDialog`, `LibraryAndAiScreen` updates (Vocab CRUD, Vision scanner with Camera/Gallery, model chips + API mode chips, targeted CSV/PDF SAF exports, `recordBackupExported`, `BackHandler`), and Home weekly backup banner + nav deep-link.**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest --no-daemon`. Expected: PASS.**
- [ ] **Step 5: Commit Task 8.**

---

### Task 9: Version Bump `v1.1.0`, `README.md` Sync, Full Verification, Signed Release APK & GitHub Release

**Files:**
- Modify: `app/build.gradle.kts` (`versionCode = 4`, `versionName = "1.1.0"`)
- Modify: `app/src/main/java/com/lexivact/app/data/local/BackupManager.kt` / `LibraryAndAiScreen.kt` (pass `BuildConfig.VERSION_NAME` when exporting `FullBackupV1`)
- Modify: `README.md` (document `v1.1.0` features, seed counts, Room v3, APK verification)

- [ ] **Step 1: Bump `versionCode = 4`, `versionName = "1.1.0"`, wire `BuildConfig.VERSION_NAME` into backup export, and update `README.md`.**
- [ ] **Step 2: Run seed validator (`tools/validate_seed.py`), full unit test suite (`./gradlew testDebugUnitTest --no-daemon`), and release build (`./gradlew assembleRelease --no-daemon`).**
- [ ] **Step 3: Verify KSP-generated `LexiVactDatabase_Impl.java` matches `MIGRATION_2_3` column-for-column.**
- [ ] **Step 4: Verify signed APK with `apksigner verify --verbose`, copy to `/storage/emulated/0/Download/LexiVACT-v1.1.0.apk`, compute SHA-256.**
- [ ] **Step 5: Commit, push `main`, tag `v1.1.0`, and publish GitHub Release `v1.1.0` with `LexiVACT-v1.1.0.apk` attached.**
