package com.example.domain.adherence

import com.example.data.entities.DoseOccurrenceEntity
import com.example.domain.model.DoseStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class AdherenceSummary(
    val last7Taken: Int = 0,
    val last7Total: Int = 0,
    val last30Taken: Int = 0,
    val last30Total: Int = 0,
    val currentStreakDays: Int = 0
) {
    val last7Percent: Int?
        get() = if (last7Total > 0) ((last7Taken * 100.0) / last7Total).roundToInt() else null

    val last30Percent: Int?
        get() = if (last30Total > 0) ((last30Taken * 100.0) / last30Total).roundToInt() else null
}

/**
 * Pure calculator deriving 7-day adherence, 30-day adherence, and consecutive perfect-day streak
 * from terminal dose history entries (TAKEN, SKIPPED, MISSED).
 */
object AdherenceStatsCalculator {

    fun compute(
        historyEntries: List<DoseOccurrenceEntity>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AdherenceSummary {
        val terminalEntries = historyEntries.filter { it.status.isTerminal }
        if (terminalEntries.isEmpty()) {
            return AdherenceSummary()
        }

        val sevenDayStart = today.minusDays(6)
        val thirtyDayStart = today.minusDays(29)

        var last7Taken = 0
        var last7Total = 0
        var last30Taken = 0
        var last30Total = 0

        val entriesByDate = HashMap<LocalDate, MutableList<DoseStatus>>()

        for (entry in terminalEntries) {
            val occDate = Instant.ofEpochMilli(entry.scheduledAtMillis)
                .atZone(zoneId)
                .toLocalDate()
            if (occDate.isAfter(today)) continue

            entriesByDate.getOrPut(occDate) { mutableListOf() }.add(entry.status)

            if (!occDate.isBefore(sevenDayStart)) {
                last7Total += 1
                if (entry.status == DoseStatus.TAKEN) last7Taken += 1
            }
            if (!occDate.isBefore(thirtyDayStart)) {
                last30Total += 1
                if (entry.status == DoseStatus.TAKEN) last30Taken += 1
            }
        }

        val streak = computeCurrentStreakDays(entriesByDate, today)

        return AdherenceSummary(
            last7Taken = last7Taken,
            last7Total = last7Total,
            last30Taken = last30Taken,
            last30Total = last30Total,
            currentStreakDays = streak
        )
    }

    private fun computeCurrentStreakDays(
        entriesByDate: Map<LocalDate, List<DoseStatus>>,
        today: LocalDate
    ): Int {
        val todayStatuses = entriesByDate[today]
        var cursor: LocalDate = when {
            todayStatuses.isNullOrEmpty() -> today.minusDays(1)
            todayStatuses.all { it == DoseStatus.TAKEN } -> today
            else -> return 0
        }

        var streak = 0
        while (true) {
            val statuses = entriesByDate[cursor]
            if (statuses.isNullOrEmpty() || !statuses.all { it == DoseStatus.TAKEN }) {
                break
            }
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}
