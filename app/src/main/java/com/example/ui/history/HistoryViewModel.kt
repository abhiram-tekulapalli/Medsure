package com.example.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.repository.MedSureRepository
import com.example.domain.adherence.AdherenceStatsCalculator
import com.example.domain.adherence.AdherenceSummary
import com.example.domain.model.DoseStatus
import com.example.domain.model.UserPreferences
import com.example.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class HistoryDateFilter {
    ALL,
    LAST_7_DAYS,
    LAST_30_DAYS,
    SINGLE_DATE
}

data class HistoryUiState(
    val isLoading: Boolean = true,
    val totalHistoryCount: Int = 0,
    val adherenceSummary: AdherenceSummary = AdherenceSummary(),
    val entries: List<DoseOccurrenceEntity> = emptyList(),
    val availableMedicineNames: List<String> = emptyList(),
    val selectedStatus: DoseStatus? = null, // null = All
    val selectedMedicineName: String? = null, // null = All medicines
    val dateFilter: HistoryDateFilter = HistoryDateFilter.ALL,
    val pickedDate: LocalDate? = null,
    val preferences: UserPreferences = UserPreferences()
)

class HistoryViewModel(
    repository: MedSureRepository,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val statusFilter = MutableStateFlow<DoseStatus?>(null)
    private val medicineFilter = MutableStateFlow<String?>(null)
    private val dateFilter = MutableStateFlow(HistoryDateFilter.ALL)
    private val pickedDate = MutableStateFlow<LocalDate?>(null)

    private val filtersFlow = combine(
        statusFilter,
        medicineFilter,
        dateFilter,
        pickedDate
    ) { status, med, dFilter, pDate ->
        FilterParams(status, med, dFilter, pDate)
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.observeHistory(limit = 500),
        filtersFlow,
        preferencesRepository.preferencesFlow
    ) { allHistory, filters, prefs ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val names = allHistory
            .map { it.medicineNameSnapshot }
            .distinct()
            .sortedBy { it.lowercase() }

        val filtered = allHistory.filter { occ ->
            val statusMatch = filters.status == null || occ.status == filters.status
            val medMatch = filters.medicineName == null ||
                occ.medicineNameSnapshot.equals(filters.medicineName, ignoreCase = true)
            val occDate = Instant.ofEpochMilli(occ.scheduledAtMillis).atZone(zone).toLocalDate()
            val dateMatch = when (filters.dateFilter) {
                HistoryDateFilter.ALL -> true
                HistoryDateFilter.LAST_7_DAYS -> !occDate.isBefore(today.minusDays(6))
                HistoryDateFilter.LAST_30_DAYS -> !occDate.isBefore(today.minusDays(29))
                HistoryDateFilter.SINGLE_DATE -> filters.pickedDate == null || occDate == filters.pickedDate
            }
            statusMatch && medMatch && dateMatch
        }

        val adherence = AdherenceStatsCalculator.compute(
            historyEntries = allHistory,
            today = today,
            zoneId = zone
        )

        HistoryUiState(
            isLoading = false,
            totalHistoryCount = allHistory.size,
            adherenceSummary = adherence,
            entries = filtered,
            availableMedicineNames = names,
            selectedStatus = filters.status,
            selectedMedicineName = filters.medicineName,
            dateFilter = filters.dateFilter,
            pickedDate = filters.pickedDate,
            preferences = prefs
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HistoryUiState()
        )

    fun setStatusFilter(status: DoseStatus?) {
        statusFilter.value = status
    }

    fun setMedicineFilter(name: String?) {
        medicineFilter.value = name
    }

    fun setDateFilter(filter: HistoryDateFilter, date: LocalDate? = null) {
        dateFilter.value = filter
        pickedDate.value = if (filter == HistoryDateFilter.SINGLE_DATE) date else null
    }

    private data class FilterParams(
        val status: DoseStatus?,
        val medicineName: String?,
        val dateFilter: HistoryDateFilter,
        val pickedDate: LocalDate?
    )

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HistoryViewModel(
                        repository = container.repository,
                        preferencesRepository = container.preferencesRepository
                    ) as T
                }
            }
    }
}
