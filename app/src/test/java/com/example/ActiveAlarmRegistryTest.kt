package com.example

import com.example.notifications.alarm.ActiveAlarmRegistry
import com.example.notifications.alarm.ActiveAlarmState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveAlarmRegistryTest {

    private fun alarm(
        id: Long,
        name: String,
        isTest: Boolean = false
    ) = ActiveAlarmState(
        occurrenceId = id,
        medicineName = name,
        dosage = "1 tablet",
        instructions = "After food",
        scheduledTimeText = "8:00 AM",
        isRepeat = false,
        isTestAlarm = isTest,
        hideSensitiveOnLockScreen = false
    )

    @Test
    fun keepsSimultaneousMedicinesInOrderWithoutOverwriting() {
        val registry = ActiveAlarmRegistry()
        registry.upsert(alarm(101L, "Metformin"))
        registry.upsert(alarm(102L, "Vitamin D"))

        val active = registry.activeAlarms.value
        assertEquals(2, active.size)
        assertEquals(listOf("Metformin", "Vitamin D"), active.map { it.medicineName })
    }

    @Test
    fun removesOnlyTargetedOccurrenceAndKeepsRemainingAlarms() {
        val registry = ActiveAlarmRegistry()
        registry.upsert(alarm(101L, "Metformin"))
        registry.upsert(alarm(102L, "Vitamin D"))

        val (removed, remaining) = registry.remove(101L)
        assertEquals("Metformin", removed?.medicineName)
        assertEquals(1, remaining.size)
        assertEquals(102L, remaining.first().occurrenceId)
        assertFalse(registry.contains(101L))
        assertTrue(registry.contains(102L))
    }

    @Test
    fun realScheduledAlarmClearsActiveTestAlarm() {
        val registry = ActiveAlarmRegistry()
        registry.upsert(alarm(-999L, "Test Alarm", isTest = true))
        assertEquals(1, registry.activeAlarms.value.size)

        registry.upsert(alarm(201L, "Aspirin", isTest = false))
        val active = registry.activeAlarms.value
        assertEquals(1, active.size)
        assertEquals(201L, active.first().occurrenceId)
    }

    @Test
    fun clearAllEmptiesRegistryAndReturnsPreviousEntries() {
        val registry = ActiveAlarmRegistry()
        registry.upsert(alarm(1L, "Med A"))
        registry.upsert(alarm(2L, "Med B"))

        val previous = registry.clearAll()
        assertEquals(2, previous.size)
        assertTrue(registry.activeAlarms.value.isEmpty())
    }
}
