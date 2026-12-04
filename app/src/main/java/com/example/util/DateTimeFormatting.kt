package com.example.util

import android.content.res.Resources
import com.example.R
import com.example.data.entities.ScheduleRuleEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.domain.model.ScheduleType
import com.example.domain.model.TimeFormatPreference
import com.example.localization.LocaleHelper
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object DateTimeFormatting {

    private val patternCache = ConcurrentHashMap<String, DateTimeFormatter>()
    private val styleCache = ConcurrentHashMap<String, DateTimeFormatter>()

    private fun patternFormatter(pattern: String, language: AppLanguage): DateTimeFormatter {
        val key = "${language.tag}|$pattern"
        return patternCache.getOrPut(key) {
            DateTimeFormatter.ofPattern(pattern, LocaleHelper.localeFor(language))
        }
    }

    private fun dateStyleFormatter(style: FormatStyle, language: AppLanguage): DateTimeFormatter {
        val key = "${language.tag}|${style.name}"
        return styleCache.getOrPut(key) {
            DateTimeFormatter.ofLocalizedDate(style).withLocale(LocaleHelper.localeFor(language))
        }
    }

    fun formatTime(
        time: LocalTime,
        preference: TimeFormatPreference,
        language: AppLanguage
    ): String {
        val pattern = when (preference) {
            TimeFormatPreference.HOUR_12 -> "h:mm a"
            TimeFormatPreference.HOUR_24 -> "HH:mm"
        }
        return time.format(patternFormatter(pattern, language))
    }

    fun formatTimeFromMillis(
        epochMillis: Long,
        preference: TimeFormatPreference,
        language: AppLanguage,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val localTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime()
        return formatTime(localTime, preference, language)
    }

    fun formatDate(
        date: LocalDate,
        language: AppLanguage
    ): String = date.format(dateStyleFormatter(FormatStyle.MEDIUM, language))

    fun formatFullDate(
        date: LocalDate,
        language: AppLanguage
    ): String = date.format(dateStyleFormatter(FormatStyle.FULL, language))

    fun formatDateFromMillis(
        epochMillis: Long,
        language: AppLanguage,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return formatDate(localDate, language)
    }

    fun formatWeekdayShort(day: DayOfWeek, resources: Resources): String = when (day) {
        DayOfWeek.MONDAY -> resources.getString(R.string.weekday_mon_short)
        DayOfWeek.TUESDAY -> resources.getString(R.string.weekday_tue_short)
        DayOfWeek.WEDNESDAY -> resources.getString(R.string.weekday_wed_short)
        DayOfWeek.THURSDAY -> resources.getString(R.string.weekday_thu_short)
        DayOfWeek.FRIDAY -> resources.getString(R.string.weekday_fri_short)
        DayOfWeek.SATURDAY -> resources.getString(R.string.weekday_sat_short)
        DayOfWeek.SUNDAY -> resources.getString(R.string.weekday_sun_short)
    }

    fun formatMedicineForm(form: MedicineForm, resources: Resources): String = when (form) {
        MedicineForm.TABLET -> resources.getString(R.string.form_tablet)
        MedicineForm.CAPSULE -> resources.getString(R.string.form_capsule)
        MedicineForm.SYRUP -> resources.getString(R.string.form_syrup)
        MedicineForm.DROPS -> resources.getString(R.string.form_drops)
        MedicineForm.INJECTION -> resources.getString(R.string.form_injection)
        MedicineForm.OTHER -> resources.getString(R.string.form_other)
    }

    fun formatScheduleType(type: ScheduleType, resources: Resources): String = when (type) {
        ScheduleType.ONCE_DAILY -> resources.getString(R.string.schedule_once_daily)
        ScheduleType.MULTIPLE_DAILY -> resources.getString(R.string.schedule_multiple_daily)
        ScheduleType.WEEKLY_DAYS -> resources.getString(R.string.schedule_weekly_days)
        ScheduleType.INTERVAL_HOURS -> resources.getString(R.string.schedule_interval)
        ScheduleType.ONE_TIME -> resources.getString(R.string.schedule_one_time)
        ScheduleType.CUSTOM -> resources.getString(R.string.schedule_custom)
    }

    fun formatDoseStatus(status: DoseStatus, resources: Resources): String = when (status) {
        DoseStatus.SCHEDULED -> resources.getString(R.string.status_upcoming)
        DoseStatus.DUE -> resources.getString(R.string.status_due)
        DoseStatus.SNOOZED -> resources.getString(R.string.status_snoozed)
        DoseStatus.TAKEN -> resources.getString(R.string.status_taken)
        DoseStatus.SKIPPED -> resources.getString(R.string.status_skipped)
        DoseStatus.MISSED -> resources.getString(R.string.status_missed)
    }

    fun formatScheduleSummary(
        rule: ScheduleRuleEntity,
        resources: Resources,
        timeFormat: TimeFormatPreference,
        language: AppLanguage
    ): String {
        val sortedTimes = rule.configuredTimes.sorted()
        val formattedTimes = sortedTimes.joinToString(", ") {
            formatTime(it, timeFormat, language)
        }
        val formattedDays = rule.selectedWeekdays
            .sortedBy { it.value }
            .joinToString(", ") { formatWeekdayShort(it, resources) }

        return when (rule.scheduleType) {
            ScheduleType.ONCE_DAILY -> {
                val t = sortedTimes.firstOrNull()?.let { formatTime(it, timeFormat, language) } ?: ""
                resources.getString(R.string.schedule_summary_once_daily, t)
            }
            ScheduleType.MULTIPLE_DAILY -> {
                resources.getQuantityString(
                    R.plurals.schedule_summary_multiple_daily,
                    sortedTimes.size,
                    sortedTimes.size,
                    formattedTimes
                )
            }
            ScheduleType.WEEKLY_DAYS -> {
                resources.getString(
                    R.string.schedule_summary_weekly,
                    formattedDays,
                    formattedTimes
                )
            }
            ScheduleType.INTERVAL_HOURS -> {
                val hours = rule.intervalHours ?: 8
                val start = (rule.windowStart ?: LocalTime.of(8, 0)).let {
                    formatTime(it, timeFormat, language)
                }
                val end = (rule.windowEnd ?: LocalTime.of(22, 0)).let {
                    formatTime(it, timeFormat, language)
                }
                resources.getString(R.string.schedule_summary_interval, hours, start, end)
            }
            ScheduleType.ONE_TIME -> {
                val date = LocalDate.ofEpochDay(rule.oneTimeDateEpochDay ?: rule.scheduleStartDateEpochDay)
                val t = sortedTimes.firstOrNull()?.let { formatTime(it, timeFormat, language) } ?: ""
                resources.getString(
                    R.string.schedule_summary_one_time,
                    formatDate(date, language),
                    t
                )
            }
            ScheduleType.CUSTOM -> {
                resources.getString(
                    R.string.schedule_summary_custom,
                    formattedDays,
                    formattedTimes
                )
            }
        }
    }

    fun greetingResId(hourOfDay: Int = LocalTime.now().hour): Int = when (hourOfDay) {
        in 4..11 -> R.string.greeting_morning
        in 12..16 -> R.string.greeting_afternoon
        else -> R.string.greeting_evening
    }

    fun backupFileName(date: LocalDate = LocalDate.now()): String {
        val iso = date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US))
        return "MedSure_Backup_${iso}.json"
    }
}
