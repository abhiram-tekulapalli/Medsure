package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.domain.model.DoseStatus
import com.example.domain.model.MedicineForm
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.ui.theme.LocalMedSureStatusColors
import com.example.util.DateTimeFormatting

@Composable
fun MedSureBrandMark(
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.ic_medsure_logo),
        contentDescription = tr(R.string.cd_app_logo),
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
}

fun iconForMedicineForm(form: MedicineForm): ImageVector = when (form) {
    MedicineForm.TABLET -> Icons.Outlined.Medication
    MedicineForm.CAPSULE -> Icons.Outlined.Medication
    MedicineForm.SYRUP -> Icons.Outlined.LocalDrink
    MedicineForm.DROPS -> Icons.Outlined.WaterDrop
    MedicineForm.INJECTION -> Icons.Outlined.Vaccines
    MedicineForm.OTHER -> Icons.Rounded.MedicalServices
}

@Composable
fun DoseStatusBadge(
    status: DoseStatus,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalMedSureStatusColors.current
    val resources = LocalLocalizedResources.current
    val label = DateTimeFormatting.formatDoseStatus(status, resources)

    val (bg, fg, icon) = when (status) {
        DoseStatus.SCHEDULED -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Outlined.Schedule
        )
        DoseStatus.DUE -> Triple(
            statusColors.dueContainer,
            statusColors.onDueContainer,
            Icons.Outlined.NotificationsActive
        )
        DoseStatus.SNOOZED -> Triple(
            statusColors.snoozedContainer,
            statusColors.onSnoozedContainer,
            Icons.Outlined.Snooze
        )
        DoseStatus.TAKEN -> Triple(
            statusColors.takenContainer,
            statusColors.onTakenContainer,
            Icons.Outlined.CheckCircle
        )
        DoseStatus.SKIPPED -> Triple(
            statusColors.skippedContainer,
            statusColors.onSkippedContainer,
            Icons.Outlined.Block
        )
        DoseStatus.MISSED -> Triple(
            statusColors.missedContainer,
            statusColors.onMissedContainer,
            Icons.Outlined.ErrorOutline
        )
    }

    Surface(
        color = bg,
        contentColor = fg,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun PermissionWarningCard(
    title: String,
    body: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalMedSureStatusColors.current
    Card(
        colors = CardDefaults.cardColors(
            containerColor = statusColors.dueContainer.copy(alpha = 0.72f),
            contentColor = statusColors.onDueContainer
        ),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, statusColors.onDueContainer.copy(alpha = 0.22f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(
                onClick = onActionClick,
                border = BorderStroke(1.dp, statusColors.onDueContainer.copy(alpha = 0.5f)),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(
                    text = actionLabel,
                    color = statusColors.onDueContainer
                )
            }
        }
    }
}

@Composable
fun MedSureEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    actionTestTag: String = "empty_state_action",
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.size(72.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.padding(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onActionClick,
                modifier = Modifier.testTag(actionTestTag)
            ) {
                Text(
                    text = actionLabel,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun BilingualLanguageConfirmDialog(
    targetLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val titleRes = when (targetLanguage) {
        AppLanguage.ENGLISH -> R.string.dialog_switch_to_english_title
        AppLanguage.HINDI -> R.string.dialog_switch_to_hindi_title
        AppLanguage.TELUGU -> R.string.dialog_switch_to_telugu_title
    }
    val messageRes = when (targetLanguage) {
        AppLanguage.ENGLISH -> R.string.dialog_switch_to_english_message
        AppLanguage.HINDI -> R.string.dialog_switch_to_hindi_message
        AppLanguage.TELUGU -> R.string.dialog_switch_to_telugu_message
    }
    val cancelRes = when (targetLanguage) {
        AppLanguage.ENGLISH -> R.string.dialog_bilingual_cancel_en
        AppLanguage.HINDI -> R.string.dialog_bilingual_cancel_hi
        AppLanguage.TELUGU -> R.string.dialog_bilingual_cancel_te
    }
    val okRes = when (targetLanguage) {
        AppLanguage.ENGLISH -> R.string.dialog_bilingual_ok_en
        AppLanguage.HINDI -> R.string.dialog_bilingual_ok_hi
        AppLanguage.TELUGU -> R.string.dialog_bilingual_ok_te
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = tr(titleRes),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = tr(messageRes),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("language_confirm_cancel")
            ) {
                Text(tr(cancelRes))
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("language_confirm_ok")
            ) {
                Text(tr(okRes))
            }
        }
    )
}

@Composable
fun MedSureSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}
