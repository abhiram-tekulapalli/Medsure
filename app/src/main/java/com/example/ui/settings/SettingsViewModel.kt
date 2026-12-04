package com.example.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupParseResult
import com.example.data.backup.ParsedBackup
import com.example.data.backup.RestoreMode
import com.example.data.repository.MedSureRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.NotificationPrivacy
import com.example.domain.model.RepeatMode
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormatPreference
import com.example.domain.model.UserPreferences
import com.example.domain.scheduler.ReminderSchedulerEngine
import com.example.notifications.alarm.ReminderAlarmClient
import com.example.notifications.channels.ReminderNotificationClient
import com.example.notifications.water.WaterNotificationManager
import com.example.notifications.water.WaterReminderScheduler
import com.example.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val hasNotificationPermission: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val pendingRestoreBackup: ParsedBackup? = null,
    val isBusy: Boolean = false
)

sealed class SettingsEvent {
    data object ExportSuccess : SettingsEvent()
    data object ExportError : SettingsEvent()
    data object RestoreSuccess : SettingsEvent()
    data object BackupInvalidFormat : SettingsEvent()
    data object BackupUnsupportedVersion : SettingsEvent()
    data object BackupCorrupted : SettingsEvent()
    data object BackupReadError : SettingsEvent()
    data object ClearDataSuccess : SettingsEvent()
}

class SettingsViewModel(
    private val repository: MedSureRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val schedulerEngine: ReminderSchedulerEngine,
    private val backupManager: BackupManager,
    private val alarmClient: ReminderAlarmClient,
    private val notificationClient: ReminderNotificationClient,
    private val waterNotificationManager: WaterNotificationManager,
    private val waterReminderScheduler: WaterReminderScheduler
) : ViewModel() {

    private val permissionRefreshTrigger = MutableStateFlow(0)
    private val pendingRestore = MutableStateFlow<ParsedBackup?>(null)
    private val busyState = MutableStateFlow(false)

    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        permissionRefreshTrigger,
        pendingRestore,
        busyState
    ) { prefs, _, restore, busy ->
        SettingsUiState(
            preferences = prefs,
            hasNotificationPermission = notificationClient.hasNotificationPermission(),
            canScheduleExactAlarms = alarmClient.canScheduleExactAlarms(),
            canUseFullScreenIntent = notificationClient.canUseFullScreenIntent(),
            pendingRestoreBackup = restore,
            isBusy = busy
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = SettingsUiState()
        )

    fun refreshPermissions() {
        permissionRefreshTrigger.value += 1
    }

    fun triggerTestAlarm() {
        viewModelScope.launch {
            val prefs = preferencesRepository.getSnapshot()
            notificationClient.triggerTestAlarm(prefs)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
            val updated = preferencesRepository.getSnapshot()
            notificationClient.ensureChannels(updated)
            waterNotificationManager.ensureChannel(updated.language)
        }
    }

    fun setTimeFormat(format: TimeFormatPreference) {
        viewModelScope.launch {
            preferencesRepository.setTimeFormat(format)
        }
    }

    fun setRepeatMode(mode: RepeatMode) {
        viewModelScope.launch {
            preferencesRepository.setRepeatMode(mode)
            val prefs = preferencesRepository.getSnapshot()
            schedulerEngine.applyRepeatSettingChange(mode, prefs.repeatIntervalMinutes)
        }
    }

    fun setRepeatIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setRepeatIntervalMinutes(minutes)
            val prefs = preferencesRepository.getSnapshot()
            if (prefs.repeatMode == RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED) {
                schedulerEngine.applyRepeatSettingChange(prefs.repeatMode, minutes)
            }
        }
    }

    fun setDefaultSnoozeMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setDefaultSnoozeMinutes(minutes)
        }
    }

    fun setNotificationSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationSoundEnabled(enabled)
            notificationClient.ensureChannels(preferencesRepository.getSnapshot())
        }
    }

    fun setNotificationVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationVibrationEnabled(enabled)
            notificationClient.ensureChannels(preferencesRepository.getSnapshot())
        }
    }

    fun setNotificationPrivacy(privacy: NotificationPrivacy) {
        viewModelScope.launch {
            preferencesRepository.setNotificationPrivacy(privacy)
            notificationClient.ensureChannels(preferencesRepository.getSnapshot())
        }
    }

    fun setAlarmTone(uri: String?, title: String?) {
        viewModelScope.launch {
            preferencesRepository.setAlarmTone(uri, title)
            notificationClient.ensureChannels(preferencesRepository.getSnapshot())
        }
    }

    fun exportBackupToUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            busyState.value = true
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = backupManager.exportToJson()
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: error("OutputStream unavailable")
                }.isSuccess
            }
            busyState.value = false
            _events.emit(if (ok) SettingsEvent.ExportSuccess else SettingsEvent.ExportError)
        }
    }

    fun inspectBackupFromUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            busyState.value = true
            val rawText = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    }
                }.getOrNull()
            }
            busyState.value = false

            if (rawText == null) {
                _events.emit(SettingsEvent.BackupReadError)
                return@launch
            }

            when (val result = backupManager.parseAndValidate(rawText)) {
                is BackupParseResult.Success -> {
                    pendingRestore.value = result.backup
                }
                BackupParseResult.InvalidFormat -> _events.emit(SettingsEvent.BackupInvalidFormat)
                is BackupParseResult.UnsupportedVersion -> _events.emit(SettingsEvent.BackupUnsupportedVersion)
                BackupParseResult.CorruptedData -> _events.emit(SettingsEvent.BackupCorrupted)
            }
        }
    }

    fun dismissPendingRestore() {
        pendingRestore.value = null
    }

    fun confirmRestore(mode: RestoreMode) {
        val backup = pendingRestore.value ?: return
        viewModelScope.launch {
            busyState.value = true
            pendingRestore.value = null
            runCatching {
                withContext(Dispatchers.IO) {
                    backupManager.restore(backup, mode)
                    waterReminderScheduler.rescheduleNext()
                }
            }.onSuccess {
                _events.emit(SettingsEvent.RestoreSuccess)
            }.onFailure {
                _events.emit(SettingsEvent.BackupCorrupted)
            }
            busyState.value = false
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            busyState.value = true
            withContext(Dispatchers.IO) {
                val cancelled = repository.clearAllData()
                schedulerEngine.cancelAlarmsAndNotifications(cancelled)
                waterNotificationManager.cancelWaterNotification()
                waterReminderScheduler.cancelScheduled()
                preferencesRepository.updateWaterConfig { it.copy(remindersEnabled = false) }
            }
            busyState.value = false
            _events.emit(SettingsEvent.ClearDataSuccess)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        repository = container.repository,
                        preferencesRepository = container.preferencesRepository,
                        schedulerEngine = container.schedulerEngine,
                        backupManager = container.backupManager,
                        alarmClient = container.alarmClient,
                        notificationClient = container.notificationClient,
                        waterNotificationManager = container.waterNotificationManager,
                        waterReminderScheduler = container.waterReminderScheduler
                    ) as T
                }
            }
    }
}
