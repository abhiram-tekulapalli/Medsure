package com.example.notifications.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.notifications.channels.AndroidReminderNotificationManager
import kotlinx.coroutines.flow.StateFlow

/**
 * Foreground service (shortService) that plays alarm audio on AudioAttributes.USAGE_ALARM
 * (so it rings audibly even when the device is in Vibrate/Silent mode, just like native alarms)
 * and runs rhythmic alarm vibration until all active due medicines are handled or silenced.
 *
 * Supports multiple simultaneous same-time medicines via [ActiveAlarmRegistry] so two medicines
 * scheduled at the exact same minute never overwrite each other.
 *
 * Audio playback priority:
 *  1) User-selected device alarm ringtone URI (if configured in Settings), else skipped
 *  2) Built-in bundled MedSure chime (R.raw.medsure_alarm_tone) — default out of the box
 *  3) ToneGenerator on STREAM_ALARM as an ultra-defensive final fallback
 */
class AlarmRingingService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var toneBeepRunnable: Runnable? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentLanguage: AppLanguage = AppLanguage.ENGLISH
    private var currentSoundEnabled: Boolean = true
    private var currentVibrationEnabled: Boolean = true
    private var currentCustomAlarmToneUri: String? = null
    private var isAudioOrVibrationActive: Boolean = false
    private var delayedAudioRunnable: Runnable? = null

    private val autoStopRunnable = Runnable {
        val hasRealAlarm = registry.currentList().any { !it.isTestAlarm }
        stopAllAndSelf(keepSilentReminderNotifications = hasRealAlarm)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALARM -> {
                val targetOccurrenceId = intent.getLongExtra(EXTRA_OCCURRENCE_ID, ALL_OCCURRENCES)
                val keepSilentNotification = intent.getBooleanExtra(EXTRA_KEEP_SILENT_NOTIFICATION, false)
                handleStopRequest(targetOccurrenceId, keepSilentNotification)
                return START_NOT_STICKY
            }

            ACTION_START_ALARM -> {
                val occurrenceId = intent.getLongExtra(EXTRA_OCCURRENCE_ID, TEST_ALARM_OCCURRENCE_ID)
                val medicineName = intent.getStringExtra(EXTRA_MEDICINE_NAME).orEmpty()
                val dosage = intent.getStringExtra(EXTRA_DOSAGE).orEmpty()
                val instructions = intent.getStringExtra(EXTRA_INSTRUCTIONS).orEmpty()
                val scheduledTimeText = intent.getStringExtra(EXTRA_SCHEDULED_TIME).orEmpty()
                val isRepeat = intent.getBooleanExtra(EXTRA_IS_REPEAT, false)
                val isTestAlarm = intent.getBooleanExtra(EXTRA_IS_TEST_ALARM, false)
                val soundEnabled = intent.getBooleanExtra(EXTRA_SOUND_ENABLED, true)
                val vibrationEnabled = intent.getBooleanExtra(EXTRA_VIBRATION_ENABLED, true)
                val hideSensitive = intent.getBooleanExtra(EXTRA_HIDE_SENSITIVE, false)
                val customToneUri = intent.getStringExtra(EXTRA_CUSTOM_ALARM_TONE_URI)
                    ?.takeIf { it.isNotBlank() }
                val languageCode = intent.getStringExtra(EXTRA_LANGUAGE_CODE)

                val previousToneUri = currentCustomAlarmToneUri
                val previousSound = currentSoundEnabled
                val previousVibration = currentVibrationEnabled

                currentLanguage = AppLanguage.fromTag(languageCode)
                currentSoundEnabled = soundEnabled
                currentVibrationEnabled = vibrationEnabled
                currentCustomAlarmToneUri = customToneUri

                val alarmState = ActiveAlarmState(
                    occurrenceId = occurrenceId,
                    medicineName = medicineName,
                    dosage = dosage,
                    instructions = instructions,
                    scheduledTimeText = scheduledTimeText,
                    isRepeat = isRepeat,
                    isTestAlarm = isTestAlarm,
                    hideSensitiveOnLockScreen = hideSensitive
                )

                val wasAlreadyRinging = registry.currentList().isNotEmpty() && isAudioOrVibrationActive
                val activeList = registry.upsert(alarmState)

                val notifManager = AndroidReminderNotificationManager(applicationContext)
                val notification = notifManager.buildActiveAlarmNotification(
                    alarms = activeList,
                    soundEnabled = soundEnabled,
                    vibrationEnabled = vibrationEnabled,
                    customAlarmToneUri = customToneUri,
                    language = currentLanguage,
                    alertOnce = wasAlreadyRinging
                )

                val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
                } else {
                    0
                }
                ServiceCompat.startForeground(
                    this,
                    AndroidReminderNotificationManager.ACTIVE_ALARM_FOREGROUND_NOTIFICATION_ID,
                    notification,
                    fgsType
                )

                acquireWakeLock()

                val playbackConfigChanged = !wasAlreadyRinging ||
                    previousSound != soundEnabled ||
                    previousVibration != vibrationEnabled ||
                    previousToneUri != customToneUri

                if (playbackConfigChanged) {
                    stopAudioAndVibration()
                    if (soundEnabled) {
                        // When notifications are allowed and this is the fresh alert, the sound-enabled
                        // USAGE_ALARM channel plays the first chime immediately; MediaPlayer seamlessly
                        // takes over continuous looping after 2.4s to avoid audio overlap.
                        if (!wasAlreadyRinging && notifManager.hasNotificationPermission()) {
                            val handoff = Runnable { startAlarmAudio(customToneUri) }
                            delayedAudioRunnable = handoff
                            mainHandler.postDelayed(handoff, CHANNEL_AUDIO_HANDOFF_DELAY_MILLIS)
                        } else {
                            startAlarmAudio(customToneUri)
                        }
                    }
                    if (vibrationEnabled) {
                        startAlarmVibration()
                    }
                    isAudioOrVibrationActive = soundEnabled || vibrationEnabled
                }

                // Launch full-screen alarm UI directly for test alarm
                if (isTestAlarm) {
                    runCatching {
                        val activityIntent = AlarmRingingActivity.createIntent(this, alarmState).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(activityIntent)
                    }
                }

                // Reset 90-second auto-silence cap whenever an alarm starts/joins
                mainHandler.removeCallbacks(autoStopRunnable)
                mainHandler.postDelayed(autoStopRunnable, MAX_RING_DURATION_MILLIS)
            }

            else -> {
                if (registry.currentList().isEmpty()) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStopRequest(targetOccurrenceId: Long, keepSilentNotification: Boolean) {
        if (targetOccurrenceId == ALL_OCCURRENCES) {
            stopAllAndSelf(keepSilentReminderNotifications = keepSilentNotification)
            return
        }

        val (removed, remaining) = registry.remove(targetOccurrenceId)
        val notifManager = AndroidReminderNotificationManager(applicationContext)

        if (keepSilentNotification && removed != null && !removed.isTestAlarm) {
            notifManager.showSilentFollowUpNotification(
                alarmState = removed,
                language = currentLanguage
            )
        } else if (removed != null) {
            NotificationManagerCompat.from(applicationContext)
                .cancel(AndroidReminderNotificationManager.notificationIdFor(removed.occurrenceId))
        }

        if (remaining.isEmpty()) {
            stopAllAndSelf(keepSilentReminderNotifications = false)
        } else {
            // Update the ongoing foreground notification silently for the remaining due medicines
            val updatedNotification = notifManager.buildActiveAlarmNotification(
                alarms = remaining,
                soundEnabled = currentSoundEnabled,
                vibrationEnabled = currentVibrationEnabled,
                customAlarmToneUri = currentCustomAlarmToneUri,
                language = currentLanguage,
                alertOnce = true
            )
            if (notifManager.hasNotificationPermission()) {
                try {
                    NotificationManagerCompat.from(applicationContext).notify(
                        AndroidReminderNotificationManager.ACTIVE_ALARM_FOREGROUND_NOTIFICATION_ID,
                        updatedNotification
                    )
                } catch (_: SecurityException) {
                    // Notification permission was revoked mid-alarm; foreground service continues safely
                }
            }
        }
    }

    override fun onTimeout(startId: Int) {
        val hasRealAlarm = registry.currentList().any { !it.isTestAlarm }
        stopAllAndSelf(keepSilentReminderNotifications = hasRealAlarm)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val hasRealAlarm = registry.currentList().any { !it.isTestAlarm }
        stopAllAndSelf(keepSilentReminderNotifications = hasRealAlarm)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoStopRunnable)
        stopAudioAndVibration()
        releaseWakeLock()
        registry.clearAll()
        isAudioOrVibrationActive = false
        super.onDestroy()
    }

    private fun stopAllAndSelf(keepSilentReminderNotifications: Boolean) {
        mainHandler.removeCallbacks(autoStopRunnable)
        stopAudioAndVibration()
        releaseWakeLock()
        isAudioOrVibrationActive = false

        val finishedAlarms = registry.clearAll()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(applicationContext)
            .cancel(AndroidReminderNotificationManager.ACTIVE_ALARM_FOREGROUND_NOTIFICATION_ID)

        val notifManager = AndroidReminderNotificationManager(applicationContext)
        finishedAlarms.forEach { finished ->
            if (keepSilentReminderNotifications && !finished.isTestAlarm) {
                notifManager.showSilentFollowUpNotification(
                    alarmState = finished,
                    language = currentLanguage
                )
            } else {
                NotificationManagerCompat.from(applicationContext)
                    .cancel(AndroidReminderNotificationManager.notificationIdFor(finished.occurrenceId))
            }
        }
        stopSelf()
    }

    private fun startAlarmAudio(customToneUriString: String?) {
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            Log.i(TAG, "Starting alarm audio (STREAM_ALARM volume=$currentVol/$maxVol)")
            val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(alarmAttrs)
                .build()
            audioFocusRequest = focusReq
            runCatching { audioManager.requestAudioFocus(focusReq) }
        }

        // Tier 1: User-selected device alarm tone (only when explicitly chosen in Settings)
        if (!customToneUriString.isNullOrBlank()) {
            val parsedUri = runCatching { customToneUriString.toUri() }.getOrNull()
            if (parsedUri != null && startMediaPlayerFromUri(parsedUri, alarmAttrs)) {
                Log.i(TAG, "Playing selected device alarm tone: $parsedUri")
                return
            }
        }

        // Tier 2 (Default): Built-in MedSure harmonic chime (guaranteed offline on every phone & emulator)
        if (startMediaPlayerFromRaw(R.raw.medsure_alarm_tone, alarmAttrs)) {
            Log.i(TAG, "Playing built-in MedSure alarm chime (R.raw.medsure_alarm_tone)")
            return
        }

        // Tier 3: Ultra-defensive ToneGenerator beep loop on STREAM_ALARM
        Log.w(TAG, "MediaPlayer unavailable; starting ToneGenerator fallback on STREAM_ALARM")
        startToneGeneratorFallback()
    }

    private fun startMediaPlayerFromUri(uri: Uri, attrs: AudioAttributes): Boolean {
        var player: MediaPlayer? = null
        return try {
            player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(applicationContext, uri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                prepare()
            }
            if (player.duration <= 200) {
                player.release()
                return false
            }
            player.start()
            if (!player.isPlaying) {
                player.release()
                return false
            }
            mediaPlayer = player
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Selected device alarm URI failed ($uri): ${t.message}")
            runCatching { player?.release() }
            false
        }
    }

    private fun startMediaPlayerFromRaw(rawResId: Int, attrs: AudioAttributes): Boolean {
        var player: MediaPlayer? = null
        return try {
            val afd = resources.openRawResourceFd(rawResId) ?: return false
            afd.use { descriptor ->
                player = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                    isLooping = true
                    setVolume(1.0f, 1.0f)
                    prepare()
                    start()
                }
            }
            val started = player?.isPlaying == true
            if (started) {
                mediaPlayer = player
            } else {
                runCatching { player?.release() }
            }
            started
        } catch (t: Throwable) {
            Log.e(TAG, "Bundled raw alarm tone failed: ${t.message}", t)
            runCatching { player?.release() }
            false
        }
    }

    private fun startToneGeneratorFallback() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            toneGenerator = tg
            val runnable = object : Runnable {
                override fun run() {
                    runCatching { tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 550) }
                    mainHandler.postDelayed(this, 950L)
                }
            }
            toneBeepRunnable = runnable
            mainHandler.post(runnable)
        }.onFailure {
            Log.e(TAG, "ToneGenerator fallback failed: ${it.message}", it)
        }
    }

    private fun startAlarmVibration() {
        val vibrator = getDeviceVibrator() ?: return
        if (!vibrator.hasVibrator()) return

        val effect = VibrationEffect.createWaveform(
            longArrayOf(0L, 500L, 350L, 500L, 650L),
            0
        )

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val vibrationAttrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(effect, vibrationAttrs)
            } else {
                val alarmAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, alarmAttrs)
            }
        }
    }

    private fun stopAudioAndVibration() {
        delayedAudioRunnable?.let { mainHandler.removeCallbacks(it) }
        delayedAudioRunnable = null

        toneBeepRunnable?.let { mainHandler.removeCallbacks(it) }
        toneBeepRunnable = null
        runCatching {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        }
        toneGenerator = null

        runCatching {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
            }
        }
        mediaPlayer = null

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioFocusRequest?.let { req ->
            runCatching { audioManager?.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null

        runCatching {
            getDeviceVibrator()?.cancel()
        }
    }

    private fun getDeviceVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "MedSure::MedicineAlarmWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(MAX_RING_DURATION_MILLIS + 15_000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        }
        wakeLock = null
    }

    companion object {
        private const val TAG = "MedSureAlarm"

        private const val ACTION_START_ALARM = "com.example.medsure.ACTION_START_ALARM_RINGING"
        private const val ACTION_STOP_ALARM = "com.example.medsure.ACTION_STOP_ALARM_RINGING"

        private const val EXTRA_OCCURRENCE_ID = "extra_occurrence_id"
        private const val EXTRA_MEDICINE_NAME = "extra_medicine_name"
        private const val EXTRA_DOSAGE = "extra_dosage"
        private const val EXTRA_INSTRUCTIONS = "extra_instructions"
        private const val EXTRA_SCHEDULED_TIME = "extra_scheduled_time"
        private const val EXTRA_IS_REPEAT = "extra_is_repeat"
        private const val EXTRA_IS_TEST_ALARM = "extra_is_test_alarm"
        private const val EXTRA_SOUND_ENABLED = "extra_sound_enabled"
        private const val EXTRA_VIBRATION_ENABLED = "extra_vibration_enabled"
        private const val EXTRA_HIDE_SENSITIVE = "extra_hide_sensitive"
        private const val EXTRA_CUSTOM_ALARM_TONE_URI = "extra_custom_alarm_tone_uri"
        private const val EXTRA_LANGUAGE_CODE = "extra_language_code"
        private const val EXTRA_KEEP_SILENT_NOTIFICATION = "extra_keep_silent_notification"

        const val ALL_OCCURRENCES = Long.MIN_VALUE
        const val TEST_ALARM_OCCURRENCE_ID = -999L
        private const val MAX_RING_DURATION_MILLIS = 90_000L
        private const val CHANNEL_AUDIO_HANDOFF_DELAY_MILLIS = 2_400L

        private val registry = ActiveAlarmRegistry()
        val activeAlarms: StateFlow<List<ActiveAlarmState>> = registry.activeAlarms

        fun startAlarm(
            context: Context,
            alarmState: ActiveAlarmState,
            soundEnabled: Boolean,
            vibrationEnabled: Boolean,
            customAlarmToneUri: String? = null,
            language: AppLanguage
        ) {
            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_START_ALARM
                putExtra(EXTRA_OCCURRENCE_ID, alarmState.occurrenceId)
                putExtra(EXTRA_MEDICINE_NAME, alarmState.medicineName)
                putExtra(EXTRA_DOSAGE, alarmState.dosage)
                putExtra(EXTRA_INSTRUCTIONS, alarmState.instructions)
                putExtra(EXTRA_SCHEDULED_TIME, alarmState.scheduledTimeText)
                putExtra(EXTRA_IS_REPEAT, alarmState.isRepeat)
                putExtra(EXTRA_IS_TEST_ALARM, alarmState.isTestAlarm)
                putExtra(EXTRA_SOUND_ENABLED, soundEnabled)
                putExtra(EXTRA_VIBRATION_ENABLED, vibrationEnabled)
                putExtra(EXTRA_HIDE_SENSITIVE, alarmState.hideSensitiveOnLockScreen)
                putExtra(EXTRA_CUSTOM_ALARM_TONE_URI, customAlarmToneUri)
                putExtra(EXTRA_LANGUAGE_CODE, language.tag)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopAlarm(
            context: Context,
            occurrenceId: Long = ALL_OCCURRENCES,
            keepSilentNotification: Boolean = false
        ) {
            val active = registry.currentList()
            if (active.isEmpty()) return
            if (occurrenceId != ALL_OCCURRENCES && !registry.contains(occurrenceId)) return

            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_STOP_ALARM
                putExtra(EXTRA_OCCURRENCE_ID, occurrenceId)
                putExtra(EXTRA_KEEP_SILENT_NOTIFICATION, keepSilentNotification)
            }
            runCatching {
                context.startService(intent)
            }.onFailure {
                if (occurrenceId == ALL_OCCURRENCES) {
                    context.stopService(Intent(context, AlarmRingingService::class.java))
                    registry.clearAll()
                } else {
                    val (_, remaining) = registry.remove(occurrenceId)
                    if (remaining.isEmpty()) {
                        context.stopService(Intent(context, AlarmRingingService::class.java))
                    }
                }
            }
        }
    }
}
