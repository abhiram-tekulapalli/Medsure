package com.example

import com.example.data.entities.WaterLogEntity
import com.example.domain.model.WaterReminderConfig
import com.example.domain.model.WaterScheduleMode
import com.example.domain.water.WaterScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class WaterScheduleCalculatorTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun returnsNullWhenRemindersDisabled() {
        val config = WaterReminderConfig(remindersEnabled = false)
        val now = ZonedDateTime.of(2026, 6, 1, 9, 0, 0, 0, utc).toInstant().toEpochMilli()

        assertNull(WaterScheduleCalculator.computeNextTriggerMillis(config, now, utc))
    }

    @Test
    fun intervalModePicksNextSlotInsideWindowToday() {
        val config = WaterReminderConfig(
            remindersEnabled = true,
            scheduleMode = WaterScheduleMode.INTERVAL,
            intervalMinutes = 120,
            windowStart = LocalTime.of(8, 0),
            windowEnd = LocalTime.of(22, 0)
        )
        // Current time: 10:15 -> slots are 08:00, 10:00, 12:00, ... -> expects 12:00 today
        val now = ZonedDateTime.of(2026, 6, 1, 10, 15, 0, 0, utc).toInstant().toEpochMilli()
        val expected = ZonedDateTime.of(2026, 6, 1, 12, 0, 0, 0, utc).toInstant().toEpochMilli()

        assertEquals(expected, WaterScheduleCalculator.computeNextTriggerMillis(config, now, utc))
    }

    @Test
    fun intervalModeRollsOverToTomorrowStartWhenAfterWindowEnd() {
        val config = WaterReminderConfig(
            remindersEnabled = true,
            scheduleMode = WaterScheduleMode.INTERVAL,
            intervalMinutes = 120,
            windowStart = LocalTime.of(8, 0),
            windowEnd = LocalTime.of(22, 0)
        )
        // Current time: 22:05 -> expects tomorrow 08:00
        val now = ZonedDateTime.of(2026, 6, 1, 22, 5, 0, 0, utc).toInstant().toEpochMilli()
        val expected = ZonedDateTime.of(2026, 6, 2, 8, 0, 0, 0, utc).toInstant().toEpochMilli()

        assertEquals(expected, WaterScheduleCalculator.computeNextTriggerMillis(config, now, utc))
    }

    @Test
    fun customTimesModeSortsAndRollsOverToTomorrow() {
        val config = WaterReminderConfig(
            remindersEnabled = true,
            scheduleMode = WaterScheduleMode.CUSTOM_TIMES,
            customTimes = listOf(LocalTime.of(18, 30), LocalTime.of(9, 15), LocalTime.of(13, 0))
        )
        // Current time: 14:00 -> expects 18:30 today
        val nowAfternoon = ZonedDateTime.of(2026, 6, 1, 14, 0, 0, 0, utc).toInstant().toEpochMilli()
        val expectedToday = ZonedDateTime.of(2026, 6, 1, 18, 30, 0, 0, utc).toInstant().toEpochMilli()
        assertEquals(expectedToday, WaterScheduleCalculator.computeNextTriggerMillis(config, nowAfternoon, utc))

        // Current time: 20:00 -> expects 09:15 tomorrow
        val nowNight = ZonedDateTime.of(2026, 6, 1, 20, 0, 0, 0, utc).toInstant().toEpochMilli()
        val expectedTomorrow = ZonedDateTime.of(2026, 6, 2, 9, 15, 0, 0, utc).toInstant().toEpochMilli()
        assertEquals(expectedTomorrow, WaterScheduleCalculator.computeNextTriggerMillis(config, nowNight, utc))
    }

    @Test
    fun customTimesReturnsNullWhenEmpty() {
        val config = WaterReminderConfig(
            remindersEnabled = true,
            scheduleMode = WaterScheduleMode.CUSTOM_TIMES,
            customTimes = emptyList()
        )
        val now = ZonedDateTime.of(2026, 6, 1, 9, 0, 0, 0, utc).toInstant().toEpochMilli()
        assertNull(WaterScheduleCalculator.computeNextTriggerMillis(config, now, utc))
    }

    @Test
    fun formatsGlassesAndCountsWeeklyGoalDays() {
        assertEquals("5", WaterScheduleCalculator.formatGlassesNumber(1250, 250))
        assertEquals("5.5", WaterScheduleCalculator.formatGlassesNumber(1375, 250))
        assertEquals(0.75f, WaterScheduleCalculator.computeProgressFraction(1500, 2000), 0.001f)
        assertEquals(1.0f, WaterScheduleCalculator.computeProgressFraction(2500, 2000), 0.001f)

        val today = LocalDate.of(2026, 6, 7)
        val day1 = ZonedDateTime.of(today.minusDays(2), LocalTime.of(10, 0), utc).toInstant().toEpochMilli()
        val day2a = ZonedDateTime.of(today, LocalTime.of(9, 0), utc).toInstant().toEpochMilli()
        val day2b = ZonedDateTime.of(today, LocalTime.of(14, 0), utc).toInstant().toEpochMilli()
        val oldDay = ZonedDateTime.of(today.minusDays(10), LocalTime.of(10, 0), utc).toInstant().toEpochMilli()

        val logs = listOf(
            WaterLogEntity(id = 1, loggedAtMillis = day1, amountMl = 2000),
            WaterLogEntity(id = 2, loggedAtMillis = day2a, amountMl = 1000),
            WaterLogEntity(id = 3, loggedAtMillis = day2b, amountMl = 1200),
            WaterLogEntity(id = 4, loggedAtMillis = oldDay, amountMl = 2500)
        )

        val daysMet = WaterScheduleCalculator.countDaysGoalMet(
            logs = logs,
            dailyGoalMl = 2000,
            endDate = today,
            daysCount = 7,
            zoneId = utc
        )
        assertEquals(2, daysMet)
    }
}
