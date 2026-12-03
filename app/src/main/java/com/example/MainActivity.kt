package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppLanguage
import com.example.domain.model.UserPreferences
import com.example.localization.LocalAppLanguage
import com.example.localization.LocalLocalizedResources
import com.example.localization.LocaleHelper
import com.example.notifications.alarm.AlarmRingingActivity
import com.example.notifications.alarm.AlarmRingingService
import com.example.ui.navigation.MedSureAppShell
import com.example.ui.onboarding.LanguageOnboardingScreen
import com.example.ui.theme.MedSureTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as MedSureApplication).container
        var isReady = false
        splashScreen.setKeepOnScreenCondition { !isReady }

        setContent {
            val prefsState by container.preferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = null)

            if (prefsState != null) {
                isReady = true
            }

            val prefs = prefsState ?: return@setContent
            MedSureRoot(
                container = container,
                preferences = prefs
            )
        }
    }
}

@Composable
fun MedSureRoot(
    container: AppContainer,
    preferences: UserPreferences
) {
    val scope = rememberCoroutineScope()
    val baseContext = LocalContext.current

    // If one or more scheduled medicine alarms fire while MedSure is open on screen, open the full-screen alarm UI immediately
    val activeAlarms by AlarmRingingService.activeAlarms.collectAsStateWithLifecycle()
    val nonTestAlarms = remember(activeAlarms) { activeAlarms.filter { !it.isTestAlarm } }
    val alarmTriggerKey = remember(nonTestAlarms) {
        nonTestAlarms.map { it.occurrenceId to it.isRepeat }
    }
    LaunchedEffect(alarmTriggerKey) {
        val ringing = nonTestAlarms.firstOrNull()
        if (ringing != null) {
            runCatching {
                val alarmIntent = AlarmRingingActivity.createIntent(baseContext, ringing).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                baseContext.startActivity(alarmIntent)
            }
        }
    }

    // During onboarding, allow live preview of the selected language before tapping Continue
    var onboardingPreviewLanguage by remember(preferences.hasCompletedOnboarding) {
        mutableStateOf(preferences.language)
    }

    val effectiveLanguage = if (preferences.hasCompletedOnboarding) {
        preferences.language
    } else {
        onboardingPreviewLanguage
    }

    val localizedResources = remember(baseContext, effectiveLanguage) {
        LocaleHelper.localizedContext(baseContext, effectiveLanguage).resources
    }

    CompositionLocalProvider(
        LocalAppLanguage provides effectiveLanguage,
        LocalLocalizedResources provides localizedResources
    ) {
        MedSureTheme(
            themeMode = preferences.themeMode,
            language = effectiveLanguage
        ) {
            if (!preferences.hasCompletedOnboarding) {
                LanguageOnboardingScreen(
                    initialLanguage = onboardingPreviewLanguage,
                    onPreviewLanguage = { lang: AppLanguage ->
                        onboardingPreviewLanguage = lang
                    },
                    onContinue = { chosen ->
                        scope.launch {
                            container.preferencesRepository.completeOnboardingWithLanguage(chosen)
                            container.notificationClient.ensureChannels(
                                container.preferencesRepository.getSnapshot()
                            )
                        }
                    }
                )
            } else {
                MedSureAppShell(container = container)
            }
        }
    }
}
