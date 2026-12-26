package com.iremindme.app.presentation.screen.spaces.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.iremindme.app.R
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.model.SpaceReminderFrequency
import com.iremindme.app.presentation.state.spaces.SpaceEditorDialogState
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceEditorDialog(
    state: SpaceEditorDialogState,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onIconSelect: (String) -> Unit,
    onColorSelect: (String) -> Unit,
    onBiometricLockChange: (Boolean) -> Unit = {},
    onReminderDefaultChange: (SpaceReminderDefault) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val isEditing = state.editingSpaceId != null
    val haptics = LocalAppHaptics.current
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "Edit Space" else "Create Space",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.space_editor_name_label)) },
                    singleLine = true,
                    isError = state.nameError != null,
                    supportingText = state.nameError?.let { error -> { Text(error) } },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = state.description,
                    onValueChange = onDescriptionChange,
                    label = { Text(stringResource(R.string.space_editor_description_label)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Icon",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(SpaceIconMapper.availableIcons, key = { it.key }) { option ->
                        val selected = option.key == state.icon
                        val palette = SpaceIconMapper.paletteFor(state.colorToken)
                        Surface(
                            onClick = { onIconSelect(option.key) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) palette.container else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(1.5.dp, palette.accent) else null
                        ) {
                            Box(
                                modifier = Modifier.size(44.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(option.iconRes),
                                    contentDescription = option.label,
                                    tint = if (selected) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(SpaceIconMapper.availableColors, key = { it.token }) { option ->
                        val selected = option.token == state.colorToken
                        val palette = SpaceIconMapper.paletteFor(option.token)
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else palette.accent,
                                    shape = CircleShape
                                )
                                .clickable { onColorSelect(option.token) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    painter = painterResource(R.drawable.round_check_24),
                                    contentDescription = option.label,
                                    tint = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                ReminderDefaultSection(
                    reminderDefault = state.reminderDefault,
                    onReminderDefaultChange = onReminderDefaultChange,
                    onPickTimeClick = { showTimePicker = true }
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.performToggle()
                                onBiometricLockChange(!state.isBiometricLocked)
                            }
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_lock_24),
                            contentDescription = null,
                            tint = if (state.isBiometricLocked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Biometric lock",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Require unlock to open this space",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.isBiometricLocked,
                            onCheckedChange = { enabled ->
                                haptics.performToggle()
                                onBiometricLockChange(enabled)
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = !state.isSaving
            ) {
                Text(if (state.isSaving) "Saving..." else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )

    if (showTimePicker) {
        SpaceReminderTimePickerDialog(
            initialHour = state.reminderDefault.hourOfDay,
            initialMinute = state.reminderDefault.minute,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                showTimePicker = false
                onReminderDefaultChange(
                    state.reminderDefault.copy(hourOfDay = hour, minute = minute)
                )
            }
        )
    }
}

@Composable
fun SpaceReminderDefaultsDialog(
    spaceName: String,
    initialDefault: SpaceReminderDefault,
    onDismiss: () -> Unit,
    onSave: (SpaceReminderDefault) -> Unit
) {
    var draft by remember(initialDefault) { mutableStateOf(initialDefault) }
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Reminder defaults · $spaceName",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            ReminderDefaultSection(
                reminderDefault = draft,
                onReminderDefaultChange = { draft = it },
                onPickTimeClick = { showTimePicker = true }
            )
        },
        confirmButton = {
            Button(onClick = { onSave(draft) }) {
                Text(stringResource(R.string.space_editor_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )

    if (showTimePicker) {
        SpaceReminderTimePickerDialog(
            initialHour = draft.hourOfDay,
            initialMinute = draft.minute,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                showTimePicker = false
                draft = draft.copy(hourOfDay = hour, minute = minute)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderDefaultSection(
    reminderDefault: SpaceReminderDefault,
    onReminderDefaultChange: (SpaceReminderDefault) -> Unit,
    onPickTimeClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = "Default review reminder",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            listOf(
                SpaceReminderFrequency.NONE to "Off",
                SpaceReminderFrequency.DAILY to "Daily",
                SpaceReminderFrequency.WEEKLY to "Weekly",
                SpaceReminderFrequency.CUSTOM_DAYS to "Custom days"
            ).forEach { (freq, label) ->
                FilterChip(
                    selected = reminderDefault.frequency == freq,
                    onClick = {
                        onReminderDefaultChange(reminderDefault.copy(frequency = freq))
                    },
                    label = { Text(label) }
                )
            }
        }

        if (reminderDefault.frequency == SpaceReminderFrequency.CUSTOM_DAYS) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = "Every",
                    style = MaterialTheme.typography.bodyMedium
                )
                IconButton(
                    onClick = {
                        val next = (reminderDefault.intervalDays - 1).coerceAtLeast(1)
                        onReminderDefaultChange(reminderDefault.copy(intervalDays = next))
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Text("-", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "${reminderDefault.intervalDays} day(s)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                IconButton(
                    onClick = {
                        val next = (reminderDefault.intervalDays + 1).coerceAtMost(365)
                        onReminderDefaultChange(reminderDefault.copy(intervalDays = next))
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Text("+", style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        if (reminderDefault.frequency != SpaceReminderFrequency.NONE) {
            val formattedTime = String.format(
                Locale.getDefault(),
                "%02d:%02d",
                reminderDefault.hourOfDay,
                reminderDefault.minute
            )
            OutlinedButton(
                onClick = onPickTimeClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(R.drawable.round_access_alarm_24),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(stringResource(R.string.space_editor_preferred_time, formattedTime))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpaceReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(Spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TimePicker(state = timePickerState)
                Spacer(Modifier.height(Spacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    TextButton(onClick = { onConfirm(timePickerState.hour, timePickerState.minute) }) {
                        Text(stringResource(R.string.common_ok))
                    }
                }
            }
        }
    }
}
