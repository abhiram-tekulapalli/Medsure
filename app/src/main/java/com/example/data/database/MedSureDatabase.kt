package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.DoseOccurrenceDao
import com.example.data.dao.MedicineDao
import com.example.data.dao.ScheduleRuleDao
import com.example.data.dao.WaterLogDao
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.data.entities.WaterLogEntity

@Database(
    entities = [
        MedicineEntity::class,
        ScheduleRuleEntity::class,
        DoseOccurrenceEntity::class,
        WaterLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(MedSureConverters::class)
abstract class MedSureDatabase : RoomDatabase() {

    abstract fun medicineDao(): MedicineDao
    abstract fun scheduleRuleDao(): ScheduleRuleDao
    abstract fun doseOccurrenceDao(): DoseOccurrenceDao
    abstract fun waterLogDao(): WaterLogDao

    companion object {
        const val DATABASE_NAME = "medsure_local.db"

        /**
         * Preserves all existing medicines, schedules, and dose history while adding
         * the water_logs table for the Water Reminder tab.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `water_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `loggedAtMillis` INTEGER NOT NULL,
                        `amountMl` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_water_logs_loggedAtMillis`
                    ON `water_logs` (`loggedAtMillis`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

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
