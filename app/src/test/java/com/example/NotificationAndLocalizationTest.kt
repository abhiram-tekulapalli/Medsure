package com.example

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.entities.DoseOccurrenceEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.domain.model.NotificationPrivacy
import com.example.domain.model.TimeFormatPreference
import com.example.domain.model.UserPreferences
import com.example.notifications.alarm.AlarmKind
import com.example.notifications.alarm.AndroidAlarmScheduler
import com.example.notifications.channels.AndroidReminderNotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationAndLocalizationTest {

    @Test
    fun `notification posts with localized Hindi actions and respects lock screen privacy`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val shadowApp = shadowOf(context as android.app.Application)
        shadowApp.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)

        val manager = AndroidReminderNotificationManager(context)
        val occ = DoseOccurrenceEntity(
            id = 42L,
            medicineId = 1L,
            scheduleRuleId = 1L,
            medicineNameSnapshot = "Metformin",
            dosageSnapshot = "1 tablet",
            medicineFormSnapshot = MedicineForm.TABLET,
            instructionsSnapshot = "After meal",
            scheduledAtMillis = 1_780_000_000_000L,
            status = DoseStatus.DUE,
            expiryAtMillis = 1_780_007_200_000L
        )

        val prefsHindiPrivate = UserPreferences(
            language = AppLanguage.HINDI,
            timeFormat = TimeFormatPreference.HOUR_24,
            notificationPrivacy = NotificationPrivacy.HIDE_SENSITIVE_ON_LOCK_SCREEN
        )

        val posted = manager.showReminderNotification(occ, prefsHindiPrivate, isRepeat = false)
        assertTrue(posted)

        val notif = shadowNm.getNotification(AndroidReminderNotificationManager.notificationIdFor(42L))
        assertNotNull(notif)
        assertEquals(Notification.VISIBILITY_PRIVATE, notif.visibility)
        assertNotNull(notif.publicVersion)
        assertEquals(3, notif.actions.size)
        assertEquals("दवा ले ली", notif.actions[0].title.toString())
        assertEquals("थोड़ी देर बाद याद दिलाएँ", notif.actions[1].title.toString())
        assertEquals("दवा नहीं ली", notif.actions[2].title.toString())
    }

    @Test
    fun `notification permission denied fails safely without throwing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val shadowApp = shadowOf(context as android.app.Application)
        shadowApp.denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        val manager = AndroidReminderNotificationManager(context)
        assertFalse(manager.hasNotificationPermission())

        val occ = DoseOccurrenceEntity(
            id = 99L,
            medicineId = 1L,
            scheduleRuleId = 1L,
            medicineNameSnapshot = "Calcium",
            dosageSnapshot = "1 tablet",
            scheduledAtMillis = 1_780_000_000_000L,
            expiryAtMillis = 1_780_007_200_000L
        )
        assertFalse(manager.showReminderNotification(occ, UserPreferences(), isRepeat = false))
    }

    @Test
    fun `alarm scheduler schedules and cancels alarms cleanly even when exact alarm denied`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)

        val scheduler = AndroidAlarmScheduler(context)
        val trigger = System.currentTimeMillis() + 60_000L

        scheduler.scheduleAlarm(occurrenceId = 7L, triggerAtMillis = trigger, kind = AlarmKind.DUE)
        assertEquals(1, shadowAlarm.scheduledAlarms.size)

        scheduler.cancelAlarm(occurrenceId = 7L, kind = AlarmKind.DUE)
        assertEquals(0, shadowAlarm.scheduledAlarms.size)
    }

    @Test
    fun `English and Hindi string resources maintain 100 percent key parity`() {
        val enFile = File("src/main/res/values/strings.xml")
        val hiFile = File("src/main/res/values-hi/strings.xml")
        assertTrue("English strings.xml missing", enFile.exists())
        assertTrue("Hindi strings.xml missing", hiFile.exists())

        val enKeys = extractStringKeys(enFile)
        val hiKeys = extractStringKeys(hiFile)

        val missingInHindi = enKeys - hiKeys
        val extraInHindi = hiKeys - enKeys

        assertTrue("Keys missing in Hindi strings.xml: $missingInHindi", missingInHindi.isEmpty())
        assertTrue("Unexpected extra keys in Hindi strings.xml: $extraInHindi", extraInHindi.isEmpty())
    }

    private fun extractStringKeys(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val keys = mutableSetOf<String>()
        for (i in 0 until nodes.length) {
            val name = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue
            if (!name.isNullOrBlank()) keys.add(name)
        }
        return keys
    }
}
