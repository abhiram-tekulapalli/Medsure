package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupParseResult
import com.example.data.backup.RestoreMode
import com.example.data.database.MedSureDatabase
import com.example.data.entities.DoseOccurrenceEntity
import com.example.data.entities.MedicineEntity
import com.example.data.entities.ScheduleRuleEntity
import com.example.data.repository.MedSureRepository
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.domain.model.RepeatMode
import com.example.domain.model.ScheduleType
import com.example.domain.model.UserPreferences
import com.example.domain.scheduler.ReminderSchedulerEngine
import com.example.notifications.alarm.AlarmKind
import com.example.notifications.alarm.ReminderAlarmClient
import com.example.notifications.channels.ReminderNotificationClient
import com.example.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private class FakeAlarmClient : ReminderAlarmClient {
    var exactAllowed: Boolean = true
    val scheduled = mutableMapOf<Pair<Long, AlarmKind>, Long>()
    val cancelled = mutableListOf<Pair<Long, AlarmKind>>()

    override fun canScheduleExactAlarms(): Boolean = exactAllowed

    override fun scheduleAlarm(occurrenceId: Long, triggerAtMillis: Long, kind: AlarmKind) {
        scheduled[occurrenceId to kind] = triggerAtMillis
    }

    override fun cancelAlarm(occurrenceId: Long, kind: AlarmKind) {
        scheduled.remove(occurrenceId to kind)
        cancelled.add(occurrenceId to kind)
    }
}

private class FakeNotificationClient : ReminderNotificationClient {
    var permissionGranted: Boolean = true
    val shown = mutableListOf<Triple<Long, Boolean, String>>()
    val cancelledIds = mutableListOf<Long>()

    override fun hasNotificationPermission(): Boolean = permissionGranted

    override fun showReminderNotification(
        occurrence: DoseOccurrenceEntity,
        preferences: UserPreferences,
        isRepeat: Boolean
    ): Boolean {
        if (!permissionGranted) return false
        shown.add(Triple(occurrence.id, isRepeat, occurrence.medicineNameSnapshot))
        return true
    }

    override fun cancelNotification(occurrenceId: Long) {
        cancelledIds.add(occurrenceId)
    }

