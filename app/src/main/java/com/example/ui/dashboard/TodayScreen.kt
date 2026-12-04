package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.entities.DoseOccurrenceEntity
import com.example.domain.model.DoseStatus
import com.example.domain.model.UserPreferences
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.ui.components.DoseStatusBadge
import com.example.ui.components.MedSureBrandMark
import com.example.ui.components.MedSureEmptyState
import com.example.ui.components.PermissionWarningCard
import com.example.ui.components.iconForMedicineForm
import com.example.ui.theme.LocalMedSureStatusColors
import com.example.util.DateTimeFormatting

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onAddMedicine: () -> Unit,
    onOpenHistory: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalLocalizedResources.current

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { event ->
            val msg = when (event) {
                TodayFeedbackEvent.MarkedTaken ->
                    resources.getString(R.string.dose_marked_taken_feedback)
                TodayFeedbackEvent.MarkedSkipped ->
                    resources.getString(R.string.dose_marked_skipped_feedback)
                is TodayFeedbackEvent.Snoozed ->
                    resources.getQuantityString(
                        R.plurals.dose_snoozed_feedback,
                        event.minutes,
                        event.minutes
                    )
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
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("today_dose_list")
        ) {
            // Greeting & Date Header + History button
            item(key = "header", contentType = "header") {
                val dateText = remember(state.todayDate, state.preferences.language) {
                    DateTimeFormatting.formatFullDate(
                        state.todayDate,
                        state.preferences.language
                    )
                }
                TodayHeader(
                    greeting = tr(DateTimeFormatting.greetingResId()),
                    dateText = dateText,
                    onOpenHistory = onOpenHistory
                )
            }

            // Permission Warnings (only shown if user has medicines and a permission is missing)
            if (state.hasAnyMedicine && !state.hasNotificationPermission) {
                item(key = "notif_permission_warning", contentType = "warning") {
                    PermissionWarningCard(
                        title = tr(R.string.permission_notifications_banner_title),
                        body = tr(R.string.permission_notifications_banner_body),
                        actionLabel = tr(R.string.permission_notifications_grant),
                        onActionClick = onRequestNotificationPermission,
                        testTag = "today_grant_notification_permission"
                    )
                }
            }

            if (state.hasAnyMedicine && state.hasNotificationPermission && !state.canScheduleExactAlarms) {
                item(key = "exact_alarm_warning", contentType = "warning") {
                    PermissionWarningCard(
                        title = tr(R.string.permission_exact_alarm_banner_title),
                        body = tr(R.string.permission_exact_alarm_banner_body),
                        actionLabel = tr(R.string.permission_exact_alarm_open_settings),
                        onActionClick = onOpenExactAlarmSettings,
                        testTag = "today_grant_exact_alarm_permission"
                    )
                }
            }

            // Summary Card (only when there are doses today)
            if (state.occurrences.isNotEmpty()) {
                item(key = "summary", contentType = "summary") {
                    TodaySummaryCard(summary = state.summary)
                }
            }

            // Empty States vs Today's Doses
            if (!state.isLoading && !state.hasAnyMedicine) {
                item(key = "empty_no_medicines", contentType = "empty") {
                    MedSureEmptyState(
                        icon = Icons.Outlined.Medication,
                        title = tr(R.string.empty_medicines_title),
                        subtitle = tr(R.string.empty_medicines_subtitle),
                        actionLabel = tr(R.string.action_add_medicine),
                        onActionClick = onAddMedicine,
                        actionTestTag = "empty_add_medicine_button"
                    )
                }
            } else if (!state.isLoading && state.occurrences.isEmpty()) {
                item(key = "empty_today", contentType = "empty") {
                    MedSureEmptyState(
                        icon = Icons.Outlined.AccessTime,
                        title = tr(R.string.empty_today_title),
                        subtitle = tr(R.string.empty_today_subtitle),
                        actionLabel = tr(R.string.action_add_medicine),
                        onActionClick = onAddMedicine,
                        actionTestTag = "empty_today_add_medicine_button"
                    )
                }
            } else {
                item(key = "section_today_title", contentType = "section_title") {
                    Text(
                        text = tr(R.string.today_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(
                    items = state.occurrences,
                    key = { it.id },
                    contentType = { "dose_card" }
                ) { occurrence ->
                    TodayDoseCard(
                        occurrence = occurrence,
                        preferences = state.preferences,
                        onTaken = { viewModel.markTaken(occurrence.id) },
                        onSnooze = { viewModel.snooze(occurrence.id) },
                        onSkip = { viewModel.markSkipped(occurrence.id) }
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onAddMedicine,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = tr(R.string.cd_add_medicine)
                )
            },
            text = { Text(tr(R.string.action_add_medicine)) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("fab_add_medicine")
        )
    }
}

@Composable
private fun TodayHeader(
    greeting: String,
    dateText: String,
    onOpenHistory: () -> Unit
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
                    text = greeting,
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
            onClick = onOpenHistory,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .height(48.dp)
                .testTag("today_history_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = tr(R.string.cd_open_history),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tr(R.string.action_view_history),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun TodaySummaryCard(summary: TodaySummary) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = tr(R.string.today_summary_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SummaryStatTile(
                    count = summary.totalScheduled,
                    label = tr(R.string.summary_scheduled),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatTile(
                    count = summary.takenCount,
                    label = tr(R.string.summary_taken),
                    highlight = true,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatTile(
                    count = summary.pendingCount,
                    label = tr(R.string.summary_pending),
                    modifier = Modifier.weight(1f)
                )
                if (summary.skippedOrMissedCount > 0) {
                    SummaryStatTile(
                        count = summary.skippedOrMissedCount,
                        label = tr(R.string.summary_skipped_missed),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStatTile(
    count: Int,
    label: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalMedSureStatusColors.current
    Surface(
        color = if (highlight) {
            statusColors.takenContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (highlight) {
                    statusColors.onTakenContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) {
                    statusColors.onTakenContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2
            )
        }
    }
}

@Composable
private fun TodayDoseCard(
    occurrence: DoseOccurrenceEntity,
    preferences: UserPreferences,
    onTaken: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit
) {
    val resources = LocalLocalizedResources.current
    val scheduledTime = remember(occurrence.scheduledAtMillis, preferences.timeFormat, preferences.language) {
        DateTimeFormatting.formatTimeFromMillis(
            epochMillis = occurrence.scheduledAtMillis,
            preference = preferences.timeFormat,
            language = preferences.language
        )
    }
    val formLabel = remember(occurrence.medicineFormSnapshot, resources) {
        DateTimeFormatting.formatMedicineForm(occurrence.medicineFormSnapshot, resources)
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(
            width = if (occurrence.status == DoseStatus.DUE) 1.5.dp else 1.dp,
            color = if (occurrence.status == DoseStatus.DUE) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dose_card_${occurrence.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Time + Status Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = scheduledTime,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                DoseStatusBadge(status = occurrence.status)
            }

            // Medicine Identity & Dosage (preserved verbatim as user entered)
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = iconForMedicineForm(occurrence.medicineFormSnapshot),
                        contentDescription = tr(R.string.cd_medicine_form),
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = occurrence.medicineNameSnapshot,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${occurrence.dosageSnapshot} • $formLabel",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (occurrence.instructionsSnapshot.isNotBlank()) {
                        Text(
                            text = occurrence.instructionsSnapshot,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Snoozed info or Recorded timestamp
            if (occurrence.status == DoseStatus.SNOOZED) {
                val snoozeUntil = remember(
                    occurrence.effectiveTriggerAtMillis,
                    preferences.timeFormat,
                    preferences.language
                ) {
                    DateTimeFormatting.formatTimeFromMillis(
                        epochMillis = occurrence.effectiveTriggerAtMillis,
                        preference = preferences.timeFormat,
                        language = preferences.language
                    )
                }
                Text(
                    text = tr(R.string.dose_snoozed_until, snoozeUntil),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (occurrence.actionAtMillis != null && occurrence.status.isTerminal) {
                val actionTime = remember(
                    occurrence.actionAtMillis,
                    preferences.timeFormat,
                    preferences.language
                ) {
                    DateTimeFormatting.formatTimeFromMillis(
                        epochMillis = occurrence.actionAtMillis,
                        preference = preferences.timeFormat,
                        language = preferences.language
                    )
                }
                Text(
                    text = tr(R.string.dose_action_recorded_at, actionTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action Buttons (large 48dp+ touch targets for elderly usability)
            if (occurrence.status.isActionable) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val statusColors = LocalMedSureStatusColors.current
                    Button(
                        onClick = onTaken,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("dose_taken_${occurrence.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = statusColors.takenButtonIcon,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr(R.string.action_taken),
                            maxLines = 1
                        )
                    }

                    FilledTonalButton(
                        onClick = onSnooze,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dose_snooze_${occurrence.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Snooze,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = tr(R.string.action_snooze),
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = onSkip,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("dose_skip_${occurrence.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = tr(R.string.action_skip),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
