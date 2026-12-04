package com.example.notifications.water

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.domain.model.UserPreferences
import com.example.domain.model.WaterUnit
import com.example.domain.water.WaterScheduleCalculator
import com.example.localization.LocaleHelper

/**
 * Delivers gentle Water Reminder notifications with vibration ONLY.
 * Strictly avoids alarm channels, alarm sound overrides, full-screen intents, or foreground ringing services.
 */
class WaterNotificationManager(
    private val context: Context
) {

    private val notificationManager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun hasNotificationPermission(): Boolean {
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

    fun ensureChannel(language: AppLanguage) {
        val localized = LocaleHelper.localizedContext(context, language)
        val channel = NotificationChannel(
            CHANNEL_WATER_REMINDER,
            localized.getString(R.string.water_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = localized.getString(R.string.water_channel_desc)
            // Notice + gentle vibration only — strictly no sound override or DND bypass.
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = GENTLE_VIBRATION_PATTERN
            setBypassDnd(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun showWaterReminderNotification(
        todayTotalMl: Int,
        preferences: UserPreferences,
        isTest: Boolean = false
    ): Boolean {
        ensureChannel(preferences.language)
        if (!hasNotificationPermission()) {
            return false
        }

        val localized = LocaleHelper.localizedContext(context, preferences.language)
        val waterConfig = preferences.waterConfig.normalized()

        val title = if (isTest) {
            localized.getString(R.string.water_notification_test_title)
        } else {
            localized.getString(R.string.water_notification_title)
        }

        val body = when (waterConfig.unit) {
            WaterUnit.GLASSES -> {
                val currentGlasses = WaterScheduleCalculator.formatGlassesNumber(
                    amountMl = todayTotalMl,
                    glassSizeMl = waterConfig.glassSizeMl
                )
                val goalGlasses = WaterScheduleCalculator.formatGlassesNumber(
                    amountMl = waterConfig.dailyGoalMl,
                    glassSizeMl = waterConfig.glassSizeMl
                )
                localized.getString(
                    R.string.water_notification_body_glasses,
                    currentGlasses,
                    goalGlasses
                )
            }
            WaterUnit.ML -> {
                localized.getString(
                    R.string.water_notification_body_ml,
                    todayTotalMl,
                    waterConfig.dailyGoalMl
                )
            }
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_WATER)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            WATER_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val addGlassIntent = Intent(context, WaterReminderReceiver::class.java).apply {
            action = WaterReminderReceiver.ACTION_LOG_GLASS
        }
        val addGlassPendingIntent = PendingIntent.getBroadcast(
            context,
            WATER_NOTIFICATION_ID + 1,
            addGlassIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, WaterReminderReceiver::class.java).apply {
            action = WaterReminderReceiver.ACTION_DISMISS_WATER
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            WATER_NOTIFICATION_ID + 2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_WATER_REMINDER)
            .setSmallIcon(R.drawable.ic_notification_medsure)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(false)
            .setAutoCancel(true)
            .setSilent(false)
            .addAction(
                0,
                localized.getString(R.string.water_notification_action_add_glass),
                addGlassPendingIntent
            )
            .addAction(
                0,
                localized.getString(R.string.water_notification_action_dismiss),
                dismissPendingIntent
            )
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(WATER_NOTIFICATION_ID, notification)
            triggerGentleVibration()
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelWaterNotification() {
        NotificationManagerCompat.from(context).cancel(WATER_NOTIFICATION_ID)
    }

    @Suppress("DEPRECATION")
    private fun triggerGentleVibration() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return

            val effect = VibrationEffect.createWaveform(GENTLE_VIBRATION_PATTERN, -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_NOTIFICATION)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                vibrator.vibrate(effect, audioAttrs)
            }
        }
    }

    companion object {
        const val CHANNEL_WATER_REMINDER = "medsure_water_reminder_v1"
        const val WATER_NOTIFICATION_ID = 98_401
        val GENTLE_VIBRATION_PATTERN = longArrayOf(0L, 220L, 160L, 220L)
    }
}
