package com.example.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.MedicineForm

@Entity(
    tableName = "medicines",
    indices = [
        Index(value = ["active", "deleted"]),
        Index(value = ["name"])
    ]
)
data class MedicineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val dosageText: String,
    val medicineForm: MedicineForm = MedicineForm.TABLET,
    val instructions: String = "",
    val startDateEpochDay: Long,
    val endDateEpochDay: Long? = null,
    val active: Boolean = true,
    val deleted: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)
