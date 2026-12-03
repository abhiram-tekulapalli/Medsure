package com.example

import com.example.data.entities.DoseOccurrenceEntity
import com.example.domain.adherence.AdherenceStatsCalculator
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class AdherenceStatsCalculatorTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 2)

    private fun entry(
        daysAgo: Long,
        status: DoseStatus,
        hour: Int = 8
    ): DoseOccurrenceEntity {
        val date = today.minusDays(daysAgo)
        val millis = date.atTime(hour, 0).toInstant(zone).toEpochMilli()
        return DoseOccurrenceEntity(
            id = daysAgo * 100 + hour,
            medicineId = 1L,
            scheduleRuleId = 1L,
            medicineNameSnapshot = "Metformin",
            dosageSnapshot = "500 mg",
            medicineFormSnapshot = MedicineForm.TABLET,
            instructionsSnapshot = "",
            scheduledAtMillis = millis,
            effectiveTriggerAtMillis = millis,
            status = status,
            actionAtMillis = millis,
            snoozeCount = 0,
            repeatCount = 0,
            expiryAtMillis = millis + 3_600_000L
        )
    }

    @Test
    fun emptyHistoryReturnsZeroesAndNullPercents() {
        val summary = AdherenceStatsCalculator.compute(emptyList(), today, zone)
        assertEquals(0, summary.last7Total)
        assertEquals(0, summary.last30Total)
        assertEquals(0, summary.currentStreakDays)
        assertNull(summary.last7Percent)
        assertNull(summary.last30Percent)
    }

    @Test
    fun computesSevenDayThirtyDayAndActiveStreakIncludingToday() {
        val entries = listOf(
            entry(daysAgo = 0, status = DoseStatus.TAKEN, hour = 8),
            entry(daysAgo = 1, status = DoseStatus.TAKEN, hour = 8),
            entry(daysAgo = 1, status = DoseStatus.TAKEN, hour = 20),
            entry(daysAgo = 2, status = DoseStatus.TAKEN, hour = 8),
            entry(daysAgo = 3, status = DoseStatus.MISSED, hour = 8),
            entry(daysAgo = 10, status = DoseStatus.TAKEN, hour = 8),
            entry(daysAgo = 10, status = DoseStatus.SKIPPED, hour = 20)
        )

        val summary = AdherenceStatsCalculator.compute(entries, today, zone)
        assertEquals(4, summary.last7Taken)
        assertEquals(5, summary.last7Total)
        assertEquals(80, summary.last7Percent)

        assertEquals(5, summary.last30Taken)
        assertEquals(7, summary.last30Total)
        assertEquals(71, summary.last30Percent)

        // Days 0, 1, 2 were 100% taken; day 3 was missed -> 3-day streak
        assertEquals(3, summary.currentStreakDays)
    }

    @Test
    fun preservesYesterdayStreakBeforeTodaysFirstDoseIsRecorded() {
        val entries = listOf(
            entry(daysAgo = 1, status = DoseStatus.TAKEN),
            entry(daysAgo = 2, status = DoseStatus.TAKEN),
            entry(daysAgo = 3, status = DoseStatus.TAKEN)
        )

        val summary = AdherenceStatsCalculator.compute(entries, today, zone)
        assertEquals(3, summary.currentStreakDays)
    }

    @Test
    fun breaksStreakImmediatelyIfTodayHasMissedOrSkippedDose() {
        val entries = listOf(
            entry(daysAgo = 0, status = DoseStatus.TAKEN, hour = 8),
            entry(daysAgo = 0, status = DoseStatus.SKIPPED, hour = 20),
            entry(daysAgo = 1, status = DoseStatus.TAKEN),
            entry(daysAgo = 2, status = DoseStatus.TAKEN)
        )

        val summary = AdherenceStatsCalculator.compute(entries, today, zone)
        assertEquals(0, summary.currentStreakDays)
    }

    @Test
    fun ignoresNonTerminalAndFutureEntries() {
        val entries = listOf(
            entry(daysAgo = -1, status = DoseStatus.TAKEN), // tomorrow
            entry(daysAgo = 0, status = DoseStatus.SCHEDULED),
            entry(daysAgo = 1, status = DoseStatus.TAKEN)
        )

        val summary = AdherenceStatsCalculator.compute(entries, today, zone)
        assertEquals(1, summary.last7Taken)
        assertEquals(1, summary.last7Total)
        assertEquals(1, summary.currentStreakDays)
    }
}
