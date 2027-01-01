package com.lexivact.app.domain.errorlog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorLogSchedulerTest {

    @Test
    fun recordMistake_startsAtStageZeroWithOneDayDelayAndUnresolved() {
        val today = 20_000L

        val state = ErrorLogScheduler.recordMistake(
            questionId = "q_vact_01",
            trapTag = "DANGLING_PARTICIPLE",
            todayEpochDay = today
        )

        assertEquals("q_vact_01", state.questionId)
        assertEquals("DANGLING_PARTICIPLE", state.trapTag)
        assertEquals(0, state.stage)
        assertEquals(today + 1L, state.nextReviewEpochDay)
        assertFalse(state.resolved)
    }

    @Test
    fun consecutiveCorrectReviews_follow137ProgressionAndResolveOnThirdPass() {
        val day0 = 20_000L
        val initial = ErrorLogScheduler.recordMistake(
            questionId = "q_vact_02",
            trapTag = "SUBJECT_VERB_AGREEMENT",
            todayEpochDay = day0
        )
        assertEquals(0, initial.stage)
        assertEquals(day0 + 1L, initial.nextReviewEpochDay)
        assertFalse(initial.resolved)

        // Pass #1 (day 1): 0 -> 1, +3 days
        val day1 = day0 + 1L
        val pass1 = ErrorLogScheduler.recordReviewResult(
            current = initial,
            isCorrect = true,
            todayEpochDay = day1
        )
        assertEquals(1, pass1.stage)
        assertEquals(day1 + 3L, pass1.nextReviewEpochDay)
        assertFalse(pass1.resolved)

        // Pass #2 (day 4): 1 -> 2, +7 days
        val day4 = day1 + 3L
        val pass2 = ErrorLogScheduler.recordReviewResult(
            current = pass1,
            isCorrect = true,
            todayEpochDay = day4
        )
        assertEquals(2, pass2.stage)
        assertEquals(day4 + 7L, pass2.nextReviewEpochDay)
        assertFalse(pass2.resolved)

        // Pass #3 (day 11): 2 -> 3, resolved = true
        val day11 = day4 + 7L
        val pass3 = ErrorLogScheduler.recordReviewResult(
            current = pass2,
            isCorrect = true,
            todayEpochDay = day11
        )
        assertEquals(3, pass3.stage)
        assertTrue(pass3.resolved)
        assertEquals("q_vact_02", pass3.questionId)
        assertEquals("SUBJECT_VERB_AGREEMENT", pass3.trapTag)
    }

    @Test
    fun failingAtStageTwo_resetsToStageZeroWithOneDayDelayAndUnresolved() {
        val today = 20_050L
        val stage2State = ErrorLogState(
            questionId = "q_thpt_12",
            trapTag = "REDUCED_RELATIVE_CLAUSE",
            stage = 2,
            nextReviewEpochDay = today,
            resolved = false
        )

        val failed = ErrorLogScheduler.recordReviewResult(
            current = stage2State,
            isCorrect = false,
            todayEpochDay = today
        )

        assertEquals(0, failed.stage)
        assertEquals(today + 1L, failed.nextReviewEpochDay)
        assertFalse(failed.resolved)
        assertEquals("q_thpt_12", failed.questionId)
        assertEquals("REDUCED_RELATIVE_CLAUSE", failed.trapTag)
    }

    @Test
    fun failingAtStageOne_orResolved_resetsToStageZeroWithOneDayDelay() {
        val today = 20_100L
        val stage1State = ErrorLogState(
            questionId = "q_vact_09",
            trapTag = "INVERSION",
            stage = 1,
            nextReviewEpochDay = today,
            resolved = false
        )
        val failedStage1 = ErrorLogScheduler.recordReviewResult(
            current = stage1State,
            isCorrect = false,
            todayEpochDay = today
        )
        assertEquals(0, failedStage1.stage)
        assertEquals(today + 1L, failedStage1.nextReviewEpochDay)
        assertFalse(failedStage1.resolved)

        val resolvedState = ErrorLogState(
            questionId = "q_vact_09",
            trapTag = "INVERSION",
            stage = 3,
            nextReviewEpochDay = today - 5L,
            resolved = true
        )
        val relapsed = ErrorLogScheduler.recordReviewResult(
            current = resolvedState,
            isCorrect = false,
            todayEpochDay = today
        )
        assertEquals(0, relapsed.stage)
        assertEquals(today + 1L, relapsed.nextReviewEpochDay)
        assertFalse(relapsed.resolved)
    }
}
