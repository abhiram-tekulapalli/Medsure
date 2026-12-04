package com.example.ui.water

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.entities.WaterLogEntity
import com.example.data.repository.MedSureRepository
import com.example.domain.model.UserPreferences
import com.example.domain.model.WaterReminderConfig
import com.example.domain.model.WaterScheduleMode
import com.example.domain.model.WaterUnit
import com.example.domain.water.WaterScheduleCalculator
import com.example.notifications.water.WaterNotificationManager
import com.example.notifications.water.WaterReminderScheduler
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
import java.time.LocalTime

data class WaterUiState(
    val todayDate: LocalDate = LocalDate.now(),
    val todayLogs: List<WaterLogEntity> = emptyList(),
    val todayTotalMl: Int = 0,
    val dailyGoalMl: Int = WaterReminderConfig.DEFAULT_DAILY_GOAL_ML,
    val glassSizeMl: Int = WaterReminderConfig.DEFAULT_GLASS_SIZE_ML,
    val progressFraction: Float = 0f,
    val progressPercent: Int = 0,
    val goalReached: Boolean = false,
    val daysGoalMetLast7: Int = 0,
    val nextReminderMillis: Long? = null,
    val hasNotificationPermission: Boolean = true,
    val preferences: UserPreferences = UserPreferences()
)

sealed class WaterFeedbackEvent {
    data class AddedWater(val amountMl: Int) : WaterFeedbackEvent()
    data object RemovedLog : WaterFeedbackEvent()
    data object GoalSaved : WaterFeedbackEvent()
    data object TestNoticeSent : WaterFeedbackEvent()
    data object TestNoticePermissionNeeded : WaterFeedbackEvent()
    data object InvalidWindowRange : WaterFeedbackEvent()
}

