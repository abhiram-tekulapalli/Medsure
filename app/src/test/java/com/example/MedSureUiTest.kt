package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.database.MedSureDatabase
import com.example.data.repository.MedSureRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import com.example.domain.scheduler.ReminderSchedulerEngine
import com.example.localization.LocalAppLanguage
import com.example.localization.LocalLocalizedResources
import com.example.localization.LocaleHelper
import com.example.notifications.alarm.AndroidAlarmScheduler
import com.example.notifications.channels.AndroidReminderNotificationManager
import com.example.notifications.water.WaterNotificationManager
import com.example.notifications.water.WaterReminderScheduler
import com.example.preferences.UserPreferencesRepository
import com.example.ui.medicines.AddEditMedicineScreen
import com.example.ui.medicines.MedicinesViewModel
import com.example.ui.onboarding.LanguageOnboardingScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.MedSureTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MedSureUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `first launch onboarding shows bilingual heading, switches preview to Hindi, and confirms selection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var confirmedLanguage: AppLanguage? = null

        composeRule.setContent {
            var lang by remember { mutableStateOf(AppLanguage.ENGLISH) }
            val resources = remember(lang) {
                LocaleHelper.localizedContext(context, lang).resources
            }
            CompositionLocalProvider(
                LocalAppLanguage provides lang,
                LocalLocalizedResources provides resources
            ) {
                MedSureTheme(themeMode = ThemeMode.LIGHT, language = lang) {
                    LanguageOnboardingScreen(
                        initialLanguage = lang,
                        onPreviewLanguage = { lang = it },
                        onContinue = { confirmedLanguage = it }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Choose your language").assertIsDisplayed()
        composeRule.onNodeWithText("अपनी भाषा चुनें").assertIsDisplayed()

        // Tap Hindi option -> Continue button label updates immediately to Hindi
        composeRule.onNodeWithTag("onboarding_language_hindi")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("onboarding_continue_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("आगे बढ़ें").assertIsDisplayed()

        // Tap Continue -> confirms Hindi
        composeRule.onNodeWithTag("onboarding_continue_button").performClick()
        composeRule.waitForIdle()
        assertEquals(AppLanguage.HINDI, confirmedLanguage)
    }

    @Test
    fun `add medicine form validates required fields and saves cleanly in Hindi`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbExecutor = java.util.concurrent.Executors.newFixedThreadPool(2)
        val db = Room.inMemoryDatabaseBuilder(context, MedSureDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(dbExecutor)
            .setTransactionExecutor(dbExecutor)
            .build()
        val repo = MedSureRepository(db)
        val dsFile = File(tempFolder.newFolder(), "ui_test_prefs.preferences_pb")
        val prefsRepo = UserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                produceFile = { dsFile }
            )
        )
        val engine = ReminderSchedulerEngine(
            repository = repo,
            preferencesRepository = prefsRepo,
            alarmClient = AndroidAlarmScheduler(context),
            notificationClient = AndroidReminderNotificationManager(context)
        )
        val vm = MedicinesViewModel(repo, prefsRepo, engine)
        var savedCallbackFired = false

        val hiResources = LocaleHelper.localizedContext(context, AppLanguage.HINDI).resources

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.HINDI,
                LocalLocalizedResources provides hiResources
            ) {
                MedSureTheme(themeMode = ThemeMode.DARK, language = AppLanguage.HINDI) {
                    AddEditMedicineScreen(
                        medicineId = null,
                        viewModel = vm,
                        onBack = {},
                        onSaved = { savedCallbackFired = true }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("दवा जोड़ें").assertIsDisplayed()

        // Scroll to Save button and tap on empty form -> Hindi validation error appears
        composeRule.onNodeWithTag("save_medicine_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("medicine_name_input").performScrollTo()
        composeRule.onNodeWithText("कृपया दवा का नाम लिखें।").assertIsDisplayed()

        // Fill in medicine name & dosage -> save succeeds
        composeRule.onNodeWithTag("medicine_name_input").performTextInput("Paracetamol")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("medicine_dosage_input").performScrollTo().performTextInput("1 tablet")
        composeRule.waitForIdle()

        assertEquals("Paracetamol", vm.formState.value.name)
        assertEquals("1 tablet", vm.formState.value.dosage)

        composeRule.onNodeWithTag("save_medicine_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val deadline = System.currentTimeMillis() + 8_000L
        while (!savedCallbackFired && !vm.formState.value.saveError && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.waitForIdle()
            Thread.sleep(50)
        }
        assertEquals(
            "isSaving=${vm.formState.value.isSaving}, validationErrors=${vm.formState.value.validationErrors}, saveError=${vm.formState.value.saveError}",
            true,
            savedCallbackFired
        )
        db.close()
        dbExecutor.shutdownNow()
    }

    @Test
    fun `settings bilingual confirmation dialog switches entire UI immediately to Hindi`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MedSureDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MedSureRepository(db)
        val dsFile = File(tempFolder.newFolder(), "settings_ui_prefs.preferences_pb")
        val prefsRepo = UserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                produceFile = { dsFile }
            )
        )
        val alarmClient = AndroidAlarmScheduler(context)
        val notificationClient = AndroidReminderNotificationManager(context)
        val engine = ReminderSchedulerEngine(repo, prefsRepo, alarmClient, notificationClient)
        val backupManager = BackupManager(repo, prefsRepo, engine)
        val waterNotificationManager = WaterNotificationManager(context)
        val waterReminderScheduler = WaterReminderScheduler(context, prefsRepo)
        val vm = SettingsViewModel(
            repo,
            prefsRepo,
            engine,
            backupManager,
            alarmClient,
            notificationClient,
            waterNotificationManager,
            waterReminderScheduler
        )

        composeRule.setContent {
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            val lang = uiState.preferences.language
            val resources = remember(lang) {
                LocaleHelper.localizedContext(context, lang).resources
            }
            CompositionLocalProvider(
                LocalAppLanguage provides lang,
                LocalLocalizedResources provides resources
            ) {
                MedSureTheme(themeMode = uiState.preferences.themeMode, language = lang) {
                    SettingsScreen(
                        viewModel = vm,
                        onRequestNotificationPermission = {},
                        onOpenNotificationSettings = {},
                        onOpenExactAlarmSettings = {},
                        onOpenFullScreenIntentSettings = {},
                        onOpenPrivacy = {},
                        onOpenAbout = {},
                        onShowSnackbar = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()

        // Scroll to language section and tap Hindi
        composeRule.onNodeWithTag("settings_list").performScrollToKey("section_language")
        composeRule.onNodeWithTag("settings_language_hindi").performClick()
        composeRule.waitForIdle()

        // Bilingual confirmation dialog must appear
        composeRule.onNodeWithText("Change application language? / ऐप की भाषा बदलें?").assertIsDisplayed()
        composeRule.onNodeWithTag("language_confirm_ok").performClick()

        // Entire Settings screen switches immediately to Hindi without restart
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeRule.onNodeWithTag("settings_list").performScrollToKey("title")
                composeRule.onNodeWithText("सेटिंग्स").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        db.close()
    }
}
