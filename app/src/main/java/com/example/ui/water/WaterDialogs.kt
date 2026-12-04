package com.example.ui.water

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.TimeFormatPreference
import com.example.domain.model.WaterReminderConfig
import com.example.domain.model.WaterUnit
import com.example.localization.tr
import com.example.localization.trPlural
import java.time.LocalTime
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditWaterGoalDialog(
    initialConfig: WaterReminderConfig,
    onDismiss: () -> Unit,
    onSave: (unit: WaterUnit, dailyGoalMl: Int, glassSizeMl: Int) -> Unit
) {
    var selectedUnit by remember(initialConfig) { mutableStateOf(initialConfig.unit) }
    var glassSizeMl by remember(initialConfig) { mutableIntStateOf(initialConfig.glassSizeMl) }
    var goalInput by remember(initialConfig) {
        mutableStateOf(
            if (initialConfig.unit == WaterUnit.GLASSES) {
                (initialConfig.dailyGoalMl.toDouble() / initialConfig.glassSizeMl.toDouble())
                    .roundToInt()
                    .coerceAtLeast(1)
                    .toString()
            } else {
                initialConfig.dailyGoalMl.toString()
            }
        )
    }

    val parsedGoalMl: Int? = remember(goalInput, selectedUnit, glassSizeMl) {
        val raw = goalInput.trim().toIntOrNull() ?: return@remember null
        val ml = if (selectedUnit == WaterUnit.GLASSES) raw * glassSizeMl else raw
        ml.takeIf { it in WaterReminderConfig.MIN_DAILY_GOAL_ML..WaterReminderConfig.MAX_DAILY_GOAL_ML }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.water_goal_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = tr(R.string.water_unit_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = selectedUnit == WaterUnit.GLASSES,
                        onClick = {
                            if (selectedUnit != WaterUnit.GLASSES) {
                                val currentMl = goalInput.trim().toIntOrNull() ?: initialConfig.dailyGoalMl
                                selectedUnit = WaterUnit.GLASSES
                                goalInput = (currentMl.toDouble() / glassSizeMl.toDouble())
                                    .roundToInt()
                                    .coerceAtLeast(1)
                                    .toString()
                            }
                        },
                        label = { Text(tr(R.string.water_unit_glasses)) },
                        modifier = Modifier.testTag("water_unit_glasses_chip")
                    )
                    FilterChip(
                        selected = selectedUnit == WaterUnit.ML,
                        onClick = {
                            if (selectedUnit != WaterUnit.ML) {
                                val currentGlasses = goalInput.trim().toIntOrNull()
                                    ?: (initialConfig.dailyGoalMl / glassSizeMl)
                                selectedUnit = WaterUnit.ML
                                goalInput = (currentGlasses * glassSizeMl)
                                    .coerceIn(
                                        WaterReminderConfig.MIN_DAILY_GOAL_ML,
                                        WaterReminderConfig.MAX_DAILY_GOAL_ML
                                    )
                                    .toString()
                            }
                        },
                        label = { Text(tr(R.string.water_unit_ml)) },
                        modifier = Modifier.testTag("water_unit_ml_chip")
                    )
                }

                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 4) {
                            goalInput = input
                        }
                    },
                    label = {
                        Text(
                            if (selectedUnit == WaterUnit.GLASSES) {
                                tr(R.string.water_daily_goal_glasses_label)
                            } else {
                                tr(R.string.water_daily_goal_ml_label)
                            }
                        )
                    },
                    supportingText = {
                        val rangeHint = if (selectedUnit == WaterUnit.GLASSES) {
                            val minG = ((WaterReminderConfig.MIN_DAILY_GOAL_ML + glassSizeMl - 1) / glassSizeMl)
                                .coerceAtLeast(1)
                            val maxG = (WaterReminderConfig.MAX_DAILY_GOAL_ML / glassSizeMl)
                                .coerceAtLeast(minG)
                            trPlural(R.plurals.water_goal_range_glasses, maxG, minG, maxG)
                        } else {
                            tr(
                                R.string.water_goal_range_ml,
                                WaterReminderConfig.MIN_DAILY_GOAL_ML,
                                WaterReminderConfig.MAX_DAILY_GOAL_ML
                            )
                        }
                        Text(rangeHint)
                    },
                    isError = goalInput.isNotBlank() && parsedGoalMl == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("water_goal_input")
                )

                Text(
                    text = tr(R.string.water_glass_size_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WaterReminderConfig.PRESET_GLASS_SIZES_ML.forEach { presetMl ->
                        FilterChip(
                            selected = glassSizeMl == presetMl,
                            onClick = { glassSizeMl = presetMl },
                            label = { Text(tr(R.string.water_ml_value, presetMl)) }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    parsedGoalMl?.let { goalMl ->
                        onSave(selectedUnit, goalMl, glassSizeMl)
                    }
                },
                enabled = parsedGoalMl != null,
                modifier = Modifier.testTag("water_goal_save_button")
            ) {
                Text(tr(R.string.action_save))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomWaterAmountDialog(
    config: WaterReminderConfig,
    onDismiss: () -> Unit,
    onConfirmMl: (Int) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val parsedMl: Int? = remember(inputText, config.unit, config.glassSizeMl) {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) return@remember null
        val ml = if (config.unit == WaterUnit.GLASSES) {
            val glasses = trimmed.toDoubleOrNull() ?: return@remember null
            (glasses * config.glassSizeMl).roundToInt()
        } else {
            trimmed.toIntOrNull() ?: return@remember null
        }
        ml.takeIf { it in 10..5000 }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.water_custom_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw ->
                        val allowed = if (config.unit == WaterUnit.GLASSES) {
                            raw.all { it.isDigit() || it == '.' } && raw.count { it == '.' } <= 1 && raw.length <= 5
                        } else {
                            raw.all { it.isDigit() } && raw.length <= 4
                        }
                        if (allowed) inputText = raw
                    },
                    label = {
                        Text(
                            if (config.unit == WaterUnit.GLASSES) {
                                tr(R.string.water_custom_amount_glasses_label)
                            } else {
                                tr(R.string.water_custom_amount_ml_label)
                            }
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (config.unit == WaterUnit.GLASSES) {
                            KeyboardType.Decimal
                        } else {
                            KeyboardType.Number
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("water_custom_amount_input")
                )

                Text(
                    text = tr(R.string.water_quick_presets_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(150, 350, 500, 750).forEach { preset ->
                        FilterChip(
                            selected = parsedMl == preset,
                            onClick = {
                                inputText = if (config.unit == WaterUnit.GLASSES) {
                                    val glasses = preset.toDouble() / config.glassSizeMl.toDouble()
                                    String.format(java.util.Locale.US, "%.1f", glasses).removeSuffix(".0")
                                } else {
                                    preset.toString()
                                }
                            },
                            label = { Text(tr(R.string.water_ml_value, preset)) }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { parsedMl?.let(onConfirmMl) },
                enabled = parsedMl != null,
                modifier = Modifier.testTag("water_custom_add_confirm")
            ) {
                Text(tr(R.string.water_action_add))
            }
        }
    )
}

@Composable
internal fun CustomIntervalDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirmMinutes: (Int) -> Unit
) {
    var minutesInput by remember(initialMinutes) { mutableStateOf(initialMinutes.toString()) }
    val parsed = minutesInput.trim().toIntOrNull()?.takeIf {
        it in WaterReminderConfig.MIN_INTERVAL_MINUTES..WaterReminderConfig.MAX_INTERVAL_MINUTES
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.water_custom_interval_title)) },
        text = {
            OutlinedTextField(
                value = minutesInput,
                onValueChange = { raw ->
                    if (raw.all { it.isDigit() } && raw.length <= 3) {
                        minutesInput = raw
                    }
                },
                label = { Text(tr(R.string.water_custom_interval_minutes_label)) },
                supportingText = {
                    Text(
                        trPlural(
                            R.plurals.water_custom_interval_range,
                            WaterReminderConfig.MAX_INTERVAL_MINUTES,
                            WaterReminderConfig.MIN_INTERVAL_MINUTES,
                            WaterReminderConfig.MAX_INTERVAL_MINUTES
                        )
                    )
                },
                isError = minutesInput.isNotBlank() && parsed == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("water_custom_interval_input")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirmMinutes) },
                enabled = parsed != null,
                modifier = Modifier.testTag("water_custom_interval_save")
            ) {
                Text(tr(R.string.action_save))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WaterTimePickerDialog(
    title: String,
    initialTime: LocalTime,
    timeFormat: TimeFormatPreference,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = timeFormat == TimeFormatPreference.HOUR_24
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            TimePicker(state = pickerState)
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(LocalTime.of(pickerState.hour, pickerState.minute))
                },
                modifier = Modifier.testTag("water_time_picker_confirm")
            ) {
                Text(tr(R.string.action_save))
            }
        }
    )
}
