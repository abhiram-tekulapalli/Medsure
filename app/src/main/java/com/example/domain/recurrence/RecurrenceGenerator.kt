package com.example.domain.recurrence

import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.domain.model.DoseStatus
import com.example.domain.model.ScheduleDraft
import com.example.domain.model.ScheduleType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class ValidationError {
    NAME_REQUIRED,
    DOSAGE_REQUIRED,
    END_DATE_BEFORE_START,
    TIME_REQUIRED,
    WEEKDAYS_REQUIRED,
    INTERVAL_INVALID,
    WINDOW_INVALID,
    ONE_TIME_IN_PAST
}

object ScheduleValidator {

    fun validateMedicineForm(
        name: String,
        dosage: String,
        draft: ScheduleDraft,
        now: ZonedDateTime = ZonedDateTime.now(),
        allowPastOneTime: Boolean = false
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()

        if (name.trim().isEmpty()) {
            errors.add(ValidationError.NAME_REQUIRED)
        }
        if (dosage.trim().isEmpty()) {
            errors.add(ValidationError.DOSAGE_REQUIRED)
        }
        if (draft.scheduleType != ScheduleType.ONE_TIME &&
            draft.endDate != null &&
            draft.endDate.isBefore(draft.startDate)
        ) {
            errors.add(ValidationError.END_DATE_BEFORE_START)
        }

        when (draft.scheduleType) {
            ScheduleType.ONCE_DAILY -> {
                if (draft.configuredTimes.isEmpty()) {
                    errors.add(ValidationError.TIME_REQUIRED)
                }
            }
            ScheduleType.MULTIPLE_DAILY -> {
                if (draft.configuredTimes.isEmpty()) {
                    errors.add(ValidationError.TIME_REQUIRED)
                }
            }
            ScheduleType.WEEKLY_DAYS -> {
                if (draft.selectedWeekdays.isEmpty()) {
                    errors.add(ValidationError.WEEKDAYS_REQUIRED)
                }
                if (draft.configuredTimes.isEmpty()) {
                    errors.add(ValidationError.TIME_REQUIRED)
                }
            }
            ScheduleType.INTERVAL_HOURS -> {
                if (draft.intervalHours !in 1..24) {
                    errors.add(ValidationError.INTERVAL_INVALID)
                }
                if (!draft.windowEnd.isAfter(draft.windowStart)) {
                    errors.add(ValidationError.WINDOW_INVALID)
                }
            }
            ScheduleType.ONE_TIME -> {
                val time = draft.configuredTimes.firstOrNull()
                if (time == null) {
                    errors.add(ValidationError.TIME_REQUIRED)
                } else if (!allowPastOneTime) {
                    val target = ZonedDateTime.of(draft.oneTimeDate, time, now.zone)
                    if (!target.isAfter(now.minusSeconds(30))) {
                        errors.add(ValidationError.ONE_TIME_IN_PAST)
                    }
                }
            }
            ScheduleType.CUSTOM -> {
                if (draft.selectedWeekdays.isEmpty()) {
                    errors.add(ValidationError.WEEKDAYS_REQUIRED)
                }
                if (draft.configuredTimes.isEmpty()) {
                    errors.add(ValidationError.TIME_REQUIRED)
                }
                if (draft.useDailyWindow && !draft.windowEnd.isAfter(draft.windowStart)) {
                    errors.add(ValidationError.WINDOW_INVALID)
                }
            }
        }

        return errors
    }
}

object RecurrenceGenerator {

    const val DEFAULT_GRACE_MINUTES = 120L
    const val MIN_GRACE_MINUTES = 15L

