package com.example.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.entities.DoseOccurrenceEntity
import com.example.domain.adherence.AdherenceSummary
import com.example.domain.model.DoseStatus
import com.example.domain.model.UserPreferences
import com.example.localization.tr
import com.example.localization.trPlural
import com.example.ui.components.DoseStatusBadge
import com.example.ui.components.MedSureBrandMark
import com.example.ui.components.MedSureEmptyState
import com.example.ui.components.MedSureSectionLabel
import com.example.ui.theme.LocalMedSureStatusColors
import com.example.util.DateTimeFormatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showMedicineMenu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.history_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("history_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    MedSureBrandMark(
                        size = 32.dp,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .testTag("history_list")
            ) {
                // Adherence Stats & Daily Streak Summary
                if (!state.isLoading && state.totalHistoryCount > 0) {
                    item(key = "adherence_summary", contentType = "adherence_card") {
                        AdherenceSummaryCard(summary = state.adherenceSummary)
                    }
                }

                // Status Filter Row
                item(key = "status_filters", contentType = "filter_row") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = state.selectedStatus == null,
                            onClick = { viewModel.setStatusFilter(null) },
                            label = { Text(tr(R.string.history_filter_all)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_filter_status_all")
                        )
                        FilterChip(
                            selected = state.selectedStatus == DoseStatus.TAKEN,
                            onClick = { viewModel.setStatusFilter(DoseStatus.TAKEN) },
                            label = { Text(tr(R.string.status_taken)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_filter_status_taken")
                        )
                        FilterChip(
                            selected = state.selectedStatus == DoseStatus.SKIPPED,
                            onClick = { viewModel.setStatusFilter(DoseStatus.SKIPPED) },
                            label = { Text(tr(R.string.status_skipped)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_filter_status_skipped")
                        )
                        FilterChip(
                            selected = state.selectedStatus == DoseStatus.MISSED,
                            onClick = { viewModel.setStatusFilter(DoseStatus.MISSED) },
                            label = { Text(tr(R.string.status_missed)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_filter_status_missed")
                        )
                    }
                }

                // Date & Medicine Filter Row
                item(key = "date_and_medicine_filters", contentType = "filter_row") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        // Medicine Filter Dropdown Chip
                        Box {
                            FilterChip(
                                selected = state.selectedMedicineName != null,
                                onClick = { showMedicineMenu = true },
                                label = {
                                    Text(
                                        state.selectedMedicineName
                                            ?: tr(R.string.history_filter_all_medicines)
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("history_filter_medicine")
                            )
                            DropdownMenu(
                                expanded = showMedicineMenu,
                                onDismissRequest = { showMedicineMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(tr(R.string.history_filter_all_medicines)) },
                                    onClick = {
                                        viewModel.setMedicineFilter(null)
                                        showMedicineMenu = false
                                    }
                                )
                                state.availableMedicineNames.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name) },
                                        onClick = {
                                            viewModel.setMedicineFilter(name)
                                            showMedicineMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        FilterChip(
                            selected = state.dateFilter == HistoryDateFilter.ALL,
                            onClick = { viewModel.setDateFilter(HistoryDateFilter.ALL) },
                            label = { Text(tr(R.string.history_filter_all_dates)) },
                            modifier = Modifier.height(48.dp)
                        )
                        FilterChip(
                            selected = state.dateFilter == HistoryDateFilter.LAST_7_DAYS,
                            onClick = { viewModel.setDateFilter(HistoryDateFilter.LAST_7_DAYS) },
                            label = { Text(tr(R.string.history_filter_last_7_days)) },
                            modifier = Modifier.height(48.dp)
                        )
                        FilterChip(
                            selected = state.dateFilter == HistoryDateFilter.LAST_30_DAYS,
                            onClick = { viewModel.setDateFilter(HistoryDateFilter.LAST_30_DAYS) },
                            label = { Text(tr(R.string.history_filter_last_30_days)) },
                            modifier = Modifier.height(48.dp)
                        )
                        FilterChip(
                            selected = state.dateFilter == HistoryDateFilter.SINGLE_DATE,
                            onClick = { showDatePicker = true },
                            label = {
                                Text(
                                    state.pickedDate?.let {
                                        DateTimeFormatting.formatDate(it, state.preferences.language)
                                    } ?: tr(R.string.history_filter_pick_date)
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_filter_pick_date")
                        )
                    }
                }

                if (!state.isLoading && state.totalHistoryCount == 0) {
                    item(key = "history_empty_all", contentType = "empty") {
                        MedSureEmptyState(
                            icon = Icons.Outlined.History,
                            title = tr(R.string.history_empty_title),
                            subtitle = tr(R.string.history_empty_subtitle)
                        )
                    }
                } else if (!state.isLoading && state.entries.isEmpty()) {
                    item(key = "history_empty_filtered", contentType = "empty") {
                        MedSureEmptyState(
                            icon = Icons.Outlined.History,
                            title = tr(R.string.history_empty_filtered),
                            subtitle = tr(R.string.history_empty_subtitle)
                        )
                    }
                } else {
                    items(
                        items = state.entries,
                        key = { it.id },
                        contentType = { "history_card" }
                    ) { entry ->
                        HistoryEntryCard(
                            entry = entry,
                            preferences = state.preferences
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = (state.pickedDate ?: LocalDate.now())
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            viewModel.setDateFilter(HistoryDateFilter.SINGLE_DATE, picked)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(tr(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(tr(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: DoseOccurrenceEntity,
    preferences: UserPreferences
) {
    val dateText = remember(entry.scheduledAtMillis, preferences.language) {
        DateTimeFormatting.formatDateFromMillis(
            epochMillis = entry.scheduledAtMillis,
            language = preferences.language
        )
    }
    val scheduledTime = remember(entry.scheduledAtMillis, preferences.timeFormat, preferences.language) {
        DateTimeFormatting.formatTimeFromMillis(
            epochMillis = entry.scheduledAtMillis,
            preference = preferences.timeFormat,
            language = preferences.language
        )
    }
    val actionTime = remember(entry.actionAtMillis, preferences.timeFormat, preferences.language) {
        entry.actionAtMillis?.let {
            DateTimeFormatting.formatTimeFromMillis(
                epochMillis = it,
                preference = preferences.timeFormat,
                language = preferences.language
            )
        }
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_entry_${entry.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                DoseStatusBadge(status = entry.status)
            }

            Text(
                text = entry.medicineNameSnapshot,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = entry.dosageSnapshot,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tr(R.string.history_scheduled_at, scheduledTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (actionTime != null) {
                    Text(
                        text = tr(R.string.history_action_at, actionTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AdherenceSummaryCard(
    summary: AdherenceSummary
) {
    val statusColors = LocalMedSureStatusColors.current

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_adherence_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            MedSureSectionLabel(tr(R.string.history_adherence_title))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AdherenceMetricTile(
                    label = tr(R.string.history_adherence_7d),
                    value = summary.last7Percent?.let { "$it%" } ?: "—",
                    subtext = if (summary.last7Total > 0) {
                        trPlural(
                            R.plurals.history_adherence_ratio,
                            summary.last7Total,
                            summary.last7Taken,
                            summary.last7Total
                        )
                    } else {
                        tr(R.string.history_adherence_no_doses)
                    },
                    accentPositive = (summary.last7Percent ?: 0) >= 80 && summary.last7Total > 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("history_adherence_7d")
                )

                AdherenceMetricTile(
                    label = tr(R.string.history_adherence_30d),
                    value = summary.last30Percent?.let { "$it%" } ?: "—",
                    subtext = if (summary.last30Total > 0) {
                        trPlural(
                            R.plurals.history_adherence_ratio,
                            summary.last30Total,
                            summary.last30Taken,
                            summary.last30Total
                        )
                    } else {
                        tr(R.string.history_adherence_no_doses)
                    },
                    accentPositive = (summary.last30Percent ?: 0) >= 80 && summary.last30Total > 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("history_adherence_30d")
                )

                // Daily Streak Tile
                val hasStreak = summary.currentStreakDays > 0
                Surface(
                    color = if (hasStreak) {
                        statusColors.takenContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("history_adherence_streak")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocalFireDepartment,
                                contentDescription = null,
                                tint = if (hasStreak) {
                                    statusColors.onTakenContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = summary.currentStreakDays.toString(),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hasStreak) {
                                    statusColors.onTakenContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        Text(
                            text = if (summary.currentStreakDays == 1) {
                                tr(R.string.history_streak_one_day)
                            } else {
                                tr(R.string.history_streak_days_label)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasStreak) {
                                statusColors.onTakenContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = tr(R.string.history_adherence_streak),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdherenceMetricTile(
    label: String,
    value: String,
    subtext: String,
    accentPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalMedSureStatusColors.current
    Surface(
        color = if (accentPositive) {
            statusColors.takenContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (accentPositive) {
                    statusColors.onTakenContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = if (accentPositive) {
                    statusColors.onTakenContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
