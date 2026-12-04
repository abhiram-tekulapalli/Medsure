package com.example.ui.medicines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.domain.model.MedicineForm
import com.example.domain.model.ScheduleType
import com.example.domain.model.TimeFormatPreference
import com.example.domain.recurrence.ValidationError
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.localization.trPlural
import com.example.ui.components.MedSureBrandMark
import com.example.ui.components.MedSureSectionLabel
import com.example.util.DateTimeFormatting
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private enum class DatePickerTarget {
    START_DATE,
    END_DATE,
    ONE_TIME_DATE
}

private enum class TimePickerTarget {
    SINGLE_TIME,
    ADD_MULTIPLE_TIME,
    WINDOW_START,
    WINDOW_END
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditMedicineScreen(
    medicineId: Long?,
    viewModel: MedicinesViewModel,
    onBack: () -> Unit,
    onSaved: (isEdit: Boolean) -> Unit
) {
    val form by viewModel.formState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferencesFlow.collectAsStateWithLifecycle()

    var activeDatePicker by remember { mutableStateOf<DatePickerTarget?>(null) }
    var activeTimePicker by remember { mutableStateOf<TimePickerTarget?>(null) }

    LaunchedEffect(medicineId) {
        if (medicineId == null) {
            viewModel.startAddMedicine()
        } else {
            viewModel.loadForEdit(medicineId)
        }
    }

    val isEdit = medicineId != null
    val scrollState = rememberScrollState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isEdit) tr(R.string.edit_medicine_title)
                        else tr(R.string.add_medicine_title)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("add_edit_back")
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
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                MedicineNameField(
                    name = form.name,
                    isError = ValidationError.NAME_REQUIRED in form.validationErrors,
                    onValueChange = viewModel::updateName
                )

                MedicineDosageField(
                    dosage = form.dosage,
                    isError = ValidationError.DOSAGE_REQUIRED in form.validationErrors,
                    onValueChange = viewModel::updateDosage
                )

                MedicineFormSelector(
                    selectedForm = form.medicineForm,
                    onSelect = viewModel::updateMedicineForm
                )

                MedicineInstructionsField(
                    instructions = form.instructions,
                    onValueChange = viewModel::updateInstructions
                )

                ScheduleTypeSelector(
                    selectedType = form.scheduleType,
                    onSelect = viewModel::updateScheduleType
                )

                ScheduleConfigurationCard(
                    scheduleType = form.scheduleType,
                    configuredTimes = form.configuredTimes,
                    selectedWeekdays = form.selectedWeekdays,
                    intervalHoursText = form.intervalHoursText,
                    windowStart = form.windowStart,
                    windowEnd = form.windowEnd,
                    useDailyWindow = form.useDailyWindow,
                    oneTimeDate = form.oneTimeDate,
                    duplicateTimeError = form.duplicateTimeError,
                    timeRequiredError = ValidationError.TIME_REQUIRED in form.validationErrors,
                    weekdaysRequiredError = ValidationError.WEEKDAYS_REQUIRED in form.validationErrors,
                    intervalInvalidError = ValidationError.INTERVAL_INVALID in form.validationErrors,
                    windowInvalidError = ValidationError.WINDOW_INVALID in form.validationErrors,
                    oneTimePastError = ValidationError.ONE_TIME_IN_PAST in form.validationErrors,
                    timeFormat = prefs.timeFormat,
                    language = prefs.language,
                    onPickSingleTime = { activeTimePicker = TimePickerTarget.SINGLE_TIME },
                    onAddMultipleTime = { activeTimePicker = TimePickerTarget.ADD_MULTIPLE_TIME },
                    onRemoveTime = viewModel::removeTime,
                    onToggleWeekday = viewModel::toggleWeekday,
                    onIntervalChange = viewModel::updateIntervalHoursText,
                    onPickWindowStart = { activeTimePicker = TimePickerTarget.WINDOW_START },
                    onPickWindowEnd = { activeTimePicker = TimePickerTarget.WINDOW_END },
                    onUseDailyWindowChange = viewModel::updateUseDailyWindow,
                    onPickOneTimeDate = { activeDatePicker = DatePickerTarget.ONE_TIME_DATE }
                )

