package com.example.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

enum class MedicineForm {
    TABLET,
    CAPSULE,
    SYRUP,
    DROPS,
    INJECTION,
    OTHER
}

enum class ScheduleType {
    ONCE_DAILY,
    MULTIPLE_DAILY,
    WEEKLY_DAYS,
    INTERVAL_HOURS,
    ONE_TIME,
    CUSTOM
}

enum class DoseStatus {
    SCHEDULED,
    DUE,
    SNOOZED,
    TAKEN,
    SKIPPED,
    MISSED;

    val isActionable: Boolean
        get() = this == SCHEDULED || this == DUE || this == SNOOZED

    val isTerminal: Boolean
        get() = this == TAKEN || this == SKIPPED || this == MISSED
}

enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    HINDI("hi");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: ENGLISH
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class TimeFormatPreference {
    HOUR_12,
    HOUR_24
}

enum class RepeatMode {
    NOTIFY_ONCE,
    REPEAT_UNTIL_ACKNOWLEDGED
}

enum class NotificationPrivacy {
    SHOW_DETAILS,
    HIDE_SENSITIVE_ON_LOCK_SCREEN
}

data class UserPreferences(
    val hasCompletedOnboarding: Boolean = false,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val timeFormat: TimeFormatPreference = TimeFormatPreference.HOUR_12,
    val repeatMode: RepeatMode = RepeatMode.NOTIFY_ONCE,
    val repeatIntervalMinutes: Int = DEFAULT_REPEAT_INTERVAL_MINUTES,
    val defaultSnoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val notificationSoundEnabled: Boolean = true,
    val notificationVibrationEnabled: Boolean = true,
    val notificationPrivacy: NotificationPrivacy = NotificationPrivacy.SHOW_DETAILS,
    val alarmToneUri: String? = null,
    val alarmToneTitle: String? = null
) {
    companion object {
        const val DEFAULT_REPEAT_INTERVAL_MINUTES = 10
        const val DEFAULT_SNOOZE_MINUTES = 10
        const val MIN_SNOOZE_MINUTES = 1
        const val MAX_SNOOZE_MINUTES = 180
        val PRESET_REPEAT_INTERVALS = listOf(5, 10, 15, 20, 30)
        val PRESET_SNOOZE_DURATIONS = listOf(5, 10, 15, 30, 60)
    }
}

data class ScheduleDraft(
    val scheduleType: ScheduleType = ScheduleType.ONCE_DAILY,
    val configuredTimes: List<LocalTime> = listOf(LocalTime.of(8, 0)),
    val selectedWeekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val intervalHours: Int = 8,
    val windowStart: LocalTime = LocalTime.of(8, 0),
    val windowEnd: LocalTime = LocalTime.of(22, 0),
    val useDailyWindow: Boolean = false,
    val startDate: LocalDate = LocalDate.now(),
    val endDate: LocalDate? = null,
    val oneTimeDate: LocalDate = LocalDate.now()
)
