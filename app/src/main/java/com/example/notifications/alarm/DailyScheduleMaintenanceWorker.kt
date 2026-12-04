package com.example.notifications.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MedSureApplication
import java.util.concurrent.TimeUnit

/**
 * Periodic maintenance worker that extends the rolling occurrence window and sweeps expired
 * doses to MISSED. Never used for exact reminder delivery timing (AlarmManager handles that).
 */
class DailyScheduleMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MedSureApplication ?: return Result.success()
        return runCatching {
            app.container.schedulerEngine.refreshAndScheduleAll()
            runCatching {
                app.container.waterReminderScheduler.rescheduleNext()
            }
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "medsure_schedule_maintenance"

        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyScheduleMaintenanceWorker>(
                12,
                TimeUnit.HOURS
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