                if (form.scheduleType != ScheduleType.ONE_TIME) {
                    ScheduleDateRangeCard(
                        startDate = form.startDate,
                        hasEndDate = form.hasEndDate,
                        endDate = form.endDate,
                        endDateBeforeStartError = ValidationError.END_DATE_BEFORE_START in form.validationErrors,
                        language = prefs.language,
                        onPickStartDate = { activeDatePicker = DatePickerTarget.START_DATE },
                        onToggleEndDate = viewModel::updateHasEndDate,
                        onPickEndDate = { activeDatePicker = DatePickerTarget.END_DATE }
                    )
                }

                if (form.saveError) {
                    Text(
                        text = tr(R.string.error_generic_save),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                FormActionButtonsRow(
                    isSaving = form.isSaving,
                    onBack = onBack,
                    onSave = { viewModel.saveMedicine(onSuccess = onSaved) }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Material 3 Date Picker Dialog
    activeDatePicker?.let { target ->
        val initialDate = when (target) {
            DatePickerTarget.START_DATE -> form.startDate
            DatePickerTarget.END_DATE -> form.endDate ?: form.startDate.plusDays(7)
            DatePickerTarget.ONE_TIME_DATE -> form.oneTimeDate
        }
        val initialMillis = remember(initialDate) {
            initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { activeDatePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val selected = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            when (target) {
                                DatePickerTarget.START_DATE -> viewModel.updateStartDate(selected)
                                DatePickerTarget.END_DATE -> viewModel.updateEndDate(selected)
                                DatePickerTarget.ONE_TIME_DATE -> viewModel.updateOneTimeDate(selected)
                            }
                        }
                        activeDatePicker = null
                    }
                ) {
                    Text(tr(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDatePicker = null }) {
                    Text(tr(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Material 3 Time Picker Dialog
    activeTimePicker?.let { target ->
        val initialTime = when (target) {
            TimePickerTarget.SINGLE_TIME -> form.configuredTimes.firstOrNull() ?: LocalTime.of(8, 0)
            TimePickerTarget.ADD_MULTIPLE_TIME -> LocalTime.of(14, 0)
            TimePickerTarget.WINDOW_START -> form.windowStart
            TimePickerTarget.WINDOW_END -> form.windowEnd
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = prefs.timeFormat == TimeFormatPreference.HOUR_24
        )

        AlertDialog(
            onDismissRequest = { activeTimePicker = null },
            title = { Text(tr(R.string.field_reminder_time)) },
            text = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimePicker = null }) {
                    Text(tr(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val picked = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        when (target) {
                            TimePickerTarget.SINGLE_TIME -> viewModel.setSingleTime(picked)
                            TimePickerTarget.ADD_MULTIPLE_TIME -> viewModel.addTime(picked)
                            TimePickerTarget.WINDOW_START -> viewModel.updateWindowStart(picked)
                            TimePickerTarget.WINDOW_END -> viewModel.updateWindowEnd(picked)
                        }
                        activeTimePicker = null
                    }
                ) {
                    Text(tr(R.string.action_ok))
                }
            }
        )
    }
}

@Composable
private fun MedicineNameField(
    name: String,
    isError: Boolean,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = name,
        onValueChange = onValueChange,
        label = { Text(tr(R.string.field_medicine_name)) },
        placeholder = { Text(tr(R.string.field_medicine_name_hint)) },
        isError = isError,
        supportingText = if (isError) {
            { Text(tr(R.string.error_name_required)) }
        } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("medicine_name_input")
    )
}

@Composable
private fun MedicineDosageField(
    dosage: String,
    isError: Boolean,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = dosage,
        onValueChange = onValueChange,
        label = { Text(tr(R.string.field_dosage)) },
        placeholder = { Text(tr(R.string.field_dosage_hint)) },
        isError = isError,
        supportingText = {
            if (isError) {
                Text(tr(R.string.error_dosage_required))
            } else {
                Text(tr(R.string.field_dosage_helper))
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("medicine_dosage_input")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicineFormSelector(
    selectedForm: MedicineForm,
    onSelect: (MedicineForm) -> Unit
) {
    val resources = LocalLocalizedResources.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MedSureSectionLabel(tr(R.string.field_medicine_form))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MedicineForm.entries.forEach { option ->
                val label = remember(option, resources) {
                    DateTimeFormatting.formatMedicineForm(option, resources)
                }
                FilterChip(
                    selected = selectedForm == option,
                    onClick = { onSelect(option) },
                    label = { Text(label) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("medicine_form_${option.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun MedicineInstructionsField(
    instructions: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = instructions,
        onValueChange = onValueChange,
        label = { Text(tr(R.string.field_instructions)) },
        placeholder = { Text(tr(R.string.field_instructions_hint)) },
        minLines = 2,
        maxLines = 4,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("medicine_instructions_input")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleTypeSelector(
    selectedType: ScheduleType,
    onSelect: (ScheduleType) -> Unit
) {
    val resources = LocalLocalizedResources.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MedSureSectionLabel(tr(R.string.field_schedule_type))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScheduleType.entries.forEach { type ->
                val label = remember(type, resources) {
                    DateTimeFormatting.formatScheduleType(type, resources)
                }
                FilterChip(
                    selected = selectedType == type,
                    onClick = { onSelect(type) },
                    label = { Text(label) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("schedule_type_${type.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun ScheduleConfigurationCard(
    scheduleType: ScheduleType,
    configuredTimes: List<LocalTime>,
    selectedWeekdays: Set<DayOfWeek>,
    intervalHoursText: String,
    windowStart: LocalTime,
    windowEnd: LocalTime,
    useDailyWindow: Boolean,
    oneTimeDate: LocalDate,
    duplicateTimeError: Boolean,
    timeRequiredError: Boolean,
    weekdaysRequiredError: Boolean,
    intervalInvalidError: Boolean,
    windowInvalidError: Boolean,
    oneTimePastError: Boolean,
    timeFormat: TimeFormatPreference,
    language: AppLanguage,
    onPickSingleTime: () -> Unit,
    onAddMultipleTime: () -> Unit,
    onRemoveTime: (LocalTime) -> Unit,
    onToggleWeekday: (DayOfWeek) -> Unit,
    onIntervalChange: (String) -> Unit,
    onPickWindowStart: () -> Unit,
    onPickWindowEnd: () -> Unit,
    onUseDailyWindowChange: (Boolean) -> Unit,
    onPickOneTimeDate: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (scheduleType) {
                ScheduleType.ONCE_DAILY -> {
                    val time = configuredTimes.firstOrNull() ?: LocalTime.of(8, 0)
                    val formattedTime = remember(time, timeFormat, language) {
                        DateTimeFormatting.formatTime(time, timeFormat, language)
                    }
                    PickerRowButton(
                        label = tr(R.string.field_reminder_time),
                        value = formattedTime,
                        icon = Icons.Outlined.AccessTime,
                        onClick = onPickSingleTime,
                        testTag = "pick_single_time"
                    )
                }

                ScheduleType.MULTIPLE_DAILY -> {
                    MultipleTimesSection(
                        times = configuredTimes,
                        timeFormat = timeFormat,
                        language = language,
                        hasTimeError = timeRequiredError,
                        duplicateError = duplicateTimeError,
                        onAddClick = onAddMultipleTime,
                        onRemoveTime = onRemoveTime
                    )
                }

                ScheduleType.WEEKLY_DAYS -> {
                    WeekdaysSelectorSection(
                        selected = selectedWeekdays,
                        hasError = weekdaysRequiredError,
                        onToggle = onToggleWeekday
                    )
                    MultipleTimesSection(
                        times = configuredTimes,
                        timeFormat = timeFormat,
                        language = language,
                        hasTimeError = timeRequiredError,
                        duplicateError = duplicateTimeError,
                        onAddClick = onAddMultipleTime,
                        onRemoveTime = onRemoveTime
                    )
                }

                ScheduleType.INTERVAL_HOURS -> {
                    IntervalScheduleSection(
                        intervalText = intervalHoursText,
                        windowStart = windowStart,
                        windowEnd = windowEnd,
                        timeFormat = timeFormat,
                        language = language,
                        intervalError = intervalInvalidError,
                        windowError = windowInvalidError,
                        onIntervalChange = onIntervalChange,
                        onPickStart = onPickWindowStart,
                        onPickEnd = onPickWindowEnd
                    )
                }

                ScheduleType.ONE_TIME -> {
                    val time = configuredTimes.firstOrNull() ?: LocalTime.of(8, 0)
                    val formattedDate = remember(oneTimeDate, language) {
                        DateTimeFormatting.formatDate(oneTimeDate, language)
                    }
                    val formattedTime = remember(time, timeFormat, language) {
                        DateTimeFormatting.formatTime(time, timeFormat, language)
                    }
                    PickerRowButton(
                        label = tr(R.string.field_one_time_date),
                        value = formattedDate,
                        icon = Icons.Outlined.CalendarToday,
                        onClick = onPickOneTimeDate,
                        testTag = "pick_one_time_date"
                    )
                    PickerRowButton(
                        label = tr(R.string.field_reminder_time),
                        value = formattedTime,
                        icon = Icons.Outlined.AccessTime,
                        onClick = onPickSingleTime,
                        testTag = "pick_one_time_time"
                    )
                    if (oneTimePastError) {
                        Text(
                            text = tr(R.string.error_one_time_past),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                ScheduleType.CUSTOM -> {
                    WeekdaysSelectorSection(
                        selected = selectedWeekdays,
                        hasError = weekdaysRequiredError,
                        onToggle = onToggleWeekday
                    )
                    MultipleTimesSection(
                        times = configuredTimes,
                        timeFormat = timeFormat,
                        language = language,
                        hasTimeError = timeRequiredError,
                        duplicateError = duplicateTimeError,
                        onAddClick = onAddMultipleTime,
                        onRemoveTime = onRemoveTime
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr(R.string.field_use_daily_window),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = useDailyWindow,
                            onCheckedChange = onUseDailyWindowChange,
                            modifier = Modifier.testTag("custom_use_window_switch")
                        )
                    }
                    if (useDailyWindow) {
                        val formattedStart = remember(windowStart, timeFormat, language) {
                            DateTimeFormatting.formatTime(windowStart, timeFormat, language)
                        }
                        val formattedEnd = remember(windowEnd, timeFormat, language) {
                            DateTimeFormatting.formatTime(windowEnd, timeFormat, language)
                        }
                        PickerRowButton(
                            label = tr(R.string.field_window_start),
                            value = formattedStart,
                            icon = Icons.Outlined.AccessTime,
                            onClick = onPickWindowStart,
                            testTag = "pick_custom_window_start"
                        )
                        PickerRowButton(
                            label = tr(R.string.field_window_end),
                            value = formattedEnd,
                            icon = Icons.Outlined.AccessTime,
                            onClick = onPickWindowEnd,
                            testTag = "pick_custom_window_end"
                        )
                        if (windowInvalidError) {
                            Text(
                                text = tr(R.string.error_window_invalid),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleDateRangeCard(
    startDate: LocalDate,
    hasEndDate: Boolean,
    endDate: LocalDate?,
    endDateBeforeStartError: Boolean,
    language: AppLanguage,
    onPickStartDate: () -> Unit,
    onToggleEndDate: (Boolean) -> Unit,
    onPickEndDate: () -> Unit
) {
    val startDateText = remember(startDate, language) {
        DateTimeFormatting.formatDate(startDate, language)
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
            PickerRowButton(
                label = tr(R.string.field_start_date),
                value = startDateText,
                icon = Icons.Outlined.CalendarToday,
                onClick = onPickStartDate,
                testTag = "pick_start_date"
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tr(R.string.field_has_end_date),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = hasEndDate,
                    onCheckedChange = onToggleEndDate,
                    modifier = Modifier.testTag("toggle_end_date_switch")
                )
            }

            if (hasEndDate) {
                val displayEnd = endDate ?: startDate.plusDays(7)
                val endDateText = remember(displayEnd, language) {
                    DateTimeFormatting.formatDate(displayEnd, language)
                }
                PickerRowButton(
                    label = tr(R.string.field_end_date),
                    value = endDateText,
                    icon = Icons.Outlined.CalendarToday,
                    onClick = onPickEndDate,
                    testTag = "pick_end_date"
                )
                if (endDateBeforeStartError) {
                    Text(
                        text = tr(R.string.error_end_date_before_start),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                Text(
                    text = tr(R.string.field_ongoing_schedule),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FormActionButtonsRow(
    isSaving: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedButton(
            onClick = onBack,
            enabled = !isSaving,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .testTag("cancel_medicine_button")
        ) {
            Text(tr(R.string.action_cancel))
        }
        Button(
            onClick = onSave,
            enabled = !isSaving,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .weight(1.4f)
                .height(54.dp)
                .testTag("save_medicine_button")
        ) {
            Text(tr(R.string.action_save))
        }
    }
}

@Composable
private fun PickerRowButton(
    label: String,
    value: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = onClick,
            shape = MaterialTheme.shapes.small,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag(testTag)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultipleTimesSection(
    times: List<LocalTime>,
    timeFormat: TimeFormatPreference,
    language: AppLanguage,
    hasTimeError: Boolean,
    duplicateError: Boolean,
    onAddClick: () -> Unit,
    onRemoveTime: (LocalTime) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = tr(R.string.field_reminder_times),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            times.forEach { time ->
                val formatted = remember(time, timeFormat, language) {
                    DateTimeFormatting.formatTime(time, timeFormat, language)
                }
                FilterChip(
                    selected = true,
                    onClick = { onRemoveTime(time) },
                    label = { Text(formatted) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = tr(R.string.cd_remove_time),
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.height(48.dp)
                )
            }
        }
        OutlinedButton(
            onClick = onAddClick,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .height(48.dp)
                .testTag("add_reminder_time_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(tr(R.string.field_add_time))
        }
        if (hasTimeError) {
            Text(
                text = tr(R.string.error_time_required),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (duplicateError) {
            Text(
                text = tr(R.string.error_duplicate_time),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekdaysSelectorSection(
    selected: Set<DayOfWeek>,
    hasError: Boolean,
    onToggle: (DayOfWeek) -> Unit
) {
    val resources = LocalLocalizedResources.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = tr(R.string.field_select_weekdays),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DayOfWeek.entries.forEach { day ->
                val dayLabel = remember(day, resources) {
                    DateTimeFormatting.formatWeekdayShort(day, resources)
                }
                FilterChip(
                    selected = day in selected,
                    onClick = { onToggle(day) },
                    label = { Text(dayLabel) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("weekday_${day.name.lowercase()}")
                )
            }
        }
        if (hasError) {
            Text(
                text = tr(R.string.error_weekdays_required),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalScheduleSection(
    intervalText: String,
    windowStart: LocalTime,
    windowEnd: LocalTime,
    timeFormat: TimeFormatPreference,
    language: AppLanguage,
    intervalError: Boolean,
    windowError: Boolean,
    onIntervalChange: (String) -> Unit,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit
) {
    val presets = remember { listOf(4, 6, 8, 12) }
    val formattedStart = remember(windowStart, timeFormat, language) {
        DateTimeFormatting.formatTime(windowStart, timeFormat, language)
    }
    val formattedEnd = remember(windowEnd, timeFormat, language) {
        DateTimeFormatting.formatTime(windowEnd, timeFormat, language)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = tr(R.string.field_interval_hours),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { hours ->
                FilterChip(
                    selected = intervalText == hours.toString(),
                    onClick = { onIntervalChange(hours.toString()) },
                    label = { Text(trPlural(R.plurals.every_n_hours_format, hours, hours)) },
                    modifier = Modifier.height(48.dp)
                )
            }
        }
        OutlinedTextField(
            value = intervalText,
            onValueChange = onIntervalChange,
            label = { Text(tr(R.string.field_custom_interval_hours)) },
            isError = intervalError,
            supportingText = if (intervalError) {
                { Text(tr(R.string.error_interval_invalid)) }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("interval_hours_input")
        )
        PickerRowButton(
            label = tr(R.string.field_window_start),
            value = formattedStart,
            icon = Icons.Outlined.AccessTime,
            onClick = onPickStart,
            testTag = "pick_interval_window_start"
        )
        PickerRowButton(
            label = tr(R.string.field_window_end),
            value = formattedEnd,
            icon = Icons.Outlined.AccessTime,
            onClick = onPickEnd,
            testTag = "pick_interval_window_end"
        )
        if (windowError) {
            Text(
                text = tr(R.string.error_window_invalid),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
