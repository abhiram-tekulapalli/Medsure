package com.example.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.backup.RestoreMode
import com.example.domain.model.AppLanguage
import com.example.domain.model.NotificationPrivacy
import com.example.domain.model.RepeatMode
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormatPreference
import com.example.domain.model.UserPreferences
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.localization.trPlural
import com.example.ui.components.BilingualLanguageConfirmDialog
import com.example.ui.components.MedSureBrandMark
import com.example.ui.components.MedSureSectionLabel
import com.example.util.DateTimeFormatting

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAbout: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val resources = LocalLocalizedResources.current
    val context = LocalContext.current

    var pendingLanguageTarget by remember { mutableStateOf<AppLanguage?>(null) }
    var showCustomSnoozeDialog by remember { mutableStateOf(false) }
    var showExportNoticeDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var selectedRestoreMode by remember { mutableStateOf(RestoreMode.MERGE) }
    var showFinalRestoreConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportBackupToUri(context.contentResolver, uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.inspectBackupFromUri(context.contentResolver, uri)
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(
                    RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                    Uri::class.java
                )
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                val title = runCatching {
                    RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
                }.getOrNull()?.takeIf { it.isNotBlank() }
                viewModel.setAlarmTone(pickedUri.toString(), title)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val msgRes = when (event) {
                SettingsEvent.ExportSuccess -> R.string.backup_export_success
                SettingsEvent.ExportError -> R.string.backup_export_error
                SettingsEvent.RestoreSuccess -> R.string.backup_restore_success
                SettingsEvent.BackupInvalidFormat -> R.string.backup_error_invalid_format
                SettingsEvent.BackupUnsupportedVersion -> R.string.backup_error_unsupported_version
                SettingsEvent.BackupCorrupted -> R.string.backup_error_corrupted
                SettingsEvent.BackupReadError -> R.string.backup_error_read
                SettingsEvent.ClearDataSuccess -> R.string.clear_data_success
            }
            onShowSnackbar(resources.getString(msgRes))
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("settings_list")
        ) {
            item(key = "title", contentType = "title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MedSureBrandMark(size = 36.dp)
                    Text(
                        text = tr(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // A. Appearance
            item(key = "section_appearance", contentType = "section") {
                SettingsCard(title = tr(R.string.settings_section_appearance)) {
                    Text(
                        text = tr(R.string.settings_theme_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = prefs.themeMode == ThemeMode.LIGHT,
                            onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                            label = { Text(tr(R.string.theme_light)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_theme_light")
                        )
                        FilterChip(
                            selected = prefs.themeMode == ThemeMode.DARK,
                            onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                            label = { Text(tr(R.string.theme_dark)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_theme_dark")
                        )
                        FilterChip(
                            selected = prefs.themeMode == ThemeMode.SYSTEM,
                            onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                            label = { Text(tr(R.string.theme_system)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_theme_system")
                        )
                    }
                }
            }

            // B. Language
            item(key = "section_language", contentType = "section") {
                SettingsCard(title = tr(R.string.settings_section_language)) {
                    Text(
                        text = tr(R.string.settings_language_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = prefs.language == AppLanguage.ENGLISH,
                            onClick = {
                                if (prefs.language != AppLanguage.ENGLISH) {
                                    pendingLanguageTarget = AppLanguage.ENGLISH
                                }
                            },
                            label = { Text(tr(R.string.language_english)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_language_english")
                        )
                        FilterChip(
                            selected = prefs.language == AppLanguage.HINDI,
                            onClick = {
                                if (prefs.language != AppLanguage.HINDI) {
                                    pendingLanguageTarget = AppLanguage.HINDI
                                }
                            },
                            label = { Text(tr(R.string.language_hindi)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_language_hindi")
                        )
                        FilterChip(
                            selected = prefs.language == AppLanguage.TELUGU,
                            onClick = {
                                if (prefs.language != AppLanguage.TELUGU) {
                                    pendingLanguageTarget = AppLanguage.TELUGU
                                }
                            },
                            label = { Text(tr(R.string.language_telugu)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_language_telugu")
                        )
                    }
                }
            }

            // C. Notifications
            item(key = "section_notifications", contentType = "section") {
                SettingsCard(title = tr(R.string.settings_section_notifications)) {
                    // Notification Permission Status
                    PermissionStatusRow(
                        label = tr(R.string.settings_notif_permission_label),
                        statusText = if (state.hasNotificationPermission) {
                            tr(R.string.permission_status_allowed)
                        } else {
                            tr(R.string.permission_status_not_allowed)
                        },
                        isGranted = state.hasNotificationPermission,
                        actionLabel = if (state.hasNotificationPermission) {
                            tr(R.string.permission_notifications_open_settings)
                        } else {
                            tr(R.string.permission_notifications_grant)
                        },
                        onAction = {
                            if (state.hasNotificationPermission) {
                                onOpenNotificationSettings()
                            } else {
                                onRequestNotificationPermission()
                            }
                        },
                        testTag = "settings_notif_permission_action"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Exact Alarm Permission Status
                    PermissionStatusRow(
                        label = tr(R.string.settings_exact_alarm_label),
                        statusText = if (state.canScheduleExactAlarms) {
                            tr(R.string.permission_status_allowed)
                        } else {
                            tr(R.string.permission_exact_status_fallback)
                        },
                        isGranted = state.canScheduleExactAlarms,
                        actionLabel = tr(R.string.permission_exact_alarm_open_settings),
                        onAction = onOpenExactAlarmSettings,
                        testTag = "settings_exact_alarm_action"
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Full-Screen Alarm Screen Permission Status (Android 14+)
                        PermissionStatusRow(
                            label = tr(R.string.settings_fullscreen_alarm_label),
                            statusText = if (state.canUseFullScreenIntent) {
                                tr(R.string.permission_status_allowed)
                            } else {
                                tr(R.string.settings_fullscreen_alarm_status_fallback)
                            },
                            isGranted = state.canUseFullScreenIntent,
                            actionLabel = tr(R.string.settings_fullscreen_alarm_open_settings),
                            onAction = onOpenFullScreenIntentSettings,
                            testTag = "settings_fullscreen_alarm_action"
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Test Alarm Button (rings immediately on Alarm volume so user can verify setup)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val audioManager = remember(context) {
                            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        }
                        var isAlarmVolumeMuted by remember {
                            mutableStateOf(
                                (audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1) == 0
                            )
                        }
                        if (isAlarmVolumeMuted) {
                            OutlinedButton(
                                onClick = {
                                    audioManager?.adjustStreamVolume(
                                        AudioManager.STREAM_ALARM,
                                        AudioManager.ADJUST_RAISE,
                                        AudioManager.FLAG_SHOW_UI
                                    )
                                    isAlarmVolumeMuted =
                                        (audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1) == 0
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_raise_alarm_volume_button")
                            ) {
                                Text(tr(R.string.alarm_volume_turn_up))
                            }
                            Text(
                                text = tr(R.string.alarm_volume_muted_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                isAlarmVolumeMuted =
                                    (audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1) == 0
                                viewModel.triggerTestAlarm()
                            },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_test_alarm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr(R.string.settings_test_alarm_button))
                        }
                        Text(
                            text = tr(R.string.settings_test_alarm_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = tr(R.string.settings_notif_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Repeat Mode
                    Text(
                        text = tr(R.string.settings_repeat_mode_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RadioOptionRow(
                        title = tr(R.string.repeat_mode_once),
                        subtitle = tr(R.string.repeat_mode_once_desc),
                        selected = prefs.repeatMode == RepeatMode.NOTIFY_ONCE,
                        onClick = { viewModel.setRepeatMode(RepeatMode.NOTIFY_ONCE) },
                        testTag = "settings_repeat_once"
                    )
                    RadioOptionRow(
                        title = tr(R.string.repeat_mode_repeat),
                        subtitle = tr(R.string.repeat_mode_repeat_desc),
                        selected = prefs.repeatMode == RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED,
                        onClick = { viewModel.setRepeatMode(RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED) },
                        testTag = "settings_repeat_until_ack"
                    )

                    // Repeat Interval (shown when Repeat until acknowledged is selected)
                    if (prefs.repeatMode == RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED) {
                        Text(
                            text = tr(R.string.settings_repeat_interval_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UserPreferences.PRESET_REPEAT_INTERVALS.forEach { mins ->
                                FilterChip(
                                    selected = prefs.repeatIntervalMinutes == mins,
                                    onClick = { viewModel.setRepeatIntervalMinutes(mins) },
                                    label = { Text(trPlural(R.plurals.minutes_format, mins, mins)) },
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Sound & Vibration toggles
                    SwitchRow(
                        label = tr(R.string.settings_sound_label),
                        checked = prefs.notificationSoundEnabled,
                        onCheckedChange = viewModel::setNotificationSoundEnabled,
                        testTag = "settings_sound_switch"
                    )
                    SwitchRow(
                        label = tr(R.string.settings_vibration_label),
                        checked = prefs.notificationVibrationEnabled,
                        onCheckedChange = viewModel::setNotificationVibrationEnabled,
                        testTag = "settings_vibration_switch"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Alarm Tone Picker (Built-in MedSure Chime default vs Device Alarm Ringtone)
                    Text(
                        text = tr(R.string.settings_alarm_tone_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RadioOptionRow(
                        title = tr(R.string.settings_alarm_tone_builtin),
                        subtitle = tr(R.string.settings_alarm_tone_builtin_desc),
                        selected = prefs.alarmToneUri == null,
                        onClick = { viewModel.setAlarmTone(null, null) },
                        testTag = "settings_alarm_tone_builtin"
                    )
                    RadioOptionRow(
                        title = tr(R.string.settings_alarm_tone_device),
                        subtitle = if (prefs.alarmToneUri != null) {
                            prefs.alarmToneTitle ?: tr(R.string.settings_alarm_tone_device_selected)
                        } else {
                            tr(R.string.settings_alarm_tone_device_desc)
                        },
                        selected = prefs.alarmToneUri != null,
                        onClick = {
                            val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                putExtra(
                                    RingtoneManager.EXTRA_RINGTONE_TITLE,
                                    resources.getString(R.string.settings_alarm_tone_picker_title)
                                )
                                val existingUri = prefs.alarmToneUri?.let {
                                    runCatching { it.toUri() }.getOrNull()
                                }
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                            }
                            runCatching {
                                ringtonePickerLauncher.launch(pickerIntent)
                            }.onFailure {
                                onShowSnackbar(
                                    resources.getString(R.string.settings_alarm_tone_picker_unavailable)
                                )
                            }
                        },
                        testTag = "settings_alarm_tone_device"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Lock Screen Privacy
                    Text(
                        text = tr(R.string.settings_privacy_notif_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RadioOptionRow(
                        title = tr(R.string.notif_privacy_show),
                        subtitle = null,
                        selected = prefs.notificationPrivacy == NotificationPrivacy.SHOW_DETAILS,
                        onClick = { viewModel.setNotificationPrivacy(NotificationPrivacy.SHOW_DETAILS) },
                        testTag = "settings_notif_privacy_show"
                    )
                    RadioOptionRow(
                        title = tr(R.string.notif_privacy_hide),
                        subtitle = null,
                        selected = prefs.notificationPrivacy == NotificationPrivacy.HIDE_SENSITIVE_ON_LOCK_SCREEN,
                        onClick = {
                            viewModel.setNotificationPrivacy(NotificationPrivacy.HIDE_SENSITIVE_ON_LOCK_SCREEN)
                        },
                        testTag = "settings_notif_privacy_hide"
                    )
                }
            }

            // D. Preferences (Snooze & Time Format)
            item(key = "section_preferences", contentType = "section") {
                SettingsCard(title = tr(R.string.settings_section_preferences)) {
                    Text(
                        text = tr(R.string.settings_snooze_duration_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val isCustomSnooze = prefs.defaultSnoozeMinutes !in UserPreferences.PRESET_SNOOZE_DURATIONS
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UserPreferences.PRESET_SNOOZE_DURATIONS.forEach { mins ->
                            FilterChip(
                                selected = prefs.defaultSnoozeMinutes == mins,
                                onClick = { viewModel.setDefaultSnoozeMinutes(mins) },
                                label = { Text(trPlural(R.plurals.minutes_format, mins, mins)) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_snooze_$mins")
                            )
                        }
                        FilterChip(
                            selected = isCustomSnooze,
                            onClick = { showCustomSnoozeDialog = true },
                            label = {
                                Text(
                                    if (isCustomSnooze) {
                                        val minsText = trPlural(
                                            R.plurals.minutes_format,
                                            prefs.defaultSnoozeMinutes,
                                            prefs.defaultSnoozeMinutes
                                        )
                                        "${tr(R.string.snooze_custom)} ($minsText)"
                                    } else {
                                        tr(R.string.snooze_custom)
                                    }
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_snooze_custom")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = tr(R.string.settings_time_format_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RadioOptionRow(
                        title = tr(R.string.time_format_12h),
                        subtitle = null,
                        selected = prefs.timeFormat == TimeFormatPreference.HOUR_12,
                        onClick = { viewModel.setTimeFormat(TimeFormatPreference.HOUR_12) },
                        testTag = "settings_time_format_12h"
                    )
                    RadioOptionRow(
                        title = tr(R.string.time_format_24h),
                        subtitle = null,
                        selected = prefs.timeFormat == TimeFormatPreference.HOUR_24,
                        onClick = { viewModel.setTimeFormat(TimeFormatPreference.HOUR_24) },
                        testTag = "settings_time_format_24h"
                    )
                }
            }

            // E. Data Management (Manual Backup, Restore, Clear Data)
            item(key = "section_data", contentType = "section") {
                SettingsCard(title = tr(R.string.settings_section_data)) {
                    SettingsActionRow(
                        icon = Icons.Outlined.FileUpload,
                        title = tr(R.string.settings_export_backup),
                        subtitle = tr(R.string.settings_export_backup_desc),
                        onClick = { showExportNoticeDialog = true },
                        testTag = "settings_export_backup"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsActionRow(
                        icon = Icons.Outlined.CloudDownload,
                        title = tr(R.string.settings_restore_backup),
                        subtitle = tr(R.string.settings_restore_backup_desc),
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        testTag = "settings_restore_backup"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsActionRow(
                        icon = Icons.Outlined.DeleteForever,
                        title = tr(R.string.settings_clear_data),
                        subtitle = tr(R.string.settings_clear_data_desc),
                        isDestructive = true,
                        onClick = { showClearDataDialog = true },
                        testTag = "settings_clear_data"
                    )
                }
            }

            // F. Privacy & About
            item(key = "section_info", contentType = "section") {
                SettingsCard(title = tr(R.string.settings_section_info)) {
                    SettingsActionRow(
                        icon = Icons.Outlined.PrivacyTip,
                        title = tr(R.string.settings_privacy_title),
                        subtitle = tr(R.string.settings_privacy_subtitle),
                        onClick = onOpenPrivacy,
                        testTag = "settings_open_privacy"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsActionRow(
                        icon = Icons.Outlined.Info,
                        title = tr(R.string.settings_about_title),
                        subtitle = tr(R.string.settings_about_subtitle),
                        onClick = onOpenAbout,
                        testTag = "settings_open_about"
                    )
                }
            }
        }
    }

    // Bilingual Language Confirmation Dialog
    pendingLanguageTarget?.let { target ->
        BilingualLanguageConfirmDialog(
            targetLanguage = target,
            onDismiss = { pendingLanguageTarget = null },
            onConfirm = {
                viewModel.setLanguage(target)
                pendingLanguageTarget = null
            }
        )
    }

    // Custom Snooze Dialog
    if (showCustomSnoozeDialog) {
        CustomSnoozeDialog(
            initialMinutes = prefs.defaultSnoozeMinutes,
            onDismiss = { showCustomSnoozeDialog = false },
            onSave = { mins ->
                viewModel.setDefaultSnoozeMinutes(mins)
                showCustomSnoozeDialog = false
            }
        )
    }

    // Export Backup Privacy Notice Dialog
    if (showExportNoticeDialog) {
        AlertDialog(
            onDismissRequest = { showExportNoticeDialog = false },
            title = { Text(tr(R.string.backup_export_notice_title)) },
            text = { Text(tr(R.string.backup_export_notice_body)) },
            dismissButton = {
                TextButton(onClick = { showExportNoticeDialog = false }) {
                    Text(tr(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportNoticeDialog = false
                        exportLauncher.launch(DateTimeFormatting.backupFileName())
                    },
                    modifier = Modifier.testTag("export_backup_proceed")
                ) {
                    Text(tr(R.string.backup_export_proceed))
                }
            }
        )
    }

    // Restore Backup Summary & Mode Choice Dialog
    state.pendingRestoreBackup?.let { parsed ->
        if (!showFinalRestoreConfirm) {
            AlertDialog(
                onDismissRequest = { viewModel.dismissPendingRestore() },
                title = { Text(tr(R.string.backup_restore_summary_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = tr(
                                R.string.backup_restore_summary_body,
                                DateTimeFormatting.formatDateFromMillis(
                                    parsed.exportedAtMillis,
                                    prefs.language
                                ),
                                parsed.medicines.size,
                                parsed.scheduleRules.size,
                                parsed.historyCount,
                                parsed.waterLogs.size
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        RadioOptionRow(
                            title = tr(R.string.backup_restore_mode_merge),
                            subtitle = tr(R.string.backup_restore_mode_merge_desc),
                            selected = selectedRestoreMode == RestoreMode.MERGE,
                            onClick = { selectedRestoreMode = RestoreMode.MERGE },
                            testTag = "restore_mode_merge"
                        )
                        RadioOptionRow(
                            title = tr(R.string.backup_restore_mode_replace),
                            subtitle = tr(R.string.backup_restore_mode_replace_desc),
                            selected = selectedRestoreMode == RestoreMode.REPLACE,
                            onClick = { selectedRestoreMode = RestoreMode.REPLACE },
                            testTag = "restore_mode_replace"
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissPendingRestore() }) {
                        Text(tr(R.string.action_cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showFinalRestoreConfirm = true },
                        modifier = Modifier.testTag("restore_continue_button")
                    ) {
                        Text(tr(R.string.action_continue))
                    }
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = {
                    showFinalRestoreConfirm = false
                    viewModel.dismissPendingRestore()
                },
                title = { Text(tr(R.string.backup_restore_confirm_title)) },
                text = {
                    Text(
                        if (selectedRestoreMode == RestoreMode.MERGE) {
                            tr(R.string.backup_restore_confirm_merge)
                        } else {
                            tr(R.string.backup_restore_confirm_replace)
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showFinalRestoreConfirm = false }) {
                        Text(tr(R.string.action_cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showFinalRestoreConfirm = false
                            viewModel.confirmRestore(selectedRestoreMode)
                        },
                        modifier = Modifier.testTag("restore_final_confirm_button")
                    ) {
                        Text(tr(R.string.action_confirm))
                    }
                }
            )
        }
    }

    // Clear All Data Confirmation Dialog
    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text(tr(R.string.dialog_clear_data_title)) },
            text = { Text(tr(R.string.dialog_clear_data_message)) },
            dismissButton = {
                TextButton(
                    onClick = { showClearDataDialog = false },
                    modifier = Modifier.testTag("clear_data_cancel")
                ) {
                    Text(tr(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDataDialog = false
                        viewModel.clearAllData()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("clear_data_confirm")
                ) {
                    Text(tr(R.string.action_delete))
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MedSureSectionLabel(title)
            content()
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    statusText: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                color = if (isGranted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
        OutlinedButton(
            onClick = onAction,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .height(48.dp)
                .testTag(testTag)
        ) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun RadioOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag)
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val contentTint = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = contentTint
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CustomSnoozeDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var input by remember { mutableStateOf(initialMinutes.toString()) }
    var invalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.snooze_custom_dialog_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it.filter { ch -> ch.isDigit() }.take(3)
                    invalid = false
                },
                label = { Text(tr(R.string.snooze_custom_hint)) },
                isError = invalid,
                supportingText = if (invalid) {
                    { Text(tr(R.string.snooze_custom_invalid)) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("custom_snooze_input")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = input.toIntOrNull()
                    if (value != null && value in UserPreferences.MIN_SNOOZE_MINUTES..UserPreferences.MAX_SNOOZE_MINUTES) {
                        onSave(value)
                    } else {
                        invalid = true
                    }
                },
                modifier = Modifier.testTag("custom_snooze_save")
            ) {
                Text(tr(R.string.action_save))
            }
        }
    )
}
