package com.lexivact.app.domain.analytics

import com.lexivact.app.data.local.DailyStudyLogEntity
import com.lexivact.app.data.local.DiagnosticSnapshotEntity
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.domain.diagnostic.CefrStartBand
import com.lexivact.app.domain.diagnostic.DiagnosticReport
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.diagnostic.ReadingStartTier
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyAnalyticsEngineTest {

    @Test
    fun buildNinetyDayHeatmap_producesChronological91CellsAndCorrectIntensityLevels() {
        val today = 20_000L
        val logs = listOf(
            DailyStudyLogEntity(epochDay = today, studyMinutes = 80, vocabBlockDone = true), // L4 (>=75m)
            DailyStudyLogEntity(epochDay = today - 1, studyMinutes = 10, vocabBlockDone = true, grammarBlockDone = true, readingBlockDone = true), // L4 (3 blocks)
            DailyStudyLogEntity(epochDay = today - 2, studyMinutes = 52), // L3
            DailyStudyLogEntity(epochDay = today - 3, studyMinutes = 25), // L2
            DailyStudyLogEntity(epochDay = today - 4, studyMinutes = 0, vocabTypedCount = 3) // L1
        )

        val cells = StudyAnalyticsEngine.buildNinetyDayHeatmap(logs, todayEpochDay = today)
        assertEquals(91, cells.size)
        assertEquals(today - 90L, cells.first().epochDay)
        assertEquals(today, cells.last().epochDay)

        assertEquals(4, cells.last().intensityLevel)
        assertEquals(4, cells[90 - 1].intensityLevel)
        assertEquals(3, cells[90 - 2].intensityLevel)
        assertEquals(2, cells[90 - 3].intensityLevel)
        assertEquals(1, cells[90 - 4].intensityLevel)
        assertEquals(0, cells[0].intensityLevel)
    }

    @Test
    fun aggregateMockTypeAnalytics_computesAccuracyAndPacingThresholds() {
        val attempts = listOf(
            MockAttemptEntity(
                id = "m1",
                examId = "vm1",
                phase = ExamPhase.VACT.name,
                rawCorrect = 20,
                totalQuestions = 30,
                scaledScore = 200.0,
                maxScaledScore = 300.0,
                sectionAccuracyJson = """{"VACT_WORD_CHOICE":0.8,"VACT_ERROR_ID":0.4,"VACT_READING":0.6}""",
                avgSecondsByTypeJson = """{"VACT_WORD_CHOICE":42.0,"VACT_ERROR_ID":60.0,"VACT_READING":110.0}"""
            ),
            MockAttemptEntity(
                id = "m2",
                examId = "tm1",
                phase = ExamPhase.THPTQG.name,
                rawCorrect = 32,
                totalQuestions = 40,
                scaledScore = 8.0,
                maxScaledScore = 10.0,
                sectionAccuracyJson = """{"THPT_ORDERING":0.9}""",
                avgSecondsByTypeJson = """{"THPT_ORDERING":70.0}"""
            )
        )

        val vact = StudyAnalyticsEngine.aggregateMockTypeAnalytics(attempts, ExamPhase.VACT)
        assertEquals(3, vact.size)

        val wordChoice = vact.first { it.type == QuestionType.VACT_WORD_CHOICE }
        assertEquals(80, wordChoice.avgAccuracyPercent)
        assertEquals(42, wordChoice.avgSecondsPerQuestion)
        assertEquals(50, wordChoice.targetSecondsPerQuestion)
        assertEquals(PacingStatus.ON_PACE, wordChoice.pacingStatus)

        val errorId = vact.first { it.type == QuestionType.VACT_ERROR_ID }
        assertEquals(40, errorId.avgAccuracyPercent)
        assertEquals(PacingStatus.SLIGHTLY_SLOW, errorId.pacingStatus) // 60 vs 50*1.25=62.5

        val reading = vact.first { it.type == QuestionType.VACT_READING }
        assertEquals(PacingStatus.TOO_SLOW, reading.pacingStatus) // 110 vs 80*1.25=100

        val thpt = StudyAnalyticsEngine.aggregateMockTypeAnalytics(attempts, ExamPhase.THPTQG)
        assertEquals(1, thpt.size)
        assertEquals(90, thpt.single().avgAccuracyPercent)
        assertEquals(PacingStatus.ON_PACE, thpt.single().pacingStatus)
    }

    @Test
    fun computeTopTraps_ignoresResolvedAndSortsByActiveCountThenWrongCount() {
        val errors = listOf(
            ErrorLogEntity("q1", trapTag = "TENSE", wrongCount = 2, resolved = false),
            ErrorLogEntity("q2", trapTag = "TENSE", wrongCount = 1, resolved = false),
            ErrorLogEntity("q3", trapTag = "ARTICLE", wrongCount = 5, resolved = false),
            ErrorLogEntity("q4", trapTag = "PASSIVE", wrongCount = 9, resolved = true)
        )
        val top = StudyAnalyticsEngine.computeTopTraps(errors, limit = 5)
        assertEquals(listOf("TENSE", "ARTICLE"), top.map { it.trapTag })
        assertEquals(2, top[0].activeCount)
        assertEquals(3, top[0].totalWrongCount)
        assertEquals(5, top[1].totalWrongCount)
    }

    @Test
    fun computeDiagnosticDiff_reportsDeltaUpgradesAndPreservedMasteredModules() {
        val prevTiers = mapOf(
            "m1" to MasteryTier.GAP,
            "m2" to MasteryTier.RUSTY,
            "m3" to MasteryTier.SOLID
        )
        val finalTiers = mapOf(
            "m1" to MasteryTier.SOLID,
            "m2" to MasteryTier.GAP,
            "m3" to MasteryTier.SOLID
        )
        val report = DiagnosticReport(
            grammarTiers = finalTiers,
            vocabStartBand = CefrStartBand.B2_C1_FASTTRACK,
            readingStartTier = ReadingStartTier.STANDARD_VACT_B2,
            estimatedBaselineOutOf30 = 24,
            orderedModuleIds = listOf("m2", "m1", "m3")
        )

        val diff = StudyAnalyticsEngine.computeDiagnosticDiff(
            previousBaselineOutOf30 = 18,
            previousTiers = prevTiers,
            newReport = report,
            finalTiers = finalTiers,
            preservedMasteredIds = listOf("m3"),
            moduleTitlesById = mapOf("m1" to "Thì động từ", "m2" to "Mạo từ", "m3" to "Bị động")
        )

        assertEquals(6, diff.baselineDelta)
        assertEquals(listOf("m1"), diff.upgradedModules.map { it.moduleId })
        assertEquals(listOf("m2"), diff.regressedModules.map { it.moduleId })
        assertEquals(listOf("m3"), diff.preservedMasteredModuleIds)
        assertEquals(2, diff.newSolidCount)
        assertEquals(0, diff.newRustyCount)
        assertEquals(1, diff.newGapCount)
    }

    @Test
    fun evaluateRetakePrompt_triggersAtWeek4AndWeek8() {
        val baseSnapshot = DiagnosticSnapshotEntity(
            id = "s1",
            takenAtEpochMs = 1_000L,
            epochDay = 100L,
            estimatedBaselineOutOf30 = 18,
            vocabStartBand = CefrStartBand.B1_CORE.name,
            readingStartTier = ReadingStartTier.WARMUP_B1.name,
            solidCount = 2,
            rustyCount = 6,
            gapCount = 8,
            isInitial = true
        )

        val tooSoon = StudyAnalyticsEngine.evaluateRetakePrompt(
            onboardingCompleted = true,
            snapshots = listOf(baseSnapshot),
            logs = emptyList(),
            profileUpdatedAtEpochMs = 0L,
            todayEpochDay = 120L
        )
        assertFalse(tooSoon.shouldSuggest)

        val week4 = StudyAnalyticsEngine.evaluateRetakePrompt(
            onboardingCompleted = true,
            snapshots = listOf(baseSnapshot),
            logs = emptyList(),
            profileUpdatedAtEpochMs = 0L,
            todayEpochDay = 128L
        )
        assertTrue(week4.shouldSuggest)
        assertEquals("Mốc Tuần 4", week4.milestoneLabel)

        val week8 = StudyAnalyticsEngine.evaluateRetakePrompt(
            onboardingCompleted = true,
            snapshots = listOf(baseSnapshot),
            logs = emptyList(),
            profileUpdatedAtEpochMs = 0L,
            todayEpochDay = 160L
        )
        assertTrue(week8.shouldSuggest)
        assertEquals("Mốc Tuần 8", week8.milestoneLabel)
    }
}
