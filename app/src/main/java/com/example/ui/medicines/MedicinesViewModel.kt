package com.example.ui.medicines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.dao.MedicineWithRules
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.data.repository.MedSureRepository
import com.example.domain.model.MedicineForm
import com.example.domain.model.ScheduleDraft
import com.example.domain.model.ScheduleType
import com.example.domain.model.UserPreferences
import com.example.domain.recurrence.ScheduleValidator
import com.example.domain.recurrence.ValidationError
import com.example.domain.scheduler.ReminderSchedulerEngine
import com.example.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class MedicineFilterTab {
    ACTIVE,
    ARCHIVED
}

data class MedicinesUiState(
    val isLoading: Boolean = true,
    val allMedicines: List<MedicineWithRules> = emptyList(),
    val filteredMedicines: List<MedicineWithRules> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: MedicineFilterTab = MedicineFilterTab.ACTIVE,
    val hasArchivedMedicines: Boolean = false,
    val preferences: UserPreferences = UserPreferences()
)

data class MedicineFormState(
    val editingMedicineId: Long? = null,
    val name: String = "",
    val dosage: String = "",
    val medicineForm: MedicineForm = MedicineForm.TABLET,
    val instructions: String = "",
    val startDate: LocalDate = LocalDate.now(),
    val hasEndDate: Boolean = false,
    val endDate: LocalDate? = null,
    val scheduleType: ScheduleType = ScheduleType.ONCE_DAILY,
    val configuredTimes: List<LocalTime> = listOf(LocalTime.of(8, 0)),
    val selectedWeekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val intervalHoursText: String = "8",
    val windowStart: LocalTime = LocalTime.of(8, 0),
    val windowEnd: LocalTime = LocalTime.of(22, 0),
    val useDailyWindow: Boolean = false,
    val oneTimeDate: LocalDate = LocalDate.now(),
    val validationErrors: List<ValidationError> = emptyList(),
    val duplicateTimeError: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: Boolean = false,
    val loaded: Boolean = false
)