    /**
     * Generates deterministic, timezone- and DST-aware [DoseOccurrenceEntity] entries for the
     * given [medicine] and [rule] within `[rangeStartDate, rangeEndDate]` inclusive.
     */
    fun generateOccurrences(
        medicine: MedicineEntity,
        rule: ScheduleRuleEntity,
        rangeStartDate: LocalDate,
        rangeEndDate: LocalDate,
        zoneId: ZoneId = runCatching { ZoneId.of(rule.timeZoneId) }.getOrElse { ZoneId.systemDefault() },
        nowMillis: Long = System.currentTimeMillis()
    ): List<DoseOccurrenceEntity> {
        if (!medicine.active || medicine.deleted || !rule.active) return emptyList()
        if (rangeEndDate.isBefore(rangeStartDate)) return emptyList()

        val rawTimestamps = mutableListOf<Long>()

        when (rule.scheduleType) {
            ScheduleType.ONE_TIME -> {
                val targetDate = LocalDate.ofEpochDay(
                    rule.oneTimeDateEpochDay ?: rule.scheduleStartDateEpochDay
                )
                val targetTime = rule.configuredTimes.firstOrNull() ?: return emptyList()
                if (!targetDate.isBefore(rangeStartDate) && !targetDate.isAfter(rangeEndDate)) {
                    val triggerMillis = ZonedDateTime.of(targetDate, targetTime, zoneId)
                        .toInstant()
                        .toEpochMilli()
                    rawTimestamps.add(triggerMillis)
                }
            }
            else -> {
                val ruleStart = LocalDate.ofEpochDay(rule.scheduleStartDateEpochDay)
                val ruleEnd = rule.scheduleEndDateEpochDay?.let { LocalDate.ofEpochDay(it) }
                val medStart = LocalDate.ofEpochDay(medicine.startDateEpochDay)
                val medEnd = medicine.endDateEpochDay?.let { LocalDate.ofEpochDay(it) }

                val effectiveStart = maxOf(rangeStartDate, ruleStart, medStart)
                val effectiveEnd = listOfNotNull(rangeEndDate, ruleEnd, medEnd).minOrNull()
                    ?: rangeEndDate

                if (effectiveEnd.isBefore(effectiveStart)) return emptyList()

                var currentDate = effectiveStart
                while (!currentDate.isAfter(effectiveEnd)) {
                    val dayTimes = timesForDate(rule, currentDate)
                    for (time in dayTimes) {
                        val triggerMillis = ZonedDateTime.of(currentDate, time, zoneId)
                            .toInstant()
                            .toEpochMilli()
                        rawTimestamps.add(triggerMillis)
                    }
                    currentDate = currentDate.plusDays(1)
                }
            }
        }

        val sortedUnique = rawTimestamps.distinct().sorted()
        if (sortedUnique.isEmpty()) return emptyList()

        return sortedUnique.mapIndexed { index, scheduledAt ->
            val defaultExpiry = scheduledAt + DEFAULT_GRACE_MINUTES * 60_000L
            val nextScheduled = sortedUnique.getOrNull(index + 1)
            val expiryAt = if (nextScheduled != null && nextScheduled < defaultExpiry) {
                maxOf(scheduledAt + MIN_GRACE_MINUTES * 60_000L, nextScheduled - 60_000L)
            } else {
                defaultExpiry
            }

            val initialStatus = when {
                expiryAt <= nowMillis -> DoseStatus.MISSED
                scheduledAt <= nowMillis -> DoseStatus.DUE
                else -> DoseStatus.SCHEDULED
            }

            DoseOccurrenceEntity(
                id = 0L,
                medicineId = medicine.id,
                scheduleRuleId = rule.id,
                medicineNameSnapshot = medicine.name,
                dosageSnapshot = medicine.dosageText,
                medicineFormSnapshot = medicine.medicineForm,
                instructionsSnapshot = medicine.instructions,
                scheduledAtMillis = scheduledAt,
                effectiveTriggerAtMillis = scheduledAt,
                status = initialStatus,
                actionAtMillis = null,
                snoozeCount = 0,
                repeatCount = 0,
                expiryAtMillis = expiryAt
            )
        }
    }

    private fun timesForDate(rule: ScheduleRuleEntity, date: LocalDate): List<LocalTime> {
        return when (rule.scheduleType) {
            ScheduleType.ONCE_DAILY -> {
                listOfNotNull(rule.configuredTimes.sorted().firstOrNull())
            }
            ScheduleType.MULTIPLE_DAILY -> {
                rule.configuredTimes.distinct().sorted()
            }
            ScheduleType.WEEKLY_DAYS -> {
                if (date.dayOfWeek in rule.selectedWeekdays) {
                    rule.configuredTimes.distinct().sorted()
                } else {
                    emptyList()
                }
            }
            ScheduleType.INTERVAL_HOURS -> {
                val interval = rule.intervalHours?.takeIf { it in 1..24 } ?: return emptyList()
                val start = rule.windowStart ?: LocalTime.of(8, 0)
                val end = rule.windowEnd ?: LocalTime.of(23, 59)
                if (end.isBefore(start)) return emptyList()
                generateIntervalTimes(start, end, interval)
            }
            ScheduleType.CUSTOM -> {
                val days = rule.selectedWeekdays.ifEmpty { DayOfWeek.entries.toSet() }
                if (date.dayOfWeek !in days) return emptyList()
                val times = rule.configuredTimes.distinct().sorted()
                val winStart = rule.windowStart
                val winEnd = rule.windowEnd
                if (winStart != null && winEnd != null && !winEnd.isBefore(winStart)) {
                    times.filter { !it.isBefore(winStart) && !it.isAfter(winEnd) }
                } else {
                    times
                }
            }
            ScheduleType.ONE_TIME -> emptyList()
        }
    }

    internal fun generateIntervalTimes(
        windowStart: LocalTime,
        windowEnd: LocalTime,
        intervalHours: Int
    ): List<LocalTime> {
        if (intervalHours !in 1..24 || windowEnd.isBefore(windowStart)) return emptyList()
        val result = mutableListOf<LocalTime>()
        val startMinutes = windowStart.hour * 60 + windowStart.minute
        val endMinutes = windowEnd.hour * 60 + windowEnd.minute
        val stepMinutes = intervalHours * 60
        var currentMinutes = startMinutes
        while (currentMinutes <= endMinutes && currentMinutes < 24 * 60) {
            result.add(LocalTime.of(currentMinutes / 60, currentMinutes % 60))
            currentMinutes += stepMinutes
        }
        return result
    }
}
