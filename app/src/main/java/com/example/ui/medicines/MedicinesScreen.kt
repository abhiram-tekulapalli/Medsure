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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.dao.MedicineWithRules
import com.example.domain.model.UserPreferences
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.ui.components.MedSureBrandMark
import com.example.ui.components.MedSureEmptyState
import com.example.ui.components.iconForMedicineForm
import com.example.util.DateTimeFormatting

@Composable
fun MedicinesScreen(
    viewModel: MedicinesViewModel,
    onAddMedicine: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.listUiState.collectAsStateWithLifecycle()

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("medicines_list")
        ) {
            item(key = "title", contentType = "title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MedSureBrandMark(size = 36.dp)
                    Text(
                        text = tr(R.string.medicines_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Show search & filter tabs when user has saved medicines
            if (state.allMedicines.isNotEmpty()) {
                item(key = "search_and_filter", contentType = "search_filter") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::updateSearchQuery,
                            placeholder = { Text(tr(R.string.medicines_search_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                if (state.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.updateSearchQuery("") },
                                        modifier = Modifier.testTag("medicines_clear_search")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = tr(R.string.cd_clear_search)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("medicines_search_input")
                        )

                        if (state.hasArchivedMedicines) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.selectedFilter == MedicineFilterTab.ACTIVE,
                                    onClick = { viewModel.selectFilter(MedicineFilterTab.ACTIVE) },
                                    label = { Text(tr(R.string.medicines_filter_active)) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("medicines_filter_active")
                                )
                                FilterChip(
                                    selected = state.selectedFilter == MedicineFilterTab.ARCHIVED,
                                    onClick = { viewModel.selectFilter(MedicineFilterTab.ARCHIVED) },
                                    label = { Text(tr(R.string.medicines_filter_archived)) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("medicines_filter_archived")
                                )
                            }
                        }
                    }
                }
            }

            if (!state.isLoading && state.allMedicines.isEmpty()) {
                item(key = "empty_all", contentType = "empty") {
                    MedSureEmptyState(
                        icon = Icons.Outlined.Medication,
                        title = tr(R.string.empty_medicines_title),
                        subtitle = tr(R.string.empty_medicines_subtitle),
                        actionLabel = tr(R.string.action_add_medicine),
                        onActionClick = onAddMedicine,
                        actionTestTag = "medicines_empty_add_button"
                    )
                }
            } else if (!state.isLoading && state.filteredMedicines.isEmpty()) {
                item(key = "empty_filtered", contentType = "empty") {
                    val emptyMsg = when {
                        state.searchQuery.isNotBlank() -> tr(R.string.medicines_empty_search)
                        state.selectedFilter == MedicineFilterTab.ARCHIVED ->
                            tr(R.string.medicines_empty_archived)
                        else -> tr(R.string.medicines_empty_active)
                    }
                    MedSureEmptyState(
                        icon = Icons.Outlined.Medication,
                        title = emptyMsg,
                        subtitle = tr(R.string.empty_medicines_subtitle)
                    )
                }
            } else {
                items(
                    items = state.filteredMedicines,
                    key = { it.medicine.id },
                    contentType = { "medicine_card" }
                ) { item ->
                    MedicineListCard(
                        item = item,
                        preferences = state.preferences,
                        onClick = { onOpenDetail(item.medicine.id) }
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
                .testTag("medicines_fab_add")
        )
    }
}

@Composable
private fun MedicineListCard(
    item: MedicineWithRules,
    preferences: UserPreferences,
    onClick: () -> Unit
) {
    val resources = LocalLocalizedResources.current
    val formLabel = remember(item.medicine.medicineForm, resources) {
        DateTimeFormatting.formatMedicineForm(item.medicine.medicineForm, resources)
    }
    val firstRule = item.rules.firstOrNull()
    val scheduleSummary = remember(firstRule, resources, preferences.timeFormat, preferences.language) {
        firstRule?.let { rule ->
            DateTimeFormatting.formatScheduleSummary(
                rule = rule,
                resources = resources,
                timeFormat = preferences.timeFormat,
                language = preferences.language
            )
        }.orEmpty()
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("medicine_card_${item.medicine.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Surface(
                color = if (item.medicine.active) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                contentColor = if (item.medicine.active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = iconForMedicineForm(item.medicine.medicineForm),
                    contentDescription = tr(R.string.cd_medicine_form),
                    modifier = Modifier.padding(12.dp)
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.medicine.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${item.medicine.dosageText} • $formLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (scheduleSummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = scheduleSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
