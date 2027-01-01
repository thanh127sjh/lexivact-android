package com.lexivact.app.service

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderTimeCalculatorTest {

    private val hcmZone: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

    @Test
    fun `schedules same day when target time is in the future`() {
        val now = ZonedDateTime.of(2026, 5, 10, 14, 30, 0, 0, hcmZone)
        val delayMs = ReminderScheduler.computeInitialDelayMillis(
            nowMillis = now.toInstant().toEpochMilli(),
            targetHour = 20,
            targetMinute = 0,
            zoneId = hcmZone
        )
        assertEquals(5 * 60 * 60 * 1000L + 30 * 60 * 1000L, delayMs)
    }

    @Test
    fun `rolls to tomorrow when target time has already passed today`() {
        val now = ZonedDateTime.of(2026, 5, 10, 21, 0, 0, 0, hcmZone)
        val delayMs = ReminderScheduler.computeInitialDelayMillis(
            nowMillis = now.toInstant().toEpochMilli(),
            targetHour = 20,
            targetMinute = 0,
            zoneId = hcmZone
        )
        assertEquals(23 * 60 * 60 * 1000L, delayMs)
    }

    @Test
    fun `rolls to tomorrow when now equals target time`() {
        val now = ZonedDateTime.of(2026, 5, 10, 20, 0, 0, 0, hcmZone)
        val delayMs = ReminderScheduler.computeInitialDelayMillis(
            nowMillis = now.toInstant().toEpochMilli(),
            targetHour = 20,
            targetMinute = 0,
            zoneId = hcmZone
        )
        assertEquals(24 * 60 * 60 * 1000L, delayMs)
    }

    @Test
    fun `handles midnight boundary from 23_55 to 00_10`() {
        val now = ZonedDateTime.of(2026, 5, 10, 23, 55, 0, 0, hcmZone)
        val delayMs = ReminderScheduler.computeInitialDelayMillis(
            nowMillis = now.toInstant().toEpochMilli(),
            targetHour = 0,
            targetMinute = 10,
            zoneId = hcmZone
        )
        assertEquals(15 * 60 * 1000L, delayMs)
    }

    @Test
    fun `handles DST spring forward accurately`() {
        val nyZone = ZoneId.of("America/New_York")
        // 2026-03-08 01:30 EST -> clocks jump 02:00 -> 03:00 EDT, so 03:30 EDT is 1 hour later
        val now = ZonedDateTime.of(2026, 3, 8, 1, 30, 0, 0, nyZone)
        val delayMs = ReminderScheduler.computeInitialDelayMillis(
            nowMillis = now.toInstant().toEpochMilli(),
            targetHour = 3,
            targetMinute = 30,
            zoneId = nyZone
        )
        assertEquals(60 * 60 * 1000L, delayMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects invalid hour`() {
        val now = ZonedDateTime.of(2026, 5, 10, 10, 0, 0, 0, hcmZone)
        ReminderScheduler.computeInitialDelayMillis(
            nowMillis = now.toInstant().toEpochMilli(),
            targetHour = 24,
            targetMinute = 0,
            zoneId = hcmZone
        )
    }
}
