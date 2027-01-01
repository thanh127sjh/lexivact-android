# LexiVACT v1.0.2 — Analytics, Pomodoro, Periodic Re-Diagnostic & Home Screen Widget

- **Status:** Approved by user (Approach A, version `v1.0.2`, `versionCode = 3`)
- **Date:** 2027-01-01
- **Base Commit:** `f9a036c` (`main`)

## Intent & Goals

Strengthen 90-day exam discipline and weakness visibility for Grade 12 students preparing for V-ACT Đợt 1 and THPTQG 2027 without adding heavy dependencies or breaking existing v1.0.1 user data:

1. **90-Day Analytics & Heatmap (`AnalyticsScreen`):** Visualize daily study intensity across 91 days (`13 × 7`), per-question-type accuracy & pacing (seconds/question vs exam-room targets), top 5 recurring trap tags, and diagnostic progress snapshots.
2. **Pomodoro Timer & Automatic Study-Minute Tracking (`PomodoroSessionController`):** 25/5 and 50/10 focus cycles backed by `elapsedRealtime` timestamps, floating mini-bar above the bottom navigation bar, plus automatic session study-minute logging across Vocab, Grammar, Reading, and Mock exams with strict anti-double-counting when Pomodoro focus is running.
3. **Periodic Re-Diagnostic (`DiagnosticRetakeScreen`):** Retake the 28-question diagnostic at Week 4 / Week 8 (or anytime manually) with a Before/After comparison, persisting history in Room (`diagnostic_snapshots` via `MIGRATION_1_2`) without downgrading or erasing already-mastered (`mastered = true`) grammar modules.
4. **Android Home Screen AppWidget (`LexiVactWidgetProvider`):** Lightweight `RemoteViews` (`4×2`, DayNight palette) displaying streak, today's minutes, V-ACT / THPTQG countdowns, due SRS cards, and active error count.

## Non-Goals & Anti-Goals

- Out of scope for v1.0.2: Custom Drill Mixer, Gemini Vision OCR, Flashcard Hands-free TTS, and Phase 2 THPTQG expanded pack (deferred to separate releases).
- Never use destructive Room migration (`fallbackToDestructiveMigration`).
- Never double-count study minutes while Pomodoro focus is running.
- Never overwrite `mastered = true`, `practiceCorrect`, or `practiceTotal` during a diagnostic retake.
- Never add background Foreground Services or unsolicited network calls.

## Technical Approach (Approach A — Selected)

- Keep **4 bottom navigation tabs** (`Hôm nay`, `Lộ trình`, `Thi thử`, `Kho & AI`); expose `analytics` and `diagnostic_retake` routes plus `PomodoroBottomSheet` and `MiniPomodoroFloatingBar`.
- Bump Room schema `version = 1 → 2` with explicit `MIGRATION_1_2` (`CREATE TABLE IF NOT EXISTS diagnostic_snapshots` + index on `takenAtEpochMs`).
- Extend `FullBackupV1` with `diagnosticSnapshots: List<DiagnosticSnapshotEntity> = emptyList()` so v1.0.x backups remain 100% compatible.
- Build the home-screen widget with pure Android `AppWidgetProvider` + `RemoteViews` (zero extra dependencies, API 26–35 compatible).
- Bump `versionCode = 3`, `versionName = "1.0.2"`, keeping `applicationId = "com.lexivact.app"` and the same release signing keystore for seamless in-place upgrades.

## Verification Plan

- Seed validation: `tools/validate_seed.py` (`0 errors`).
- Unit tests: `StudyAnalyticsEngineTest`, `PomodoroSessionControllerTest`, `DatabaseMigrationTest`, updated `BackupManagerTest` & `StudyRepositoryTest`, plus full existing suite (`testDebugUnitTest`).
- Signed release APK build with R8 (`assembleRelease`), `apksigner verify --verbose`, exported to `/storage/emulated/0/Download/LexiVACT-v1.0.2.apk`.
