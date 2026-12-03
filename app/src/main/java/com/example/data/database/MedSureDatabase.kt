package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.example.data.dao.DoseOccurrenceDao
import com.example.data.dao.MedicineDao
import com.example.data.dao.ScheduleRuleDao
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity

@Database(
    entities = [
        MedicineEntity::class,
        ScheduleRuleEntity::class,
        DoseOccurrenceEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(MedSureConverters::class)
abstract class MedSureDatabase : RoomDatabase() {

    abstract fun medicineDao(): MedicineDao
    abstract fun scheduleRuleDao(): ScheduleRuleDao
    abstract fun doseOccurrenceDao(): DoseOccurrenceDao

    companion object {
        const val DATABASE_NAME = "medsure_local.db"

        /**
         * Explicit migrations registry so future schema updates never lose user data.
         */
        val MIGRATIONS: Array<Migration> = arrayOf()

        @Volatile
        private var INSTANCE: MedSureDatabase? = null

        fun getInstance(context: Context): MedSureDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MedSureDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