    override fun ensureChannels(preferences: UserPreferences) = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderSchedulerAndDatabaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: MedSureDatabase
    private lateinit var repository: MedSureRepository
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var alarmClient: FakeAlarmClient
    private lateinit var notificationClient: FakeNotificationClient
    private lateinit var engine: ReminderSchedulerEngine
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MedSureDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MedSureRepository(database)
        val dsFile = File(tempFolder.newFolder(), "test_prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { dsFile }
        )
        prefsRepo = UserPreferencesRepository(dataStore)
        alarmClient = FakeAlarmClient()
        notificationClient = FakeNotificationClient()
        engine = ReminderSchedulerEngine(
            repository = repository,
            preferencesRepository = prefsRepo,
            alarmClient = alarmClient,
            notificationClient = notificationClient,
            horizonDays = 3L
        )
        backupManager = BackupManager(repository, prefsRepo, engine)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `medicine creation, taken action idempotency, and deletion preserving history`() = runTest {
        val zone = ZoneId.of("Asia/Kolkata")
        val today = LocalDate.of(2026, 8, 10)
        val now = ZonedDateTime.of(today, LocalTime.of(7, 0), zone).toInstant().toEpochMilli()

        val medId = repository.saveMedicineAndRule(
            medicine = MedicineEntity(
                name = "Amlodipine",
                dosageText = "5 mg",
                medicineForm = MedicineForm.TABLET,
                instructions = "Morning with water",
                startDateEpochDay = today.toEpochDay(),
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            rule = ScheduleRuleEntity(
                medicineId = 0L,
                scheduleType = ScheduleType.ONCE_DAILY,
                configuredTimes = listOf(LocalTime.of(8, 0)),
                selectedWeekdays = DayOfWeek.entries.toSet(),
                scheduleStartDateEpochDay = today.toEpochDay(),
                timeZoneId = zone.id
            ),
            nowMillis = now
        )

        engine.rescheduleMedicine(medId, nowMillis = now, zoneId = zone)

        val todayOccs = repository.observeOccurrencesForDate(today, zone).first()
        assertEquals(1, todayOccs.size)
        val occ = todayOccs.first()
        assertEquals(DoseStatus.SCHEDULED, occ.status)
        assertTrue(alarmClient.scheduled.containsKey(occ.id to AlarmKind.DUE))

        // Mark Taken twice -> idempotent!
        val firstTake = engine.markTaken(occ.id, actionTimeMillis = now + 3_600_000L)
        val secondTake = engine.markTaken(occ.id, actionTimeMillis = now + 3_700_000L)
        assertTrue(firstTake)
        assertFalse(secondTake)
        assertFalse(alarmClient.scheduled.containsKey(occ.id to AlarmKind.DUE))

        // Delete medicine -> pending future occurrences cancelled, historical TAKEN record preserved!
        val cancelledPending = repository.deleteMedicinePreservingHistory(medId)
        engine.cancelAlarmsAndNotifications(cancelledPending)
        assertTrue(cancelledPending.isNotEmpty()) // future days cancelled

        val history = repository.observeHistory().first()
        assertEquals(1, history.size)
        assertEquals("Amlodipine", history.first().medicineNameSnapshot)
        assertEquals("5 mg", history.first().dosageSnapshot)
        assertEquals(DoseStatus.TAKEN, history.first().status)
    }

    @Test
    fun `snooze preserves occurrence identity and repeat stops on skip or expiry`() = runTest {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 8, 12)
        val dueTime = ZonedDateTime.of(today, LocalTime.of(9, 0), zone).toInstant().toEpochMilli()

        prefsRepo.setRepeatMode(RepeatMode.REPEAT_UNTIL_ACKNOWLEDGED)
        prefsRepo.setRepeatIntervalMinutes(10)
        prefsRepo.setDefaultSnoozeMinutes(15)

        val medId = repository.saveMedicineAndRule(
            medicine = MedicineEntity(
                name = "Vitamin D3",
                dosageText = "1 capsule",
                medicineForm = MedicineForm.CAPSULE,
                startDateEpochDay = today.toEpochDay(),
                createdAtMillis = dueTime - 3_600_000L,
                updatedAtMillis = dueTime - 3_600_000L
            ),
            rule = ScheduleRuleEntity(
                medicineId = 0L,
                scheduleType = ScheduleType.ONCE_DAILY,
                configuredTimes = listOf(LocalTime.of(9, 0)),
                selectedWeekdays = DayOfWeek.entries.toSet(),
                scheduleStartDateEpochDay = today.toEpochDay(),
                timeZoneId = zone.id
            ),
            nowMillis = dueTime - 3_600_000L
        )

        engine.rescheduleMedicine(medId, nowMillis = dueTime - 3_600_000L, zoneId = zone)
        val occ = repository.observeOccurrencesForDate(today, zone).first().first()

        // Trigger DUE alarm -> posts notification & schedules REPEAT + EXPIRY
        engine.handleAlarmTriggered(occ.id, AlarmKind.DUE, nowMillis = dueTime)
        assertEquals(1, notificationClient.shown.size)
        assertTrue(alarmClient.scheduled.containsKey(occ.id to AlarmKind.REPEAT))
        assertTrue(alarmClient.scheduled.containsKey(occ.id to AlarmKind.EXPIRY))

        // Trigger REPEAT alarm -> repeatCount increments
        engine.handleAlarmTriggered(occ.id, AlarmKind.REPEAT, nowMillis = dueTime + 10 * 60_000L)
        assertEquals(1, repository.getOccurrenceById(occ.id)?.repeatCount)
        assertEquals(2, notificationClient.shown.size)

        // Snooze -> preserves occurrence ID, cancels REPEAT, schedules single DUE snooze
        val snoozedMins = engine.snooze(occ.id, nowMillis = dueTime + 12 * 60_000L)
        assertEquals(15, snoozedMins)
        val afterSnooze = repository.getOccurrenceById(occ.id)
        assertNotNull(afterSnooze)
        assertEquals(DoseStatus.SNOOZED, afterSnooze?.status)
        assertEquals(1, afterSnooze?.snoozeCount)
        assertFalse(alarmClient.scheduled.containsKey(occ.id to AlarmKind.REPEAT))
        assertTrue(alarmClient.scheduled.containsKey(occ.id to AlarmKind.DUE))

        // Switch repeat mode to NOTIFY_ONCE -> cancels repeat alarms cleanly
        engine.handleAlarmTriggered(occ.id, AlarmKind.DUE, nowMillis = dueTime + 27 * 60_000L)
        assertTrue(alarmClient.scheduled.containsKey(occ.id to AlarmKind.REPEAT))
        engine.applyRepeatSettingChange(RepeatMode.NOTIFY_ONCE, 10, nowMillis = dueTime + 28 * 60_000L)
        assertFalse(alarmClient.scheduled.containsKey(occ.id to AlarmKind.REPEAT))

        // Expiry -> marks MISSED and stops notifications/alarms
        val expiryTime = repository.getOccurrenceById(occ.id)!!.expiryAtMillis
        engine.handleAlarmTriggered(occ.id, AlarmKind.EXPIRY, nowMillis = expiryTime + 1_000L)
        assertEquals(DoseStatus.MISSED, repository.getOccurrenceById(occ.id)?.status)
        assertFalse(alarmClient.scheduled.containsKey(occ.id to AlarmKind.REPEAT))
    }

