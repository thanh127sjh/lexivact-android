package com.lexivact.app.data.local

import com.lexivact.app.domain.diagnostic.CefrStartBand
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.diagnostic.ReadingStartTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    private val manager = BackupManager()

    @Test
    fun fullBackupRoundTripsLosslessly() {
        val original = FullBackupV1(
            backupSchemaVersion = BackupManager.SUPPORTED_BACKUP_SCHEMA_VERSION,
            appVersionName = "1.0.0",
            exportedAtEpochMs = 1_798_761_600_000L,
            userProfile = UserProfileEntity(
                id = 1,
                onboardingCompleted = true,
                currentPhase = "THPTQG",
                vactExamEpochDay = 20900L,
                thptExamEpochDay = 20980L,
                dailyNewVocabTarget = 20,
                dailyReviewCap = 45,
                reminderEnabled = true,
                reminderHour = 19,
                reminderMinute = 30,
                fontScale = 1.15f,
                darkMode = true,
                currentStreak = 12,
                longestStreak = 18,
                lastActiveEpochDay = 20836L,
                diagnosticBaselineOutOf30 = 18,
                vocabStartBand = CefrStartBand.B1_PLUS_MIXED.name,
                readingStartTier = ReadingStartTier.STANDARD_VACT_B2.name,
                appliedSeedVersion = 2,
                glossaryLicense = "CC-BY-SA-4.0",
                glossaryAttribution = "Wiktionary via Kaikki",
                updatedAtEpochMs = 1_798_761_500_000L
            ),
            customVocab = listOf(
                VocabItemEntity(
                    id = "custom_v1",
                    word = "alleviate",
                    pos = "v",
                    ipa = "/əˈliː.vi.eɪt/",
                    meaningVi = "làm dịu bớt",
                    theme = "Health",
                    cefrLevel = "C1",
                    wordFamilyJson = """["alleviation (n)"]""",
                    collocationsJson = """["alleviate poverty"]""",
                    synonymsJson = """["ease","mitigate"]""",
                    antonymsJson = """["aggravate"]""",
                    clozeSentence = "Policy reforms helped ____ poverty.",
                    clozeAnswer = "alleviate",
                    exampleVi = "Cải cách chính sách giúp giảm bớt nghèo đói.",
                    spellingTrapNote = "Chú ý hai chữ l: alleviate.",
                    source = ContentSources.CUSTOM,
                    createdAtEpochMs = 1_798_000_000_000L
                )
            ),
            vocabSrsStates = listOf(
                VocabSrsStateEntity(
                    vocabId = "custom_v1",
                    easeFactor = 2.55,
                    intervalDays = 6,
                    repetitions = 2,
                    lapses = 0,
                    dueEpochDay = 20842L,
                    lastTypingAccuracy = 1.0f,
                    lastReviewedEpochDay = 20836L
                )
            ),
            grammarProgress = listOf(
                GrammarModuleEntity(
                    id = "g_001",
                    orderIndex = 1,
                    title = "Subject-Verb Agreement",
                    coreIdeaVi = "Hòa hợp chủ ngữ – động từ",
                    formulaAndSignalsJson = """["The number of + N(pl) + V(sg)"]""",
                    trapMatrixJson = "[]",
                    masteryTier = MasteryTier.SOLID.name,
                    practiceCorrect = 10,
                    practiceTotal = 10,
                    mastered = true,
                    source = ContentSources.SEED
                )
            ),
            readingPassages = listOf(
                ReadingPassageEntity(
                    id = "p_custom_1",
                    title = "Solar Microgrids",
                    phase = "VACT",
                    cefrLevel = "B2",
                    textType = "ARTICLE",
                    paragraphsJson = """["Microgrids bring clean power to remote islands."]""",
                    sentencesJson = """["Microgrids bring clean power to remote islands."]""",
                    wordCount = 7,
                    completed = true,
                    lastReadEpochDay = 20836L,
                    source = ContentSources.CUSTOM
                )
            ),
            customQuestions = listOf(
                QuestionEntity(
                    id = "q_custom_1",
                    type = "THPT_ORDERING",
                    phase = "THPTQG",
                    prompt = "Arrange the utterances.",
                    segmentsJson = """["a. Hi","b. Hello","c. Bye"]""",
                    optionsJson = """["a-b-c","b-a-c","c-a-b","a-c-b"]""",
                    correctIndex = 0,
                    optionExplanationsJson = """["ok","no","no","no"]""",
                    trapTag = "DISCOURSE_COHESION",
                    source = ContentSources.AI
                )
            ),
            errorLogs = listOf(
                ErrorLogEntity(
                    questionId = "q_custom_1",
                    selectedOptionIndex = 1,
                    trapTag = "DISCOURSE_COHESION",
                    stage = 1,
                    nextReviewEpochDay = 20839L,
                    resolved = false,
                    wrongCount = 1,
                    lastAttemptEpochDay = 20836L
                )
            ),
            customMockExams = listOf(
                MockExamEntity(
                    id = "mock_custom_1",
                    title = "AI Mini Mock",
                    phase = "THPTQG",
                    durationMinutes = 15,
                    questionIdsJson = """["q_custom_1"]""",
                    description = "Generated mini test",
                    source = ContentSources.AI
                )
            ),
            mockAttempts = listOf(
                MockAttemptEntity(
                    id = "att_001",
                    examId = "mock_custom_1",
                    phase = "THPTQG",
                    rawCorrect = 34,
                    totalQuestions = 40,
                    scaledScore = 8.5,
                    maxScaledScore = 10.0,
                    sectionAccuracyJson = """{"THPT_ORDERING":[4,5]}""",
                    avgSecondsByTypeJson = """{"THPT_ORDERING":48}""",
                    responsesJson = """[{"questionId":"q_custom_1","isCorrect":true}]""",
                    durationSeconds = 2780,
                    completedAtEpochMs = 1_798_750_000_000L
                )
            ),
            dailyStudyLogs = listOf(
                DailyStudyLogEntity(
                    epochDay = 20836L,
                    studyMinutes = 92,
                    vocabBlockDone = true,
                    grammarBlockDone = true,
                    readingBlockDone = true,
                    vocabTypedCount = 55,
                    drillAnsweredCount = 20,
                    drillCorrectCount = 18,
                    errorReviewedCount = 5
                )
            ),
            readingHighlights = listOf(
                ReadingHighlightEntity(
                    passageId = "p_custom_1",
                    tokenKeysJson = """["0:2","0:5"]""",
                    updatedAtEpochMs = 1_798_760_000_000L
                )
            )
        )

        val serialized = manager.serialize(original)
        val restored = manager.deserialize(serialized)

        assertTrue(restored.isSuccess)
        assertEquals(original, restored.getOrThrow())
    }

    @Test
    fun deserializeRejectsCorruptedAndUnsupportedBackups() {
        val corrupted = manager.deserialize("""{ "backupSchemaVersion": 1, "userProfile": [broken""")
        assertTrue(corrupted.isFailure)

        val blank = manager.deserialize("   \n  ")
        assertTrue(blank.isFailure)

        val wrongVersion = manager.deserialize("""{"backupSchemaVersion": 99}""")
        assertTrue(wrongVersion.isFailure)
        assertTrue(wrongVersion.exceptionOrNull()!!.message!!.contains("99"))

        val duplicateIds = manager.deserialize(
            """
            {
              "backupSchemaVersion": 1,
              "userProfile": null,
              "vocabSrsStates": [
                {"vocabId": "v1", "easeFactor": 2.5},
                {"vocabId": "v1", "easeFactor": 2.2}
              ]
            }
            """.trimIndent()
        )
        assertTrue(duplicateIds.isFailure)
        assertTrue(duplicateIds.exceptionOrNull()!!.message!!.contains("v1"))
    }

    @Test
    fun deserializeRejectsEmptyAndPartialJsonObjects() {
        val emptyObject = manager.deserialize("{}")
        assertTrue(emptyObject.isFailure)
        assertTrue(emptyObject.exceptionOrNull()!!.message!!.contains("backupSchemaVersion"))

        val partialMetadata = manager.deserialize("""{"exportedAtEpochMs": 123}""")
        assertTrue(partialMetadata.isFailure)
        assertTrue(partialMetadata.exceptionOrNull()!!.message!!.contains("backupSchemaVersion"))

        val missingUserProfile = manager.deserialize("""{"backupSchemaVersion": 1, "exportedAtEpochMs": 123}""")
        assertTrue(missingUserProfile.isFailure)
        assertTrue(missingUserProfile.exceptionOrNull()!!.message!!.contains("userProfile"))

        val nonObject = manager.deserialize("[]")
        assertTrue(nonObject.isFailure)
        assertTrue(nonObject.exceptionOrNull()!!.message!!.contains("đối tượng"))

        val nonIntVersion = manager.deserialize("""{"backupSchemaVersion": "1", "userProfile": null}""")
        assertTrue(nonIntVersion.isFailure)
        assertTrue(nonIntVersion.exceptionOrNull()!!.message!!.contains("backupSchemaVersion"))
    }

    @Test
    fun deserializeLegacyBackupWithoutDiagnosticSnapshotsAndRejectsDuplicateSnapshots() {
        val legacyJson = """{"backupSchemaVersion": 1, "userProfile": null, "dailyStudyLogs": []}"""
        val parsed = manager.deserialize(legacyJson)
        assertTrue(parsed.isSuccess)
        assertTrue(parsed.getOrThrow().diagnosticSnapshots.isEmpty())

        val duplicateSnapshots = manager.deserialize(
            """
            {
              "backupSchemaVersion": 1,
              "userProfile": null,
              "diagnosticSnapshots": [
                {"id": "s1", "takenAtEpochMs": 1, "epochDay": 1, "estimatedBaselineOutOf30": 18, "vocabStartBand": "B1_CORE", "readingStartTier": "WARMUP_B1", "solidCount": 2, "rustyCount": 4, "gapCount": 10},
                {"id": "s1", "takenAtEpochMs": 2, "epochDay": 30, "estimatedBaselineOutOf30": 22, "vocabStartBand": "B1_PLUS_MIXED", "readingStartTier": "STANDARD_VACT_B2", "solidCount": 6, "rustyCount": 4, "gapCount": 6}
              ]
            }
            """.trimIndent()
        )
        assertTrue(duplicateSnapshots.isFailure)
        assertTrue(duplicateSnapshots.exceptionOrNull()!!.message!!.contains("s1"))
    }

    @Test
    fun deserializeLegacyV102BackupWithoutReadingHighlightsOrBackupTimestampsSucceeds() {
        val legacyV102Json = """
            {
              "backupSchemaVersion": 1,
              "appVersionName": "1.0.2",
              "exportedAtEpochMs": 1798761600000,
              "userProfile": {
                "id": 1,
                "onboardingCompleted": true,
                "currentPhase": "VACT",
                "appliedSeedVersion": 1
              },
              "dailyStudyLogs": []
            }
        """.trimIndent()
        val parsed = manager.deserialize(legacyV102Json)
        assertTrue("Expected v1.0.2 backup to deserialize cleanly: ${parsed.exceptionOrNull()}", parsed.isSuccess)
        val backup = parsed.getOrThrow()
        assertEquals(0L, backup.userProfile?.lastBackupEpochMs)
        assertEquals(0L, backup.userProfile?.backupReminderDismissedUntilEpochDay)
        assertTrue(backup.readingHighlights.isEmpty())

        val duplicateHighlights = manager.deserialize(
            """
            {
              "backupSchemaVersion": 1,
              "userProfile": null,
              "readingHighlights": [
                {"passageId": "p1", "tokenKeysJson": "[\"0:1\"]", "updatedAtEpochMs": 100},
                {"passageId": "p1", "tokenKeysJson": "[\"0:2\"]", "updatedAtEpochMs": 200}
              ]
            }
            """.trimIndent()
        )
        assertTrue(duplicateHighlights.isFailure)
        assertTrue(duplicateHighlights.exceptionOrNull()!!.message!!.contains("p1"))
    }
}
