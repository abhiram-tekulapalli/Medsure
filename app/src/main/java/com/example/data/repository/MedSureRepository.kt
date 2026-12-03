package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.dao.MedicineWithRules
import com.example.data.database.MedSureDatabase
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.domain.model.DoseStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.ZoneId

class MedSureRepository(
    private val database: MedSureDatabase
) {
    private val medicineDao = database.medicineDao()
    private val scheduleRuleDao = database.scheduleRuleDao()
    private val doseOccurrenceDao = database.doseOccurrenceDao()

    fun observeAllMedicinesWithRules(): Flow<List<MedicineWithRules>> {
        return combine(
            medicineDao.observeNonDeletedMedicines(),
            scheduleRuleDao.observeAllRules()
        ) { medicines, rules ->
            val rulesByMed = rules.groupBy { it.medicineId }
            medicines.map { med ->
                MedicineWithRules(med, rulesByMed[med.id].orEmpty())
            }
        }
    }

    fun observeMedicineWithRules(medicineId: Long): Flow<MedicineWithRules?> {
        return combine(
            medicineDao.observeMedicineById(medicineId),
            scheduleRuleDao.observeRulesForMedicine(medicineId)
        ) { medicine, rules ->
            medicine?.takeIf { !it.deleted }?.let { MedicineWithRules(it, rules) }
        }
    }

    fun observeHasAnyMedicine(): Flow<Boolean> {
        return combine(
            medicineDao.observeNonDeletedCount()
        ) { counts -> counts[0] > 0 }
    }

    fun observeOccurrencesForDate(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Flow<List<DoseOccurrenceEntity>> {
        val startMillis = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return doseOccurrenceDao.observeOccurrencesInRange(startMillis, endMillis)
    }

    fun observeHistory(limit: Int = 500): Flow<List<DoseOccurrenceEntity>> =
        doseOccurrenceDao.observeHistory(limit = limit)

    fun observeRecentHistoryForMedicine(medicineId: Long, limit: Int = 20): Flow<List<DoseOccurrenceEntity>> =
        doseOccurrenceDao.observeRecentHistoryForMedicine(medicineId = medicineId, limit = limit)

    suspend fun getMedicineById(id: Long): MedicineEntity? = medicineDao.getMedicineById(id)

    suspend fun getRulesForMedicine(medicineId: Long): List<ScheduleRuleEntity> =
        scheduleRuleDao.getRulesForMedicineSync(medicineId)

    suspend fun getActiveMedicinesWithRules(): List<MedicineWithRules> {
        val activeMedicines = medicineDao.getActiveMedicinesSync()
        val allRules = scheduleRuleDao.getActiveRulesSync().groupBy { it.medicineId }
        return activeMedicines.map { med ->
            MedicineWithRules(med, allRules[med.id].orEmpty())
        }
    }

    suspend fun saveMedicineAndRule(
        medicine: MedicineEntity,
        rule: ScheduleRuleEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return database.withTransaction {
            val medicineId = if (medicine.id == 0L) {
                medicineDao.insert(medicine)
            } else {
                medicineDao.update(medicine.copy(updatedAtMillis = nowMillis))
                // Clear obsolete future scheduled occurrences when editing schedule
                doseOccurrenceDao.deleteFutureScheduledForMedicine(medicine.id, nowMillis)
                scheduleRuleDao.deleteForMedicine(medicine.id)
                medicine.id
            }
            scheduleRuleDao.insert(rule.copy(id = 0L, medicineId = medicineId))
            medicineId
        }
    }

    suspend fun setMedicineActive(
        medicineId: Long,
        active: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DoseOccurrenceEntity> {
        return database.withTransaction {
            val med = medicineDao.getMedicineById(medicineId) ?: return@withTransaction emptyList()
            medicineDao.update(med.copy(active = active, updatedAtMillis = nowMillis))
            val rules = scheduleRuleDao.getRulesForMedicineSync(medicineId)
            rules.forEach { scheduleRuleDao.update(it.copy(active = active)) }
            if (!active) {
                val pending = doseOccurrenceDao.getForMedicineWithStatusesSync(
                    medicineId,
                    listOf(DoseStatus.SCHEDULED, DoseStatus.DUE, DoseStatus.SNOOZED)
                )
                doseOccurrenceDao.deletePendingForMedicine(medicineId)
                pending
            } else {
                emptyList()
            }
        }
    }

    /**
     * Deletes a medicine and its active schedules while preserving all historical dose records
     * (TAKEN, SKIPPED, MISSED) with their medicineNameSnapshot and dosageSnapshot.
     * Returns the cancelled pending occurrences so their Android alarms/notifications can be cancelled.
     */
    suspend fun deleteMedicinePreservingHistory(medicineId: Long): List<DoseOccurrenceEntity> {
        return database.withTransaction {
            val pending = doseOccurrenceDao.getForMedicineWithStatusesSync(
                medicineId,
                listOf(DoseStatus.SCHEDULED, DoseStatus.DUE, DoseStatus.SNOOZED)
            )
            // Remove unacted future/pending occurrences; keep TAKEN/SKIPPED/MISSED intact
            doseOccurrenceDao.deletePendingForMedicine(medicineId)
            // Hard-delete medicine -> ScheduleRule cascades, historical DoseOccurrences keep snapshots (SET_NULL)
            medicineDao.hardDeleteById(medicineId)
            pending
        }
    }

    suspend fun getOccurrenceById(id: Long): DoseOccurrenceEntity? = doseOccurrenceDao.getById(id)

    suspend fun getPendingOccurrences(): List<DoseOccurrenceEntity> =
        doseOccurrenceDao.getByStatusesSync(
            listOf(DoseStatus.SCHEDULED, DoseStatus.DUE, DoseStatus.SNOOZED)
        )

    suspend fun getDueOccurrences(): List<DoseOccurrenceEntity> =
        doseOccurrenceDao.getByStatusesSync(listOf(DoseStatus.DUE))

    suspend fun insertOccurrencesIgnore(occurrences: List<DoseOccurrenceEntity>): List<Long> =
        doseOccurrenceDao.insertAllIgnore(occurrences)

    suspend fun updateOccurrence(occurrence: DoseOccurrenceEntity) =
        doseOccurrenceDao.update(occurrence)

    suspend fun sweepStatuses(nowMillis: Long) {
        database.withTransaction {
            doseOccurrenceDao.markExpiredAsMissed(nowMillis)
            doseOccurrenceDao.markReachedAsDue(nowMillis)
        }
    }

    suspend fun getAllDataForBackup(): Triple<List<MedicineEntity>, List<ScheduleRuleEntity>, List<DoseOccurrenceEntity>> {
        return database.withTransaction {
            Triple(
                medicineDao.getAllMedicinesSync(),
                scheduleRuleDao.getAllRulesSync(),
                doseOccurrenceDao.getAllSync()
            )
        }
    }

    suspend fun replaceAllDataInTransaction(
        medicines: List<MedicineEntity>,
        rules: List<ScheduleRuleEntity>,
        occurrences: List<DoseOccurrenceEntity>
    ) {
        database.withTransaction {
            doseOccurrenceDao.deleteAll()
            scheduleRuleDao.deleteAll()
            medicineDao.deleteAll()

            val medIdMap = mutableMapOf<Long, Long>()
            for (med in medicines) {
                val newId = medicineDao.insert(med.copy(id = 0L))
                medIdMap[med.id] = newId
            }

            val ruleIdMap = mutableMapOf<Long, Long>()
            for (rule in rules) {
                val mappedMedId = medIdMap[rule.medicineId] ?: continue
                val newRuleId = scheduleRuleDao.insert(
                    rule.copy(id = 0L, medicineId = mappedMedId)
                )
                ruleIdMap[rule.id] = newRuleId
            }

            val mappedOccurrences = occurrences.map { occ ->
                occ.copy(
                    id = 0L,
                    medicineId = occ.medicineId?.let { medIdMap[it] },
                    scheduleRuleId = occ.scheduleRuleId?.let { ruleIdMap[it] }
                )
            }
            doseOccurrenceDao.insertAllIgnore(mappedOccurrences)
        }
    }

    suspend fun mergeDataInTransaction(
        medicines: List<MedicineEntity>,
        rules: List<ScheduleRuleEntity>,
        occurrences: List<DoseOccurrenceEntity>
    ) {
        database.withTransaction {
            val existingMeds = medicineDao.getAllMedicinesSync()
            val medIdMap = mutableMapOf<Long, Long>()

            for (med in medicines) {
                val match = existingMeds.firstOrNull {
                    !it.deleted &&
                        it.name.equals(med.name, ignoreCase = true) &&
                        it.dosageText.equals(med.dosageText, ignoreCase = true) &&
                        it.startDateEpochDay == med.startDateEpochDay
                }
                if (match != null) {
                    medIdMap[med.id] = match.id
                } else {
                    val newId = medicineDao.insert(med.copy(id = 0L))
                    medIdMap[med.id] = newId
                }
            }

            val existingRules = scheduleRuleDao.getAllRulesSync()
            val ruleIdMap = mutableMapOf<Long, Long>()
            for (rule in rules) {
                val mappedMedId = medIdMap[rule.medicineId] ?: continue
                val duplicateRule = existingRules.firstOrNull {
                    it.medicineId == mappedMedId &&
                        it.scheduleType == rule.scheduleType &&
                        it.configuredTimes == rule.configuredTimes &&
                        it.selectedWeekdays == rule.selectedWeekdays &&
                        it.intervalHours == rule.intervalHours
                }
                if (duplicateRule != null) {
                    ruleIdMap[rule.id] = duplicateRule.id
                } else {
                    val newRuleId = scheduleRuleDao.insert(
                        rule.copy(id = 0L, medicineId = mappedMedId)
                    )
                    ruleIdMap[rule.id] = newRuleId
                }
            }

            val existingOccurrences = doseOccurrenceDao.getAllSync()
            val existingFingerprints = existingOccurrences.map {
                Triple(it.medicineNameSnapshot.lowercase(), it.dosageSnapshot.lowercase(), it.scheduledAtMillis)
            }.toHashSet()

            val toInsert = occurrences.mapNotNull { occ ->
                val fp = Triple(
                    occ.medicineNameSnapshot.lowercase(),
                    occ.dosageSnapshot.lowercase(),
                    occ.scheduledAtMillis
                )
                if (fp in existingFingerprints) {
                    null
                } else {
                    existingFingerprints.add(fp)
                    occ.copy(
                        id = 0L,
                        medicineId = occ.medicineId?.let { medIdMap[it] },
                        scheduleRuleId = occ.scheduleRuleId?.let { ruleIdMap[it] }
                    )
                }
            }
            if (toInsert.isNotEmpty()) {
                doseOccurrenceDao.insertAllIgnore(toInsert)
            }
        }
    }

    suspend fun clearAllData(): List<DoseOccurrenceEntity> {
        return database.withTransaction {
            val pending = doseOccurrenceDao.getByStatusesSync(
                listOf(DoseStatus.SCHEDULED, DoseStatus.DUE, DoseStatus.SNOOZED)
            )
            doseOccurrenceDao.deleteAll()
            scheduleRuleDao.deleteAll()
            medicineDao.deleteAll()
            pending
        }
    }
}
