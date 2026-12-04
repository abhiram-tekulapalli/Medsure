package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.data.entities.WaterLogEntity
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import kotlinx.coroutines.flow.Flow

data class MedicineWithRules(
    val medicine: MedicineEntity,
    val rules: List<ScheduleRuleEntity>
)

@Dao
interface MedicineDao {
    @Query("SELECT * FROM medicines WHERE deleted = 0 ORDER BY active DESC, name COLLATE NOCASE ASC")
    fun observeNonDeletedMedicines(): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines WHERE deleted = 0 AND active = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveMedicines(): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines WHERE id = :id")
    fun observeMedicineById(id: Long): Flow<MedicineEntity?>

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun getMedicineById(id: Long): MedicineEntity?

    @Query("SELECT * FROM medicines WHERE deleted = 0 AND active = 1")
    suspend fun getActiveMedicinesSync(): List<MedicineEntity>

    @Query("SELECT * FROM medicines ORDER BY id ASC")
    suspend fun getAllMedicinesSync(): List<MedicineEntity>

    @Query("SELECT COUNT(*) FROM medicines WHERE deleted = 0")
    fun observeNonDeletedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(medicine: MedicineEntity): Long

    @Update
    suspend fun update(medicine: MedicineEntity)

    @Query("DELETE FROM medicines WHERE id = :id")
    suspend fun hardDeleteById(id: Long)

    @Query("DELETE FROM medicines")
    suspend fun deleteAll()
}

@Dao
interface ScheduleRuleDao {
    @Query("SELECT * FROM schedule_rules ORDER BY id ASC")
    fun observeAllRules(): Flow<List<ScheduleRuleEntity>>

    @Query("SELECT * FROM schedule_rules WHERE medicineId = :medicineId ORDER BY id ASC")
    fun observeRulesForMedicine(medicineId: Long): Flow<List<ScheduleRuleEntity>>

    @Query("SELECT * FROM schedule_rules WHERE medicineId = :medicineId ORDER BY id ASC")
    suspend fun getRulesForMedicineSync(medicineId: Long): List<ScheduleRuleEntity>

    @Query("SELECT * FROM schedule_rules WHERE active = 1 ORDER BY id ASC")
    suspend fun getActiveRulesSync(): List<ScheduleRuleEntity>

    @Query("SELECT * FROM schedule_rules ORDER BY id ASC")
    suspend fun getAllRulesSync(): List<ScheduleRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: ScheduleRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<ScheduleRuleEntity>)

    @Update
    suspend fun update(rule: ScheduleRuleEntity)

    @Query("DELETE FROM schedule_rules WHERE medicineId = :medicineId")
    suspend fun deleteForMedicine(medicineId: Long)

    @Query("DELETE FROM schedule_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM schedule_rules")
    suspend fun deleteAll()
}

@Dao
interface DoseOccurrenceDao {
    @Query(
        """
        SELECT * FROM dose_occurrences
        WHERE scheduledAtMillis >= :startMillis AND scheduledAtMillis < :endMillis
        ORDER BY scheduledAtMillis ASC, id ASC
        """
    )
    fun observeOccurrencesInRange(
        startMillis: Long,
        endMillis: Long
    ): Flow<List<DoseOccurrenceEntity>>

    @Query(
        """
        SELECT * FROM dose_occurrences
        WHERE status IN (:statuses)
        ORDER BY scheduledAtMillis DESC, id DESC
        LIMIT :limit
        """
    )
    fun observeHistory(
        statuses: List<DoseStatus> = listOf(DoseStatus.TAKEN, DoseStatus.SKIPPED, DoseStatus.MISSED),
        limit: Int = 500
    ): Flow<List<DoseOccurrenceEntity>>

    @Query(
        """
        SELECT * FROM dose_occurrences
        WHERE medicineId = :medicineId
          AND status IN (:statuses)
        ORDER BY scheduledAtMillis DESC
        LIMIT :limit
        """
    )
    fun observeRecentHistoryForMedicine(
        medicineId: Long,
        statuses: List<DoseStatus> = listOf(DoseStatus.TAKEN, DoseStatus.SKIPPED, DoseStatus.MISSED),
        limit: Int = 20
    ): Flow<List<DoseOccurrenceEntity>>

    @Query("SELECT * FROM dose_occurrences WHERE id = :id")
    suspend fun getById(id: Long): DoseOccurrenceEntity?

    @Query(
        """
        SELECT * FROM dose_occurrences
        WHERE status IN (:statuses)
        ORDER BY effectiveTriggerAtMillis ASC
        """
    )
    suspend fun getByStatusesSync(statuses: List<DoseStatus>): List<DoseOccurrenceEntity>

    @Query(
        """
        SELECT * FROM dose_occurrences
        WHERE medicineId = :medicineId AND status IN (:statuses)
        """
    )
    suspend fun getForMedicineWithStatusesSync(
        medicineId: Long,
        statuses: List<DoseStatus>
    ): List<DoseOccurrenceEntity>

