package com.example.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm

@Entity(
    tableName = "dose_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = MedicineEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicineId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = ScheduleRuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleRuleId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["medicineId"]),
        Index(value = ["scheduleRuleId"]),
        Index(value = ["scheduledAtMillis"]),
        Index(value = ["status"]),
        Index(
            value = ["medicineId", "scheduleRuleId", "scheduledAtMillis"],
            unique = true
        )
    ]
)
data class DoseOccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val medicineId: Long?,
    val scheduleRuleId: Long?,
    val medicineNameSnapshot: String,
    val dosageSnapshot: String,
    val medicineFormSnapshot: MedicineForm = MedicineForm.TABLET,
    val instructionsSnapshot: String = "",
    val scheduledAtMillis: Long,
    val effectiveTriggerAtMillis: Long = scheduledAtMillis,
    val status: DoseStatus = DoseStatus.SCHEDULED,
    val actionAtMillis: Long? = null,
    val snoozeCount: Int = 0,
    val repeatCount: Int = 0,
    val expiryAtMillis: Long
)
