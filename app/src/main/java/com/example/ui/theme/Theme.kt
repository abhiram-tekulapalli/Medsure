package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode

@Immutable
data class MedSureStatusColors(
    val takenContainer: Color,
    val onTakenContainer: Color,
    val takenButtonIcon: Color,
    val dueContainer: Color,
    val onDueContainer: Color,
    val snoozedContainer: Color,
    val onSnoozedContainer: Color,
    val skippedContainer: Color,
    val onSkippedContainer: Color,
    val missedContainer: Color,
    val onMissedContainer: Color
)

private val LightStatusColors = MedSureStatusColors(
    takenContainer = StatusTakenBgLight,
    onTakenContainer = StatusTakenFgLight,
    takenButtonIcon = TakenButtonIconLight,
    dueContainer = StatusDueBgLight,
    onDueContainer = StatusDueFgLight,
    snoozedContainer = StatusSnoozedBgLight,
    onSnoozedContainer = StatusSnoozedFgLight,
    skippedContainer = StatusSkippedBgLight,
    onSkippedContainer = StatusSkippedFgLight,
    missedContainer = StatusMissedBgLight,
    onMissedContainer = StatusMissedFgLight
)

private val DarkStatusColors = MedSureStatusColors(
    takenContainer = StatusTakenBgDark,
    onTakenContainer = StatusTakenFgDark,
    takenButtonIcon = TakenButtonIconDark,
    dueContainer = StatusDueBgDark,
    onDueContainer = StatusDueFgDark,
    snoozedContainer = StatusSnoozedBgDark,
    onSnoozedContainer = StatusSnoozedFgDark,
    skippedContainer = StatusSkippedBgDark,
    onSkippedContainer = StatusSkippedFgDark,
    missedContainer = StatusMissedBgDark,
    onMissedContainer = StatusMissedFgDark
)

val LocalMedSureStatusColors = staticCompositionLocalOf { LightStatusColors }

private val MedSureLightColorScheme = lightColorScheme(
    primary = MonoPrimaryLight,
    onPrimary = MonoOnPrimaryLight,
    primaryContainer = MonoPrimaryContainerLight,
    onPrimaryContainer = MonoOnPrimaryContainerLight,
    secondary = MonoSecondaryLight,
    onSecondary = MonoOnSecondaryLight,
    secondaryContainer = MonoSecondaryContainerLight,
    onSecondaryContainer = MonoOnSecondaryContainerLight,
    tertiary = MonoAccentTertiaryLight,
    onTertiary = MonoOnAccentTertiaryLight,
    tertiaryContainer = MonoAccentTertiaryContainerLight,
    onTertiaryContainer = MonoOnAccentTertiaryContainerLight,
    error = MedErrorLight,
    onError = MedOnErrorLight,
    errorContainer = MedErrorContainerLight,
    onErrorContainer = MedOnErrorContainerLight,
    background = MedBackgroundLight,
    onBackground = MedOnBackgroundLight,
    surface = MedSurfaceLight,
    onSurface = MedOnSurfaceLight,
    surfaceVariant = MedSurfaceVariantLight,
    onSurfaceVariant = MedOnSurfaceVariantLight,
    outline = MedOutlineLight,
    outlineVariant = MedOutlineVariantLight,
    surfaceContainerLowest = MedSurfaceContainerLowestLight,
    surfaceContainerLow = MedSurfaceContainerLowLight,
    surfaceContainer = MedSurfaceContainerLight,
    surfaceContainerHigh = MedSurfaceContainerHighLight
)

private val MedSureDarkColorScheme = darkColorScheme(
    primary = MonoPrimaryDark,
    onPrimary = MonoOnPrimaryDark,
    primaryContainer = MonoPrimaryContainerDark,
    onPrimaryContainer = MonoOnPrimaryContainerDark,
    secondary = MonoSecondaryDark,
    onSecondary = MonoOnSecondaryDark,
    secondaryContainer = MonoSecondaryContainerDark,
    onSecondaryContainer = MonoOnSecondaryContainerDark,
    tertiary = MonoAccentTertiaryDark,
    onTertiary = MonoOnAccentTertiaryDark,
    tertiaryContainer = MonoAccentTertiaryContainerDark,
    onTertiaryContainer = MonoOnAccentTertiaryContainerDark,
    error = MedErrorDark,
    onError = MedOnErrorDark,
    errorContainer = MedErrorContainerDark,
    onErrorContainer = MedOnErrorContainerDark,
    background = MedBackgroundDark,
    onBackground = MedOnBackgroundDark,
    surface = MedSurfaceDark,
    onSurface = MedOnSurfaceDark,
    surfaceVariant = MedSurfaceVariantDark,
    onSurfaceVariant = MedOnSurfaceVariantDark,
    outline = MedOutlineDark,
    outlineVariant = MedOutlineVariantDark,
    surfaceContainerLowest = MedSurfaceContainerLowestDark,
    surfaceContainerLow = MedSurfaceContainerLowDark,
    surfaceContainer = MedSurfaceContainerDark,
    surfaceContainerHigh = MedSurfaceContainerHighDark
)

private val MedSureShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MedSureTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val colorScheme = if (darkTheme) MedSureDarkColorScheme else MedSureLightColorScheme
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors
    val typography = remember(language) { medSureTypography(language) }

    CompositionLocalProvider(LocalMedSureStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = MedSureShapes,
            content = content
        )
    }
}
