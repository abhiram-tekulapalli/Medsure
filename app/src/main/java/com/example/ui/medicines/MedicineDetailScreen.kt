package com.example.ui.medicines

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.ui.components.DoseStatusBadge
import com.example.ui.components.MedSureBrandMark
import com.example.ui.components.MedSureSectionLabel
import com.example.util.DateTimeFormatting
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicineDetailScreen(
    medicineId: Long,
    viewModel: MedicinesViewModel,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val listState by viewModel.listUiState.collectAsStateWithLifecycle()
    val detail by remember(medicineId) {
        viewModel.observeMedicineDetail(medicineId)
    }.collectAsStateWithLifecycle(initialValue = null)
    val recentHistory by remember(medicineId) {
        viewModel.observeMedicineHistory(medicineId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val resources = LocalLocalizedResources.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.medicine_detail_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("medicine_detail_back")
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
        val item = detail
        if (item == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Text(
                    text = tr(R.string.medicines_empty_active),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            return@Scaffold
        }

        val med = item.medicine
        val prefs = listState.preferences
        val formLabel = remember(med.medicineForm, resources) {
            DateTimeFormatting.formatMedicineForm(med.medicineForm, resources)
        }
        val startDateText = remember(med.startDateEpochDay, prefs.language) {
            DateTimeFormatting.formatDate(
                LocalDate.ofEpochDay(med.startDateEpochDay),
                prefs.language
            )
        }
        val ongoingText = tr(R.string.field_ongoing_schedule)
        val endDateText = remember(med.endDateEpochDay, prefs.language, ongoingText) {
            med.endDateEpochDay?.let {
                DateTimeFormatting.formatDate(LocalDate.ofEpochDay(it), prefs.language)
            } ?: ongoingText
        }

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
            ) {
                // Header card
                item(key = "med_header", contentType = "med_header") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = med.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${med.dosageText} • $formLabel",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (med.instructions.isNotBlank()) {
                                Text(
                                    text = med.instructions,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailInfoRow(tr(R.string.field_start_date), startDateText)
                            DetailInfoRow(tr(R.string.field_end_date), endDateText)
                            DetailInfoRow(
                                label = tr(R.string.medicine_section_details),
                                value = if (med.active) {
                                    tr(R.string.medicine_status_active)
                                } else {
                                    tr(R.string.medicine_status_archived)
                                }
                            )
                        }
                    }
                }

                // Schedule Card
                item(key = "med_schedule", contentType = "med_schedule") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MedSureSectionLabel(tr(R.string.medicine_section_schedule))
                            item.rules.forEach { rule ->
                                Text(
                                    text = DateTimeFormatting.formatScheduleType(rule.scheduleType, resources),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = DateTimeFormatting.formatScheduleSummary(
                                        rule = rule,
                                        resources = resources,
                                        timeFormat = prefs.timeFormat,
                                        language = prefs.language
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Action Buttons
                item(key = "med_actions", contentType = "med_actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { onEdit(med.id) },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("medicine_detail_edit")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(tr(R.string.action_edit))
                            }

                            FilledTonalButton(
                                onClick = {
                                    val nextActive = !med.active
                                    viewModel.setMedicineActive(med.id, nextActive) {
                                        onShowSnackbar(
                                            resources.getString(
                                                if (nextActive) R.string.medicine_reactivated_feedback
                                                else R.string.medicine_archived_feedback
                                            )
                                        )
                                    }
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("medicine_detail_archive_toggle")
                            ) {
                                Icon(
                                    imageVector = if (med.active) {
                                        Icons.Outlined.Archive
                                    } else {
                                        Icons.Outlined.Restore
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (med.active) tr(R.string.action_archive)
                                    else tr(R.string.action_reactivate)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showDeleteDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("medicine_detail_delete")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr(R.string.action_delete))
                        }
                    }
                }

                // Recent History for this Medicine
                item(key = "recent_history_header", contentType = "section_header") {
                    MedSureSectionLabel(tr(R.string.medicine_section_recent_history))
                }

                if (recentHistory.isEmpty()) {
                    item(key = "recent_history_empty", contentType = "empty") {
                        Text(
                            text = tr(R.string.medicine_no_recent_history),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(
                        items = recentHistory,
                        key = { it.id },
                        contentType = { "history_row" }
                    ) { occ ->
                        val dateText = remember(occ.scheduledAtMillis, prefs.language) {
                            DateTimeFormatting.formatDateFromMillis(
                                occ.scheduledAtMillis,
                                prefs.language
                            )
                        }
                        val timeText = remember(occ.scheduledAtMillis, prefs.timeFormat, prefs.language) {
                            DateTimeFormatting.formatTimeFromMillis(
                                occ.scheduledAtMillis,
                                prefs.timeFormat,
                                prefs.language
                            )
                        }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = dateText,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = tr(R.string.history_scheduled_at, timeText),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DoseStatusBadge(status = occ.status)
                            }
                        }
                    }
                }
            }
        }

        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text(tr(R.string.dialog_delete_medicine_title)) },
                text = { Text(tr(R.string.dialog_delete_medicine_message, med.name)) },
                dismissButton = {
                    TextButton(
                        onClick = { showDeleteDialog = false },
                        modifier = Modifier.testTag("delete_medicine_cancel")
                    ) {
                        Text(tr(R.string.action_cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteDialog = false
                            viewModel.deleteMedicine(med.id) {
                                onShowSnackbar(resources.getString(R.string.medicine_deleted_feedback))
                                onBack()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("delete_medicine_confirm")
                    ) {
                        Text(tr(R.string.action_delete))
                    }
                }
            )
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
