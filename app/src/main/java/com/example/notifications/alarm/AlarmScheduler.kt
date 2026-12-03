package com.example.notifications.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.notifications.receiver.ReminderAlarmReceiver

enum class AlarmKind(val codeOffset: Int) {
    DUE(0),
    REPEAT(1_000_000),
    EXPIRY(2_000_000)
}

interface ReminderAlarmClient {
    fun canScheduleExactAlarms(): Boolean
    fun scheduleAlarm(occurrenceId: Long, triggerAtMillis: Long, kind: AlarmKind)
    fun cancelAlarm(occurrenceId: Long, kind: AlarmKind)
    fun cancelAllAlarmsForOccurrence(occurrenceId: Long) {
        AlarmKind.entries.forEach { cancelAlarm(occurrenceId, it) }
    }
}

class AndroidAlarmScheduler(
    private val context: Context
) : ReminderAlarmClient {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun scheduleAlarm(occurrenceId: Long, triggerAtMillis: Long, kind: AlarmKind) {
        val pendingIntent = buildPendingIntent(occurrenceId, kind)
        val safeTrigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 1_000L)

        try {
            if (canScheduleExactAlarms()) {
                when (kind) {
                    AlarmKind.DUE, AlarmKind.REPEAT -> {
                        // Use setAlarmClock (the same API as native Android Clock alarms)
                        // so medicine alarms fire reliably through Doze mode and grant
                        // foreground-service exemption to ring continuously.
                        val showIntent = buildShowIntent()
                        alarmManager.setAlarmClock(
                            AlarmManager.AlarmClockInfo(safeTrigger, showIntent),
                            pendingIntent
                        )
                    }
                    AlarmKind.EXPIRY -> {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            safeTrigger,
                            pendingIntent
                        )
                    }
                }
            } else {
                // Compatible fallback when SCHEDULE_EXACT_ALARM is denied/revoked
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    safeTrigger,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            // Defensive fallback in case exact alarm permission was revoked mid-flight
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                safeTrigger,
                pendingIntent
            )
        }
    }

    override fun cancelAlarm(occurrenceId: Long, kind: AlarmKind) {
        val pendingIntent = buildPendingIntent(occurrenceId, kind)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildShowIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            SHOW_INTENT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPendingIntent(occurrenceId: Long, kind: AlarmKind): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_REMINDER_ALARM
            putExtra(ReminderAlarmReceiver.EXTRA_OCCURRENCE_ID, occurrenceId)
            putExtra(ReminderAlarmReceiver.EXTRA_ALARM_KIND, kind.name)
        }
        val requestCode = requestCodeFor(occurrenceId, kind)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val SHOW_INTENT_REQUEST_CODE = 9_999_001

        fun requestCodeFor(occurrenceId: Long, kind: AlarmKind): Int {
            val base = (occurrenceId and 0x000F_FFFFL).toInt()
            return kind.codeOffset + base
        }
    }
}
