# LexiVACT v1.1.0 — Complete Exam-Prep Feature Suite Design

- **Status:** Approved by user (`v1.1.0`, `versionCode = 4`)
- **Date:** 2027-01-02
- **Base Commit:** `09e725b` (`main`, `v1.0.2`)

## Intent & Goals

Deliver all remaining high-impact Grade 12 V-ACT Đợt 1 + THPTQG 2027 exam-prep features not yet shipped in `v1.0.2` (Group 2 — Analytics/Heatmap, Pomodoro, Periodic Re-Diagnostic, and AppWidget — already shipped in `v1.0.2`), while preserving LexiVACT's offline-first core, lightweight APK footprint, zero-data-loss upgrade path, and strict Android security hygiene:

1. **Custom Drill Mixer (Group 1):** Practice any chosen combination of question types independently of grammar modules (e.g., 10 `VACT_ERROR_ID` or 10 `VACT_CLOSEST_MEANING`), with count selector (`5 / 10 / 15 / 20`) and pool filter (`ALL`, `MISTAKES_ONLY`, `UNSEEN_FIRST`), feeding straight into the existing 4-option explanation & Error Log 1-3-7 runner.
2. **Paper Exam Photo Scanner via Gemini Vision (Group 1):** Capture a photo via Android Camera (`FileProvider` + `TakePicture`, no `CAMERA` permission required) or pick an image from device gallery, downsample & compress to JPEG (`<= 1.2 MB`), send multimodal payload via existing BYOK Gemini API key, display Vietnamese step-by-step explanation & takeaway, and allow 1-tap checkbox import of extracted vocabulary into SRS.
3. **Full Phase 2 THPTQG 2027 Content Vault (`seedVersion = 2`, Group 1):** Expand bundled offline assets by **+6 complete 40-question THPTQG QĐ 764 mock exams** (bringing total THPTQG mocks from 2 to **8**, total mocks to **16**) and **+16 dedicated standalone THPTQG reading passages** (8 passages × 8 questions + 8 passages × 10 questions = **144** standalone THPTQG reading questions), all validated by `tools/validate_seed.py` and Kotlin `PackValidator` with zero mock/diagnostic overlap.
4. **Quick Flashcard Flip & Hands-Free Passive TTS Modes (Group 1):** Extend Vocab Study (`VocabTypingScreen`) with a 3-mode selector sharing the daily SRS queue: **Gõ sâu** (existing default), **Lật thẻ nhanh (Flashcard)** with 4-level SM-2 grading, and **Nghe thụ động (Hands-free TTS)** with automated sequential playback, speed/repeat controls, safe Vietnamese-voice detection fallback, and wake-lock (`FLAG_KEEP_SCREEN_ON`) strictly while playing.
5. **Manual Vocab CRUD (Group 3):** Add `+ Thêm từ`, Edit, and Delete flows in the Vocab Library tab (`LibraryAndAiScreen`), validating cloze placeholders and promoting edited `SEED` items to `CUSTOM` so future seed updates never overwrite personal edits.
6. **Reading Keyword Highlights & Pacing Timer (Group 3):** Add a `Tra từ ↔ Tô sáng` mode toggle in `ReadingStudioScreen` to highlight/unhighlight individual words persistently per passage (`reading_highlights` Room table), plus a configurable target timer (`8 / 10 / 12 min`) with amber/red overrun warnings.
7. **Targeted Weak-Vocab & Unresolved-Error Exports (CSV & Printable A4 PDF, Group 3):** Export leech vocabulary (`lapses >= 2`) and unresolved Error Log items separately to `.csv` and Unicode Vietnamese printable A4 `.pdf` via Android's built-in `PdfDocument` (100% offline, zero external dependencies).
8. **Technical & UX Quick Wins (Group 4):**
   - System `BackHandler` for in-screen overlays (`showPassagePicker`, `InlineAiDrillRunner`, and new dialogs/modes).
   - `SecureKeyStore` exception separation: never call `clearApiKey()` on transient `ProviderException`/Keystore unavailability; clear only on genuine ciphertext/key corruption (`AEADBadTagException`, `BadPaddingException`, `IllegalBlockSizeException`, `InvalidKeyException`, `InvalidAlgorithmParameterException`, `UnrecoverableKeyException`, malformed Base64).
   - Weekly Backup Reminder: persist `lastBackupEpochMs` and `backupReminderDismissedUntilEpochDay` on `user_profile`; show a dismissible Home reminder banner after 7 days without a `FullBackupV1` export with direct jump to the Backup tab.
   - Gemini Model Presets & Interactions API support: quick-select model chips (default `gemini-3.5-flash-lite`) alongside custom model input, plus endpoint mode toggle (`generateContent` default vs **Interactions API** `POST /v1beta/interactions`).

