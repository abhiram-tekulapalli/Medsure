package com.example

import com.example.data.entities.DoseOccurrenceEntity
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.domain.scheduler.OccurrenceDeduplicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OccurrenceDeduplicatorTest {

    private fun occurrence(
        medicineId: Long = 1L,
        ruleId: Long? = 10L,
        name: String = "Paracetamol",
        scheduledAt: Long
    ) = DoseOccurrenceEntity(
        id = 0L,
        medicineId = medicineId,
        scheduleRuleId = ruleId,
        medicineNameSnapshot = name,
        dosageSnapshot = "500 mg",
        medicineFormSnapshot = MedicineForm.TABLET,
        instructionsSnapshot = "",
        scheduledAtMillis = scheduledAt,
        effectiveTriggerAtMillis = scheduledAt,
        status = DoseStatus.SCHEDULED,
        actionAtMillis = null,
        snoozeCount = 0,
        repeatCount = 0,
        expiryAtMillis = scheduledAt + 3_600_000L
    )

    @Test
    fun filtersOutSlotAlreadyPresentOnTodayAfterEditingMedicine() {
        val morningSlot = 1_735_718_400_000L
        val eveningSlot = 1_735_761_600_000L

        val candidates = listOf(
            occurrence(scheduledAt = morningSlot),
            occurrence(scheduledAt = eveningSlot)
        )
        val existingTimestamps = setOf(morningSlot)

        val result = OccurrenceDeduplicator.filterNonDuplicateOccurrences(
            candidates = candidates,
            existingScheduledTimestamps = existingTimestamps
        )

        assertEquals(1, result.size)
        assertEquals(eveningSlot, result.first().scheduledAtMillis)
    }

    @Test
    fun keepsAllCandidatesWhenNoExistingTimestamps() {
        val slotA = 1_735_718_400_000L
        val slotB = 1_735_761_600_000L
        val candidates = listOf(
            occurrence(scheduledAt = slotA),
            occurrence(scheduledAt = slotB)
        )

        val result = OccurrenceDeduplicator.filterNonDuplicateOccurrences(
            candidates = candidates,
            existingScheduledTimestamps = emptySet()
        )

        assertEquals(2, result.size)
    }

    @Test
    fun returnsEmptyWhenAllSlotsAlreadyExist() {
        val slotA = 1_735_718_400_000L
        val result = OccurrenceDeduplicator.filterNonDuplicateOccurrences(
            candidates = listOf(occurrence(scheduledAt = slotA)),
            existingScheduledTimestamps = setOf(slotA)
        )
        assertTrue(result.isEmpty())
    }
}
