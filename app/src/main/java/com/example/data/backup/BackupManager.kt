package com.example.data.backup

import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.data.entities.WaterLogEntity
import com.example.data.repository.MedSureRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.domain.model.NotificationPrivacy
import com.example.domain.model.RepeatMode
import com.example.domain.model.ScheduleType
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormatPreference
import com.example.domain.model.UserPreferences
import com.example.domain.model.WaterReminderConfig
import com.example.domain.model.WaterScheduleMode
import com.example.domain.model.WaterUnit
import com.example.domain.scheduler.ReminderSchedulerEngine
import com.example.preferences.UserPreferencesRepository
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class RestoreMode {
    MERGE,
    REPLACE
}

data class ParsedBackup(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val preferences: UserPreferences?,
    val medicines: List<MedicineEntity>,
    val scheduleRules: List<ScheduleRuleEntity>,
    val doseOccurrences: List<DoseOccurrenceEntity>,
    val waterLogs: List<WaterLogEntity> = emptyList()
) {
    val historyCount: Int
        get() = doseOccurrences.count { it.status.isTerminal }
}

sealed class BackupParseResult {
    data class Success(val backup: ParsedBackup) : BackupParseResult()
    data object InvalidFormat : BackupParseResult()
    data class UnsupportedVersion(val version: Int) : BackupParseResult()
    data object CorruptedData : BackupParseResult()
}

