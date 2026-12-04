package com.example.ui.water

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.entities.WaterLogEntity
import com.example.domain.model.UserPreferences
import com.example.domain.model.WaterReminderConfig
import com.example.domain.model.WaterScheduleMode
import com.example.domain.model.WaterUnit
import com.example.domain.water.WaterScheduleCalculator
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.localization.trPlural
import com.example.ui.components.MedSureBrandMark
import com.example.ui.components.PermissionWarningCard
import com.example.ui.theme.LocalMedSureStatusColors
import com.example.util.DateTimeFormatting
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private enum class ActiveWaterTimePicker {
    WINDOW_START,
    WINDOW_END,
    ADD_CUSTOM_TIME
}

@Composable
fun WaterScreen(
    viewModel: WaterViewModel,
    onRequestNotificationPermission: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalLocalizedResources.current
    val config = state.preferences.waterConfig.normalized()

    var showEditGoalDialog by remember { mutableStateOf(false) }
    var showCustomAddDialog by remember { mutableStateOf(false) }
    var showCustomIntervalDialog by remember { mutableStateOf(false) }
    var activeTimePicker by remember { mutableStateOf<ActiveWaterTimePicker?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { event ->
            val msg = when (event) {
                is WaterFeedbackEvent.AddedWater ->
                    resources.getString(R.string.water_added_feedback, event.amountMl)
                WaterFeedbackEvent.RemovedLog ->
                    resources.getString(R.string.water_removed_feedback)
                WaterFeedbackEvent.GoalSaved ->
                    resources.getString(R.string.water_goal_saved_feedback)
                WaterFeedbackEvent.TestNoticeSent ->
                    resources.getString(R.string.water_test_notice_sent_feedback)
                WaterFeedbackEvent.TestNoticePermissionNeeded ->
                    resources.getString(R.string.water_permission_needed_feedback)
                WaterFeedbackEvent.InvalidWindowRange ->
                    resources.getString(R.string.water_invalid_window_feedback)
            }
            onShowSnackbar(msg)
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("water_screen_list")
        ) {
            // Header
            item(key = "water_header", contentType = "header") {
                val dateText = remember(state.todayDate, state.preferences.language) {
                    DateTimeFormatting.formatFullDate(
                        state.todayDate,
                        state.preferences.language
                    )
                }
                WaterHeader(
                    dateText = dateText,
                    onEditGoalClick = { showEditGoalDialog = true }
                )
            }

            // Notification permission banner when water reminders are turned on
            if (config.remindersEnabled && !state.hasNotificationPermission) {
                item(key = "water_notif_warning", contentType = "warning") {
                    PermissionWarningCard(
                        title = tr(R.string.water_permission_banner_title),
                        body = tr(R.string.water_permission_banner_body),
                        actionLabel = tr(R.string.permission_notifications_grant),
                        onActionClick = onRequestNotificationPermission,
                        testTag = "water_grant_notification_permission"
                    )
                }
            }

            // Hero Hydration Progress Card
            item(key = "water_progress_card", contentType = "progress") {
                HydrationProgressCard(
                    state = state,
                    config = config
                )
            }

            // Quick Add Intake Card
            item(key = "water_quick_add_card", contentType = "quick_add") {
                QuickAddWaterCard(
                    config = config,
                    onQuickAdd = { amountMl -> viewModel.addWater(amountMl) },
                    onOpenCustom = { showCustomAddDialog = true }
                )
            }

            // Gentle Water Reminders Card (Notice + Vibration ONLY)
            item(key = "water_reminders_card", contentType = "reminders") {
                WaterRemindersCard(
                    config = config,
                    preferences = state.preferences,
                    todayDate = state.todayDate,
                    nextReminderMillis = state.nextReminderMillis,
                    onToggleReminders = { enabled ->
                        viewModel.setRemindersEnabled(enabled)
                        if (enabled && !state.hasNotificationPermission) {
                            onRequestNotificationPermission()
                        }
                    },
                    onSelectMode = { mode -> viewModel.setScheduleMode(mode) },
                    onSelectInterval = { minutes -> viewModel.setIntervalMinutes(minutes) },
                    onOpenCustomInterval = { showCustomIntervalDialog = true },
                    onPickWindowStart = { activeTimePicker = ActiveWaterTimePicker.WINDOW_START },
                    onPickWindowEnd = { activeTimePicker = ActiveWaterTimePicker.WINDOW_END },
                    onAddCustomTime = { activeTimePicker = ActiveWaterTimePicker.ADD_CUSTOM_TIME },
                    onRemoveCustomTime = { time -> viewModel.removeCustomTime(time) },
                    onSendTestNotice = {
                        if (!state.hasNotificationPermission) {
                            onRequestNotificationPermission()
                        } else {
                            viewModel.sendTestWaterNotice()
                        }
                    }
                )
            }

            // Today's Water Log Header
            item(key = "water_log_header", contentType = "section_title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Text(
                        text = tr(R.string.water_todays_log_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (state.todayLogs.isNotEmpty()) {
                        Text(
                            text = trPlural(
                                R.plurals.water_entries_count,
                                state.todayLogs.size,
                                state.todayLogs.size
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.todayLogs.isEmpty()) {
                item(key = "water_log_empty", contentType = "empty") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WaterDrop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tr(R.string.water_log_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = tr(R.string.water_log_empty_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    items = state.todayLogs,
                    key = { it.id },
                    contentType = { "water_log_item" }
                ) { entry ->
                    WaterLogEntryCard(
                        entry = entry,
                        config = config,
                        preferences = state.preferences,
                        onDelete = { viewModel.deleteWaterLog(entry.id) }
                    )
                }
            }
        }
    }

    if (showEditGoalDialog) {
        EditWaterGoalDialog(
            initialConfig = config,
            onDismiss = { showEditGoalDialog = false },
            onSave = { unit, dailyGoalMl, glassSizeMl ->
                showEditGoalDialog = false
                viewModel.updateGoalAndUnit(unit, dailyGoalMl, glassSizeMl)
            }
        )
    }

    if (showCustomAddDialog) {
        CustomWaterAmountDialog(
            config = config,
            onDismiss = { showCustomAddDialog = false },
            onConfirmMl = { ml ->
                showCustomAddDialog = false
                viewModel.addWater(ml)
            }
        )
    }

    if (showCustomIntervalDialog) {
        CustomIntervalDialog(
            initialMinutes = config.intervalMinutes,
            onDismiss = { showCustomIntervalDialog = false },
            onConfirmMinutes = { minutes ->
                showCustomIntervalDialog = false
                viewModel.setIntervalMinutes(minutes)
            }
        )
    }

    activeTimePicker?.let { pickerKind ->
        val (titleRes, initialTime) = when (pickerKind) {
            ActiveWaterTimePicker.WINDOW_START ->
                R.string.water_pick_start_time to config.windowStart
            ActiveWaterTimePicker.WINDOW_END ->
                R.string.water_pick_end_time to config.windowEnd
            ActiveWaterTimePicker.ADD_CUSTOM_TIME ->
                R.string.water_pick_custom_time to LocalTime.of(10, 0)
        }
        WaterTimePickerDialog(
            title = tr(titleRes),
            initialTime = initialTime,
            timeFormat = state.preferences.timeFormat,
            onDismiss = { activeTimePicker = null },
            onConfirm = { picked ->
                activeTimePicker = null
                when (pickerKind) {
                    ActiveWaterTimePicker.WINDOW_START -> viewModel.setWindowStart(picked)
                    ActiveWaterTimePicker.WINDOW_END -> viewModel.setWindowEnd(picked)
                    ActiveWaterTimePicker.ADD_CUSTOM_TIME -> viewModel.addCustomTime(picked)
                }
            }
        )
    }
}

@Composable
private fun WaterHeader(
    dateText: String,
    onEditGoalClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MedSureBrandMark(size = 44.dp)
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = tr(R.string.water_screen_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        FilledTonalButton(
            onClick = onEditGoalClick,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .height(48.dp)
                .testTag("water_edit_goal_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = tr(R.string.water_edit_goal_action),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tr(R.string.water_edit_goal_action),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun HydrationProgressCard(
    state: WaterUiState,
    config: WaterReminderConfig
) {
    val statusColors = LocalMedSureStatusColors.current
    val currentGlasses = WaterScheduleCalculator.formatGlassesNumber(state.todayTotalMl, config.glassSizeMl)
    val goalGlasses = WaterScheduleCalculator.formatGlassesNumber(config.dailyGoalMl, config.glassSizeMl)

    val primaryProgressText = when (config.unit) {
        WaterUnit.GLASSES -> tr(R.string.water_progress_glasses_format, currentGlasses, goalGlasses)
        WaterUnit.ML -> tr(R.string.water_progress_ml_format, state.todayTotalMl, config.dailyGoalMl)
    }
    val secondaryProgressText = when (config.unit) {
        WaterUnit.GLASSES -> tr(
            R.string.water_secondary_ml_format,
            state.todayTotalMl,
            config.dailyGoalMl,
            config.glassSizeMl
        )
        WaterUnit.ML -> tr(
            R.string.water_secondary_glasses_format,
            currentGlasses,
            goalGlasses,
            config.glassSizeMl
        )
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("water_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = if (state.goalReached) {
                        statusColors.takenContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (state.goalReached) {
                        statusColors.onTakenContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (state.goalReached) {
                            Icons.Outlined.CheckCircle
                        } else {
                            Icons.Outlined.WaterDrop
                        },
                        contentDescription = null,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = tr(R.string.water_daily_intake_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = primaryProgressText,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = if (state.goalReached) {
                        statusColors.takenContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (state.goalReached) {
                        statusColors.onTakenContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = if (state.goalReached) {
                            tr(R.string.water_goal_met_badge)
                        } else {
                            tr(R.string.water_percent_format, state.progressPercent)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { state.progressFraction },
                color = if (state.goalReached) {
                    statusColors.takenButtonIcon
                } else {
                    MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = secondaryProgressText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = tr(R.string.water_weekly_consistency, state.daysGoalMetLast7),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun QuickAddWaterCard(
    config: WaterReminderConfig,
    onQuickAdd: (Int) -> Unit,
    onOpenCustom: () -> Unit
) {
    val oneGlassMl = config.glassSizeMl
    val twoGlassMl = config.glassSizeMl * 2

    val primaryLabel = if (config.unit == WaterUnit.GLASSES) {
        tr(R.string.water_quick_add_one_glass)
    } else {
        tr(R.string.water_quick_add_ml, oneGlassMl)
    }
    val secondaryLabel = if (config.unit == WaterUnit.GLASSES) {
        tr(R.string.water_quick_add_two_glasses)
    } else {
        tr(R.string.water_quick_add_ml, twoGlassMl)
    }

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
            Text(
                text = tr(R.string.water_quick_add_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onQuickAdd(oneGlassMl) },
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("water_quick_add_1")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                FilledTonalButton(
                    onClick = { onQuickAdd(twoGlassMl) },
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("water_quick_add_2")
                ) {
                    Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onOpenCustom,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("water_quick_add_custom")
                ) {
                    Text(
                        text = tr(R.string.water_quick_add_custom),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaterRemindersCard(
    config: WaterReminderConfig,
    preferences: UserPreferences,
    todayDate: LocalDate,
    nextReminderMillis: Long?,
    onToggleReminders: (Boolean) -> Unit,
    onSelectMode: (WaterScheduleMode) -> Unit,
    onSelectInterval: (Int) -> Unit,
    onOpenCustomInterval: () -> Unit,
    onPickWindowStart: () -> Unit,
    onPickWindowEnd: () -> Unit,
    onAddCustomTime: () -> Unit,
    onRemoveCustomTime: (LocalTime) -> Unit,
    onSendTestNotice: () -> Unit
) {
    val resources = LocalLocalizedResources.current

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("water_reminders_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = tr(R.string.water_reminders_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr(R.string.water_reminders_gentle_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.remindersEnabled,
                    onCheckedChange = onToggleReminders,
                    modifier = Modifier.testTag("water_reminders_switch")
                )
            }

            if (config.remindersEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Schedule mode toggle
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = config.scheduleMode == WaterScheduleMode.INTERVAL,
                        onClick = { onSelectMode(WaterScheduleMode.INTERVAL) },
                        label = { Text(tr(R.string.water_mode_interval)) },
                        modifier = Modifier.testTag("water_mode_interval_chip")
                    )
                    FilterChip(
                        selected = config.scheduleMode == WaterScheduleMode.CUSTOM_TIMES,
                        onClick = { onSelectMode(WaterScheduleMode.CUSTOM_TIMES) },
                        label = { Text(tr(R.string.water_mode_custom_times)) },
                        modifier = Modifier.testTag("water_mode_custom_times_chip")
                    )
                }

                if (config.scheduleMode == WaterScheduleMode.INTERVAL) {
                    Text(
                        text = tr(R.string.water_interval_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WaterReminderConfig.PRESET_INTERVAL_MINUTES.forEach { preset ->
                            FilterChip(
                                selected = config.intervalMinutes == preset,
                                onClick = { onSelectInterval(preset) },
                                label = { Text(formatIntervalLabel(preset, resources)) }
                            )
                        }
                        val isCustomInterval = config.intervalMinutes !in WaterReminderConfig.PRESET_INTERVAL_MINUTES
                        FilterChip(
                            selected = isCustomInterval,
                            onClick = onOpenCustomInterval,
                            label = {
                                Text(
                                    if (isCustomInterval) {
                                        formatIntervalLabel(config.intervalMinutes, resources)
                                    } else {
                                        tr(R.string.water_interval_custom)
                                    }
                                )
                            },
                            modifier = Modifier.testTag("water_interval_custom_chip")
                        )
                    }

                    Text(
                        text = tr(R.string.water_active_hours_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onPickWindowStart,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("water_window_start_button")
                        ) {
                            val startFormatted = DateTimeFormatting.formatTime(
                                config.windowStart,
                                preferences.timeFormat,
                                preferences.language
                            )
                            Text(tr(R.string.water_window_start_value, startFormatted))
                        }

                        OutlinedButton(
                            onClick = onPickWindowEnd,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("water_window_end_button")
                        ) {
                            val endFormatted = DateTimeFormatting.formatTime(
                                config.windowEnd,
                                preferences.timeFormat,
                                preferences.language
                            )
                            Text(tr(R.string.water_window_end_value, endFormatted))
                        }
                    }
                } else {
                    Text(
                        text = tr(R.string.water_custom_times_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (config.customTimes.isEmpty()) {
                        Text(
                            text = tr(R.string.water_custom_times_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            config.customTimes.forEach { time ->
                                val label = DateTimeFormatting.formatTime(
                                    time,
                                    preferences.timeFormat,
                                    preferences.language
                                )
                                InputChip(
                                    selected = true,
                                    onClick = { onRemoveCustomTime(time) },
                                    label = { Text(label) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = tr(R.string.water_remove_time_cd),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onAddCustomTime,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("water_add_custom_time_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr(R.string.water_add_time_action))
                    }
                }

                // Next scheduled reminder preview
                if (nextReminderMillis != null) {
                    val zoned = Instant.ofEpochMilli(nextReminderMillis).atZone(ZoneId.systemDefault())
                    val nextTimeStr = DateTimeFormatting.formatTime(
                        zoned.toLocalTime(),
                        preferences.timeFormat,
                        preferences.language
                    )
                    val dayPrefix = if (zoned.toLocalDate() == todayDate) {
                        tr(R.string.water_next_today, nextTimeStr)
                    } else {
                        tr(R.string.water_next_tomorrow, nextTimeStr)
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = dayPrefix,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Test Water Notice button
                OutlinedButton(
                    onClick = onSendTestNotice,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("water_test_notice_button")
                ) {
                    Text(tr(R.string.water_send_test_notice))
                }
            }
        }
    }
}

@Composable
private fun WaterLogEntryCard(
    entry: WaterLogEntity,
    config: WaterReminderConfig,
    preferences: UserPreferences,
    onDelete: () -> Unit
) {
    val timeText = DateTimeFormatting.formatTimeFromMillis(
        epochMillis = entry.loggedAtMillis,
        preference = preferences.timeFormat,
        language = preferences.language
    )
    val amountText = when (config.unit) {
        WaterUnit.GLASSES -> {
            val glasses = WaterScheduleCalculator.formatGlassesNumber(entry.amountMl, config.glassSizeMl)
            tr(R.string.water_log_entry_glasses_ml, glasses, entry.amountMl)
        }
        WaterUnit.ML -> tr(R.string.water_ml_value, entry.amountMl)
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocalDrink,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("water_delete_log_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = tr(R.string.water_delete_entry_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatIntervalLabel(minutes: Int, resources: android.content.res.Resources): String {
    return when {
        minutes == 60 -> resources.getString(R.string.water_interval_1_hr)
        minutes == 90 -> resources.getString(R.string.water_interval_1_5_hrs)
        minutes % 60 == 0 -> resources.getString(R.string.water_interval_hours_format, minutes / 60)
        else -> resources.getString(R.string.water_interval_minutes_format, minutes)
    }
}
