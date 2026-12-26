package com.iremindme.app.presentation.screen.spaces.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.presentation.components.status_scaffold.LocalStatusController
import com.iremindme.app.presentation.components.status_scaffold.warning
import com.iremindme.app.presentation.screen.messages.components.MessageSchedulingDialogs
import com.iremindme.app.presentation.screen.messages.components.VoiceRecordingIndicator
import com.iremindme.app.presentation.screen.messages.utils.rememberRecordAudioPermissionHandler
import com.iremindme.app.presentation.state.spaces.QuickCaptureSheetState
import com.iremindme.app.presentation.status.SchedulingStage
import com.iremindme.app.presentation.theme.Spacing
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCaptureSheet(
    sheetState: QuickCaptureSheetState,
    spaces: List<SpaceModel>,
    onSelectSpace: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onPriorityChange: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onSetReminder: (Long?) -> Unit,
    onImportAttachments: (List<Uri>, String?) -> Unit,
    onCancelImport: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onToggleVoicePlayback: (String) -> Unit,
    onOpenCamera: () -> Unit,
    onPreviewImage: (String) -> Unit = {},
    onExpandToNoteEditor: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val statusController = LocalStatusController.current
    val dateFormatter = LocalDateFormatter.current
    val modalSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showMetadata by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("") }
    var showReminderChoices by remember { mutableStateOf(false) }
    var schedulingStage by remember { mutableStateOf(SchedulingStage.Hidden) }
    var pendingReminderAt by remember { mutableStateOf<Long?>(null) }

    val alarmScheduler = remember(context) { AlarmScheduler(context) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingReminderAt
        pendingReminderAt = null
        if (pending != null) {
            onSetReminder(pending)
            if (!granted) {
                statusController.warning("Notification permission denied; reminder saved without alert permission")
            }
        }
    }

    fun applyReminderWithPermissionCheck(triggerAt: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingReminderAt = triggerAt
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onSetReminder(triggerAt)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onOpenCamera()
        } else {
            statusController.warning("Camera permission is needed to take a photo")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportAttachments(uris, null)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportAttachments(uris, null)
        }
    }

    val requestAudioPermission = rememberRecordAudioPermissionHandler(
        statusController = statusController,
        onPermissionGranted = onStartRecording
    )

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

    val canSave = !sheetState.isSaving &&
        (sheetState.text.isNotBlank() || sheetState.title.isNotBlank() || sheetState.stagedAttachments.isNotEmpty())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = modalSheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Quick Capture",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = onExpandToNoteEditor) {
                    Text("Full Note Editor")
                }
            }

            // Target Space Picker
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(spaces, key = { it.id }) { space ->
                    val selected = space.id == sheetState.targetSpaceId
                    val palette = SpaceIconMapper.paletteFor(space.colorToken)
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSpace(space.id) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(SpaceIconMapper.iconResFor(space.icon)),
                                contentDescription = null,
                                tint = if (selected) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = space.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            // Zero-required-fields text capture
            OutlinedTextField(
                value = sheetState.text,
                onValueChange = onTextChange,
                placeholder = { Text("Capture a thought, link, task, or reminder…") },
                minLines = 3,
                maxLines = 7,
                modifier = Modifier.fillMaxWidth()
            )

            // Voice recording active banner
            AnimatedVisibility(visible = sheetState.isRecording) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        val durationText = String.format(
                            Locale.getDefault(),
                            "%02d:%02d",
                            sheetState.recordingSeconds / 60,
                            sheetState.recordingSeconds % 60
                        )
                        VoiceRecordingIndicator(
                            amplitudes = sheetState.recordingAmplitudes,
                            durationText = durationText,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancelRecording) {
                            Text("Cancel")
                        }
                        Button(onClick = onStopRecording) {
                            Text("Attach")
                        }
                    }
                }
            }

            // Attachment import progress
            val importState = sheetState.importState
            if (importState is AttachmentImportState.InProgress) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Importing ${importState.currentIndex}/${importState.totalCount}: ${importState.currentFileName ?: "file"}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onCancelImport) {
                                Text(stringResource(R.string.common_cancel))
                            }
                        }
                        val total = importState.totalBytes
                        if (total != null && total > 0L) {
                            LinearProgressIndicator(
                                progress = { (importState.bytesCopied.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            // Staged attachments
            if (sheetState.stagedAttachments.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(sheetState.stagedAttachments, key = { it.id }) { attachment ->
                        StagedAttachmentChip(
                            attachment = attachment,
                            isPlaying = sheetState.playingVoicePath == attachment.localPath,
                            onTogglePlay = { onToggleVoicePlayback(attachment.localPath) },
                            onPreviewImage = { onPreviewImage(attachment.localPath) },
                            onRemove = { onRemoveAttachment(attachment.id) }
                        )
                    }
                }
            }

            // Optional reminder badge + picker toggle
            if (sheetState.reminderTriggerAt != null) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    InputChip(
                        selected = true,
                        onClick = { showReminderChoices = !showReminderChoices },
                        label = { Text("Remind: ${dateFormatter.formatDateTime(sheetState.reminderTriggerAt)}") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.round_access_alarm_24),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        trailingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.round_close_24),
                                contentDescription = "Clear reminder",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onSetReminder(null) }
                            )
                        }
                    )
                    if (!alarmScheduler.canScheduleExactAlarms()) {
                        Text(
                            text = "Exact alarms are off. Reminders will use battery-friendly delivery.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showReminderChoices) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    quickReminderPresets().forEach { (label, triggerAt) ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                showReminderChoices = false
                                applyReminderWithPermissionCheck(triggerAt)
                            },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = {
                            showReminderChoices = false
                            schedulingStage = SchedulingStage.SelectingDate
                        },
                        label = { Text("Custom…") }
                    )
                }
            }

            // Collapsible optional metadata (title, priority, tags)
            AnimatedVisibility(visible = showMetadata) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(
                        value = sheetState.title,
                        onValueChange = onTitleChange,
                        label = { Text("Optional title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        listOf(
                            ItemPriority.LOW to "Low",
                            ItemPriority.NORMAL to "Normal",
                            ItemPriority.HIGH to "High",
                            ItemPriority.CRITICAL to "Critical"
                        ).forEach { (priority, label) ->
                            FilterChip(
                                selected = sheetState.priority == priority,
                                onClick = { onPriorityChange(priority) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        OutlinedTextField(
                            value = tagInput,
                            onValueChange = { tagInput = it },
                            label = { Text("Add #tag") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (tagInput.isNotBlank()) {
                                        onAddTag(tagInput)
                                        tagInput = ""
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (tagInput.isNotBlank()) {
                                    onAddTag(tagInput)
                                    tagInput = ""
                                }
                            }
                        ) {
                            Text("Add")
                        }
                    }

                    if (sheetState.tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            sheetState.tags.forEach { tag ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRemoveTag(tag) },
                                    label = { Text("#$tag") },
                                    trailingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.round_close_24),
                                            contentDescription = "Remove #$tag",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Capture actions row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            onOpenCamera()
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_add_photo_alternate_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Camera")
                }

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_image_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Gallery")
                }

                OutlinedButton(
                    onClick = { documentPickerLauncher.launch(arrayOf("*/*")) }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_folder_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Files")
                }

                OutlinedButton(
                    onClick = {
                        if (sheetState.isRecording) onStopRecording() else requestAudioPermission()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_keyboard_voice_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (sheetState.isRecording) "Stop" else "Voice")
                }

                OutlinedButton(onClick = { showReminderChoices = !showReminderChoices }) {
                    Icon(
                        painter = painterResource(R.drawable.round_access_alarm_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Remind")
                }

                TextButton(onClick = { showMetadata = !showMetadata }) {
                    Icon(
                        painter = painterResource(R.drawable.round_tag_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (showMetadata) "Hide details" else "Title & Tags")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
                Spacer(Modifier.width(Spacing.sm))
                Button(
                    onClick = onSave,
                    enabled = canSave
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_send_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    Text(if (sheetState.isSaving) "Saving..." else "Save to Space")
                }
            }

            Spacer(Modifier.height(Spacing.sm))
        }
    }

    MessageSchedulingDialogs(
        stage = schedulingStage,
        datePickerState = datePickerState,
        timePickerState = timePickerState,
        onStageChange = { schedulingStage = it },
        onSchedule = { triggerAt -> applyReminderWithPermissionCheck(triggerAt) }
    )
}

@Composable
internal fun StagedAttachmentChip(
    attachment: AttachmentModel,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onRemove: () -> Unit,
    onPreviewImage: (() -> Unit)? = null
) {
    val context = LocalContext.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (attachment.kind) {
                AttachmentKind.IMAGE -> {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(
                                runCatching {
                                    com.iremindme.app.util.AttachmentContentUris.forPath(
                                        context,
                                        attachment.localPath
                                    )
                                }.getOrNull()
                            )
                            .diskCachePolicy(CachePolicy.DISABLED)
                            .build(),
                        contentDescription = attachment.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(MaterialTheme.shapes.small)
                            .then(
                                if (onPreviewImage != null) Modifier.clickable(onClick = onPreviewImage)
                                else Modifier
                            )
                    )
                }
                AttachmentKind.VOICE, AttachmentKind.AUDIO -> {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isPlaying) R.drawable.round_pause_24
                                else R.drawable.round_play_arrow_24
                            ),
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                else -> {
                    Icon(
                        painter = painterResource(
                            when (attachment.kind) {
                                AttachmentKind.VIDEO -> R.drawable.round_videocam_24
                                AttachmentKind.PDF -> R.drawable.round_description_24
                                AttachmentKind.DOCUMENT -> R.drawable.round_docs_24
                                else -> R.drawable.round_folder_24
                            }
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.width(104.dp)) {
                Text(
                    text = attachment.displayName ?: attachment.kind,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = SpaceIconMapper.formatFileSize(attachment.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.round_close_24),
                    contentDescription = "Remove attachment",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

internal fun quickReminderPresets(nowMillis: Long = System.currentTimeMillis()): List<Pair<String, Long>> {
    val zone = ZoneId.systemDefault()
    val nowZdt = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone)
    val inOneHour = nowMillis + 60L * 60L * 1_000L

    val laterTodayTarget = nowZdt.toLocalDate().atTime(LocalTime.of(18, 0)).atZone(zone)
    val laterTodayMillis = if (laterTodayTarget.toInstant().toEpochMilli() > nowMillis + 15 * 60_000L) {
        laterTodayTarget.toInstant().toEpochMilli()
    } else {
        nowMillis + 3L * 60L * 60L * 1_000L
    }

    val tomorrowNineAm = nowZdt.toLocalDate().plusDays(1)
        .atTime(LocalTime.of(9, 0))
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    val nextWeekNineAm = nowZdt.toLocalDate().plusWeeks(1)
        .atTime(LocalTime.of(9, 0))
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    return listOf(
        "In 1 hour" to inOneHour,
        "Later today" to laterTodayMillis,
        "Tomorrow 9 AM" to tomorrowNineAm,
        "Next week" to nextWeekNineAm
    )
}
