package com.example

import android.app.Application
import com.example.data.backup.BackupManager
import com.example.data.database.MedSureDatabase
import com.example.data.repository.MedSureRepository
import com.example.domain.scheduler.ReminderSchedulerEngine
import com.example.notifications.alarm.AndroidAlarmScheduler
import com.example.notifications.alarm.DailyScheduleMaintenanceWorker
import com.example.notifications.alarm.ReminderAlarmClient
import com.example.notifications.channels.AndroidReminderNotificationManager
import com.example.notifications.channels.ReminderNotificationClient
import com.example.notifications.water.WaterNotificationManager
import com.example.notifications.water.WaterReminderScheduler
import com.example.preferences.UserPreferencesRepository
import com.example.preferences.medSureDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: MedSureDatabase by lazy {
        MedSureDatabase.getInstance(application)
    }

    val repository: MedSureRepository by lazy {
        MedSureRepository(database)
    }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(application.medSureDataStore)
    }

    val alarmClient: ReminderAlarmClient by lazy {
        AndroidAlarmScheduler(application)
    }

    val notificationClient: ReminderNotificationClient by lazy {
        AndroidReminderNotificationManager(application)
    }

    val schedulerEngine: ReminderSchedulerEngine by lazy {
        ReminderSchedulerEngine(
            repository = repository,
            preferencesRepository = preferencesRepository,
            alarmClient = alarmClient,
            notificationClient = notificationClient
        )
    }

    val waterNotificationManager: WaterNotificationManager by lazy {
        WaterNotificationManager(application)
    }

    val waterReminderScheduler: WaterReminderScheduler by lazy {
        WaterReminderScheduler(
            context = application,
            preferencesRepository = preferencesRepository
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            repository = repository,
            preferencesRepository = preferencesRepository,
            schedulerEngine = schedulerEngine
        )
    }
}

class MedSureApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Schedule periodic rolling-window maintenance and refresh pending alarms off the main thread
        appScope.launch {
            runCatching { DailyScheduleMaintenanceWorker.enqueuePeriodic(this@MedSureApplication) }
            runCatching { container.schedulerEngine.refreshAndScheduleAll() }
            runCatching { container.waterReminderScheduler.rescheduleNext() }
        }
    }
}
