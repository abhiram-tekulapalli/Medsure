package com.example.notifications.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveAlarmState(
    val occurrenceId: Long,
    val medicineName: String,
    val dosage: String,
    val instructions: String,
    val scheduledTimeText: String,
    val isRepeat: Boolean,
    val isTestAlarm: Boolean,
    val hideSensitiveOnLockScreen: Boolean
)

/**
 * Thread-safe ordered registry of currently ringing alarms so multiple medicines scheduled
 * at the same time (e.g., 8:00 AM) are preserved together on one combined alarm screen
 * instead of overwriting each other.
 */
class ActiveAlarmRegistry {

    private val lock = Any()
    private val alarmsById = LinkedHashMap<Long, ActiveAlarmState>()
    private val _activeAlarms = MutableStateFlow<List<ActiveAlarmState>>(emptyList())
    val activeAlarms: StateFlow<List<ActiveAlarmState>> = _activeAlarms.asStateFlow()

    fun upsert(alarm: ActiveAlarmState): List<ActiveAlarmState> {
        synchronized(lock) {
            if (!alarm.isTestAlarm) {
                // Real scheduled medicine alarm takes precedence over any active test alarm
                val testIds = alarmsById.values
                    .filter { it.isTestAlarm }
                    .map { it.occurrenceId }
                testIds.forEach { alarmsById.remove(it) }
            }
            alarmsById[alarm.occurrenceId] = alarm
            val snapshot = alarmsById.values.toList()
            _activeAlarms.value = snapshot
            return snapshot
        }
    }

    fun remove(occurrenceId: Long): Pair<ActiveAlarmState?, List<ActiveAlarmState>> {
        synchronized(lock) {
            val removed = alarmsById.remove(occurrenceId)
            val remaining = alarmsById.values.toList()
            _activeAlarms.value = remaining
            return removed to remaining
        }
    }

    fun clearAll(): List<ActiveAlarmState> {
        synchronized(lock) {
            val previous = alarmsById.values.toList()
            alarmsById.clear()
            _activeAlarms.value = emptyList()
            return previous
        }
    }

    fun contains(occurrenceId: Long): Boolean {
        synchronized(lock) {
            return alarmsById.containsKey(occurrenceId)
        }
    }

    fun currentList(): List<ActiveAlarmState> {
        synchronized(lock) {
            return alarmsById.values.toList()
        }
    }
}