    @Query("SELECT * FROM dose_occurrences ORDER BY scheduledAtMillis ASC")
    suspend fun getAllSync(): List<DoseOccurrenceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(occurrence: DoseOccurrenceEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(occurrences: List<DoseOccurrenceEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllReplace(occurrences: List<DoseOccurrenceEntity>)

    @Update
    suspend fun update(occurrence: DoseOccurrenceEntity)

    @Query(
        """
        SELECT * FROM dose_occurrences
        WHERE medicineId = :medicineId
          AND status = :scheduledStatus
          AND scheduledAtMillis > :afterMillis
        """
    )
    suspend fun getFutureScheduledForMedicineSync(
        medicineId: Long,
        afterMillis: Long,
        scheduledStatus: DoseStatus = DoseStatus.SCHEDULED
    ): List<DoseOccurrenceEntity>

    @Query(
        """
        SELECT scheduledAtMillis FROM dose_occurrences
        WHERE medicineId = :medicineId
          AND scheduledAtMillis >= :startMillis
          AND scheduledAtMillis < :endMillis
        """
    )
    suspend fun getScheduledTimestampsForMedicineInRange(
        medicineId: Long,
        startMillis: Long,
        endMillis: Long
    ): List<Long>

    @Query(
        """
        UPDATE dose_occurrences
        SET medicineNameSnapshot = :name,
            dosageSnapshot = :dosage,
            medicineFormSnapshot = :form,
            instructionsSnapshot = :instructions
        WHERE medicineId = :medicineId
          AND (
              scheduledAtMillis >= :startOfTodayMillis
              OR status IN (:pendingStatuses)
          )
        """
    )
    suspend fun updateSnapshotsForTodayAndPending(
        medicineId: Long,
        name: String,
        dosage: String,
        form: MedicineForm,
        instructions: String,
        startOfTodayMillis: Long,
        pendingStatuses: List<DoseStatus> = listOf(
            DoseStatus.SCHEDULED,
            DoseStatus.DUE,
            DoseStatus.SNOOZED
        )
    )

    @Query(
        """
        DELETE FROM dose_occurrences
        WHERE medicineId = :medicineId
          AND status = :scheduledStatus
          AND scheduledAtMillis > :afterMillis
        """
    )
    suspend fun deleteFutureScheduledForMedicine(
        medicineId: Long,
        afterMillis: Long,
        scheduledStatus: DoseStatus = DoseStatus.SCHEDULED
    )

    @Query(
        """
        DELETE FROM dose_occurrences
        WHERE medicineId = :medicineId
          AND status IN (:pendingStatuses)
        """
    )
    suspend fun deletePendingForMedicine(
        medicineId: Long,
        pendingStatuses: List<DoseStatus> = listOf(
            DoseStatus.SCHEDULED,
            DoseStatus.DUE,
            DoseStatus.SNOOZED
        )
    )

    @Query(
        """
        UPDATE dose_occurrences
        SET status = :missedStatus
        WHERE status IN (:pendingStatuses)
          AND expiryAtMillis <= :nowMillis
        """
    )
    suspend fun markExpiredAsMissed(
        nowMillis: Long,
        missedStatus: DoseStatus = DoseStatus.MISSED,
        pendingStatuses: List<DoseStatus> = listOf(
            DoseStatus.SCHEDULED,
            DoseStatus.DUE,
            DoseStatus.SNOOZED
        )
    ): Int

    @Query(
        """
        UPDATE dose_occurrences
        SET status = :dueStatus
        WHERE status = :scheduledStatus
          AND scheduledAtMillis <= :nowMillis
          AND expiryAtMillis > :nowMillis
        """
    )
    suspend fun markReachedAsDue(
        nowMillis: Long,
        dueStatus: DoseStatus = DoseStatus.DUE,
        scheduledStatus: DoseStatus = DoseStatus.SCHEDULED
    ): Int

    @Query("DELETE FROM dose_occurrences")
    suspend fun deleteAll()
}

@Dao
interface WaterLogDao {
    @Query(
        """
        SELECT * FROM water_logs
        WHERE loggedAtMillis >= :startMillis AND loggedAtMillis < :endMillis
        ORDER BY loggedAtMillis DESC, id DESC
        """
    )
    fun observeLogsInRange(startMillis: Long, endMillis: Long): Flow<List<WaterLogEntity>>

    @Query(
        """
        SELECT * FROM water_logs
        WHERE loggedAtMillis >= :startMillis
        ORDER BY loggedAtMillis DESC, id DESC
        """
    )
    fun observeLogsSince(startMillis: Long): Flow<List<WaterLogEntity>>

    @Query(
        """
        SELECT * FROM water_logs
        WHERE loggedAtMillis >= :startMillis AND loggedAtMillis < :endMillis
        ORDER BY loggedAtMillis DESC, id DESC
        """
    )
    suspend fun getLogsInRangeSync(startMillis: Long, endMillis: Long): List<WaterLogEntity>

    @Query("SELECT * FROM water_logs ORDER BY loggedAtMillis ASC")
    suspend fun getAllSync(): List<WaterLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: WaterLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<WaterLogEntity>)

    @Query("DELETE FROM water_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM water_logs")
    suspend fun deleteAll()
}
