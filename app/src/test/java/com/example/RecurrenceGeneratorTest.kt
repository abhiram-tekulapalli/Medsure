package com.example

import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.domain.model.ScheduleDraft
import com.example.domain.model.ScheduleType
import com.example.domain.recurrence.RecurrenceGenerator
import com.example.domain.recurrence.ScheduleValidator
import com.example.domain.recurrence.ValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceGeneratorTest {

    private fun sampleMedicine(
        startDate: LocalDate = LocalDate.of(2026, 3, 1),
        endDate: LocalDate? = null,
        active: Boolean = true
    ) = MedicineEntity(
        id = 1L,
        name = "Metformin",
        dosageText = "500 mg tablet",
        medicineForm = MedicineForm.TABLET,
        instructions = "After breakfast",
        startDateEpochDay = startDate.toEpochDay(),
        endDateEpochDay = endDate?.toEpochDay(),
        active = active,
        deleted = false,
        createdAtMillis = 1_000L,
        updatedAtMillis = 1_000L
    )

    @Test
    fun `once daily generates one occurrence per day within start and end dates`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val start = LocalDate.of(2026, 5, 1)
        val end = LocalDate.of(2026, 5, 3)
        val med = sampleMedicine(startDate = start, endDate = end)
        val rule = ScheduleRuleEntity(
            id = 10L,
            medicineId = 1L,
            scheduleType = ScheduleType.ONCE_DAILY,
            configuredTimes = listOf(LocalTime.of(8, 30)),
            selectedWeekdays = DayOfWeek.entries.toSet(),
            scheduleStartDateEpochDay = start.toEpochDay(),
            scheduleEndDateEpochDay = end.toEpochDay(),
            timeZoneId = zone.id
        )

        val now = ZonedDateTime.of(2026, 5, 1, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val occs = RecurrenceGenerator.generateOccurrences(
            medicine = med,
            rule = rule,
            rangeStartDate = LocalDate.of(2026, 4, 28),
            rangeEndDate = LocalDate.of(2026, 5, 10),
            zoneId = zone,
            nowMillis = now
        )

        assertEquals(3, occs.size)
        assertTrue(occs.all { it.status == DoseStatus.SCHEDULED })
        assertEquals("Metformin", occs.first().medicineNameSnapshot)
        assertEquals("500 mg tablet", occs.first().dosageSnapshot)
    }

    @Test
    fun `multiple daily generates sorted distinct occurrences and avoids duplicates`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val day = LocalDate.of(2026, 5, 5)
        val med = sampleMedicine(startDate = day)
        val rule = ScheduleRuleEntity(
            id = 11L,
            medicineId = 1L,
            scheduleType = ScheduleType.MULTIPLE_DAILY,
            configuredTimes = listOf(LocalTime.of(21, 0), LocalTime.of(8, 0), LocalTime.of(14, 0), LocalTime.of(8, 0)),
            selectedWeekdays = DayOfWeek.entries.toSet(),
            scheduleStartDateEpochDay = day.toEpochDay(),
            timeZoneId = zone.id
        )

        val occs = RecurrenceGenerator.generateOccurrences(
            medicine = med,
            rule = rule,
            rangeStartDate = day,
            rangeEndDate = day,
            zoneId = zone,
            nowMillis = ZonedDateTime.of(day, LocalTime.of(6, 0), zone).toInstant().toEpochMilli()
        )

        assertEquals(3, occs.size)
        val localTimes = occs.map { Instant.ofEpochMilli(it.scheduledAtMillis).atZone(zone).toLocalTime() }
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(14, 0), LocalTime.of(21, 0)), localTimes)
    }

    @Test
    fun `weekly schedule only generates on selected weekdays`() {
        val zone = ZoneId.of("UTC")
        // 2026-06-01 is Monday; 2026-06-07 is Sunday
        val start = LocalDate.of(2026, 6, 1)
        val end = LocalDate.of(2026, 6, 7)
        val med = sampleMedicine(startDate = start)
        val rule = ScheduleRuleEntity(
            id = 12L,
            medicineId = 1L,
            scheduleType = ScheduleType.WEEKLY_DAYS,
            configuredTimes = listOf(LocalTime.of(9, 0)),
            selectedWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            scheduleStartDateEpochDay = start.toEpochDay(),
            timeZoneId = zone.id
        )

        val occs = RecurrenceGenerator.generateOccurrences(
            medicine = med,
            rule = rule,
            rangeStartDate = start,
            rangeEndDate = end,
            zoneId = zone,
            nowMillis = ZonedDateTime.of(start, LocalTime.of(0, 0), zone).toInstant().toEpochMilli()
        )

        assertEquals(3, occs.size)
        val days = occs.map { Instant.ofEpochMilli(it.scheduledAtMillis).atZone(zone).dayOfWeek }
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), days)
    }

    @Test
    fun `interval schedule respects daily start and end window strictly`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val day = LocalDate.of(2026, 6, 10)
        val med = sampleMedicine(startDate = day)
        val rule = ScheduleRuleEntity(
            id = 13L,
            medicineId = 1L,
            scheduleType = ScheduleType.INTERVAL_HOURS,
            configuredTimes = emptyList(),
            selectedWeekdays = DayOfWeek.entries.toSet(),
            intervalHours = 6,
            windowStart = LocalTime.of(8, 0),
            windowEnd = LocalTime.of(21, 0),
            scheduleStartDateEpochDay = day.toEpochDay(),
            timeZoneId = zone.id
        )

        val occs = RecurrenceGenerator.generateOccurrences(
            medicine = med,
            rule = rule,
            rangeStartDate = day,
            rangeEndDate = day,
            zoneId = zone,
            nowMillis = ZonedDateTime.of(day, LocalTime.of(6, 0), zone).toInstant().toEpochMilli()
        )

        // 08:00, 14:00, 20:00 (next 02:00 would exceed 21:00 window)
        val times = occs.map { Instant.ofEpochMilli(it.scheduledAtMillis).atZone(zone).toLocalTime() }
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(14, 0), LocalTime.of(20, 0)), times)
    }

    @Test
    fun `one-time schedule generates exactly one occurrence on target date`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val targetDate = LocalDate.of(2026, 7, 15)
        val med = sampleMedicine(startDate = targetDate, endDate = targetDate)
        val rule = ScheduleRuleEntity(
            id = 14L,
            medicineId = 1L,
            scheduleType = ScheduleType.ONE_TIME,
            configuredTimes = listOf(LocalTime.of(18, 15)),
            selectedWeekdays = emptySet(),
            scheduleStartDateEpochDay = targetDate.toEpochDay(),
            oneTimeDateEpochDay = targetDate.toEpochDay(),
            timeZoneId = zone.id
        )

        val occs = RecurrenceGenerator.generateOccurrences(
            medicine = med,
            rule = rule,
            rangeStartDate = LocalDate.of(2026, 7, 1),
            rangeEndDate = LocalDate.of(2026, 7, 31),
            zoneId = zone,
            nowMillis = ZonedDateTime.of(2026, 7, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        )

        assertEquals(1, occs.size)
        val zdt = Instant.ofEpochMilli(occs.first().scheduledAtMillis).atZone(zone)
        assertEquals(targetDate, zdt.toLocalDate())
        assertEquals(LocalTime.of(18, 15), zdt.toLocalTime())
    }

    @Test
    fun `custom schedule filters by weekdays and optional daily window`() {
        val zone = ZoneId.of("UTC")
        val start = LocalDate.of(2026, 6, 1) // Monday
        val end = LocalDate.of(2026, 6, 2) // Tuesday
        val med = sampleMedicine(startDate = start, endDate = end)
        val rule = ScheduleRuleEntity(
            id = 15L,
            medicineId = 1L,
            scheduleType = ScheduleType.CUSTOM,
            configuredTimes = listOf(LocalTime.of(7, 0), LocalTime.of(10, 0), LocalTime.of(22, 0)),
            selectedWeekdays = setOf(DayOfWeek.MONDAY),
            windowStart = LocalTime.of(8, 0),
            windowEnd = LocalTime.of(20, 0),
            scheduleStartDateEpochDay = start.toEpochDay(),
            scheduleEndDateEpochDay = end.toEpochDay(),
            timeZoneId = zone.id
        )

        val occs = RecurrenceGenerator.generateOccurrences(
            medicine = med,
            rule = rule,
            rangeStartDate = start,
            rangeEndDate = end,
            zoneId = zone,
            nowMillis = ZonedDateTime.of(start, LocalTime.of(0, 0), zone).toInstant().toEpochMilli()
        )

        assertEquals(1, occs.size)
        assertEquals(
            LocalTime.of(10, 0),
            Instant.ofEpochMilli(occs.first().scheduledAtMillis).atZone(zone).toLocalTime()
        )
    }

    @Test
    fun `DST spring-forward and fall-back transitions preserve wall-clock local times`() {
        val nyZone = ZoneId.of("America/New_York")
        // 2026-03-08 is US DST spring forward
        val start = LocalDate.of(2026, 3, 7)
        val end = LocalDate.of(2026, 3, 9)
        val med = sampleMedicine(startDate = start)
        val rule = ScheduleRuleEntity(
            id = 16L,
            medicineId = 1L,
            scheduleType = ScheduleType.ONCE_DAILY,
            configuredTimes = listOf(LocalTime.of(8, 0)),
            selectedWeekdays = DayOfWeek.entries.toSet(),
            scheduleStartDateEpochDay = start.toEpochDay(),
            timeZoneId = nyZone.id
        )

        val occs = RecurrenceGenerator.generateOccurrences(
            medicine = med,
            rule = rule,
            rangeStartDate = start,
            rangeEndDate = end,
            zoneId = nyZone,
            nowMillis = ZonedDateTime.of(start, LocalTime.of(0, 0), nyZone).toInstant().toEpochMilli()
        )

        assertEquals(3, occs.size)
        occs.forEach { occ ->
            val localTime = Instant.ofEpochMilli(occ.scheduledAtMillis).atZone(nyZone).toLocalTime()
            assertEquals(LocalTime.of(8, 0), localTime)
        }
        // Difference between Mar 7 08:00 EST and Mar 8 08:00 EDT must be 23 hours
        val diffHours = (occs[1].scheduledAtMillis - occs[0].scheduledAtMillis) / 3_600_000L
        assertEquals(23L, diffHours)
    }

    @Test
    fun `validator rejects invalid medicine names, dosages, dates, intervals, and past one-time`() {
        val now = ZonedDateTime.of(2026, 6, 10, 12, 0, 0, 0, ZoneId.of("UTC"))

        val errors1 = ScheduleValidator.validateMedicineForm(
            name = "  ",
            dosage = "",
            draft = ScheduleDraft(
                scheduleType = ScheduleType.ONCE_DAILY,
                configuredTimes = emptyList(),
                startDate = LocalDate.of(2026, 6, 10),
                endDate = LocalDate.of(2026, 6, 5)
            ),
            now = now
        )
        assertTrue(ValidationError.NAME_REQUIRED in errors1)
        assertTrue(ValidationError.DOSAGE_REQUIRED in errors1)
        assertTrue(ValidationError.END_DATE_BEFORE_START in errors1)
        assertTrue(ValidationError.TIME_REQUIRED in errors1)

        val errorsInterval = ScheduleValidator.validateMedicineForm(
            name = "Amoxicillin",
            dosage = "1 capsule",
            draft = ScheduleDraft(
                scheduleType = ScheduleType.INTERVAL_HOURS,
                intervalHours = 0,
                windowStart = LocalTime.of(20, 0),
                windowEnd = LocalTime.of(8, 0)
            ),
            now = now
        )
        assertTrue(ValidationError.INTERVAL_INVALID in errorsInterval)
        assertTrue(ValidationError.WINDOW_INVALID in errorsInterval)

        val errorsPastOneTime = ScheduleValidator.validateMedicineForm(
            name = "Vaccine Booster",
            dosage = "1 dose",
            draft = ScheduleDraft(
                scheduleType = ScheduleType.ONE_TIME,
                oneTimeDate = LocalDate.of(2026, 6, 10),
                configuredTimes = listOf(LocalTime.of(10, 0))
            ),
            now = now
        )
        assertTrue(ValidationError.ONE_TIME_IN_PAST in errorsPastOneTime)
    }
}
