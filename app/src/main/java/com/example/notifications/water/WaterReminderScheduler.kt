package com.example.notifications.water

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.domain.water.WaterScheduleCalculator
import com.example.preferences.UserPreferencesRepository

/**
 * Schedules the single next Water Reminder trigger using AlarmManager.
 * Uses setExactAndAllowWhileIdle / setAndAllowWhileIdle only (never setAlarmClock)
 * so water reminders remain gentle notices rather than system alarms.
 */
class WaterReminderScheduler(
    private val context: Context,
    private val preferencesRepository: UserPreferencesRepository
) {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun rescheduleNext(nowMillis: Long = System.currentTimeMillis()): Long? {
        cancelScheduled()
        val prefs = preferencesRepository.getSnapshot()
        val nextTriggerMillis = WaterScheduleCalculator.computeNextTriggerMillis(
            config = prefs.waterConfig,
            nowMillis = nowMillis
        ) ?: return null

        val pendingIntent = buildPendingIntent()
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextTriggerMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextTriggerMillis,
                    pendingIntent
                )
            }
        } catch (err: SecurityException) {
            Log.w(TAG, "Exact water reminder fell back to inexact: ${err.message}")
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextTriggerMillis,
                pendingIntent
            )
        }
        return nextTriggerMillis
    }

    fun cancelScheduled() {
        val pendingIntent = buildPendingIntent()
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildPendingIntent(): PendingIntent {
        val intent = Intent(context, WaterReminderReceiver::class.java).apply {
            action = WaterReminderReceiver.ACTION_WATER_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            WATER_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "MedSureWaterScheduler"
        private const val WATER_ALARM_REQUEST_CODE = 8_888_001
    }
}
