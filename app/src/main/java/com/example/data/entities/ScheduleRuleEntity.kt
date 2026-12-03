package com.example.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.ScheduleType
import java.time.DayOfWeek
import java.time.LocalTime

@Entity(
    tableName = "schedule_rules",
    foreignKeys = [
        ForeignKey(
            entity = MedicineEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicineId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["medicineId"]),
        Index(value = ["active"])
    ]
)
data class ScheduleRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val medicineId: Long,
    val scheduleType: ScheduleType,
    val configuredTimes: List<LocalTime>,
    val selectedWeekdays: Set<DayOfWeek>,
    val intervalHours: Int? = null,
    val windowStart: LocalTime? = null,
    val windowEnd: LocalTime? = null,
    val scheduleStartDateEpochDay: Long,
    val scheduleEndDateEpochDay: Long? = null,
    val oneTimeDateEpochDay: Long? = null,
    val timeZoneId: String,
    val active: Boolean = true
)