    @Test
    fun `manual JSON backup export, merge, replace, and corrupted rejection work transactionally`() = runTest {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 9, 1)
        val now = ZonedDateTime.of(today, LocalTime.of(8, 0), zone).toInstant().toEpochMilli()

        val medId = repository.saveMedicineAndRule(
            medicine = MedicineEntity(
                name = "Aspirin",
                dosageText = "75 mg",
                medicineForm = MedicineForm.TABLET,
                instructions = "After lunch",
                startDateEpochDay = today.toEpochDay(),
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            rule = ScheduleRuleEntity(
                medicineId = 0L,
                scheduleType = ScheduleType.ONCE_DAILY,
                configuredTimes = listOf(LocalTime.of(13, 0)),
                selectedWeekdays = DayOfWeek.entries.toSet(),
                scheduleStartDateEpochDay = today.toEpochDay(),
                timeZoneId = zone.id
            ),
            nowMillis = now
        )
        engine.rescheduleMedicine(medId, nowMillis = now, zoneId = zone)
        val occ = repository.observeOccurrencesForDate(today, zone).first().first()
        engine.markTaken(occ.id, now + 60_000L)

        // Export JSON
        val exportedJson = backupManager.exportToJson(nowMillis = now)
        val parsedResult = backupManager.parseAndValidate(exportedJson)
        assertTrue(parsedResult is BackupParseResult.Success)
        val parsed = (parsedResult as BackupParseResult.Success).backup
        assertEquals(1, parsed.medicines.size)
        assertEquals(1, parsed.scheduleRules.size)
        assertEquals(1, parsed.historyCount)

        // Corrupted / invalid / unsupported version rejection
        assertTrue(backupManager.parseAndValidate("not json") is BackupParseResult.InvalidFormat)
        assertTrue(
            backupManager.parseAndValidate("""{"app":"Other","schemaVersion":1}""")
                is BackupParseResult.InvalidFormat
        )
        assertTrue(
            backupManager.parseAndValidate("""{"app":"MedSure","schemaVersion":99}""")
                is BackupParseResult.UnsupportedVersion
        )
        assertTrue(
            backupManager.parseAndValidate("""{"app":"MedSure","schemaVersion":1,"exportedAtMillis":100}""")
                is BackupParseResult.CorruptedData
        )

        // Add another medicine locally, then test MERGE preserves both
        repository.saveMedicineAndRule(
            medicine = MedicineEntity(
                name = "Calcium",
                dosageText = "1 tablet",
                medicineForm = MedicineForm.TABLET,
                startDateEpochDay = today.toEpochDay(),
                createdAtMillis = now,
                updatedAtMillis = now
            ),
            rule = ScheduleRuleEntity(
                medicineId = 0L,
                scheduleType = ScheduleType.ONCE_DAILY,
                configuredTimes = listOf(LocalTime.of(20, 0)),
                selectedWeekdays = DayOfWeek.entries.toSet(),
                scheduleStartDateEpochDay = today.toEpochDay(),
                timeZoneId = zone.id
            ),
            nowMillis = now
        )

        backupManager.restore(parsed, RestoreMode.MERGE, nowMillis = now)
        val medsAfterMerge = repository.observeAllMedicinesWithRules().first()
        assertEquals(2, medsAfterMerge.size)

        // Test REPLACE restores only backup contents
        backupManager.restore(parsed, RestoreMode.REPLACE, nowMillis = now)
        val medsAfterReplace = repository.observeAllMedicinesWithRules().first()
        assertEquals(1, medsAfterReplace.size)
        assertEquals("Aspirin", medsAfterReplace.first().medicine.name)
        val historyAfterReplace = repository.observeHistory().first()
        assertEquals(1, historyAfterReplace.size)
        assertEquals(DoseStatus.TAKEN, historyAfterReplace.first().status)
    }
}
