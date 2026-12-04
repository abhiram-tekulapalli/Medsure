package com.example.notifications.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.MedSureApplication
import com.example.notifications.alarm.AlarmKind
import com.example.notifications.alarm.AlarmRingingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMINDER_ALARM) return
        val occurrenceId = intent.getLongExtra(EXTRA_OCCURRENCE_ID, -1L)
        if (occurrenceId <= 0L) return

        val kindName = intent.getStringExtra(EXTRA_ALARM_KIND)
        val kind = AlarmKind.entries.firstOrNull { it.name == kindName } ?: AlarmKind.DUE

        val pendingResult = goAsync()
        val app = context.applicationContext as? MedSureApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.schedulerEngine.handleAlarmTriggered(
                    occurrenceId = occurrenceId,
                    kind = kind
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMINDER_ALARM = "com.example.medsure.ACTION_REMINDER_ALARM"
        const val EXTRA_OCCURRENCE_ID = "extra_occurrence_id"
        const val EXTRA_ALARM_KIND = "extra_alarm_kind"
    }
}

class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return

        if (action == ACTION_DISMISS_TEST) {
            AlarmRingingService.stopAlarm(
                context = context,
                occurrenceId = AlarmRingingService.TEST_ALARM_OCCURRENCE_ID,
                keepSilentNotification = false
            )
            return
        }

        if (action == ACTION_TAKEN_ALL || action == ACTION_SNOOZE_ALL) {
            val ids = intent.getLongArrayExtra(EXTRA_OCCURRENCE_IDS)
                ?.filter { it > 0L }
                .orEmpty()
            AlarmRingingService.stopAlarm(
                context = context,
                occurrenceId = AlarmRingingService.ALL_OCCURRENCES,
                keepSilentNotification = false
            )
            if (ids.isEmpty()) return

            val pendingResult = goAsync()
            val app = context.applicationContext as? MedSureApplication
            if (app == null) {
                pendingResult.finish()
                return
            }

            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val engine = app.container.schedulerEngine
                    ids.forEach { id ->
                        when (action) {
                            ACTION_TAKEN_ALL -> engine.markTaken(id)
                            ACTION_SNOOZE_ALL -> engine.snooze(id)
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        val occurrenceId = intent.getLongExtra(EXTRA_OCCURRENCE_ID, -1L)
        if (occurrenceId <= 0L) return

        // Stop ringing sound & vibration for this dose immediately on tap without waiting for DB I/O
        AlarmRingingService.stopAlarm(
            context = context,
            occurrenceId = occurrenceId,
            keepSilentNotification = false
        )

        val pendingResult = goAsync()
        val app = context.applicationContext as? MedSureApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val engine = app.container.schedulerEngine
                when (action) {
                    ACTION_TAKEN -> engine.markTaken(occurrenceId)
                    ACTION_SKIP -> engine.markSkipped(occurrenceId)
                    ACTION_SNOOZE -> engine.snooze(occurrenceId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TAKEN = "com.example.medsure.ACTION_DOSE_TAKEN"
        const val ACTION_SKIP = "com.example.medsure.ACTION_DOSE_SKIP"
        const val ACTION_SNOOZE = "com.example.medsure.ACTION_DOSE_SNOOZE"
        const val ACTION_TAKEN_ALL = "com.example.medsure.ACTION_DOSE_TAKEN_ALL"
        const val ACTION_SNOOZE_ALL = "com.example.medsure.ACTION_DOSE_SNOOZE_ALL"
        const val ACTION_DISMISS_TEST = "com.example.medsure.ACTION_DISMISS_TEST_ALARM"
        const val EXTRA_OCCURRENCE_ID = "extra_occurrence_id"
        const val EXTRA_OCCURRENCE_IDS = "extra_occurrence_ids"
    }
}

class SystemEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? MedSureApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching {
                    app.container.schedulerEngine.refreshAndScheduleAll()
                }.onFailure { err ->
                    Log.w(TAG, "SystemEventReceiver refresh failed for $action: ${err.message}")
                }
                runCatching {
                    app.container.waterReminderScheduler.rescheduleNext()
                }.onFailure { err ->
                    Log.w(TAG, "SystemEventReceiver water reschedule failed for $action: ${err.message}")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "MedSureSystemReceiver"

        private const val ACTION_EXACT_ALARM_STATE_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_EXACT_ALARM_STATE_CHANGED
        )
    }
}
