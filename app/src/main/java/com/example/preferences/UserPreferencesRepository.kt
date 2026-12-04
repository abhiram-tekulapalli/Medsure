package com.example.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.NotificationPrivacy
import com.example.domain.model.RepeatMode
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormatPreference
import com.example.domain.model.UserPreferences
import com.example.domain.model.WaterReminderConfig
import com.example.domain.model.WaterScheduleMode
import com.example.domain.model.WaterUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.LocalTime
import java.time.format.DateTimeFormatter

val Context.medSureDataStore: DataStore<Preferences> by preferencesDataStore(name = "medsure_preferences")

class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>
) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val NOTIFICATION_PERMISSION_PROMPTED = booleanPreferencesKey("notification_permission_prompted")
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TIME_FORMAT = stringPreferencesKey("time_format")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val REPEAT_INTERVAL_MINUTES = intPreferencesKey("repeat_interval_minutes")
        val DEFAULT_SNOOZE_MINUTES = intPreferencesKey("default_snooze_minutes")
        val NOTIFICATION_SOUND = booleanPreferencesKey("notification_sound")
        val NOTIFICATION_VIBRATION = booleanPreferencesKey("notification_vibration")
        val NOTIFICATION_PRIVACY = stringPreferencesKey("notification_privacy")
        val ALARM_TONE_URI = stringPreferencesKey("alarm_tone_uri")
        val ALARM_TONE_TITLE = stringPreferencesKey("alarm_tone_title")
        val WATER_UNIT = stringPreferencesKey("water_unit")
        val WATER_DAILY_GOAL_ML = intPreferencesKey("water_daily_goal_ml")
        val WATER_GLASS_SIZE_ML = intPreferencesKey("water_glass_size_ml")
        val WATER_REMINDERS_ENABLED = booleanPreferencesKey("water_reminders_enabled")
        val WATER_SCHEDULE_MODE = stringPreferencesKey("water_schedule_mode")
        val WATER_INTERVAL_MINUTES = intPreferencesKey("water_interval_minutes")
        val WATER_WINDOW_START = stringPreferencesKey("water_window_start")
        val WATER_WINDOW_END = stringPreferencesKey("water_window_end")
        val WATER_CUSTOM_TIMES = stringPreferencesKey("water_custom_times")
    }

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> mapPreferences(prefs) }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun completeOnboardingWithLanguage(language: AppLanguage) {
        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.tag
            prefs[Keys.ONBOARDING_COMPLETED] = true
        }
    }

    suspend fun markNotificationPermissionPrompted() {
        dataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_PERMISSION_PROMPTED] = true
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.tag
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setTimeFormat(format: TimeFormatPreference) {
        dataStore.edit { prefs ->
            prefs[Keys.TIME_FORMAT] = format.name
        }
    }

    suspend fun setRepeatMode(mode: RepeatMode) {
        dataStore.edit { prefs ->
            prefs[Keys.REPEAT_MODE] = mode.name
        }
    }

    suspend fun setRepeatIntervalMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(1, 120)
        dataStore.edit { prefs ->
            prefs[Keys.REPEAT_INTERVAL_MINUTES] = clamped
        }
    }

    suspend fun setDefaultSnoozeMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(
            UserPreferences.MIN_SNOOZE_MINUTES,
            UserPreferences.MAX_SNOOZE_MINUTES
        )
        dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SNOOZE_MINUTES] = clamped
        }
    }

    suspend fun setNotificationSoundEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_SOUND] = enabled
        }
    }

    suspend fun setNotificationVibrationEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_VIBRATION] = enabled
        }
    }

    suspend fun setNotificationPrivacy(privacy: NotificationPrivacy) {
        dataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_PRIVACY] = privacy.name
        }
    }

    suspend fun setAlarmTone(uri: String?, title: String?) {
        dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.ALARM_TONE_URI)
                prefs.remove(Keys.ALARM_TONE_TITLE)
            } else {
                prefs[Keys.ALARM_TONE_URI] = uri
                if (title.isNullOrBlank()) {
                    prefs.remove(Keys.ALARM_TONE_TITLE)
                } else {
                    prefs[Keys.ALARM_TONE_TITLE] = title
                }
            }
        }
    }

    suspend fun updateWaterConfig(
        transform: (WaterReminderConfig) -> WaterReminderConfig
    ): WaterReminderConfig {
        var saved = WaterReminderConfig()
        dataStore.edit { prefs ->
            val current = mapWaterConfig(prefs)
            val updated = transform(current).normalized()
            writeWaterConfig(prefs, updated)
            saved = updated
        }
        return saved
    }

    suspend fun restoreFromBackup(restored: UserPreferences) {
        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = restored.language.tag
            prefs[Keys.THEME_MODE] = restored.themeMode.name
            prefs[Keys.TIME_FORMAT] = restored.timeFormat.name
            prefs[Keys.REPEAT_MODE] = restored.repeatMode.name
            prefs[Keys.REPEAT_INTERVAL_MINUTES] = restored.repeatIntervalMinutes.coerceIn(1, 120)
            prefs[Keys.DEFAULT_SNOOZE_MINUTES] = restored.defaultSnoozeMinutes.coerceIn(
                UserPreferences.MIN_SNOOZE_MINUTES,
                UserPreferences.MAX_SNOOZE_MINUTES
            )
            prefs[Keys.NOTIFICATION_SOUND] = restored.notificationSoundEnabled
            prefs[Keys.NOTIFICATION_VIBRATION] = restored.notificationVibrationEnabled
            prefs[Keys.NOTIFICATION_PRIVACY] = restored.notificationPrivacy.name
            if (restored.alarmToneUri.isNullOrBlank()) {
                prefs.remove(Keys.ALARM_TONE_URI)
                prefs.remove(Keys.ALARM_TONE_TITLE)
            } else {
                prefs[Keys.ALARM_TONE_URI] = restored.alarmToneUri
                if (restored.alarmToneTitle.isNullOrBlank()) {
                    prefs.remove(Keys.ALARM_TONE_TITLE)
                } else {
                    prefs[Keys.ALARM_TONE_TITLE] = restored.alarmToneTitle
                }
            }
            writeWaterConfig(prefs, restored.waterConfig.normalized())
        }
    }

    private fun writeWaterConfig(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        config: WaterReminderConfig
    ) {
        prefs[Keys.WATER_UNIT] = config.unit.name
        prefs[Keys.WATER_DAILY_GOAL_ML] = config.dailyGoalMl
        prefs[Keys.WATER_GLASS_SIZE_ML] = config.glassSizeMl
        prefs[Keys.WATER_REMINDERS_ENABLED] = config.remindersEnabled
        prefs[Keys.WATER_SCHEDULE_MODE] = config.scheduleMode.name
        prefs[Keys.WATER_INTERVAL_MINUTES] = config.intervalMinutes
        prefs[Keys.WATER_WINDOW_START] = config.windowStart.format(timeFormatter)
        prefs[Keys.WATER_WINDOW_END] = config.windowEnd.format(timeFormatter)
        prefs[Keys.WATER_CUSTOM_TIMES] = config.customTimes.joinToString(",") { it.format(timeFormatter) }
    }

    private fun mapWaterConfig(prefs: Preferences): WaterReminderConfig {
        val unit = prefs[Keys.WATER_UNIT]?.let { name ->
            WaterUnit.entries.firstOrNull { it.name == name }
        } ?: WaterUnit.GLASSES

        val scheduleMode = prefs[Keys.WATER_SCHEDULE_MODE]?.let { name ->
            WaterScheduleMode.entries.firstOrNull { it.name == name }
        } ?: WaterScheduleMode.INTERVAL

        val windowStart = prefs[Keys.WATER_WINDOW_START]?.let { parseLocalTimeOrNull(it) }
            ?: WaterReminderConfig.DEFAULT_WINDOW_START
        val windowEnd = prefs[Keys.WATER_WINDOW_END]?.let { parseLocalTimeOrNull(it) }
            ?: WaterReminderConfig.DEFAULT_WINDOW_END

        val customTimes = prefs[Keys.WATER_CUSTOM_TIMES]?.let { raw ->
            if (raw.isBlank()) {
                emptyList()
            } else {
                raw.split(",")
                    .mapNotNull { token -> parseLocalTimeOrNull(token.trim()) }
            }
        } ?: WaterReminderConfig.DEFAULT_CUSTOM_TIMES

        return WaterReminderConfig(
            unit = unit,
            dailyGoalMl = prefs[Keys.WATER_DAILY_GOAL_ML]
                ?: WaterReminderConfig.DEFAULT_DAILY_GOAL_ML,
            glassSizeMl = prefs[Keys.WATER_GLASS_SIZE_ML]
                ?: WaterReminderConfig.DEFAULT_GLASS_SIZE_ML,
            remindersEnabled = prefs[Keys.WATER_REMINDERS_ENABLED] ?: false,
            scheduleMode = scheduleMode,
            intervalMinutes = prefs[Keys.WATER_INTERVAL_MINUTES]
                ?: WaterReminderConfig.DEFAULT_INTERVAL_MINUTES,
            windowStart = windowStart,
            windowEnd = windowEnd,
            customTimes = customTimes
        ).normalized()
    }

    private fun parseLocalTimeOrNull(raw: String): LocalTime? {
        return runCatching { LocalTime.parse(raw, timeFormatter) }.getOrNull()
    }

    private fun mapPreferences(prefs: Preferences): UserPreferences {
        return UserPreferences(
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            hasPromptedNotificationPermission = prefs[Keys.NOTIFICATION_PERMISSION_PROMPTED] ?: false,
            language = AppLanguage.fromTag(prefs[Keys.LANGUAGE]),
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            } ?: ThemeMode.SYSTEM,
            timeFormat = prefs[Keys.TIME_FORMAT]?.let { name ->
                TimeFormatPreference.entries.firstOrNull { it.name == name }
            } ?: TimeFormatPreference.HOUR_12,
            repeatMode = prefs[Keys.REPEAT_MODE]?.let { name ->
                RepeatMode.entries.firstOrNull { it.name == name }
            } ?: RepeatMode.NOTIFY_ONCE,
            repeatIntervalMinutes = (prefs[Keys.REPEAT_INTERVAL_MINUTES]
                ?: UserPreferences.DEFAULT_REPEAT_INTERVAL_MINUTES).coerceIn(1, 120),
            defaultSnoozeMinutes = (prefs[Keys.DEFAULT_SNOOZE_MINUTES]
                ?: UserPreferences.DEFAULT_SNOOZE_MINUTES).coerceIn(
                UserPreferences.MIN_SNOOZE_MINUTES,
                UserPreferences.MAX_SNOOZE_MINUTES
            ),
            notificationSoundEnabled = prefs[Keys.NOTIFICATION_SOUND] ?: true,
            notificationVibrationEnabled = prefs[Keys.NOTIFICATION_VIBRATION] ?: true,
            notificationPrivacy = prefs[Keys.NOTIFICATION_PRIVACY]?.let { name ->
                NotificationPrivacy.entries.firstOrNull { it.name == name }
            } ?: NotificationPrivacy.SHOW_DETAILS,
            alarmToneUri = prefs[Keys.ALARM_TONE_URI]?.takeIf { it.isNotBlank() },
            alarmToneTitle = prefs[Keys.ALARM_TONE_TITLE]?.takeIf { it.isNotBlank() },
            waterConfig = mapWaterConfig(prefs)
        )
    }
}
