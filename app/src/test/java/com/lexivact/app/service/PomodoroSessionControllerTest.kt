package com.lexivact.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroSessionControllerTest {

    @Test
    fun focusCycle_awardsExactMinutesOnceAndTriggersLongBreakOn4thCycle() {
        var nowMs = 0L
        val controller = PomodoroSessionController(clockElapsedMs = { nowMs })

        controller.selectPreset(PomodoroPreset.CLASSIC_25_5)
        assertFalse(controller.isFocusActive())

        repeat(4) { cycleIdx ->
            controller.startOrResume()
            assertTrue(controller.isFocusActive())

            // Advance 10 minutes
            nowMs += 10 * 60_000L
            assertEquals(0, controller.tick())
            assertEquals(15 * 60, controller.state.value.remainingSeconds)

            // Pause for 5 minutes — must NOT drift remaining time
            controller.pause()
            assertFalse(controller.isFocusActive())
            nowMs += 5 * 60_000L
            assertEquals(15 * 60, controller.state.value.remainingSeconds)

            // Resume and complete remaining 15 minutes
            controller.startOrResume()
            nowMs += 15 * 60_000L
            assertEquals(25, controller.tick())
            // Calling tick again immediately must NOT double-award
            assertEquals(0, controller.tick())

            val expectedBreak = if (cycleIdx == 3) PomodoroMode.LONG_BREAK else PomodoroMode.SHORT_BREAK
            assertEquals(expectedBreak, controller.state.value.mode)
            assertEquals(PomodoroStatus.PAUSED, controller.state.value.status)

            controller.skipBreak()
            assertEquals(PomodoroMode.FOCUS, controller.state.value.mode)
        }
        assertEquals(4, controller.state.value.completedFocusCycles)
    }

    @Test
    fun finishFocusEarly_returnsWholeMinutesAndResetsToIdle() {
        var nowMs = 1_000L
        val controller = PomodoroSessionController(clockElapsedMs = { nowMs })
        controller.selectPreset(PomodoroPreset.DEEP_50_10)
        controller.startOrResume()
        nowMs += 12 * 60_000L + 45_000L
        assertEquals(12, controller.finishFocusEarlyAndCollectMinutes())
        assertEquals(PomodoroStatus.IDLE, controller.state.value.status)
        assertEquals(50 * 60, controller.state.value.remainingSeconds)
        assertFalse(controller.isFocusActive())
    }

    @Test
    fun studyTimeTracker_suppressesDuringPomodoroAndCapsIdleSpikes() {
        var nowMs = 0L
        val tracker = StudyTimeTracker(clockElapsedMs = { nowMs }, maxDeltaMinutes = 60)

        // 5 minutes while Pomodoro is active -> returns 0 and advances watermark
        nowMs += 5 * 60_000L
        assertEquals(0, tracker.flushDeltaMinutes(isPomodoroFocusActive = true))

        // Immediately after Pomodoro stops -> still 0 (no retroactive double-count)
        nowMs += 20_000L
        assertEquals(0, tracker.flushDeltaMinutes(isPomodoroFocusActive = false))

        // 2 minutes of normal study -> returns 2
        nowMs += 2 * 60_000L
        assertEquals(2, tracker.flushDeltaMinutes(isPomodoroFocusActive = false))

        // 4 hours idle spike -> capped at 60
        nowMs += 240 * 60_000L
        assertEquals(60, tracker.flushDeltaMinutes(isPomodoroFocusActive = false))
    }
}
