package com.iremindme.app.presentation.screen.timeline.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.components.status_scaffold.LocalStatusController
import com.iremindme.app.presentation.components.status_scaffold.warning
import com.iremindme.app.presentation.screen.messages.components.VoiceRecordingIndicator
import com.iremindme.app.presentation.screen.messages.utils.rememberRecordAudioPermissionHandler
import com.iremindme.app.presentation.screen.spaces.components.StagedAttachmentChip
import com.iremindme.app.presentation.state.timeline.SpaceTimelineUiState
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.util.ClipboardPreviewHelper
import com.iremindme.app.util.MentionAndTagParser
import com.iremindme.app.util.NaturalReminderParser
import com.iremindme.app.util.SmartTagSuggester
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickCaptureComposer(
    uiState: SpaceTimelineUiState,
    onTextChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onPriorityChange: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onToggleMetadata: () -> Unit,
    onSetReminder: (Long?) -> Unit,
    onCancelReply: () -> Unit,
    onImportAttachments: (List<Uri>, String?) -> Unit,
    onCancelImport: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onToggleAudioPlayback: (String) -> Unit,
    onSend: () -> Unit,
    onExpandToNoteEditor: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenImagePreview: (String) -> Unit,
    onDismissDraftBanner: () -> Unit,
    onDiscardDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val statusController = LocalStatusController.current
    val dateFormatter = LocalDateFormatter.current

    val textFieldState = rememberTextFieldState(initialText = uiState.composerText)
    val latestComposerText by rememberUpdatedState(uiState.composerText)
    val echoedLocalTexts = remember { ArrayDeque<String>() }
    var showAttachStrip by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("") }
    var dismissedClipHashes by remember { mutableStateOf(emptySet<String>()) }

    val clipboardCandidate = remember(dismissedClipHashes, uiState.composerText) {
        if (uiState.composerText.isNotBlank()) null
        else ClipboardPreviewHelper.readCandidate(context, dismissedClipHashes)
    }
    val suggestedTags = remember(uiState.composerText, uiState.composerTags) {
        SmartTagSuggester.suggest(
            text = uiState.composerText,
            existingTags = uiState.composerTags.toSet()
        )
    }
    val detectedReminder = remember(uiState.composerText, uiState.composerReminderTriggerAt) {
        if (uiState.composerReminderTriggerAt != null) null
        else NaturalReminderParser.parse(uiState.composerText)
    }
    val activeHashtagQuery = remember(uiState.composerText) {
        MentionAndTagParser.activeHashtagQuery(uiState.composerText)
    }
    val hashtagAutocomplete = remember(activeHashtagQuery, suggestedTags) {
        val q = activeHashtagQuery?.lowercase() ?: return@remember emptyList()
        val defaults = listOf("todo", "idea", "receipt", "docs", "work", "personal", "meeting", "link", "urgent")
        (suggestedTags + defaults)
            .distinct()
            .filter { q.isEmpty() || it.startsWith(q) }
            .take(5)
    }
    val activeMentionQuery = remember(uiState.composerText) {
        MentionAndTagParser.activeMentionQuery(uiState.composerText)
    }
    val mentionCandidates = remember(activeMentionQuery, uiState.availableSpaces) {
        val q = activeMentionQuery?.lowercase() ?: return@remember emptyList()
        uiState.availableSpaces
            .filter { q.isEmpty() || it.name.lowercase().contains(q) }
            .take(5)
    }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }.collectLatest { current ->
            if (current != latestComposerText) {
                echoedLocalTexts.addLast(current)
                while (echoedLocalTexts.size > 32) {
                    echoedLocalTexts.removeFirst()
                }
                onTextChange(current)
            }
        }
    }

    LaunchedEffect(uiState.composerText) {
        val echoIndex = echoedLocalTexts.indexOf(uiState.composerText)
        if (echoIndex >= 0) {
            repeat(echoIndex + 1) { echoedLocalTexts.removeFirst() }
        } else if (textFieldState.text.toString() != uiState.composerText) {
            if (uiState.composerText.isEmpty()) {
                textFieldState.clearText()
            } else {
                textFieldState.setTextAndPlaceCursorAtEnd(uiState.composerText)
            }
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
            showAttachStrip = false
            onImportAttachments(uris, null)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            showAttachStrip = false
            onImportAttachments(uris, null)
        }
    }

    val requestAudioPermission = rememberRecordAudioPermissionHandler(
        statusController = statusController,
        onPermissionGranted = onStartRecording
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Clipboard Quick-Capture Banner
            AnimatedVisibility(visible = clipboardCandidate != null) {
                clipboardCandidate?.let { snippet ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.md, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (snippet.isUrl) "Paste saved link?" else "Paste copied snippet?",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = snippet.text.replace('\n', ' ').take(64),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1
                                )
                            }
                            Row {
                                TextButton(onClick = {
                                    dismissedClipHashes = dismissedClipHashes + snippet.hash
                                    textFieldState.setTextAndPlaceCursorAtEnd(snippet.text)
                                    onTextChange(snippet.text)
                                }) {
                                    Text("Paste")
                                }
                                TextButton(onClick = {
                                    dismissedClipHashes = dismissedClipHashes + snippet.hash
                                }) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }

            // Instant Offline Natural-Language Reminder Chip
            AnimatedVisibility(visible = detectedReminder != null) {
                detectedReminder?.let { suggestion ->
                    Surface(
                        onClick = { onSetReminder(suggestion.triggerAtMillis) },
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(horizontal = Spacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_access_alarm_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${suggestion.label} (tap to set)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Live #tag Autocomplete Pills
            AnimatedVisibility(visible = activeHashtagQuery != null && hashtagAutocomplete.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    hashtagAutocomplete.forEach { tag ->
                        Surface(
                            onClick = {
                                val updated = uiState.composerText.replace(
                                    Regex("""(?:^|\s)#[A-Za-z0-9_-]*$""")
                                ) { match ->
                                    val lead = if (match.value.startsWith("#")) "" else match.value.first().toString()
                                    "$lead#$tag "
                                }
                                textFieldState.setTextAndPlaceCursorAtEnd(updated)
                                onTextChange(updated)
                                onAddTag(tag)
                            },
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Live @space Autocomplete & New-Space Creation Pills
            AnimatedVisibility(visible = activeMentionQuery != null) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    mentionCandidates.forEach { space ->
                        Surface(
                            onClick = {
                                val updated = MentionAndTagParser.replaceTrailingMention(
                                    uiState.composerText,
                                    space.name
                                )
                                textFieldState.setTextAndPlaceCursorAtEnd(updated)
                                onTextChange(updated)
                            },
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "@${space.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    val typed = activeMentionQuery.orEmpty().trim()
                    if (typed.isNotEmpty() && mentionCandidates.none { it.name.equals(typed, ignoreCase = true) }) {
                        val newDisplay = MentionAndTagParser.displayNameFromMention(typed)
                        Surface(
                            onClick = {
                                val updated = MentionAndTagParser.replaceTrailingMention(
                                    uiState.composerText,
                                    newDisplay
                                )
                                textFieldState.setTextAndPlaceCursorAtEnd(updated)
                                onTextChange(updated)
                            },
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "+ Create @$newDisplay",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Smart Offline Auto-Tag Suggestions
            AnimatedVisibility(visible = suggestedTags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    suggestedTags.forEach { tag ->
                        Surface(
                            onClick = { onAddTag(tag) },
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "+ #$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Draft restored banner
            AnimatedVisibility(visible = uiState.restoredDraftBanner) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Draft restored",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row {
                            TextButton(onClick = onDiscardDraft) {
                                Text("Discard", color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = onDismissDraftBanner) {
                                Text("Keep")
                            }
                        }
                    }
                }
            }

            // Reply header
            AnimatedVisibility(visible = uiState.replyToItem != null) {
                uiState.replyToItem?.let { reply ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.md, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_reply_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(Spacing.sm))
                            Text(
                                text = reply.title?.takeIf { it.isNotBlank() }
                                    ?: reply.previewText.ifBlank { reply.itemType },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onCancelReply,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.round_close_24),
                                    contentDescription = "Cancel reply",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Import progress bar with Cancel
            val importState = uiState.importState
            if (importState is AttachmentImportState.InProgress) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Importing ${importState.currentIndex}/${importState.totalCount}: ${importState.currentFileName ?: "file"}",
                                style = MaterialTheme.typography.labelSmall,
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

            // Staged attachments strip
            if (uiState.stagedAttachments.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(uiState.stagedAttachments, key = { it.id }) { attachment ->
                        StagedAttachmentChip(
                            attachment = attachment,
                            isPlaying = uiState.playingAudioPath == attachment.localPath,
                            onTogglePlay = { onToggleAudioPlayback(attachment.localPath) },
                            onPreviewImage = { onOpenImagePreview(attachment.localPath) },
                            onRemove = { onRemoveAttachment(attachment.id) }
                        )
                    }
                }
            }

            // Quick reminder pill if set
            if (uiState.composerReminderTriggerAt != null) {
                InputChip(
                    selected = true,
                    onClick = { showReminderDialog = true },
                    label = {
                        Text(
                            text = "Remind: ${dateFormatter.formatDateTime(uiState.composerReminderTriggerAt)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.round_access_alarm_24),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    trailingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.round_close_24),
                            contentDescription = "Clear reminder",
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onSetReminder(null) }
                        )
                    }
                )
            }

            // Collapsible optional metadata (title, priority, tags)
            AnimatedVisibility(visible = uiState.isMetadataExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    OutlinedTextField(
                        value = uiState.composerTitle,
                        onValueChange = onTitleChange,
                        placeholder = { Text("Optional title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ItemPriority.LOW to "Low",
                            ItemPriority.NORMAL to "Normal",
                            ItemPriority.HIGH to "High",
                            ItemPriority.CRITICAL to "Critical"
                        ).forEach { (priority, label) ->
                            FilterChip(
                                selected = uiState.composerPriority == priority,
                                onClick = { onPriorityChange(priority) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        OutlinedTextField(
                            value = tagInput,
                            onValueChange = { tagInput = it },
                            placeholder = { Text("Add #tag") },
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

                    if (uiState.composerTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            uiState.composerTags.forEach { tag ->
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

            // Attachment & capture options bar
            AnimatedVisibility(visible = showAttachStrip && !uiState.isRecording) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xs)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            showAttachStrip = false
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                onOpenCamera()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.round_add_photo_alternate_24),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Camera") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.round_image_24),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Gallery") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { documentPickerLauncher.launch(arrayOf("*/*")) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.round_folder_24),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Files / Audio") }
                    )
                    FilterChip(
                        selected = uiState.isMetadataExpanded,
                        onClick = onToggleMetadata,
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.round_tag_24),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Title & Tags") }
                    )
                }
            }

            // Main input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                if (!uiState.isRecording) {
                    HintTooltip("Attach or add tags") {
                        IconButton(
                            onClick = { showAttachStrip = !showAttachStrip },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (showAttachStrip) R.drawable.round_close_24
                                    else R.drawable.round_add_24
                                ),
                                contentDescription = "Attachments",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onCancelRecording,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_close_24),
                            contentDescription = "Cancel recording",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (uiState.isRecording) {
                        val durationText = String.format(
                            Locale.getDefault(),
                            "%02d:%02d",
                            uiState.recordingSeconds / 60,
                            uiState.recordingSeconds % 60
                        )
                        VoiceRecordingIndicator(
                            amplitudes = uiState.recordingAmplitudes,
                            durationText = durationText,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        BasicTextField(
                            state = textFieldState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onKeyEvent {
                                    if (it.key == Key.Enter && it.isCtrlPressed) {
                                        onSend()
                                        true
                                    } else {
                                        false
                                    }
                                },
                            lineLimits = if (uiState.sendWithEnter) {
                                TextFieldLineLimits.SingleLine
                            } else {
                                TextFieldLineLimits.MultiLine(1, 6)
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textDirection = TextDirection.Content
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                imeAction = if (uiState.sendWithEnter) ImeAction.Send else ImeAction.Default,
                                keyboardType = KeyboardType.Text
                            ),
                            onKeyboardAction = { onSend() },
                            decorator = { innerTextField ->
                                if (textFieldState.text.isEmpty()) {
                                    Text(
                                        text = "Quick capture…",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                                innerTextField()
                            }
                        )
                    }
                }

                if (!uiState.isRecording) {
                    HintTooltip("Expand to Full Note Editor") {
                        IconButton(
                            onClick = onExpandToNoteEditor,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_docs_24),
                                contentDescription = "Expand to Note Editor",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    HintTooltip("Quick reminder") {
                        IconButton(
                            onClick = { showReminderDialog = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_access_alarm_24),
                                contentDescription = "Quick reminder",
                                tint = if (uiState.composerReminderTriggerAt != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (uiState.isRecording) {
                    IconButton(
                        onClick = onStopRecording,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_check_24),
                            contentDescription = "Attach voice recording",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                } else if (uiState.canSendQuickCapture) {
                    IconButton(
                        onClick = onSend,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_send_24),
                            contentDescription = stringResource(R.string.common_send),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                } else {
                    HintTooltip("Record voice note") {
                        IconButton(
                            onClick = requestAudioPermission,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_keyboard_voice_24),
                                contentDescription = "Record voice note",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showReminderDialog) {
        QuickReminderPickerDialog(
            currentTriggerAt = uiState.composerReminderTriggerAt,
            onSetReminder = { triggerAt ->
                showReminderDialog = false
                onSetReminder(triggerAt)
            },
            onDismiss = { showReminderDialog = false }
        )
    }
}
