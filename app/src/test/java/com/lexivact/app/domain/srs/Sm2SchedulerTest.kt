package com.lexivact.app.domain.srs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class Sm2SchedulerTest {

    @Test
    fun consecutiveGoodGrades_followSm2Progression() {
        val today = 20_000L
        val initial = SrsCardState(vocabId = "v_01")

        val first = Sm2Scheduler.nextState(initial, SrsGrade.GOOD, today)
        assertEquals(1, first.intervalDays)
        assertEquals(1, first.repetitions)
        assertEquals(today + 1, first.dueEpochDay)

        val second = Sm2Scheduler.nextState(first, SrsGrade.GOOD, today + 1)
        assertEquals(6, second.intervalDays)
        assertEquals(2, second.repetitions)
        assertEquals(today + 1 + 6, second.dueEpochDay)

        val third = Sm2Scheduler.nextState(second, SrsGrade.GOOD, today + 7)
        val expectedThirdInterval = (6 * second.easeFactor).roundToInt()
        assertEquals(expectedThirdInterval, third.intervalDays)
        assertEquals(3, third.repetitions)
        assertEquals(today + 7 + expectedThirdInterval, third.dueEpochDay)
    }

    @Test
    fun againGrade_resetsRepetitionsAndInterval_incrementsLapses_andClampsEaseFactor() {
        val today = 20_000L
        val nearFloor = SrsCardState(
            vocabId = "v_02",
            easeFactor = 1.35,
            intervalDays = 18,
            repetitions = 4,
            lapses = 2,
            dueEpochDay = today
        )

        val failed = Sm2Scheduler.nextState(nearFloor, SrsGrade.AGAIN, today)
        assertEquals(0, failed.repetitions)
        assertEquals(1, failed.intervalDays)
        assertEquals(3, failed.lapses)
        assertEquals(today + 1, failed.dueEpochDay)
        assertTrue("Ease factor must remain >= 1.3, got ${failed.easeFactor}", failed.easeFactor >= 1.3)

        val failedAgain = Sm2Scheduler.nextState(failed, SrsGrade.AGAIN, today + 1)
        assertEquals(1.3, failedAgain.easeFactor, 1e-9)
        assertEquals(4, failedAgain.lapses)
    }

    @Test
    fun hardAndEasyGrades_adjustEaseAndIntervalsDifferentlyFromGood() {
        val today = 20_000L
        val mature = SrsCardState(
            vocabId = "v_03",
            easeFactor = 2.5,
            intervalDays = 10,
            repetitions = 3,
            lapses = 0,
            dueEpochDay = today
        )

        val hard = Sm2Scheduler.nextState(mature, SrsGrade.HARD, today)
        val good = Sm2Scheduler.nextState(mature, SrsGrade.GOOD, today)
        val easy = Sm2Scheduler.nextState(mature, SrsGrade.EASY, today)

        assertTrue(hard.easeFactor < mature.easeFactor)
        assertTrue(easy.easeFactor > mature.easeFactor)
        assertTrue(hard.intervalDays < good.intervalDays)
        assertTrue(easy.intervalDays > good.intervalDays)
    }

    @Test
    fun buildDailyQueue_handlesBacklogAvalancheWithoutDumping180Cards() {
        val today = 20_100L
        val overdueCards = (0 until 180).map { index ->
            val daysAgo = (index % 6).toLong() // today - 5 .. today
            val lapses = index % 4
            SrsCardState(
                vocabId = "due_$index",
                easeFactor = 2.3,
                intervalDays = 5,
                repetitions = 2,
                lapses = lapses,
                dueEpochDay = today - daysAgo
            )
        }
        val futureCard = SrsCardState(
            vocabId = "future_1",
            dueEpochDay = today + 3
        )
        val newVocabIds = (1..30).map { "new_$it" }

        val plan = Sm2Scheduler.buildDailyQueue(
            dueCards = overdueCards + futureCard,
            newVocabIds = newVocabIds,
            todayEpochDay = today,
            newCap = 17,
            reviewCap = 40
        )

        assertEquals(40, plan.reviewCards.size)
        assertEquals(140, plan.deferredOverdueCount)
        assertTrue(
            "New cards should be throttled when overdue > 80, got ${plan.newVocabIds.size}",
            plan.newVocabIds.size <= 5
        )
        assertTrue(
            "Total session must stay <= 45, got ${plan.reviewCards.size + plan.newVocabIds.size}",
            plan.reviewCards.size + plan.newVocabIds.size <= 45
        )
        assertTrue(plan.reviewCards.none { it.vocabId == "future_1" })

        // Verify most-overdue first, then highest-lapse first on ties
        val firstBatch = plan.reviewCards
        for (i in 0 until firstBatch.size - 1) {
            val a = firstBatch[i]
            val b = firstBatch[i + 1]
            assertTrue(
                "Expected most-overdue first at $i: ${a.dueEpochDay} vs ${b.dueEpochDay}",
                a.dueEpochDay <= b.dueEpochDay
            )
            if (a.dueEpochDay == b.dueEpochDay) {
                assertTrue(
                    "Expected highest-lapse first on tie at $i: ${a.lapses} vs ${b.lapses}",
                    a.lapses >= b.lapses
                )
            }
        }
        // Specifically, the very first cards must be due on today - 5 with highest lapses (3)
        assertEquals(today - 5, firstBatch.first().dueEpochDay)
        assertEquals(3, firstBatch.first().lapses)
    }

    @Test
    fun buildDailyQueue_allowsFullNewCapWhenNoBacklogOverflow() {
        val today = 20_100L
        val dueCards = (1..12).map {
            SrsCardState(vocabId = "due_$it", dueEpochDay = today)
        }
        val newVocabIds = (1..25).map { "new_$it" }

        val plan = Sm2Scheduler.buildDailyQueue(
            dueCards = dueCards,
            newVocabIds = newVocabIds,
            todayEpochDay = today,
            newCap = 17,
            reviewCap = 40
        )

        assertEquals(12, plan.reviewCards.size)
        assertEquals(17, plan.newVocabIds.size)
        assertEquals(0, plan.deferredOverdueCount)
    }
}
