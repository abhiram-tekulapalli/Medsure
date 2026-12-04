package com.example.domain.water

import com.example.data.entities.WaterLogEntity
import com.example.domain.model.WaterReminderConfig
import com.example.domain.model.WaterScheduleMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object WaterScheduleCalculator {

    private const val MIN_LEAD_TIME_MILLIS = 5_000L

    /**
     * Computes the next scheduled water reminder trigger timestamp in epoch millis.
     * Returns null when reminders are disabled or when no valid future trigger exists.
     */
    fun computeNextTriggerMillis(
        config: WaterReminderConfig,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (!config.remindersEnabled) return null

        val normalized = config.normalized()
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today = nowZoned.toLocalDate()
        val thresholdMillis = nowMillis + MIN_LEAD_TIME_MILLIS

        val candidateTimes: List<LocalTime> = when (normalized.scheduleMode) {
            WaterScheduleMode.INTERVAL -> buildIntervalTimes(
                windowStart = normalized.windowStart,
                windowEnd = normalized.windowEnd,
                intervalMinutes = normalized.intervalMinutes
            )
            WaterScheduleMode.CUSTOM_TIMES -> normalized.customTimes.distinct().sorted()
        }

        if (candidateTimes.isEmpty()) return null

        val dates = listOf(today, today.plusDays(1))
        for (date in dates) {
            for (time in candidateTimes) {
                val triggerMillis = ZonedDateTime.of(date, time, zoneId)
                    .toInstant()
                    .toEpochMilli()
                if (triggerMillis > thresholdMillis) {
                    return triggerMillis
                }
            }
        }
        return null
    }

    /**
     * Builds the ordered list of daily reminder times for interval mode within [windowStart, windowEnd].
     */
    fun buildIntervalTimes(
        windowStart: LocalTime,
        windowEnd: LocalTime,
        intervalMinutes: Int
    ): List<LocalTime> {
        val safeInterval = intervalMinutes.coerceIn(
            WaterReminderConfig.MIN_INTERVAL_MINUTES,
            WaterReminderConfig.MAX_INTERVAL_MINUTES
        )
        val startMinutes = windowStart.hour * 60 + windowStart.minute
        val endMinutes = windowEnd.hour * 60 + windowEnd.minute
        if (endMinutes < startMinutes) return emptyList()

        val times = mutableListOf<LocalTime>()
        var current = startMinutes
        while (current <= endMinutes && current < 24 * 60) {
            times += LocalTime.of(current / 60, current % 60)
            current += safeInterval
        }
        return times
    }

    fun computeProgressFraction(totalMl: Int, dailyGoalMl: Int): Float {
        if (dailyGoalMl <= 0) return 0f
        return (totalMl.coerceAtLeast(0).toFloat() / dailyGoalMl.toFloat()).coerceIn(0f, 1f)
    }

    fun computeProgressPercent(totalMl: Int, dailyGoalMl: Int): Int {
        if (dailyGoalMl <= 0) return 0
        return ((totalMl.coerceAtLeast(0).toDouble() / dailyGoalMl.toDouble()) * 100.0)
            .roundToInt()
            .coerceAtLeast(0)
    }

    fun glassesFromMl(amountMl: Int, glassSizeMl: Int): Double {
        val safeGlass = glassSizeMl.coerceAtLeast(1)
        return amountMl.coerceAtLeast(0).toDouble() / safeGlass.toDouble()
    }

    fun formatGlassesNumber(amountMl: Int, glassSizeMl: Int): String {
        val value = glassesFromMl(amountMl, glassSizeMl)
        val roundedTenth = (value * 10.0).roundToInt() / 10.0
        val nearestInt = roundedTenth.roundToInt()
        return if (abs(roundedTenth - nearestInt) < 0.05) {
            nearestInt.toString()
        } else {
            String.format(Locale.US, "%.1f", roundedTenth)
        }
    }

    fun countDaysGoalMet(
        logs: List<WaterLogEntity>,
        dailyGoalMl: Int,
        endDate: LocalDate,
        daysCount: Int = 7,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        if (dailyGoalMl <= 0 || daysCount <= 0 || logs.isEmpty()) return 0
        val startDate = endDate.minusDays((daysCount - 1).toLong())
        val totalsByDate = mutableMapOf<LocalDate, Int>()
        for (log in logs) {
            val date = Instant.ofEpochMilli(log.loggedAtMillis).atZone(zoneId).toLocalDate()
            if (!date.isBefore(startDate) && !date.isAfter(endDate)) {
                totalsByDate[date] = (totalsByDate[date] ?: 0) + log.amountMl.coerceAtLeast(0)
            }
        }
        return totalsByDate.values.count { it >= dailyGoalMl }
    }
}
