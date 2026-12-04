package com.example.notifications.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.MedSureApplication
import com.example.R
import com.example.domain.model.UserPreferences
import com.example.localization.LocalAppLanguage
import com.example.localization.LocalLocalizedResources
import com.example.localization.LocaleHelper
import com.example.localization.tr
import com.example.localization.trPlural
import com.example.ui.components.MedSureBrandMark
import com.example.ui.theme.LocalMedSureStatusColors
import com.example.ui.theme.MedSureTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen alarm activity that wakes the display and shows over the lock screen
 * whenever one or more medicine alarms ring simultaneously.
 *
 * - Single medicine due: focused card with large Taken / Snooze / Skip / Silence controls.
 * - Multiple medicines due at the same time: combined scrollable checklist with per-medicine
 *   Taken / Snooze / Skip controls plus bottom Mark All Taken / Snooze All / Silence Alarm.
 */
class AlarmRingingActivity : ComponentActivity() {

    private var initialAlarmState by mutableStateOf<ActiveAlarmState?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenDisplay()

        initialAlarmState = extractAlarmFromIntent(intent)

        val app = application as MedSureApplication
        val container = app.container
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceLocked = keyguardManager?.isKeyguardLocked == true

        setContent {
            val prefs by container.preferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            val liveAlarms by AlarmRingingService.activeAlarms.collectAsStateWithLifecycle()
            val fallbackAlarm = initialAlarmState
            val displayAlarms = if (liveAlarms.isNotEmpty()) {
                liveAlarms
            } else {
                listOfNotNull(fallbackAlarm)
            }

            // Close immediately when all live alarms finish, or if the screen was launched stale
            // (e.g., user already acted from notification shade before the Activity composed).
            var hadLiveAlarm by remember { mutableStateOf(liveAlarms.isNotEmpty()) }
            LaunchedEffect(liveAlarms) {
                if (liveAlarms.isNotEmpty()) {
                    hadLiveAlarm = true
                } else if (hadLiveAlarm || fallbackAlarm == null) {
                    finish()
                } else {
                    // Brief grace window for cold-start PendingIntent handoff, then verify live state
                    delay(450L)
                    if (AlarmRingingService.activeAlarms.value.isEmpty()) {
                        if (fallbackAlarm.isTestAlarm) {
                            finish()
                        } else {
                            val stillActionable = withContext(Dispatchers.IO) {
                                container.repository.getOccurrenceById(fallbackAlarm.occurrenceId)
                                    ?.status?.isActionable == true
                            }
                            if (!stillActionable) {
                                finish()
                            }
                        }
                    }
                }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        if (hadLiveAlarm && AlarmRingingService.activeAlarms.value.isEmpty()) {
                            finish()
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val localizedResources = remember(this, prefs.language) {
                LocaleHelper.localizedContext(this, prefs.language).resources
            }

            CompositionLocalProvider(
                LocalAppLanguage provides prefs.language,
                LocalLocalizedResources provides localizedResources
            ) {
                MedSureTheme(
                    themeMode = prefs.themeMode,
                    language = prefs.language
                ) {
                    if (displayAlarms.isNotEmpty()) {
                        AlarmRingingScreen(
                            alarms = displayAlarms,
                            isLocked = isDeviceLocked,
                            onTakenSingle = { alarm ->
                                lifecycleScope.launch {
                                    if (!alarm.isTestAlarm) {
                                        container.schedulerEngine.markTaken(alarm.occurrenceId)
                                    } else {
                                        AlarmRingingService.stopAlarm(
                                            context = this@AlarmRingingActivity,
                                            occurrenceId = alarm.occurrenceId,
                                            keepSilentNotification = false
                                        )
                                    }
                                    if (displayAlarms.size <= 1) {
                                        finish()
                                    }
                                }
                            },
                            onSnoozeSingle = { alarm ->
                                lifecycleScope.launch {
                                    if (!alarm.isTestAlarm) {
                                        container.schedulerEngine.snooze(alarm.occurrenceId)
                                    } else {
                                        AlarmRingingService.stopAlarm(
                                            context = this@AlarmRingingActivity,
                                            occurrenceId = alarm.occurrenceId,
                                            keepSilentNotification = false
                                        )
                                    }
                                    if (displayAlarms.size <= 1) {
                                        finish()
                                    }
                                }
                            },
                            onSkipSingle = { alarm ->
                                lifecycleScope.launch {
                                    if (!alarm.isTestAlarm) {
                                        container.schedulerEngine.markSkipped(alarm.occurrenceId)
                                    } else {
                                        AlarmRingingService.stopAlarm(
                                            context = this@AlarmRingingActivity,
                                            occurrenceId = alarm.occurrenceId,
                                            keepSilentNotification = false
                                        )
                                    }
                                    if (displayAlarms.size <= 1) {
                                        finish()
                                    }
                                }
                            },
                            onMarkAllTaken = {
                                lifecycleScope.launch {
                                    val targets = displayAlarms.toList()
                                    AlarmRingingService.stopAlarm(
                                        context = this@AlarmRingingActivity,
                                        occurrenceId = AlarmRingingService.ALL_OCCURRENCES,
                                        keepSilentNotification = false
                                    )
                                    targets.filter { !it.isTestAlarm }.forEach { item ->
                                        container.schedulerEngine.markTaken(item.occurrenceId)
                                    }
                                    finish()
                                }
                            },
                            onSnoozeAll = {
                                lifecycleScope.launch {
                                    val targets = displayAlarms.toList()
                                    AlarmRingingService.stopAlarm(
                                        context = this@AlarmRingingActivity,
                                        occurrenceId = AlarmRingingService.ALL_OCCURRENCES,
                                        keepSilentNotification = false
                                    )
                                    targets.filter { !it.isTestAlarm }.forEach { item ->
                                        container.schedulerEngine.snooze(item.occurrenceId)
                                    }
                                    finish()
                                }
                            },
                            onSilenceAll = {
                                val hasRealAlarm = displayAlarms.any { !it.isTestAlarm }
                                AlarmRingingService.stopAlarm(
                                    context = this@AlarmRingingActivity,
                                    occurrenceId = AlarmRingingService.ALL_OCCURRENCES,
                                    keepSilentNotification = hasRealAlarm
                                )
                                finish()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractAlarmFromIntent(intent)?.let { updated ->
            initialAlarmState = updated
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            // Standard native Android alarm behavior: hardware volume keys silence the alarm
            val active = AlarmRingingService.activeAlarms.value
            val hasRealAlarm = active.any { !it.isTestAlarm } || initialAlarmState?.isTestAlarm == false
            AlarmRingingService.stopAlarm(
                context = this,
                occurrenceId = AlarmRingingService.ALL_OCCURRENCES,
                keepSilentNotification = hasRealAlarm
            )
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun configureLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val EXTRA_OCCURRENCE_ID = "alarm_occ_id"
        private const val EXTRA_MEDICINE_NAME = "alarm_med_name"
        private const val EXTRA_DOSAGE = "alarm_dosage"
        private const val EXTRA_INSTRUCTIONS = "alarm_instructions"
        private const val EXTRA_SCHEDULED_TIME = "alarm_time"
        private const val EXTRA_IS_REPEAT = "alarm_repeat"
        private const val EXTRA_IS_TEST = "alarm_test"
        private const val EXTRA_HIDE_SENSITIVE = "alarm_hide_sensitive"

        fun createIntent(context: Context, state: ActiveAlarmState): Intent {
            return Intent(context, AlarmRingingActivity::class.java).apply {
                putExtra(EXTRA_OCCURRENCE_ID, state.occurrenceId)
                putExtra(EXTRA_MEDICINE_NAME, state.medicineName)
                putExtra(EXTRA_DOSAGE, state.dosage)
                putExtra(EXTRA_INSTRUCTIONS, state.instructions)
                putExtra(EXTRA_SCHEDULED_TIME, state.scheduledTimeText)
                putExtra(EXTRA_IS_REPEAT, state.isRepeat)
                putExtra(EXTRA_IS_TEST, state.isTestAlarm)
                putExtra(EXTRA_HIDE_SENSITIVE, state.hideSensitiveOnLockScreen)
            }
        }

        private fun extractAlarmFromIntent(intent: Intent?): ActiveAlarmState? {
            if (intent == null || !intent.hasExtra(EXTRA_OCCURRENCE_ID)) return null
            return ActiveAlarmState(
                occurrenceId = intent.getLongExtra(
                    EXTRA_OCCURRENCE_ID,
                    AlarmRingingService.TEST_ALARM_OCCURRENCE_ID
                ),
                medicineName = intent.getStringExtra(EXTRA_MEDICINE_NAME).orEmpty(),
                dosage = intent.getStringExtra(EXTRA_DOSAGE).orEmpty(),
                instructions = intent.getStringExtra(EXTRA_INSTRUCTIONS).orEmpty(),
                scheduledTimeText = intent.getStringExtra(EXTRA_SCHEDULED_TIME).orEmpty(),
                isRepeat = intent.getBooleanExtra(EXTRA_IS_REPEAT, false),
                isTestAlarm = intent.getBooleanExtra(EXTRA_IS_TEST, false),
                hideSensitiveOnLockScreen = intent.getBooleanExtra(EXTRA_HIDE_SENSITIVE, false)
            )
        }
    }
}

@Composable
private fun AlarmRingingScreen(
    alarms: List<ActiveAlarmState>,
    isLocked: Boolean,
    onTakenSingle: (ActiveAlarmState) -> Unit,
    onSnoozeSingle: (ActiveAlarmState) -> Unit,
    onSkipSingle: (ActiveAlarmState) -> Unit,
    onMarkAllTaken: () -> Unit,
    onSnoozeAll: () -> Unit,
    onSilenceAll: () -> Unit
) {
    val isMultiple = alarms.size > 1
    val primaryAlarm = alarms.first()
    val statusColors = LocalMedSureStatusColors.current
    var revealDetailsOnLock by remember { mutableStateOf(false) }
    val anyHideSensitive = alarms.any { it.hideSensitiveOnLockScreen && !it.isTestAlarm }
    val shouldHideDetails = isLocked && anyHideSensitive && !revealDetailsOnLock

    val pulseTransition = rememberInfiniteTransition(label = "alarm_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
            ) {
                // Top Alarm Pill + Optional Alarm Volume Muted Warning
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    primaryAlarm.isTestAlarm -> tr(R.string.alarm_test_badge)
                                    isMultiple -> trPlural(R.plurals.alarm_multiple_due_title, alarms.size, alarms.size)
                                    else -> tr(R.string.alarm_ringing_badge)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    AlarmVolumeMutedBanner()
                }

                // Center Content: Focused Single Medicine Card OR Combined Multi-Medicine Checklist
                if (!isMultiple) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(124.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .scale(pulseScale)
                                    .background(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                        shape = CircleShape
                                    )
                            )
                            MedSureBrandMark(size = 80.dp)
                        }

                        if (primaryAlarm.scheduledTimeText.isNotBlank()) {
                            Text(
                                text = primaryAlarm.scheduledTimeText,
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                        }

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 22.dp)
                            ) {
                                if (shouldHideDetails) {
                                    Text(
                                        text = tr(R.string.notification_private_title),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = tr(R.string.notification_private_body),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    TextButton(onClick = { revealDetailsOnLock = true }) {
                                        Text(tr(R.string.alarm_reveal_details))
                                    }
                                } else {
                                    Text(
                                        text = primaryAlarm.medicineName,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    if (primaryAlarm.dosage.isNotBlank()) {
                                        Text(
                                            text = primaryAlarm.dosage,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    if (primaryAlarm.instructions.isNotBlank()) {
                                        Text(
                                            text = primaryAlarm.instructions,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Multi-medicine combined checklist
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .scale(pulseScale)
                                        .background(
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                            shape = CircleShape
                                        )
                                )
                                MedSureBrandMark(size = 44.dp)
                            }
                            if (primaryAlarm.scheduledTimeText.isNotBlank()) {
                                Text(
                                    text = primaryAlarm.scheduledTimeText,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        if (shouldHideDetails) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 24.dp)
                                ) {
                                    Text(
                                        text = tr(R.string.notification_private_title),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = trPlural(R.plurals.alarm_private_multiple_body, alarms.size, alarms.size),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    TextButton(onClick = { revealDetailsOnLock = true }) {
                                        Text(tr(R.string.alarm_reveal_details))
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .testTag("alarm_checklist")
                            ) {
                                items(
                                    items = alarms,
                                    key = { it.occurrenceId }
                                ) { item ->
                                    AlarmChecklistItemCard(
                                        alarm = item,
                                        onTaken = { onTakenSingle(item) },
                                        onSnooze = { onSnoozeSingle(item) },
                                        onSkip = { onSkipSingle(item) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Action Controls (56dp+ primary targets)
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (primaryAlarm.isTestAlarm && !isMultiple) {
                        Button(
                            onClick = onSilenceAll,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("alarm_stop_test_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = statusColors.takenButtonIcon,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr(R.string.alarm_stop_test),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    } else if (!isMultiple) {
                        Button(
                            onClick = { onTakenSingle(primaryAlarm) },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("alarm_taken_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = statusColors.takenButtonIcon,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr(R.string.action_taken),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = { onSnoozeSingle(primaryAlarm) },
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("alarm_snooze_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Snooze,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr(R.string.action_snooze))
                            }

                            OutlinedButton(
                                onClick = { onSkipSingle(primaryAlarm) },
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("alarm_skip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr(R.string.action_skip))
                            }
                        }

                        TextButton(
                            onClick = onSilenceAll,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("alarm_silence_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VolumeOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr(R.string.alarm_silence))
                        }
                    } else {
                        // Batch controls for combined multi-medicine alarm
                        Button(
                            onClick = onMarkAllTaken,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("alarm_mark_all_taken_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = statusColors.takenButtonIcon,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr(R.string.alarm_mark_all_taken),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = onSnoozeAll,
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("alarm_snooze_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Snooze,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr(R.string.alarm_snooze_all))
                            }

                            OutlinedButton(
                                onClick = onSilenceAll,
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("alarm_silence_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VolumeOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr(R.string.alarm_silence))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmChecklistItemCard(
    alarm: ActiveAlarmState,
    onTaken: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit
) {
    val statusColors = LocalMedSureStatusColors.current

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_checklist_item_${alarm.occurrenceId}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = alarm.medicineName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (alarm.dosage.isNotBlank()) {
                        Text(
                            text = alarm.dosage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (alarm.instructions.isNotBlank()) {
                        Text(
                            text = alarm.instructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (alarm.scheduledTimeText.isNotBlank()) {
                    Text(
                        text = alarm.scheduledTimeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onTaken,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("alarm_item_taken_${alarm.occurrenceId}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = statusColors.takenButtonIcon,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tr(R.string.action_taken),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                FilledTonalButton(
                    onClick = onSnooze,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("alarm_item_snooze_${alarm.occurrenceId}")
                ) {
                    Text(
                        text = tr(R.string.action_snooze),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onSkip,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .height(48.dp)
                        .testTag("alarm_item_skip_${alarm.occurrenceId}")
                ) {
                    Text(
                        text = tr(R.string.action_skip),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmVolumeMutedBanner() {
    val screenContext = LocalContext.current
    val audioManager = remember(screenContext) {
        screenContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var isAlarmMuted by remember {
        mutableStateOf(
            (audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1) == 0
        )
    }
    if (isAlarmMuted) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = tr(R.string.alarm_volume_muted_warning),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                TextButton(
                    onClick = {
                        audioManager?.adjustStreamVolume(
                            AudioManager.STREAM_ALARM,
                            AudioManager.ADJUST_RAISE,
                            AudioManager.FLAG_SHOW_UI
                        )
                        isAlarmMuted =
                            (audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1) == 0
                    }
                ) {
                    Text(tr(R.string.alarm_volume_turn_up))
                }
            }
        }
    }
}
