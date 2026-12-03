package com.example.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.repository.MedSureRepository
import com.example.domain.model.DoseStatus
import com.example.domain.model.UserPreferences
import com.example.domain.scheduler.ReminderSchedulerEngine
import com.example.notifications.alarm.ReminderAlarmClient
import com.example.notifications.channels.ReminderNotificationClient
import com.example.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodaySummary(
    val totalScheduled: Int = 0,
    val takenCount: Int = 0,
    val pendingCount: Int = 0,
    val skippedOrMissedCount: Int = 0
)

data class TodayUiState(
    val isLoading: Boolean = true,
    val todayDate: LocalDate = LocalDate.now(),
    val hasAnyMedicine: Boolean = false,
    val occurrences: List<DoseOccurrenceEntity> = emptyList(),
    val summary: TodaySummary = TodaySummary(),
    val preferences: UserPreferences = UserPreferences(),
    val hasNotificationPermission: Boolean = true,
    val canScheduleExactAlarms: Boolean = true
)

sealed class TodayFeedbackEvent {
    data object MarkedTaken : TodayFeedbackEvent()
    data object MarkedSkipped : TodayFeedbackEvent()
    data class Snoozed(val minutes: Int) : TodayFeedbackEvent()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val repository: MedSureRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val schedulerEngine: ReminderSchedulerEngine,
    private val alarmClient: ReminderAlarmClient,
    private val notificationClient: ReminderNotificationClient
) : ViewModel() {

    private val currentDateFlow = MutableStateFlow(LocalDate.now())
    private val permissionRefreshTrigger = MutableStateFlow(0)
    private val _feedback = MutableSharedFlow<TodayFeedbackEvent>()
    val feedback: SharedFlow<TodayFeedbackEvent> = _feedback.asSharedFlow()

    private val todayOccurrencesFlow = currentDateFlow.flatMapLatest { date ->
        repository.observeOccurrencesForDate(date)
    }

    val uiState: StateFlow<TodayUiState> = combine(
        currentDateFlow,
        repository.observeHasAnyMedicine(),
        todayOccurrencesFlow,
        preferencesRepository.preferencesFlow,
        permissionRefreshTrigger
    ) { activeDate, hasAnyMedicine, occurrences, prefs, _ ->
        val summary = TodaySummary(
            totalScheduled = occurrences.size,
            takenCount = occurrences.count { it.status == DoseStatus.TAKEN },
            pendingCount = occurrences.count { it.status.isActionable },
            skippedOrMissedCount = occurrences.count {
                it.status == DoseStatus.SKIPPED || it.status == DoseStatus.MISSED
            }
        )
        TodayUiState(
            isLoading = false,
            todayDate = activeDate,
            hasAnyMedicine = hasAnyMedicine,
            occurrences = occurrences,
            summary = summary,
            preferences = prefs,
            hasNotificationPermission = notificationClient.hasNotificationPermission(),
            canScheduleExactAlarms = alarmClient.canScheduleExactAlarms()
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = TodayUiState()
        )

    fun refreshState(force: Boolean = false) {
        val today = LocalDate.now()
        val dateRolledOver = currentDateFlow.value != today
        if (dateRolledOver) {
            currentDateFlow.value = today
        }
        permissionRefreshTrigger.value += 1
        viewModelScope.launch {
            if (force || dateRolledOver) {
                schedulerEngine.refreshAndScheduleAll()
            } else {
                schedulerEngine.refreshIfStale()
            }
        }
    }

    fun markTaken(occurrenceId: Long) {
        viewModelScope.launch {
            val changed = schedulerEngine.markTaken(occurrenceId)
            if (changed) {
                _feedback.emit(TodayFeedbackEvent.MarkedTaken)
            }
        }
    }

    fun markSkipped(occurrenceId: Long) {
        viewModelScope.launch {
            val changed = schedulerEngine.markSkipped(occurrenceId)
            if (changed) {
                _feedback.emit(TodayFeedbackEvent.MarkedSkipped)
            }
        }
    }

    fun snooze(occurrenceId: Long) {
        viewModelScope.launch {
            val minutes = schedulerEngine.snooze(occurrenceId)
            if (minutes != null) {
                _feedback.emit(TodayFeedbackEvent.Snoozed(minutes))
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TodayViewModel(
                        repository = container.repository,
                        preferencesRepository = container.preferencesRepository,
                        schedulerEngine = container.schedulerEngine,
                        alarmClient = container.alarmClient,
                        notificationClient = container.notificationClient
                    ) as T
                }
            }
    }
}
