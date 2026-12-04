package com.example.notifications.channels

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.MainActivity
import com.example.R
import com.example.data.entities.DoseOccurrenceEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.NotificationPrivacy
import com.example.domain.model.UserPreferences
import com.example.localization.LocaleHelper
import com.example.notifications.alarm.ActiveAlarmState
import com.example.notifications.alarm.AlarmRingingActivity
import com.example.notifications.alarm.AlarmRingingService
import com.example.notifications.receiver.ReminderActionReceiver
import com.example.util.DateTimeFormatting

interface ReminderNotificationClient {
    fun hasNotificationPermission(): Boolean
    fun canUseFullScreenIntent(): Boolean = true
    fun showReminderNotification(
        occurrence: DoseOccurrenceEntity,
        preferences: UserPreferences,
        isRepeat: Boolean
    ): Boolean
    fun triggerTestAlarm(preferences: UserPreferences): Boolean = false
    fun cancelNotification(occurrenceId: Long)
    fun ensureChannels(preferences: UserPreferences)
}

class AndroidReminderNotificationManager(
    private val context: Context
) : ReminderNotificationClient {

    private val notificationManager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun hasNotificationPermission(): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    override fun canUseFullScreenIntent(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }
    }

    override fun ensureChannels(preferences: UserPreferences) {
        val localized = LocaleHelper.localizedContext(context, preferences.language)
        val lockscreenVisibility = when (preferences.notificationPrivacy) {
            NotificationPrivacy.SHOW_DETAILS -> Notification.VISIBILITY_PUBLIC
            NotificationPrivacy.HIDE_SENSITIVE_ON_LOCK_SCREEN -> Notification.VISIBILITY_PRIVATE
        }

        // 1. Primary Sound-Enabled Alarm Channel (USAGE_ALARM + selected alarm tone + IMPORTANCE_HIGH)
        ensureAlarmChannel(
            language = preferences.language,
            soundEnabled = preferences.notificationSoundEnabled,
            vibrationEnabled = preferences.notificationVibrationEnabled,
            customAlarmToneUri = preferences.alarmToneUri,
            hideSensitive = preferences.notificationPrivacy == NotificationPrivacy.HIDE_SENSITIVE_ON_LOCK_SCREEN
        )

        // 2. Quiet follow-up channel (shown after auto-timeout or Silence so the dose stays visible)
        val silentFollowUpChannel = NotificationChannel(
            CHANNEL_SILENT_FOLLOWUP,
            localized.getString(R.string.notification_channel_silent_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = localized.getString(R.string.notification_channel_silent_desc)
            setSound(null, null)
            enableVibration(false)
            this.lockscreenVisibility = lockscreenVisibility
        }
        notificationManager.createNotificationChannel(silentFollowUpChannel)
    }

    override fun showReminderNotification(
        occurrence: DoseOccurrenceEntity,
        preferences: UserPreferences,
        isRepeat: Boolean
    ): Boolean {
        ensureChannels(preferences)

        val scheduledTimeText = DateTimeFormatting.formatTimeFromMillis(
            epochMillis = occurrence.scheduledAtMillis,
            preference = preferences.timeFormat,
            language = preferences.language
        )

        val alarmState = ActiveAlarmState(
            occurrenceId = occurrence.id,
            medicineName = occurrence.medicineNameSnapshot,
            dosage = occurrence.dosageSnapshot,
            instructions = occurrence.instructionsSnapshot,
            scheduledTimeText = scheduledTimeText,
            isRepeat = isRepeat,
            isTestAlarm = false,
            hideSensitiveOnLockScreen = preferences.notificationPrivacy == NotificationPrivacy.HIDE_SENSITIVE_ON_LOCK_SCREEN
        )

        // Primary path: Launch AlarmRingingService with the sound-enabled USAGE_ALARM channel,
        // full-screen intent, and continuous looping alarm audio + vibration.
        val startedService = runCatching {
            AlarmRingingService.startAlarm(
                context = context,
                alarmState = alarmState,
                soundEnabled = preferences.notificationSoundEnabled,
                vibrationEnabled = preferences.notificationVibrationEnabled,
                customAlarmToneUri = preferences.alarmToneUri,
                language = preferences.language
            )
            true
        }.onFailure { err ->
            Log.w(TAG, "AlarmRingingService start failed; posting insistent alarm notification fallback: ${err.message}")
        }.getOrDefault(false)

        if (startedService) {
            return true
        }

        // Fallback path: Post an insistent CATEGORY_ALARM notification on the sound-enabled channel.
        if (!hasNotificationPermission()) {
            return false
        }

        val alarmChannelId = alarmChannelIdFor(
            soundEnabled = preferences.notificationSoundEnabled,
            vibrationEnabled = preferences.notificationVibrationEnabled,
            customAlarmToneUri = preferences.alarmToneUri
        )
        val notification = buildSingleAlarmNotificationInternal(
            channelId = alarmChannelId,
            alarmState = alarmState,
            language = preferences.language,
            ongoing = false,
            includeFullScreenIntent = true,
            alertOnce = false
        ).apply {
            if (preferences.notificationSoundEnabled || preferences.notificationVibrationEnabled) {
                flags = flags or Notification.FLAG_INSISTENT
            }
        }

        return try {
            NotificationManagerCompat.from(context)
                .notify(notificationIdFor(occurrence.id), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun triggerTestAlarm(preferences: UserPreferences): Boolean {
        ensureChannels(preferences)
        val localized = LocaleHelper.localizedContext(context, preferences.language)
        val nowTimeText = DateTimeFormatting.formatTimeFromMillis(
            epochMillis = System.currentTimeMillis(),
            preference = preferences.timeFormat,
            language = preferences.language
        )
        val testState = ActiveAlarmState(
            occurrenceId = AlarmRingingService.TEST_ALARM_OCCURRENCE_ID,
            medicineName = localized.getString(R.string.alarm_test_medicine_name),
            dosage = localized.getString(R.string.alarm_test_dosage),
            instructions = localized.getString(R.string.alarm_test_instructions),
            scheduledTimeText = nowTimeText,
            isRepeat = false,
            isTestAlarm = true,
            hideSensitiveOnLockScreen = false
        )
        return runCatching {
            AlarmRingingService.startAlarm(
                context = context,
                alarmState = testState,
                soundEnabled = preferences.notificationSoundEnabled,
                vibrationEnabled = preferences.notificationVibrationEnabled,
                customAlarmToneUri = preferences.alarmToneUri,
                language = preferences.language
            )
            true
        }.onFailure { err ->
            Log.e(TAG, "Failed to start test alarm service: ${err.message}", err)
        }.getOrDefault(false)
    }

    /**
     * Builds the sound-enabled CATEGORY_ALARM foreground-service notification with fullScreenIntent.
     * Supports both single-medicine alerts and grouped multi-medicine alerts when 2+ medicines share a time.
     */
    fun buildActiveAlarmNotification(
        alarms: List<ActiveAlarmState>,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        customAlarmToneUri: String?,
        language: AppLanguage,
        alertOnce: Boolean = false
    ): Notification {
        val hideSensitive = alarms.any { it.hideSensitiveOnLockScreen && !it.isTestAlarm }
        val channelId = ensureAlarmChannel(
            language = language,
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
            customAlarmToneUri = customAlarmToneUri,
            hideSensitive = hideSensitive
        )
        return if (alarms.size <= 1) {
            buildSingleAlarmNotificationInternal(
                channelId = channelId,
                alarmState = alarms.first(),
                language = language,
                ongoing = true,
                includeFullScreenIntent = true,
                alertOnce = alertOnce
            )
        } else {
            buildGroupedAlarmNotificationInternal(
                channelId = channelId,
                alarms = alarms,
                language = language,
                alertOnce = alertOnce
            )
        }
    }

    /**
     * Posts a quiet persistent reminder after the 90-second ringing timeout or when silenced.
     */
    fun showSilentFollowUpNotification(
        alarmState: ActiveAlarmState,
        language: AppLanguage
    ) {
        if (!hasNotificationPermission()) return
        val localized = LocaleHelper.localizedContext(context, language)
        val channel = NotificationChannel(
            CHANNEL_SILENT_FOLLOWUP,
            localized.getString(R.string.notification_channel_silent_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = localized.getString(R.string.notification_channel_silent_desc)
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)

        val notification = buildSingleAlarmNotificationInternal(
            channelId = CHANNEL_SILENT_FOLLOWUP,
            alarmState = alarmState,
            language = language,
            ongoing = false,
            includeFullScreenIntent = false,
            alertOnce = true
        )
        try {
            NotificationManagerCompat.from(context)
                .notify(notificationIdFor(alarmState.occurrenceId), notification)
        } catch (_: SecurityException) {
            // Ignore if notification permission was revoked concurrently
        }
    }

    override fun cancelNotification(occurrenceId: Long) {
        AlarmRingingService.stopAlarm(
            context = context,
            occurrenceId = occurrenceId,
            keepSilentNotification = false
        )
        NotificationManagerCompat.from(context).cancel(notificationIdFor(occurrenceId))
    }

    private fun ensureAlarmChannel(
        language: AppLanguage,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        customAlarmToneUri: String?,
        hideSensitive: Boolean
    ): String {
        val localized = LocaleHelper.localizedContext(context, language)
        val channelId = alarmChannelIdFor(
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
            customAlarmToneUri = customAlarmToneUri
        )
        val builtInChimeUri = "android.resource://${context.packageName}/${R.raw.medsure_alarm_tone}".toUri()
        val selectedToneUri = customAlarmToneUri
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { it.toUri() }.getOrNull() }
            ?: builtInChimeUri

        val alarmAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            channelId,
            localized.getString(R.string.notification_channel_alarm_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = localized.getString(R.string.notification_channel_alarm_desc)
            enableVibration(vibrationEnabled)
            if (vibrationEnabled) {
                vibrationPattern = longArrayOf(0L, 500L, 350L, 500L, 650L)
            }
            if (soundEnabled) {
                setSound(selectedToneUri, alarmAudioAttrs)
            } else {
                setSound(null, null)
            }
            setBypassDnd(true)
            lockscreenVisibility = if (hideSensitive) {
                Notification.VISIBILITY_PRIVATE
            } else {
                Notification.VISIBILITY_PUBLIC
            }
        }
        notificationManager.createNotificationChannel(channel)
        return channelId
    }

    private fun buildGroupedAlarmNotificationInternal(
        channelId: String,
        alarms: List<ActiveAlarmState>,
        language: AppLanguage,
        alertOnce: Boolean
    ): Notification {
        val localized = LocaleHelper.localizedContext(context, language)
        val firstAlarm = alarms.first()
        val hideSensitive = alarms.any { it.hideSensitiveOnLockScreen && !it.isTestAlarm }

        val title = localized.resources.getQuantityString(
            R.plurals.alarm_multiple_due_title,
            alarms.size,
            alarms.size
        )
        val summaryLine = alarms.joinToString(" • ") { it.medicineName }
        val expandedBody = alarms.joinToString("\n") { item ->
            if (item.dosage.isNotBlank()) {
                "• ${item.medicineName} (${item.dosage}) — ${item.scheduledTimeText}"
            } else {
                "• ${item.medicineName} — ${item.scheduledTimeText}"
            }
        }

        val alarmActivityIntent = AlarmRingingActivity.createIntent(context, firstAlarm).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            ACTIVE_ALARM_FOREGROUND_NOTIFICATION_ID * 10 + 9,
            alarmActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicFallback = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_medsure)
            .setContentTitle(localized.getString(R.string.notification_private_title))
            .setContentText(
                localized.resources.getQuantityString(
                    R.plurals.alarm_private_multiple_body,
                    alarms.size,
                    alarms.size
                )
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()

        val occurrenceIds = alarms
            .filter { !it.isTestAlarm }
            .map { it.occurrenceId }
            .toLongArray()

        val markAllTakenIntent = batchActionPendingIntent(
            occurrenceIds = occurrenceIds,
            action = ReminderActionReceiver.ACTION_TAKEN_ALL,
            requestCode = ACTIVE_ALARM_FOREGROUND_NOTIFICATION_ID * 10 + 1
        )
        val snoozeAllIntent = batchActionPendingIntent(
            occurrenceIds = occurrenceIds,
            action = ReminderActionReceiver.ACTION_SNOOZE_ALL,
            requestCode = ACTIVE_ALARM_FOREGROUND_NOTIFICATION_ID * 10 + 2
        )

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_medsure)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(
                if (hideSensitive) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setPublicVersion(publicFallback)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(alertOnce)
            .addAction(0, localized.getString(R.string.alarm_mark_all_taken), markAllTakenIntent)
            .addAction(0, localized.getString(R.string.alarm_snooze_all), snoozeAllIntent)
            .build()
    }

    private fun buildSingleAlarmNotificationInternal(
        channelId: String,
        alarmState: ActiveAlarmState,
        language: AppLanguage,
        ongoing: Boolean,
        includeFullScreenIntent: Boolean,
        alertOnce: Boolean
    ): Notification {
        val localized = LocaleHelper.localizedContext(context, language)

        val title = when {
            alarmState.isTestAlarm -> localized.getString(R.string.alarm_test_badge)
            alarmState.isRepeat -> localized.getString(
                R.string.notification_repeat_title_format,
                alarmState.medicineName
            )
            else -> localized.getString(
                R.string.notification_title_format,
                alarmState.medicineName
            )
        }

        val body = if (alarmState.instructions.isNotBlank()) {
            localized.getString(
                R.string.notification_body_with_instructions_format,
                alarmState.dosage,
                alarmState.instructions,
                alarmState.scheduledTimeText
            )
        } else {
            localized.getString(
                R.string.notification_body_format,
                alarmState.dosage,
                alarmState.scheduledTimeText
            )
        }

        val alarmActivityIntent = AlarmRingingActivity.createIntent(context, alarmState).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notificationIdFor(alarmState.occurrenceId) * 10 + 9,
            alarmActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentPendingIntent = if (includeFullScreenIntent) {
            fullScreenPendingIntent
        } else {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            PendingIntent.getActivity(
                context,
                notificationIdFor(alarmState.occurrenceId),
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val publicFallback = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_medsure)
            .setContentTitle(localized.getString(R.string.notification_private_title))
            .setContentText(localized.getString(R.string.notification_private_body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()

        val visibility = if (alarmState.hideSensitiveOnLockScreen && !alarmState.isTestAlarm) {
            NotificationCompat.VISIBILITY_PRIVATE
        } else {
            NotificationCompat.VISIBILITY_PUBLIC
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_medsure)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentPendingIntent)
            .setPriority(if (includeFullScreenIntent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(visibility)
            .setPublicVersion(publicFallback)
            .setOngoing(ongoing)
            .setAutoCancel(false)
            .setOnlyAlertOnce(alertOnce)

        if (includeFullScreenIntent) {
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        if (alarmState.isTestAlarm) {
            val dismissTestIntent = actionPendingIntent(
                occurrenceId = alarmState.occurrenceId,
                action = ReminderActionReceiver.ACTION_DISMISS_TEST,
                offset = 4
            )
            builder.addAction(
                0,
                localized.getString(R.string.alarm_stop_test),
                dismissTestIntent
            )
        } else {
            val takenIntent = actionPendingIntent(
                occurrenceId = alarmState.occurrenceId,
                action = ReminderActionReceiver.ACTION_TAKEN,
                offset = 1
            )
            val snoozeIntent = actionPendingIntent(
                occurrenceId = alarmState.occurrenceId,
                action = ReminderActionReceiver.ACTION_SNOOZE,
                offset = 2
            )
            val skipIntent = actionPendingIntent(
                occurrenceId = alarmState.occurrenceId,
                action = ReminderActionReceiver.ACTION_SKIP,
                offset = 3
            )
            builder
                .addAction(0, localized.getString(R.string.notification_action_taken), takenIntent)
                .addAction(0, localized.getString(R.string.notification_action_snooze), snoozeIntent)
                .addAction(0, localized.getString(R.string.notification_action_skip), skipIntent)
        }

        return builder.build()
    }

    private fun actionPendingIntent(
        occurrenceId: Long,
        action: String,
        offset: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderActionReceiver.EXTRA_OCCURRENCE_ID, occurrenceId)
        }
        val requestCode = notificationIdFor(occurrenceId) * 10 + offset
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun batchActionPendingIntent(
        occurrenceIds: LongArray,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderActionReceiver.EXTRA_OCCURRENCE_IDS, occurrenceIds)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "MedSureAlarm"
        const val CHANNEL_SILENT_FOLLOWUP = "medsure_reminder_silent_v2"
        const val ACTIVE_ALARM_FOREGROUND_NOTIFICATION_ID = 99_900

        fun alarmChannelIdFor(
            soundEnabled: Boolean,
            vibrationEnabled: Boolean,
            customAlarmToneUri: String? = null
        ): String {
            val base = when {
                soundEnabled && vibrationEnabled -> "medsure_alarm_ringing_sv"
                soundEnabled -> "medsure_alarm_ringing_s"
                vibrationEnabled -> "medsure_alarm_ringing_v"
                else -> "medsure_alarm_ringing_silent"
            }
            val toneSuffix = if (soundEnabled && !customAlarmToneUri.isNullOrBlank()) {
                val hash = (customAlarmToneUri.hashCode().toLong() and 0xffffffffL).toString(16)
                "c_$hash"
            } else {
                "v5"
            }
            return "${base}_$toneSuffix"
        }

        fun notificationIdFor(occurrenceId: Long): Int {
            if (occurrenceId == AlarmRingingService.TEST_ALARM_OCCURRENCE_ID) {
                return 99_999
            }
            return ((Math.abs(occurrenceId) % 80_000L) + 10_000L).toInt()
        }
    }
}
