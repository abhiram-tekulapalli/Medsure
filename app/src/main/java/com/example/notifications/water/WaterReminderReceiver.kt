package com.example.notifications.water

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.MedSureApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WaterReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? MedSureApplication ?: return

        if (action == ACTION_DISMISS_WATER) {
            app.container.waterNotificationManager.cancelWaterNotification()
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_WATER_REMINDER -> {
                        val prefs = app.container.preferencesRepository.getSnapshot()
                        if (prefs.waterConfig.remindersEnabled) {
                            val todayTotalMl = app.container.repository.getTodayWaterTotalMl()
                            app.container.waterNotificationManager.showWaterReminderNotification(
                                todayTotalMl = todayTotalMl,
                                preferences = prefs,
                                isTest = false
                            )
                            app.container.waterReminderScheduler.rescheduleNext()
                        } else {
                            app.container.waterReminderScheduler.cancelScheduled()
                        }
                    }
                    ACTION_LOG_GLASS -> {
                        val prefs = app.container.preferencesRepository.getSnapshot()
                        val amountMl = prefs.waterConfig.normalized().glassSizeMl
                        app.container.repository.addWaterLog(amountMl = amountMl)
                        app.container.waterNotificationManager.cancelWaterNotification()
                    }
                }
            } catch (err: Exception) {
                Log.w(TAG, "WaterReminderReceiver error for $action: ${err.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "MedSureWaterReceiver"
        const val ACTION_WATER_REMINDER = "com.example.medsure.ACTION_WATER_REMINDER"
        const val ACTION_LOG_GLASS = "com.example.medsure.ACTION_WATER_LOG_GLASS"
        const val ACTION_DISMISS_WATER = "com.example.medsure.ACTION_WATER_DISMISS"
    }
}
