package com.example.domain.scheduler

import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.repository.MedSureRepository
import com.example.domain.model.DoseStatus
import com.example.domain.model.RepeatMode
import com.example.domain.recurrence.RecurrenceGenerator
import com.example.notifications.alarm.AlarmKind
import com.example.notifications.alarm.ReminderAlarmClient
import com.example.notifications.channels.ReminderNotificationClient
import com.example.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

class ReminderSchedulerEngine(
    private val repository: MedSureRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val alarmClient: ReminderAlarmClient,
    private val notificationClient: ReminderNotificationClient,
    private val horizonDays: Long = DEFAULT_HORIZON_DAYS
) {

    private val scheduleMutex = Mutex()
    @Volatile
    private var lastFullRefreshMillis: Long = 0L

    /**
     * Refreshes occurrences and alarms only if enough time has passed (default 60s),
     * preventing redundant AlarmManager IPC bursts on rapid resume/tab switches.
     */
    suspend fun refreshIfStale(
        minIntervalMillis: Long = 60_000L,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (nowMillis - lastFullRefreshMillis < minIntervalMillis) return
        refreshAndScheduleAll(nowMillis = nowMillis)
    }

    /**
     * Generates upcoming occurrences for all active medicines over `[today, today + horizonDays]`,
     * sweeps expired occurrences to MISSED, and schedules AlarmManager triggers cleanly.
     */
    suspend fun refreshAndScheduleAll(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = withContext(Dispatchers.IO) {
        scheduleMutex.withLock {
            val prefs = preferencesRepository.getSnapshot()
            notificationClient.ensureChannels(prefs)

            // 1. Sweep expired occurrences and cancel their notifications/alarms
            val pendingBeforeSweep = repository.getPendingOccurrences()
            for (occ in pendingBeforeSweep) {
                if (occ.expiryAtMillis <= nowMillis) {
                    alarmClient.cancelAllAlarmsForOccurrence(occ.id)
                    notificationClient.cancelNotification(occ.id)
                }
            }
            repository.sweepStatuses(nowMillis)

            // 2. Generate rolling future occurrences for all active medicines
            val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            val endDate = today.plusDays(horizonDays)
            val rangeStartMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val rangeEndMillis = endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val activeMedicines = repository.getActiveMedicinesWithRules()
            for (item in activeMedicines) {
                val existingTimestamps = repository.getScheduledTimestampsForMedicineInRange(
                    medicineId = item.medicine.id,
                    startMillis = rangeStartMillis,
                    endMillis = rangeEndMillis
                ).toMutableSet()
                for (rule in item.rules) {
                    if (!rule.active) continue
                    val generated = RecurrenceGenerator.generateOccurrences(
                        medicine = item.medicine,
                        rule = rule,
                        rangeStartDate = today,
                        rangeEndDate = endDate,
                        zoneId = zoneId,
                        nowMillis = nowMillis
                    )
                    val uniqueNew = OccurrenceDeduplicator.filterNonDuplicateOccurrences(
                        candidates = generated,
                        existingScheduledTimestamps = existingTimestamps
                    )
                    if (uniqueNew.isNotEmpty()) {
                        repository.insertOccurrencesIgnore(uniqueNew)
                        uniqueNew.forEach { existingTimestamps.add(it.scheduledAtMillis) }
                    }
                }
            }

            // 3. Schedule alarms for all pending occurrences
            val pending = repository.getPendingOccurrences()
            for (occ in pending) {
                scheduleAlarmsForOccurrence(
                    occ = occ,
                    repeatMode = prefs.repeatMode,
                    repeatIntervalMinutes = prefs.repeatIntervalMinutes,
                    nowMillis = nowMillis
                )
            }
            lastFullRefreshMillis = nowMillis
        }
    }

    suspend fun rescheduleMedicine(
        medicineId: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = withContext(Dispatchers.IO) {
        val medicine = repository.getMedicineById(medicineId) ?: return@withContext
        val rules = repository.getRulesForMedicine(medicineId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val endDate = today.plusDays(horizonDays)
        val rangeStartMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val rangeEndMillis = endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val existingTimestamps = repository.getScheduledTimestampsForMedicineInRange(
            medicineId = medicineId,
            startMillis = rangeStartMillis,
            endMillis = rangeEndMillis
        ).toMutableSet()

        for (rule in rules) {
            if (!rule.active) continue
            val generated = RecurrenceGenerator.generateOccurrences(
                medicine = medicine,
                rule = rule,
                rangeStartDate = today,
                rangeEndDate = endDate,
                zoneId = zoneId,
                nowMillis = nowMillis
            )
            val uniqueNew = OccurrenceDeduplicator.filterNonDuplicateOccurrences(
                candidates = generated,
                existingScheduledTimestamps = existingTimestamps
            )
            if (uniqueNew.isNotEmpty()) {
                repository.insertOccurrencesIgnore(uniqueNew)
                uniqueNew.forEach { existingTimestamps.add(it.scheduledAtMillis) }
            }
        }

        refreshAndScheduleAll(nowMillis, zoneId)
    }

    fun cancelAlarmsAndNotifications(occurrences: List<DoseOccurrenceEntity>) {
        for (occ in occurrences) {
            alarmClient.cancelAllAlarmsForOccurrence(occ.id)
            notificationClient.cancelNotification(occ.id)
        }
    }

    /**
     * Handles an incoming AlarmManager trigger for DUE, REPEAT, or EXPIRY.
     */
    suspend fun handleAlarmTriggered(
        occurrenceId: Long,
        kind: AlarmKind,
        nowMillis: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val occurrence = repository.getOccurrenceById(occurrenceId) ?: return@withContext
        if (occurrence.status.isTerminal) {
            alarmClient.cancelAllAlarmsForOccurrence(occurrenceId)
            notificationClient.cancelNotification(occurrenceId)
            return@withContext
        }

        // Check expiry first
        if (kind == AlarmKind.EXPIRY || occurrence.expiryAtMillis <= nowMillis) {
            val missed = occurrence.copy(status = DoseStatus.MISSED)
            repository.updateOccurrence(missed)
            alarmClient.cancelAllAlarmsForOccurrence(occurrenceId)
            notificationClient.cancelNotification(occurrenceId)
            return@withContext
        }

        val prefs = preferencesRepository.getSnapshot()

        // If this is a repeat alarm, verify repeat mode is still enabled
        if (kind == AlarmKind.REPEAT && prefs.repeatMode != RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED) {
            alarmClient.cancelAlarm(occurrenceId, AlarmKind.REPEAT)
            return@withContext
        }

        val updated = occurrence.copy(
            status = DoseStatus.DUE,
            repeatCount = if (kind == AlarmKind.REPEAT) occurrence.repeatCount + 1 else occurrence.repeatCount
        )
        repository.updateOccurrence(updated)

        // Post localized notification
        notificationClient.showReminderNotification(
            occurrence = updated,
            preferences = prefs,
            isRepeat = kind == AlarmKind.REPEAT
        )

        // Schedule expiry cleanup alarm so it never stays DUE/repeating indefinitely
        alarmClient.scheduleAlarm(occurrenceId, updated.expiryAtMillis, AlarmKind.EXPIRY)

        // Schedule next repeat if REPEAT_UNTIL_ACKNOWLEDGED is active and before expiry
        if (prefs.repeatMode == RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED) {
            val nextRepeatAt = nowMillis + prefs.repeatIntervalMinutes * 60_000L
            if (nextRepeatAt < updated.expiryAtMillis) {
                alarmClient.scheduleAlarm(occurrenceId, nextRepeatAt, AlarmKind.REPEAT)
            } else {
                alarmClient.cancelAlarm(occurrenceId, AlarmKind.REPEAT)
            }
        } else {
            alarmClient.cancelAlarm(occurrenceId, AlarmKind.REPEAT)
        }
    }

    /**
     * Idempotent Taken transition.
     */
    suspend fun markTaken(
        occurrenceId: Long,
        actionTimeMillis: Long = System.currentTimeMillis()
    ): Boolean = withContext(Dispatchers.IO) {
        val occurrence = repository.getOccurrenceById(occurrenceId) ?: return@withContext false
        if (occurrence.status == DoseStatus.TAKEN) {
            alarmClient.cancelAllAlarmsForOccurrence(occurrenceId)
            notificationClient.cancelNotification(occurrenceId)
            return@withContext false
        }
        val updated = occurrence.copy(
            status = DoseStatus.TAKEN,
            actionAtMillis = actionTimeMillis
        )
        repository.updateOccurrence(updated)
        alarmClient.cancelAllAlarmsForOccurrence(occurrenceId)
        notificationClient.cancelNotification(occurrenceId)
        true
    }

    /**
     * Idempotent Skip transition.
     */
    suspend fun markSkipped(
        occurrenceId: Long,
        actionTimeMillis: Long = System.currentTimeMillis()
    ): Boolean = withContext(Dispatchers.IO) {
        val occurrence = repository.getOccurrenceById(occurrenceId) ?: return@withContext false
        if (occurrence.status == DoseStatus.SKIPPED) {
            alarmClient.cancelAllAlarmsForOccurrence(occurrenceId)
            notificationClient.cancelNotification(occurrenceId)
            return@withContext false
        }
        val updated = occurrence.copy(
            status = DoseStatus.SKIPPED,
            actionAtMillis = actionTimeMillis
        )
        repository.updateOccurrence(updated)
        alarmClient.cancelAllAlarmsForOccurrence(occurrenceId)
        notificationClient.cancelNotification(occurrenceId)
        true
    }

    /**
     * Snoozes an actionable occurrence while preserving its identity and preventing duplicates.
     */
    suspend fun snooze(
        occurrenceId: Long,
        snoozeMinutes: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Int? = withContext(Dispatchers.IO) {
        val occurrence = repository.getOccurrenceById(occurrenceId) ?: return@withContext null
        if (occurrence.status.isTerminal) return@withContext null

        val prefs = preferencesRepository.getSnapshot()
        val minutes = (snoozeMinutes ?: prefs.defaultSnoozeMinutes).coerceIn(1, 180)
        val triggerAt = nowMillis + minutes * 60_000L
        val extendedExpiry = maxOf(
            occurrence.expiryAtMillis,
            triggerAt + 60 * 60_000L
        )

        val updated = occurrence.copy(
            status = DoseStatus.SNOOZED,
            effectiveTriggerAtMillis = triggerAt,
            snoozeCount = occurrence.snoozeCount + 1,
            expiryAtMillis = extendedExpiry
        )
        repository.updateOccurrence(updated)

        notificationClient.cancelNotification(occurrenceId)
        alarmClient.cancelAlarm(occurrenceId, AlarmKind.REPEAT)
        alarmClient.scheduleAlarm(occurrenceId, triggerAt, AlarmKind.DUE)
        alarmClient.scheduleAlarm(occurrenceId, extendedExpiry, AlarmKind.EXPIRY)
        minutes
    }

    /**
     * Applies updated repeat mode/interval to all currently pending DUE occurrences immediately.
     */
    suspend fun applyRepeatSettingChange(
        repeatMode: RepeatMode,
        repeatIntervalMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val dueOccurrences = repository.getDueOccurrences()
        for (occ in dueOccurrences) {
            if (occ.expiryAtMillis <= nowMillis) {
                alarmClient.cancelAllAlarmsForOccurrence(occ.id)
                continue
            }
            if (repeatMode == RepeatMode.NOTIFY_ONCE) {
                alarmClient.cancelAlarm(occ.id, AlarmKind.REPEAT)
            } else {
                val nextRepeatAt = nowMillis + repeatIntervalMinutes * 60_000L
                if (nextRepeatAt < occ.expiryAtMillis) {
                    alarmClient.scheduleAlarm(occ.id, nextRepeatAt, AlarmKind.REPEAT)
                } else {
                    alarmClient.cancelAlarm(occ.id, AlarmKind.REPEAT)
                }
            }
        }
    }

    private fun scheduleAlarmsForOccurrence(
        occ: DoseOccurrenceEntity,
        repeatMode: RepeatMode,
        repeatIntervalMinutes: Int,
        nowMillis: Long
    ) {
        if (occ.expiryAtMillis <= nowMillis) return
        when (occ.status) {
            DoseStatus.SCHEDULED, DoseStatus.SNOOZED -> {
                val trigger = occ.effectiveTriggerAtMillis
                if (trigger > nowMillis) {
                    alarmClient.scheduleAlarm(occ.id, trigger, AlarmKind.DUE)
                }
                alarmClient.scheduleAlarm(occ.id, occ.expiryAtMillis, AlarmKind.EXPIRY)
            }
            DoseStatus.DUE -> {
                alarmClient.scheduleAlarm(occ.id, occ.expiryAtMillis, AlarmKind.EXPIRY)
                if (repeatMode == RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED) {
                    val nextRepeatAt = nowMillis + repeatIntervalMinutes * 60_000L
                    if (nextRepeatAt < occ.expiryAtMillis) {
                        alarmClient.scheduleAlarm(occ.id, nextRepeatAt, AlarmKind.REPEAT)
                    }
                } else {
                    alarmClient.cancelAlarm(occ.id, AlarmKind.REPEAT)
                }
            }
            DoseStatus.TAKEN, DoseStatus.SKIPPED, DoseStatus.MISSED -> {
                alarmClient.cancelAllAlarmsForOccurrence(occ.id)
            }
        }
    }

    companion object {
        const val DEFAULT_HORIZON_DAYS = 14L
    }
}