@OptIn(ExperimentalCoroutinesApi::class)
class WaterViewModel(
    private val repository: MedSureRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val waterNotificationManager: WaterNotificationManager,
    private val waterReminderScheduler: WaterReminderScheduler
) : ViewModel() {

    private val currentDateFlow = MutableStateFlow(LocalDate.now())
    private val refreshTrigger = MutableStateFlow(0)

    private val _feedback = MutableSharedFlow<WaterFeedbackEvent>()
    val feedback: SharedFlow<WaterFeedbackEvent> = _feedback.asSharedFlow()

    private val todayLogsFlow = currentDateFlow.flatMapLatest { date ->
        repository.observeWaterLogsForDate(date)
    }

    private val recentLogsFlow = currentDateFlow.flatMapLatest { date ->
        repository.observeWaterLogsSince(date.minusDays(6))
    }

    val uiState: StateFlow<WaterUiState> = combine(
        currentDateFlow,
        todayLogsFlow,
        recentLogsFlow,
        preferencesRepository.preferencesFlow,
        refreshTrigger
    ) { todayDate, todayLogs, recentLogs, prefs, _ ->
        val config = prefs.waterConfig.normalized()
        val todayTotalMl = todayLogs.sumOf { it.amountMl }
        val progressFraction = WaterScheduleCalculator.computeProgressFraction(
            totalMl = todayTotalMl,
            dailyGoalMl = config.dailyGoalMl
        )
        val progressPercent = WaterScheduleCalculator.computeProgressPercent(
            totalMl = todayTotalMl,
            dailyGoalMl = config.dailyGoalMl
        )
        val daysGoalMetLast7 = WaterScheduleCalculator.countDaysGoalMet(
            logs = recentLogs,
            dailyGoalMl = config.dailyGoalMl,
            endDate = todayDate,
            daysCount = 7
        )
        val nextReminderMillis = WaterScheduleCalculator.computeNextTriggerMillis(
            config = config,
            nowMillis = System.currentTimeMillis()
        )
        WaterUiState(
            todayDate = todayDate,
            todayLogs = todayLogs,
            todayTotalMl = todayTotalMl,
            dailyGoalMl = config.dailyGoalMl,
            glassSizeMl = config.glassSizeMl,
            progressFraction = progressFraction,
            progressPercent = progressPercent,
            goalReached = todayTotalMl >= config.dailyGoalMl,
            daysGoalMetLast7 = daysGoalMetLast7,
            nextReminderMillis = nextReminderMillis,
            hasNotificationPermission = waterNotificationManager.hasNotificationPermission(),
            preferences = prefs
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = WaterUiState()
        )

    fun refreshState() {
        val nowDate = LocalDate.now()
        if (currentDateFlow.value != nowDate) {
            currentDateFlow.value = nowDate
        }
        refreshTrigger.value += 1
    }

    fun addWater(amountMl: Int) {
        val safeMl = amountMl.coerceIn(10, 5000)
        viewModelScope.launch {
            repository.addWaterLog(amountMl = safeMl)
            _feedback.emit(WaterFeedbackEvent.AddedWater(safeMl))
        }
    }

    fun deleteWaterLog(id: Long) {
        viewModelScope.launch {
            repository.deleteWaterLog(id)
            _feedback.emit(WaterFeedbackEvent.RemovedLog)
        }
    }

    fun updateGoalAndUnit(unit: WaterUnit, dailyGoalMl: Int, glassSizeMl: Int) {
        viewModelScope.launch {
            preferencesRepository.updateWaterConfig { current ->
                current.copy(
                    unit = unit,
                    dailyGoalMl = dailyGoalMl,
                    glassSizeMl = glassSizeMl
                )
            }
            _feedback.emit(WaterFeedbackEvent.GoalSaved)
        }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateWaterConfig { current ->
                current.copy(remindersEnabled = enabled)
            }
            if (enabled) {
                waterReminderScheduler.rescheduleNext()
            } else {
                waterReminderScheduler.cancelScheduled()
                waterNotificationManager.cancelWaterNotification()
            }
            refreshTrigger.value += 1
        }
    }

    fun setScheduleMode(mode: WaterScheduleMode) {
        viewModelScope.launch {
            preferencesRepository.updateWaterConfig { current ->
                current.copy(scheduleMode = mode)
            }
            waterReminderScheduler.rescheduleNext()
            refreshTrigger.value += 1
        }
    }

    fun setIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.updateWaterConfig { current ->
                current.copy(intervalMinutes = minutes)
            }
            waterReminderScheduler.rescheduleNext()
            refreshTrigger.value += 1
        }
    }

    fun setWindowStart(start: LocalTime) {
        viewModelScope.launch {
            val current = preferencesRepository.getSnapshot().waterConfig
            if (current.windowEnd.isBefore(start)) {
                _feedback.emit(WaterFeedbackEvent.InvalidWindowRange)
                return@launch
            }
            preferencesRepository.updateWaterConfig { cfg ->
                cfg.copy(windowStart = start)
            }
            waterReminderScheduler.rescheduleNext()
            refreshTrigger.value += 1
        }
    }

    fun setWindowEnd(end: LocalTime) {
        viewModelScope.launch {
            val current = preferencesRepository.getSnapshot().waterConfig
            if (end.isBefore(current.windowStart)) {
                _feedback.emit(WaterFeedbackEvent.InvalidWindowRange)
                return@launch
            }
            preferencesRepository.updateWaterConfig { cfg ->
                cfg.copy(windowEnd = end)
            }
            waterReminderScheduler.rescheduleNext()
            refreshTrigger.value += 1
        }
    }

    fun addCustomTime(time: LocalTime) {
        viewModelScope.launch {
            preferencesRepository.updateWaterConfig { cfg ->
                cfg.copy(customTimes = (cfg.customTimes + time).distinct().sorted())
            }
            waterReminderScheduler.rescheduleNext()
            refreshTrigger.value += 1
        }
    }

    fun removeCustomTime(time: LocalTime) {
        viewModelScope.launch {
            preferencesRepository.updateWaterConfig { cfg ->
                cfg.copy(customTimes = cfg.customTimes.filterNot { it == time })
            }
            waterReminderScheduler.rescheduleNext()
            refreshTrigger.value += 1
        }
    }

    fun sendTestWaterNotice() {
        viewModelScope.launch {
            if (!waterNotificationManager.hasNotificationPermission()) {
                _feedback.emit(WaterFeedbackEvent.TestNoticePermissionNeeded)
                return@launch
            }
            val prefs = preferencesRepository.getSnapshot()
            val todayTotal = repository.getTodayWaterTotalMl()
            val posted = waterNotificationManager.showWaterReminderNotification(
                todayTotalMl = todayTotal,
                preferences = prefs,
                isTest = true
            )
            _feedback.emit(
                if (posted) WaterFeedbackEvent.TestNoticeSent
                else WaterFeedbackEvent.TestNoticePermissionNeeded
            )
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WaterViewModel(
                        repository = container.repository,
                        preferencesRepository = container.preferencesRepository,
                        waterNotificationManager = container.waterNotificationManager,
                        waterReminderScheduler = container.waterReminderScheduler
                    ) as T
                }
            }
    }
}
