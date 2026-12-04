package com.example.domain.scheduler

import com.example.data.entities.DoseOccurrenceEntity

/**
 * Prevents duplicate dose occurrences for the same medicine and scheduled timestamp
 * even if an earlier occurrence had its scheduleRuleId nulled or came from an edited rule.
 */
object OccurrenceDeduplicator {

    fun filterNonDuplicateOccurrences(
        candidates: List<DoseOccurrenceEntity>,
        existingScheduledTimestamps: Set<Long>
    ): List<DoseOccurrenceEntity> {
        if (candidates.isEmpty()) return emptyList()
        if (existingScheduledTimestamps.isEmpty()) return candidates
        return candidates.filter { it.scheduledAtMillis !in existingScheduledTimestamps }
    }
}