## Non-Goals & Anti-Goals

- Do not bundle Google Play Services / ML Kit offline OCR (avoids +10–15 MB APK bloat and GMS dependency; approved approach uses Gemini Vision directly).
- Never use destructive Room migration (`fallbackToDestructiveMigration`).
- Never send unsolicited or background Gemini requests; all AI text/image calls run strictly on explicit user tap with a user-supplied BYOK key.
- Never overwrite user edits or SRS progress when bumping `seedVersion` from `1 → 2` or restoring `v1.0.x` `FullBackupV1` files.
- Never emit isolated pronunciation/stress questions in THPTQG or V-ACT content packs.

## Approaches Considered

1. **Selected — Direct Gemini Vision + Native Android PDF + Additive Room `2 → 3` + Bundled `seedVersion = 2`:** Keeps APK compact (~3.5–4 MB even with 384 new THPTQG questions), 0 new Gradle dependencies, 100% offline core except explicit BYOK AI actions, seamless in-place upgrade from `v1.0.2`.
2. **Rejected — Bundled ML Kit On-Device OCR + External PDF Library (iText/PDFBox):** Adds 15+ MB to APK, introduces Play Services runtime requirements, and still requires AI to explain paper exam mistakes.
3. **Rejected — External Downloadable THPTQG Expansion Pack Only:** Forces manual file hunting after V-ACT Đợt 1 instead of providing an offline-ready Phase 2 vault immediately inside `v1.1.0`.

## Key Architecture & Data Changes

- **Room Schema `2 → 3` (`MIGRATION_2_3`):**
  - `ALTER TABLE user_profile ADD COLUMN lastBackupEpochMs INTEGER NOT NULL DEFAULT 0`
  - `ALTER TABLE user_profile ADD COLUMN backupReminderDismissedUntilEpochDay INTEGER NOT NULL DEFAULT 0`
  - `CREATE TABLE IF NOT EXISTS reading_highlights (passageId TEXT NOT NULL PRIMARY KEY, tokenKeysJson TEXT NOT NULL, updatedAtEpochMs INTEGER NOT NULL)`
- **Backward-Compatible `FullBackupV1`:** Add `readingHighlights: List<ReadingHighlightEntity> = emptyList()` with default value so `v1.0.x` JSON backups deserialize and restore cleanly.
- **Seed Version `1 → 2`:** Add 5 new validated pack JSON files (`mocks_thptqg_01.json`, `mocks_thptqg_02.json`, `mocks_thptqg_03.json`, `reading_thptqg_01.json`, `reading_thptqg_02.json`) to `app/src/main/assets/seed/manifest.json` with SHA-256 hashes.
- **App Versioning:** `versionCode = 4`, `versionName = "1.1.0"`, same `applicationId = "com.lexivact.app"` and release signing keystore.

## Verification Plan

- `python3 tools/validate_seed.py --seed-dir app/src/main/assets/seed --expect-glossary-min 2500 --expect-grammar-modules 16 --expect-grammar-questions-min 320 --expect-vocab-min 1500 --expect-vact-passages-min 30 --expect-vact-mocks 8 --expect-thpt-mocks 8 --expect-thpt-passages-min 17` → `0 errors`.
- Unit tests (`./gradlew testDebugUnitTest --no-daemon`): new tests for `MIGRATION_2_3`, `SecureKeyStore` error classification, `GeminiTutorClient` Vision + Interactions API, `StudyRepository` Custom Mixer / Vocab CRUD / Highlights / Weekly Backup / Export queries, `StudyExportFormatter`, and updated `SeedAssetsIntegrityTest` & `BackupManagerTest`.
- Signed release APK (`./gradlew assembleRelease --no-daemon`), KSP schema verification against `MIGRATION_2_3`, `apksigner verify --verbose`, exported to `/storage/emulated/0/Download/LexiVACT-v1.1.0.apk`, pushed to GitHub `main` + tag/Release `v1.1.0`.
