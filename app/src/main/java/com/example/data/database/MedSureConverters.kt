package com.example.data.database

import androidx.room.TypeConverter
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.domain.model.ScheduleType
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class MedSureConverters {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    @TypeConverter
    fun fromMedicineForm(value: MedicineForm): String = value.name

    @TypeConverter
    fun toMedicineForm(value: String): MedicineForm =
        MedicineForm.entries.firstOrNull { it.name == value } ?: MedicineForm.OTHER

    @TypeConverter
    fun fromScheduleType(value: ScheduleType): String = value.name

    @TypeConverter
    fun toScheduleType(value: String): ScheduleType =
        ScheduleType.entries.firstOrNull { it.name == value } ?: ScheduleType.ONCE_DAILY

    @TypeConverter
    fun fromDoseStatus(value: DoseStatus): String = value.name

    @TypeConverter
    fun toDoseStatus(value: String): DoseStatus =
        DoseStatus.entries.firstOrNull { it.name == value } ?: DoseStatus.SCHEDULED

    @TypeConverter
    fun fromLocalTime(value: LocalTime?): String? = value?.format(timeFormatter)

    @TypeConverter
    fun toLocalTime(value: String?): LocalTime? =
        value?.takeIf { it.isNotBlank() }?.let { LocalTime.parse(it, timeFormatter) }

    @TypeConverter
    fun fromLocalTimeList(times: List<LocalTime>): String =
        times.sorted().joinToString(",") { it.format(timeFormatter) }

    @TypeConverter
    fun toLocalTimeList(raw: String): List<LocalTime> {
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { part ->
                part.trim().takeIf { it.isNotEmpty() }?.let {
                    runCatching { LocalTime.parse(it, timeFormatter) }.getOrNull()
                }
            }
            .distinct()
            .sorted()
    }

    @TypeConverter
    fun fromDayOfWeekSet(days: Set<DayOfWeek>): String =
        days.map { it.value }.sorted().joinToString(",")

    @TypeConverter
    fun toDayOfWeekSet(raw: String): Set<DayOfWeek> {
        if (raw.isBlank()) return emptySet()
        return raw.split(",")
            .mapNotNull { part ->
                part.trim().toIntOrNull()?.takeIf { it in 1..7 }?.let { DayOfWeek.of(it) }
            }
            .toSet()
    }
}
