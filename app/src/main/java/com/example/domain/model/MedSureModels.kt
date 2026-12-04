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
    HINDI("hi"),
    TELUGU("te");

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

enum class WaterUnit {
    GLASSES,
    ML
}

enum class WaterScheduleMode {
    INTERVAL,
    CUSTOM_TIMES
}

data class WaterReminderConfig(
    val unit: WaterUnit = WaterUnit.GLASSES,
    val dailyGoalMl: Int = DEFAULT_DAILY_GOAL_ML,
    val glassSizeMl: Int = DEFAULT_GLASS_SIZE_ML,
    val remindersEnabled: Boolean = false,
    val scheduleMode: WaterScheduleMode = WaterScheduleMode.INTERVAL,
    val intervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
    val windowStart: LocalTime = DEFAULT_WINDOW_START,
    val windowEnd: LocalTime = DEFAULT_WINDOW_END,
    val customTimes: List<LocalTime> = DEFAULT_CUSTOM_TIMES
) {
    fun normalized(): WaterReminderConfig {
        val clampedGlass = glassSizeMl.coerceIn(MIN_GLASS_SIZE_ML, MAX_GLASS_SIZE_ML)
        val clampedGoal = dailyGoalMl.coerceIn(MIN_DAILY_GOAL_ML, MAX_DAILY_GOAL_ML)
        val clampedInterval = intervalMinutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
        val distinctSortedTimes = customTimes.distinct().sorted()
        return copy(
            dailyGoalMl = clampedGoal,
            glassSizeMl = clampedGlass,
            intervalMinutes = clampedInterval,
            customTimes = distinctSortedTimes
        )
    }

    companion object {
        const val DEFAULT_DAILY_GOAL_ML = 2000
        const val MIN_DAILY_GOAL_ML = 500
        const val MAX_DAILY_GOAL_ML = 6000
        const val DEFAULT_GLASS_SIZE_ML = 250
        const val MIN_GLASS_SIZE_ML = 100
        const val MAX_GLASS_SIZE_ML = 500
        const val DEFAULT_INTERVAL_MINUTES = 120
        const val MIN_INTERVAL_MINUTES = 15
        const val MAX_INTERVAL_MINUTES = 720
        val PRESET_INTERVAL_MINUTES = listOf(60, 90, 120, 180)
        val PRESET_GLASS_SIZES_ML = listOf(200, 250, 300, 350)
        val DEFAULT_WINDOW_START: LocalTime = LocalTime.of(8, 0)
        val DEFAULT_WINDOW_END: LocalTime = LocalTime.of(22, 0)
        val DEFAULT_CUSTOM_TIMES: List<LocalTime> = listOf(
            LocalTime.of(9, 0),
            LocalTime.of(13, 0),
            LocalTime.of(17, 0),
            LocalTime.of(21, 0)
        )
    }
}

data class UserPreferences(
    val hasCompletedOnboarding: Boolean = false,
    val hasPromptedNotificationPermission: Boolean = false,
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
    val alarmToneTitle: String? = null,
    val waterConfig: WaterReminderConfig = WaterReminderConfig()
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
