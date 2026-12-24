package com.iremindme.app.presentation.screen.timeline.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.presentation.components.status_scaffold.LocalStatusController
import com.iremindme.app.presentation.components.status_scaffold.warning
import com.iremindme.app.presentation.screen.messages.components.MessageSchedulingDialogs
import com.iremindme.app.presentation.screen.spaces.components.quickReminderPresets
import com.iremindme.app.presentation.status.SchedulingStage
import com.iremindme.app.presentation.theme.Spacing
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineItemContextSheet(
    item: InformationItemModel,
    onDismiss: () -> Unit,
    onOpenEditor: () -> Unit,
    onReply: () -> Unit,
    onMoveToSpace: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSetReminder: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
        ) {
            val previewTitle = item.title?.takeIf { it.isNotBlank() }
                ?: item.previewText.ifBlank { item.itemType }
            Text(
                text = previewTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = Spacing.sm)
            )

            HorizontalDivider(modifier = Modifier.padding(bottom = Spacing.xs))

            ContextActionRow(
                iconRes = R.drawable.round_edit_24,
                label = "Edit / Open in Note Editor",
                onClick = onOpenEditor
            )
            ContextActionRow(
                iconRes = R.drawable.round_reply_24,
                label = "Reply",
                onClick = onReply
            )
            ContextActionRow(
                iconRes = R.drawable.round_folder_24,
                label = "Move to Space",
                onClick = onMoveToSpace
            )
            ContextActionRow(
                iconRes = if (item.isPinned) R.drawable.round_keep_off_24 else R.drawable.round_push_pin_24,
                label = if (item.isPinned) "Unpin" else "Pin to top",
                onClick = onTogglePin
            )
            ContextActionRow(
                iconRes = R.drawable.round_star_24,
                label = if (item.isFavorite) "Remove favorite" else "Favorite",
                onClick = onToggleFavorite
            )
            ContextActionRow(
                iconRes = R.drawable.round_content_copy_24,
                label = "Copy text",
                onClick = onCopy
            )
            ContextActionRow(
                iconRes = R.drawable.round_share_24,
                label = "Share / WhatsApp / SMS",
                onClick = onShare
            )
            ContextActionRow(
                iconRes = R.drawable.round_access_alarm_24,
                label = "Set quick reminder",
                onClick = onSetReminder
            )
            ContextActionRow(
                iconRes = R.drawable.round_select_all_24,
                label = "Select",
                onClick = onSelect
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.xs))

            ContextActionRow(
                iconRes = R.drawable.round_delete_24,
                label = "Delete",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete
            )

            Spacer(Modifier.height(Spacing.md))
        }
    }
}

@Composable
private fun ContextActionRow(
    @DrawableRes iconRes: Int,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickReminderPickerDialog(
    currentTriggerAt: Long?,
    onSetReminder: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val statusController = LocalStatusController.current
    val dateFormatter = LocalDateFormatter.current
    val alarmScheduler = remember(context) { AlarmScheduler(context) }

    var schedulingStage by remember { mutableStateOf(SchedulingStage.Hidden) }
    var pendingTriggerAt by remember { mutableStateOf<Long?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingTriggerAt
        pendingTriggerAt = null
        if (pending != null) {
            onSetReminder(pending)
            if (!granted) {
                statusController.warning("Notification permission denied; reminder saved without alert permission")
            }
        }
    }

    fun confirmReminder(triggerAt: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingTriggerAt = triggerAt
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onSetReminder(triggerAt)
        }
    }

    val datePickerState = rememberDatePickerState(
        selectableDates = remember {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val today = LocalDate.now(ZoneId.systemDefault())
                    val todayUtc = today.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
                    return utcTimeMillis >= todayUtc
                }
            }
        }
    )
    val calendar = remember { Calendar.getInstance() }
    val timePickerState = rememberTimePickerState(
        initialHour = calendar.get(Calendar.HOUR_OF_DAY),
        initialMinute = calendar.get(Calendar.MINUTE)
    )

    if (schedulingStage == SchedulingStage.Hidden) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.round_access_alarm_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Quick Reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (currentTriggerAt != null) {
                        Text(
                            text = "Currently set for ${dateFormatter.formatDateTime(currentTriggerAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        quickReminderPresets().forEach { (label, triggerAt) ->
                            FilterChip(
                                selected = false,
                                onClick = { confirmReminder(triggerAt) },
                                label = { Text(label) }
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { schedulingStage = SchedulingStage.SelectingDate },
                            label = { Text("Custom date & time…") }
                        )
                    }

                    if (!alarmScheduler.canScheduleExactAlarms()) {
                        Text(
                            text = "Exact alarm permission is not enabled — reminders will use battery-friendly inexact delivery.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            },
            confirmButton = {
                if (currentTriggerAt != null) {
                    TextButton(onClick = { onSetReminder(null) }) {
                        Text("Clear reminder", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    MessageSchedulingDialogs(
        stage = schedulingStage,
        datePickerState = datePickerState,
        timePickerState = timePickerState,
        onStageChange = { schedulingStage = it },
        onSchedule = { triggerAt -> confirmReminder(triggerAt) }
    )
}

@Composable
fun DeleteTimelineItemsDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.round_delete_sweep_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(if (count == 1) "Delete item?" else "Delete $count items?") },
        text = {
            Text("You can undo this action immediately from the status banner.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(R.string.common_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
fun PinnedItemsListDialog(
    pinnedItems: List<InformationItemModel>,
    onSelectItem: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormatter = LocalDateFormatter.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pinned Items (${pinnedItems.size})") },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(pinnedItems, key = { it.id }) { item ->
                    Surface(
                        onClick = { onSelectItem(item.id) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = item.title?.takeIf { it.isNotBlank() }
                                    ?: item.previewText.ifBlank { item.itemType },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = dateFormatter.formatDateTime(item.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        }
    )
}