class MedicinesViewModel(
    private val repository: MedSureRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val schedulerEngine: ReminderSchedulerEngine
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedFilterFlow = MutableStateFlow(MedicineFilterTab.ACTIVE)

    val preferencesFlow: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UserPreferences()
        )

    val listUiState: StateFlow<MedicinesUiState> = combine(
        repository.observeAllMedicinesWithRules(),
        searchQueryFlow,
        selectedFilterFlow,
        preferencesRepository.preferencesFlow
    ) { all, query, filter, prefs ->
        val hasArchived = all.any { !it.medicine.active }
        val byTab = when (filter) {
            MedicineFilterTab.ACTIVE -> all.filter { it.medicine.active }
            MedicineFilterTab.ARCHIVED -> all.filter { !it.medicine.active }
        }
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            byTab
        } else {
            byTab.filter {
                it.medicine.name.contains(trimmed, ignoreCase = true) ||
                    it.medicine.dosageText.contains(trimmed, ignoreCase = true) ||
                    it.medicine.instructions.contains(trimmed, ignoreCase = true)
            }
        }
        MedicinesUiState(
            isLoading = false,
            allMedicines = all,
            filteredMedicines = filtered,
            searchQuery = query,
            selectedFilter = filter,
            hasArchivedMedicines = hasArchived,
            preferences = prefs
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = MedicinesUiState()
        )

    private val _formState = MutableStateFlow(MedicineFormState())
    val formState: StateFlow<MedicineFormState> = _formState.asStateFlow()

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun selectFilter(tab: MedicineFilterTab) {
        selectedFilterFlow.value = tab
    }

    fun observeMedicineDetail(medicineId: Long): Flow<MedicineWithRules?> =
        repository.observeMedicineWithRules(medicineId)

    fun observeMedicineHistory(medicineId: Long): Flow<List<DoseOccurrenceEntity>> =
        repository.observeRecentHistoryForMedicine(medicineId)

    fun startAddMedicine() {
        _formState.value = MedicineFormState(loaded = true)
    }

    fun loadForEdit(medicineId: Long) {
        viewModelScope.launch {
            val (med, rule) = withContext(Dispatchers.IO) {
                repository.getMedicineById(medicineId) to
                    repository.getRulesForMedicine(medicineId).firstOrNull()
            }
            if (med == null) {
                _formState.value = MedicineFormState(loaded = true)
                return@launch
            }
            _formState.value = MedicineFormState(
                editingMedicineId = med.id,
                name = med.name,
                dosage = med.dosageText,
                medicineForm = med.medicineForm,
                instructions = med.instructions,
                startDate = LocalDate.ofEpochDay(med.startDateEpochDay),
                hasEndDate = med.endDateEpochDay != null,
                endDate = med.endDateEpochDay?.let { LocalDate.ofEpochDay(it) },
                scheduleType = rule?.scheduleType ?: ScheduleType.ONCE_DAILY,
                configuredTimes = rule?.configuredTimes?.ifEmpty { listOf(LocalTime.of(8, 0)) }
                    ?: listOf(LocalTime.of(8, 0)),
                selectedWeekdays = rule?.selectedWeekdays?.ifEmpty { DayOfWeek.entries.toSet() }
                    ?: DayOfWeek.entries.toSet(),
                intervalHoursText = (rule?.intervalHours ?: 8).toString(),
                windowStart = rule?.windowStart ?: LocalTime.of(8, 0),
                windowEnd = rule?.windowEnd ?: LocalTime.of(22, 0),
                useDailyWindow = rule?.scheduleType == ScheduleType.CUSTOM &&
                    rule.windowStart != null && rule.windowEnd != null,
                oneTimeDate = rule?.oneTimeDateEpochDay?.let { LocalDate.ofEpochDay(it) }
                    ?: LocalDate.ofEpochDay(med.startDateEpochDay),
                loaded = true
            )
        }
    }

    fun updateName(value: String) {
        _formState.update {
            it.copy(
                name = value,
                validationErrors = it.validationErrors - ValidationError.NAME_REQUIRED
            )
        }
    }

    fun updateDosage(value: String) {
        _formState.update {
            it.copy(
                dosage = value,
                validationErrors = it.validationErrors - ValidationError.DOSAGE_REQUIRED
            )
        }
    }

    fun updateMedicineForm(form: MedicineForm) {
        _formState.update { it.copy(medicineForm = form) }
    }

    fun updateInstructions(value: String) {
        _formState.update { it.copy(instructions = value) }
    }

    fun updateStartDate(date: LocalDate) {
        _formState.update {
            it.copy(
                startDate = date,
                validationErrors = it.validationErrors - ValidationError.END_DATE_BEFORE_START
            )
        }
    }

    fun updateHasEndDate(enabled: Boolean) {
        _formState.update {
            it.copy(
                hasEndDate = enabled,
                endDate = if (enabled) (it.endDate ?: it.startDate.plusDays(7)) else null,
                validationErrors = it.validationErrors - ValidationError.END_DATE_BEFORE_START
            )
        }
    }

    fun updateEndDate(date: LocalDate) {
        _formState.update {
            it.copy(
                hasEndDate = true,
                endDate = date,
                validationErrors = it.validationErrors - ValidationError.END_DATE_BEFORE_START
            )
        }
    }

    fun updateScheduleType(type: ScheduleType) {
        _formState.update { current ->
            val adjustedTimes = when (type) {
                ScheduleType.ONCE_DAILY, ScheduleType.ONE_TIME ->
                    listOf(current.configuredTimes.firstOrNull() ?: LocalTime.of(8, 0))
                ScheduleType.MULTIPLE_DAILY ->
                    if (current.configuredTimes.size >= 2) current.configuredTimes
                    else listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))
                else -> current.configuredTimes.ifEmpty { listOf(LocalTime.of(8, 0)) }
            }
            current.copy(
                scheduleType = type,
                configuredTimes = adjustedTimes,
                validationErrors = emptyList(),
                duplicateTimeError = false
            )
        }
    }

    fun setSingleTime(time: LocalTime) {
        _formState.update {
            it.copy(
                configuredTimes = listOf(time),
                validationErrors = it.validationErrors - ValidationError.TIME_REQUIRED - ValidationError.ONE_TIME_IN_PAST,
                duplicateTimeError = false
            )
        }
    }

    fun addTime(time: LocalTime) {
        _formState.update { current ->
            if (time in current.configuredTimes) {
                current.copy(duplicateTimeError = true)
            } else {
                current.copy(
                    configuredTimes = (current.configuredTimes + time).sorted(),
                    validationErrors = current.validationErrors - ValidationError.TIME_REQUIRED,
                    duplicateTimeError = false
                )
            }
        }
    }

    fun removeTime(time: LocalTime) {
        _formState.update { current ->
            current.copy(
                configuredTimes = current.configuredTimes.filterNot { it == time },
                duplicateTimeError = false
            )
        }
    }

    fun toggleWeekday(day: DayOfWeek) {
        _formState.update { current ->
            val updated = if (day in current.selectedWeekdays) {
                current.selectedWeekdays - day
            } else {
                current.selectedWeekdays + day
            }
            current.copy(
                selectedWeekdays = updated,
                validationErrors = current.validationErrors - ValidationError.WEEKDAYS_REQUIRED
            )
        }
    }

    fun updateIntervalHoursText(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(2)
        _formState.update {
            it.copy(
                intervalHoursText = digitsOnly,
                validationErrors = it.validationErrors - ValidationError.INTERVAL_INVALID
            )
        }
    }

    fun updateWindowStart(time: LocalTime) {
        _formState.update {
            it.copy(
                windowStart = time,
                validationErrors = it.validationErrors - ValidationError.WINDOW_INVALID
            )
        }
    }

    fun updateWindowEnd(time: LocalTime) {
        _formState.update {
            it.copy(
                windowEnd = time,
                validationErrors = it.validationErrors - ValidationError.WINDOW_INVALID
            )
        }
    }

    fun updateUseDailyWindow(enabled: Boolean) {
        _formState.update {
            it.copy(
                useDailyWindow = enabled,
                validationErrors = it.validationErrors - ValidationError.WINDOW_INVALID
            )
        }
    }

    fun updateOneTimeDate(date: LocalDate) {
        _formState.update {
            it.copy(
                oneTimeDate = date,
                validationErrors = it.validationErrors - ValidationError.ONE_TIME_IN_PAST
            )
        }
    }

    fun saveMedicine(onSuccess: (isEdit: Boolean) -> Unit) {
        val state = _formState.value
        if (state.isSaving) return

        val intervalInt = state.intervalHoursText.toIntOrNull() ?: 0
        val draft = ScheduleDraft(
            scheduleType = state.scheduleType,
            configuredTimes = state.configuredTimes,
            selectedWeekdays = state.selectedWeekdays,
            intervalHours = intervalInt,
            windowStart = state.windowStart,
            windowEnd = state.windowEnd,
            useDailyWindow = state.useDailyWindow,
            startDate = state.startDate,
            endDate = if (state.hasEndDate) state.endDate else null,
            oneTimeDate = state.oneTimeDate
        )

        val errors = ScheduleValidator.validateMedicineForm(
            name = state.name,
            dosage = state.dosage,
            draft = draft,
            allowPastOneTime = state.editingMedicineId != null
        )

        if (errors.isNotEmpty()) {
            _formState.update { it.copy(validationErrors = errors) }
            return
        }

        _formState.update { it.copy(isSaving = true, saveError = false, validationErrors = emptyList()) }

        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val isEdit = state.editingMedicineId != null
                val existing = state.editingMedicineId?.let { repository.getMedicineById(it) }

                // Preserve user-entered medicine name, dosage, and instructions verbatim (trimmed only for leading/trailing whitespace)
                val medicine = MedicineEntity(
                    id = existing?.id ?: 0L,
                    name = state.name.trim(),
                    dosageText = state.dosage.trim(),
                    medicineForm = state.medicineForm,
                    instructions = state.instructions.trim(),
                    startDateEpochDay = if (state.scheduleType == ScheduleType.ONE_TIME) {
                        state.oneTimeDate.toEpochDay()
                    } else {
                        state.startDate.toEpochDay()
                    },
                    endDateEpochDay = if (state.scheduleType == ScheduleType.ONE_TIME) {
                        state.oneTimeDate.toEpochDay()
                    } else if (state.hasEndDate) {
                        state.endDate?.toEpochDay()
                    } else {
                        null
                    },
                    active = existing?.active ?: true,
                    deleted = false,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )

                val rule = ScheduleRuleEntity(
                    id = 0L,
                    medicineId = medicine.id,
                    scheduleType = state.scheduleType,
                    configuredTimes = when (state.scheduleType) {
                        ScheduleType.INTERVAL_HOURS -> emptyList()
                        ScheduleType.ONCE_DAILY, ScheduleType.ONE_TIME ->
                            listOfNotNull(state.configuredTimes.firstOrNull())
                        else -> state.configuredTimes.distinct().sorted()
                    },
                    selectedWeekdays = when (state.scheduleType) {
                        ScheduleType.WEEKLY_DAYS, ScheduleType.CUSTOM -> state.selectedWeekdays
                        else -> DayOfWeek.entries.toSet()
                    },
                    intervalHours = if (state.scheduleType == ScheduleType.INTERVAL_HOURS) intervalInt else null,
                    windowStart = when {
                        state.scheduleType == ScheduleType.INTERVAL_HOURS -> state.windowStart
                        state.scheduleType == ScheduleType.CUSTOM && state.useDailyWindow -> state.windowStart
                        else -> null
                    },
                    windowEnd = when {
                        state.scheduleType == ScheduleType.INTERVAL_HOURS -> state.windowEnd
                        state.scheduleType == ScheduleType.CUSTOM && state.useDailyWindow -> state.windowEnd
                        else -> null
                    },
                    scheduleStartDateEpochDay = medicine.startDateEpochDay,
                    scheduleEndDateEpochDay = medicine.endDateEpochDay,
                    oneTimeDateEpochDay = if (state.scheduleType == ScheduleType.ONE_TIME) {
                        state.oneTimeDate.toEpochDay()
                    } else {
                        null
                    },
                    timeZoneId = ZoneId.systemDefault().id,
                    active = medicine.active
                )

                withContext(Dispatchers.IO) {
                    val (savedId, obsoleteFuture) = repository.saveMedicineAndRuleWithCancelled(
                        medicine = medicine,
                        rule = rule,
                        nowMillis = now
                    )
                    if (obsoleteFuture.isNotEmpty()) {
                        schedulerEngine.cancelAlarmsAndNotifications(obsoleteFuture)
                    }
                    schedulerEngine.rescheduleMedicine(savedId, now)
                }

                _formState.update { it.copy(isSaving = false, saveError = false) }
                onSuccess(isEdit)
            } catch (_: Exception) {
                _formState.update { it.copy(isSaving = false, saveError = true) }
            }
        }
    }

    fun setMedicineActive(medicineId: Long, active: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val cancelled = repository.setMedicineActive(medicineId, active)
                if (cancelled.isNotEmpty()) {
                    schedulerEngine.cancelAlarmsAndNotifications(cancelled)
                }
                if (active) {
                    schedulerEngine.rescheduleMedicine(medicineId)
                }
            }
            onDone()
        }
    }

    fun deleteMedicine(medicineId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val cancelled = repository.deleteMedicinePreservingHistory(medicineId)
                schedulerEngine.cancelAlarmsAndNotifications(cancelled)
            }
            onDeleted()
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MedicinesViewModel(
                        repository = container.repository,
                        preferencesRepository = container.preferencesRepository,
                        schedulerEngine = container.schedulerEngine
                    ) as T
                }
            }
    }
}