class BackupManager(
    private val repository: MedSureRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val schedulerEngine: ReminderSchedulerEngine
) {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    suspend fun exportToJson(nowMillis: Long = System.currentTimeMillis()): String {
        val (medicines, rules, occurrences) = repository.getAllDataForBackup()
        val waterLogs = repository.getAllWaterLogsForBackup()
        val prefs = preferencesRepository.getSnapshot()

        val root = JSONObject().apply {
            put("app", APP_IDENTIFIER)
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAtMillis", nowMillis)
            put("preferences", encodePreferences(prefs))
            put("medicines", JSONArray().apply {
                medicines.forEach { put(encodeMedicine(it)) }
            })
            put("scheduleRules", JSONArray().apply {
                rules.forEach { put(encodeRule(it)) }
            })
            put("doseOccurrences", JSONArray().apply {
                occurrences.forEach { put(encodeOccurrence(it)) }
            })
            put("waterLogs", JSONArray().apply {
                waterLogs.forEach { put(encodeWaterLog(it)) }
            })
        }
        return root.toString(2)
    }

    fun parseAndValidate(jsonText: String): BackupParseResult {
        if (jsonText.isBlank()) return BackupParseResult.InvalidFormat

        val root = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: return BackupParseResult.InvalidFormat

        if (root.optString("app", "") != APP_IDENTIFIER) {
            return BackupParseResult.InvalidFormat
        }
        if (!root.has("schemaVersion")) {
            return BackupParseResult.InvalidFormat
        }
        val schemaVersion = runCatching { root.getInt("schemaVersion") }.getOrNull()
            ?: return BackupParseResult.InvalidFormat

        if (schemaVersion != CURRENT_SCHEMA_VERSION) {
            return BackupParseResult.UnsupportedVersion(schemaVersion)
        }

        val exportedAt = root.optLong("exportedAtMillis", 0L)
        if (exportedAt <= 0L) {
            return BackupParseResult.CorruptedData
        }

        if (!root.has("medicines") || !root.has("scheduleRules") || !root.has("doseOccurrences")) {
            return BackupParseResult.CorruptedData
        }

        return try {
            val medsArray = root.getJSONArray("medicines")
            val rulesArray = root.getJSONArray("scheduleRules")
            val occsArray = root.getJSONArray("doseOccurrences")

            val medicines = (0 until medsArray.length()).map { idx ->
                decodeMedicine(medsArray.getJSONObject(idx))
            }
            val rules = (0 until rulesArray.length()).map { idx ->
                decodeRule(rulesArray.getJSONObject(idx))
            }
            val occurrences = (0 until occsArray.length()).map { idx ->
                decodeOccurrence(occsArray.getJSONObject(idx))
            }
            val waterLogsArray = root.optJSONArray("waterLogs")
            val waterLogs = if (waterLogsArray != null) {
                (0 until waterLogsArray.length()).mapNotNull { idx ->
                    runCatching { decodeWaterLog(waterLogsArray.getJSONObject(idx)) }.getOrNull()
                }
            } else {
                emptyList()
            }
            val preferences = root.optJSONObject("preferences")?.let { decodePreferences(it) }

            BackupParseResult.Success(
                ParsedBackup(
                    schemaVersion = schemaVersion,
                    exportedAtMillis = exportedAt,
                    preferences = preferences,
                    medicines = medicines,
                    scheduleRules = rules,
                    doseOccurrences = occurrences,
                    waterLogs = waterLogs
                )
            )
        } catch (_: Exception) {
            BackupParseResult.CorruptedData
        }
    }

    suspend fun restore(
        backup: ParsedBackup,
        mode: RestoreMode,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (mode == RestoreMode.REPLACE) {
            val existingPending = repository.getPendingOccurrences()
            schedulerEngine.cancelAlarmsAndNotifications(existingPending)
            repository.replaceAllDataInTransaction(
                medicines = backup.medicines,
                rules = backup.scheduleRules,
                occurrences = backup.doseOccurrences,
                waterLogs = backup.waterLogs
            )
            backup.preferences?.let { preferencesRepository.restoreFromBackup(it) }
        } else {
            repository.mergeDataInTransaction(
                medicines = backup.medicines,
                rules = backup.scheduleRules,
                occurrences = backup.doseOccurrences,
                waterLogs = backup.waterLogs
            )
        }
        schedulerEngine.refreshAndScheduleAll(nowMillis = nowMillis)
    }

    private fun encodePreferences(prefs: UserPreferences): JSONObject = JSONObject().apply {
        put("language", prefs.language.tag)
        put("themeMode", prefs.themeMode.name)
        put("timeFormat", prefs.timeFormat.name)
        put("repeatMode", prefs.repeatMode.name)
        put("repeatIntervalMinutes", prefs.repeatIntervalMinutes)
        put("defaultSnoozeMinutes", prefs.defaultSnoozeMinutes)
        put("notificationSoundEnabled", prefs.notificationSoundEnabled)
        put("notificationVibrationEnabled", prefs.notificationVibrationEnabled)
        put("notificationPrivacy", prefs.notificationPrivacy.name)
        if (!prefs.alarmToneUri.isNullOrBlank()) {
            put("alarmToneUri", prefs.alarmToneUri)
        }
        if (!prefs.alarmToneTitle.isNullOrBlank()) {
            put("alarmToneTitle", prefs.alarmToneTitle)
        }
        put("waterConfig", encodeWaterConfig(prefs.waterConfig))
    }

    private fun decodePreferences(obj: JSONObject): UserPreferences {
        val waterConfig = obj.optJSONObject("waterConfig")?.let { decodeWaterConfig(it) }
            ?: WaterReminderConfig()
        return UserPreferences(
            hasCompletedOnboarding = true,
            language = AppLanguage.fromTag(obj.optString("language", "en")),
            themeMode = ThemeMode.entries.firstOrNull {
                it.name == obj.optString("themeMode")
            } ?: ThemeMode.SYSTEM,
            timeFormat = TimeFormatPreference.entries.firstOrNull {
                it.name == obj.optString("timeFormat")
            } ?: TimeFormatPreference.HOUR_12,
            repeatMode = RepeatMode.entries.firstOrNull {
                it.name == obj.optString("repeatMode")
            } ?: RepeatMode.NOTIFY_ONCE,
            repeatIntervalMinutes = obj.optInt(
                "repeatIntervalMinutes",
                UserPreferences.DEFAULT_REPEAT_INTERVAL_MINUTES
            ).coerceIn(1, 120),
            defaultSnoozeMinutes = obj.optInt(
                "defaultSnoozeMinutes",
                UserPreferences.DEFAULT_SNOOZE_MINUTES
            ).coerceIn(1, 180),
            notificationSoundEnabled = obj.optBoolean("notificationSoundEnabled", true),
            notificationVibrationEnabled = obj.optBoolean("notificationVibrationEnabled", true),
            notificationPrivacy = NotificationPrivacy.entries.firstOrNull {
                it.name == obj.optString("notificationPrivacy")
            } ?: NotificationPrivacy.SHOW_DETAILS,
            alarmToneUri = obj.optString("alarmToneUri", "").takeIf { it.isNotBlank() },
            alarmToneTitle = obj.optString("alarmToneTitle", "").takeIf { it.isNotBlank() },
            waterConfig = waterConfig
        )
    }

    private fun encodeWaterConfig(config: WaterReminderConfig): JSONObject = JSONObject().apply {
        put("unit", config.unit.name)
        put("dailyGoalMl", config.dailyGoalMl)
        put("glassSizeMl", config.glassSizeMl)
        put("remindersEnabled", config.remindersEnabled)
        put("scheduleMode", config.scheduleMode.name)
        put("intervalMinutes", config.intervalMinutes)
        put("windowStart", config.windowStart.format(timeFormatter))
        put("windowEnd", config.windowEnd.format(timeFormatter))
        put("customTimes", JSONArray().apply {
            config.customTimes.forEach { put(it.format(timeFormatter)) }
        })
    }

    private fun decodeWaterConfig(obj: JSONObject): WaterReminderConfig {
        val unit = WaterUnit.entries.firstOrNull { it.name == obj.optString("unit") }
            ?: WaterUnit.GLASSES
        val scheduleMode = WaterScheduleMode.entries.firstOrNull {
            it.name == obj.optString("scheduleMode")
        } ?: WaterScheduleMode.INTERVAL
        val windowStart = obj.optString("windowStart", "").takeIf { it.isNotBlank() }?.let {
            runCatching { LocalTime.parse(it, timeFormatter) }.getOrNull()
        } ?: WaterReminderConfig.DEFAULT_WINDOW_START
        val windowEnd = obj.optString("windowEnd", "").takeIf { it.isNotBlank() }?.let {
            runCatching { LocalTime.parse(it, timeFormatter) }.getOrNull()
        } ?: WaterReminderConfig.DEFAULT_WINDOW_END
        val timesArr = obj.optJSONArray("customTimes")
        val customTimes = if (timesArr != null) {
            (0 until timesArr.length()).mapNotNull { idx ->
                runCatching { LocalTime.parse(timesArr.getString(idx), timeFormatter) }.getOrNull()
            }
        } else {
            WaterReminderConfig.DEFAULT_CUSTOM_TIMES
        }
        return WaterReminderConfig(
            unit = unit,
            dailyGoalMl = obj.optInt("dailyGoalMl", WaterReminderConfig.DEFAULT_DAILY_GOAL_ML),
            glassSizeMl = obj.optInt("glassSizeMl", WaterReminderConfig.DEFAULT_GLASS_SIZE_ML),
            remindersEnabled = obj.optBoolean("remindersEnabled", false),
            scheduleMode = scheduleMode,
            intervalMinutes = obj.optInt("intervalMinutes", WaterReminderConfig.DEFAULT_INTERVAL_MINUTES),
            windowStart = windowStart,
            windowEnd = windowEnd,
            customTimes = customTimes
        ).normalized()
    }

    private fun encodeWaterLog(log: WaterLogEntity): JSONObject = JSONObject().apply {
        put("id", log.id)
        put("loggedAtMillis", log.loggedAtMillis)
        put("amountMl", log.amountMl)
    }

    private fun decodeWaterLog(obj: JSONObject): WaterLogEntity {
        val amountMl = obj.getInt("amountMl")
        require(amountMl > 0)
        return WaterLogEntity(
            id = obj.optLong("id", 0L),
            loggedAtMillis = obj.getLong("loggedAtMillis"),
            amountMl = amountMl.coerceIn(1, 5000)
        )
    }

    private fun encodeMedicine(med: MedicineEntity): JSONObject = JSONObject().apply {
        put("id", med.id)
        put("name", med.name)
        put("dosageText", med.dosageText)
        put("medicineForm", med.medicineForm.name)
        put("instructions", med.instructions)
        put("startDateEpochDay", med.startDateEpochDay)
        if (med.endDateEpochDay != null) put("endDateEpochDay", med.endDateEpochDay)
        put("active", med.active)
        put("deleted", med.deleted)
        put("createdAtMillis", med.createdAtMillis)
        put("updatedAtMillis", med.updatedAtMillis)
    }

    private fun decodeMedicine(obj: JSONObject): MedicineEntity {
        val name = obj.getString("name").trim()
        val dosage = obj.getString("dosageText").trim()
        require(name.isNotEmpty() && dosage.isNotEmpty())
        val form = MedicineForm.entries.firstOrNull {
            it.name == obj.optString("medicineForm")
        } ?: MedicineForm.TABLET

        return MedicineEntity(
            id = obj.getLong("id"),
            name = name,
            dosageText = dosage,
            medicineForm = form,
            instructions = obj.optString("instructions", ""),
            startDateEpochDay = obj.getLong("startDateEpochDay"),
            endDateEpochDay = if (obj.has("endDateEpochDay") && !obj.isNull("endDateEpochDay")) {
                obj.getLong("endDateEpochDay")
            } else {
                null
            },
            active = obj.optBoolean("active", true),
            deleted = obj.optBoolean("deleted", false),
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun encodeRule(rule: ScheduleRuleEntity): JSONObject = JSONObject().apply {
        put("id", rule.id)
        put("medicineId", rule.medicineId)
        put("scheduleType", rule.scheduleType.name)
        put("configuredTimes", JSONArray().apply {
            rule.configuredTimes.forEach { put(it.format(timeFormatter)) }
        })
        put("selectedWeekdays", JSONArray().apply {
            rule.selectedWeekdays.sortedBy { it.value }.forEach { put(it.value) }
        })
        if (rule.intervalHours != null) put("intervalHours", rule.intervalHours)
        if (rule.windowStart != null) put("windowStart", rule.windowStart.format(timeFormatter))
        if (rule.windowEnd != null) put("windowEnd", rule.windowEnd.format(timeFormatter))
        put("scheduleStartDateEpochDay", rule.scheduleStartDateEpochDay)
        if (rule.scheduleEndDateEpochDay != null) {
            put("scheduleEndDateEpochDay", rule.scheduleEndDateEpochDay)
        }
        if (rule.oneTimeDateEpochDay != null) {
            put("oneTimeDateEpochDay", rule.oneTimeDateEpochDay)
        }
        put("timeZoneId", rule.timeZoneId)
        put("active", rule.active)
    }

    private fun decodeRule(obj: JSONObject): ScheduleRuleEntity {
        val scheduleType = ScheduleType.valueOf(obj.getString("scheduleType"))
        val timesArr = obj.getJSONArray("configuredTimes")
        val times = (0 until timesArr.length()).map { idx ->
            LocalTime.parse(timesArr.getString(idx), timeFormatter)
        }
        val daysArr = obj.getJSONArray("selectedWeekdays")
        val days = (0 until daysArr.length()).map { idx ->
            DayOfWeek.of(daysArr.getInt(idx))
        }.toSet()

        return ScheduleRuleEntity(
            id = obj.getLong("id"),
            medicineId = obj.getLong("medicineId"),
            scheduleType = scheduleType,
            configuredTimes = times,
            selectedWeekdays = days,
            intervalHours = if (obj.has("intervalHours") && !obj.isNull("intervalHours")) {
                obj.getInt("intervalHours")
            } else {
                null
            },
            windowStart = obj.optString("windowStart", "").takeIf { it.isNotBlank() }?.let {
                LocalTime.parse(it, timeFormatter)
            },
            windowEnd = obj.optString("windowEnd", "").takeIf { it.isNotBlank() }?.let {
                LocalTime.parse(it, timeFormatter)
            },
            scheduleStartDateEpochDay = obj.getLong("scheduleStartDateEpochDay"),
            scheduleEndDateEpochDay = if (obj.has("scheduleEndDateEpochDay") && !obj.isNull("scheduleEndDateEpochDay")) {
                obj.getLong("scheduleEndDateEpochDay")
            } else {
                null
            },
            oneTimeDateEpochDay = if (obj.has("oneTimeDateEpochDay") && !obj.isNull("oneTimeDateEpochDay")) {
                obj.getLong("oneTimeDateEpochDay")
            } else {
                null
            },
            timeZoneId = obj.optString("timeZoneId", "UTC"),
            active = obj.optBoolean("active", true)
        )
    }

    private fun encodeOccurrence(occ: DoseOccurrenceEntity): JSONObject = JSONObject().apply {
        put("id", occ.id)
        if (occ.medicineId != null) put("medicineId", occ.medicineId)
        if (occ.scheduleRuleId != null) put("scheduleRuleId", occ.scheduleRuleId)
        put("medicineNameSnapshot", occ.medicineNameSnapshot)
        put("dosageSnapshot", occ.dosageSnapshot)
        put("medicineFormSnapshot", occ.medicineFormSnapshot.name)
        put("instructionsSnapshot", occ.instructionsSnapshot)
        put("scheduledAtMillis", occ.scheduledAtMillis)
        put("effectiveTriggerAtMillis", occ.effectiveTriggerAtMillis)
        put("status", occ.status.name)
        if (occ.actionAtMillis != null) put("actionAtMillis", occ.actionAtMillis)
        put("snoozeCount", occ.snoozeCount)
        put("repeatCount", occ.repeatCount)
        put("expiryAtMillis", occ.expiryAtMillis)
    }

    private fun decodeOccurrence(obj: JSONObject): DoseOccurrenceEntity {
        val status = DoseStatus.valueOf(obj.getString("status"))
        val form = MedicineForm.entries.firstOrNull {
            it.name == obj.optString("medicineFormSnapshot")
        } ?: MedicineForm.TABLET

        return DoseOccurrenceEntity(
            id = obj.optLong("id", 0L),
            medicineId = if (obj.has("medicineId") && !obj.isNull("medicineId")) {
                obj.getLong("medicineId")
            } else {
                null
            },
            scheduleRuleId = if (obj.has("scheduleRuleId") && !obj.isNull("scheduleRuleId")) {
                obj.getLong("scheduleRuleId")
            } else {
                null
            },
            medicineNameSnapshot = obj.getString("medicineNameSnapshot"),
            dosageSnapshot = obj.getString("dosageSnapshot"),
            medicineFormSnapshot = form,
            instructionsSnapshot = obj.optString("instructionsSnapshot", ""),
            scheduledAtMillis = obj.getLong("scheduledAtMillis"),
            effectiveTriggerAtMillis = obj.optLong(
                "effectiveTriggerAtMillis",
                obj.getLong("scheduledAtMillis")
            ),
            status = status,
            actionAtMillis = if (obj.has("actionAtMillis") && !obj.isNull("actionAtMillis")) {
                obj.getLong("actionAtMillis")
            } else {
                null
            },
            snoozeCount = obj.optInt("snoozeCount", 0),
            repeatCount = obj.optInt("repeatCount", 0),
            expiryAtMillis = obj.getLong("expiryAtMillis")
        )
    }

    companion object {
        const val APP_IDENTIFIER = "MedSure"
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
