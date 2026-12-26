package com.iremindme.app.presentation.screen.timeline.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.LocalReducedMotion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.domain.markdown.MarkdownFormatter
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.presentation.screen.messages.components.LinkPreviewCard
import com.iremindme.app.presentation.screen.messages.components.SmartText
import com.iremindme.app.presentation.screen.messages.components.StaggeredImageGrid
import com.iremindme.app.presentation.screen.messages.components.VoiceMessageBubbleContent
import com.iremindme.app.presentation.screen.spaces.components.SpaceIconMapper
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.util.AttachmentThumbnailGenerator
import com.iremindme.app.util.AttachmentContentUris
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import java.io.File
import com.iremindme.app.util.MentionAndTagParser
import com.iremindme.app.util.getFirstLinkOrNull
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TimelineItemCard(
    item: InformationItemModel,
    replyToItem: InformationItemModel?,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isBlinking: Boolean,
    searchQuery: String,
    playingAudioPath: String?,
    audioPlaybackProgress: Float,
    audioPlaybackSpeed: Float = 1.0f,
    reactions: List<String> = emptyList(),
    hapticFeedbackEnabled: Boolean,
    externalLinkWarningEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onReplyPreviewClick: (String) -> Unit,
    onOpenNoteEditor: () -> Unit,
    onOpenImagePreview: (String) -> Unit,
    onOpenAttachment: (AttachmentModel) -> Unit,
    onToggleAudioPlayback: (String) -> Unit,
    onCycleAudioSpeed: (() -> Unit)? = null,
    onSeekAudioToFraction: ((String, Float) -> Unit)? = null,
    onToggleReaction: (String) -> Unit = {},
    onToggleChecklistItem: (Int) -> Unit,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val appHaptics = LocalAppHaptics.current
    val reducedMotion = LocalReducedMotion.current
    val dateFormatter = LocalDateFormatter.current

    val scale = remember { Animatable(1f) }
    val blinkAlpha = remember { Animatable(0f) }

    LaunchedEffect(isBlinking, reducedMotion) {
        if (isBlinking && !reducedMotion) {
            repeat(2) {
                launch {
                    scale.animateTo(1.03f, tween(160))
                    scale.animateTo(1f, tween(260))
                }
                blinkAlpha.animateTo(1f, tween(160))
                blinkAlpha.animateTo(0f, tween(260))
            }
        } else if (isBlinking) {
            blinkAlpha.snapTo(0.8f)
        } else {
            scale.snapTo(1f)
            blinkAlpha.snapTo(0f)
        }
    }

    val isNoteOrChecklist = item.itemType == ItemType.NOTE || item.itemType == ItemType.CHECKLIST
    val baseContainerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isNoteOrChecklist -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val containerColor = if (blinkAlpha.value > 0.02f) {
        androidx.compose.ui.graphics.lerp(
            baseContainerColor,
            MaterialTheme.colorScheme.primaryContainer,
            blinkAlpha.value * 0.55f
        )
    } else {
        baseContainerColor
    }
    val borderStroke = when {
        isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        blinkAlpha.value > 0.05f -> BorderStroke(
            2.dp,
            MaterialTheme.colorScheme.tertiary.copy(alpha = blinkAlpha.value)
        )
        isNoteOrChecklist -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        else -> null
    }

    val imageAttachments = remember(item.attachments) {
        item.attachments.filter { it.kind == AttachmentKind.IMAGE }
    }
    val voiceAttachments = remember(item.attachments) {
        item.attachments.filter { it.kind == AttachmentKind.VOICE || it.kind == AttachmentKind.AUDIO }
    }
    val fileAttachments = remember(item.attachments) {
        item.attachments.filter {
            it.kind != AttachmentKind.IMAGE &&
                it.kind != AttachmentKind.VOICE &&
                it.kind != AttachmentKind.AUDIO
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 160.dp, max = 340.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .clip(MaterialTheme.shapes.large)
                .combinedClickable(
                    onClick = {
                        if (isSelectionMode) {
                            onClick()
                        } else if (isNoteOrChecklist) {
                            onOpenNoteEditor()
                        } else {
                            onClick()
                        }
                    },
                    onLongClick = {
                        if (hapticFeedbackEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onLongClick()
                    }
                ),
            shape = MaterialTheme.shapes.large,
            color = containerColor,
            border = borderStroke,
            tonalElevation = if (isNoteOrChecklist) 2.dp else 0.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                if (replyToItem != null) {
                    Surface(
                        onClick = { onReplyPreviewClick(replyToItem.id) },
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .size(width = 3.dp, height = 24.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                            )
                            Text(
                                text = replyToItem.title?.takeIf { it.isNotBlank() }
                                    ?: replyToItem.previewText.ifBlank { replyToItem.itemType },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Metadata indicators row (priority, pin, favorite, reminder)
                val showHeaderRow = item.priority != ItemPriority.NORMAL ||
                    item.isPinned ||
                    item.isFavorite ||
                    item.reminderPolicy?.isEnabled == true ||
                    isSelectionMode

                if (showHeaderRow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSelectionMode) {
                            Icon(
                                painter = painterResource(
                                    if (isSelected) R.drawable.round_check_24
                                    else R.drawable.round_select_all_24
                                ),
                                contentDescription = if (isSelected) "Selected" else "Not selected",
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        if (item.priority != ItemPriority.NORMAL) {
                            PriorityPill(priority = item.priority)
                        }

                        item.reminderPolicy?.takeIf { it.isEnabled }?.let { policy ->
                            val nextTrigger = policy.nextTriggerAt ?: return@let
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.round_access_alarm_24),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = dateFormatter.formatDateTime(nextTrigger),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        if (item.isFavorite) {
                            Icon(
                                painter = painterResource(R.drawable.round_star_24),
                                contentDescription = "Favorite",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        if (item.isPinned) {
                            Icon(
                                painter = painterResource(R.drawable.round_push_pin_24),
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Content by item type
                if (isNoteOrChecklist) {
                    if (!item.title.isNullOrBlank()) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (item.checklist.isNotEmpty()) {
                        val completed = item.checklist.count { it.isChecked }
                        val total = item.checklist.size
                        val animatedProgress by animateFloatAsState(
                            targetValue = if (total > 0) completed.toFloat() / total.toFloat() else 0f,
                            animationSpec = if (reducedMotion) {
                                tween(0)
                            } else {
                                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                            },
                            label = "checklistProgress"
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "✓ $completed/$total",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            item.checklist.take(5).forEach { entry ->
                                val entryTextColor by animateColorAsState(
                                    targetValue = if (entry.isChecked) {
                                        MaterialTheme.colorScheme.outline
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    animationSpec = tween(if (reducedMotion) 0 else 180),
                                    label = "checklistItemColor"
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable(enabled = !isSelectionMode) {
                                            appHaptics.performToggle()
                                            onToggleChecklistItem(entry.lineIndex)
                                        }
                                ) {
                                    Checkbox(
                                        checked = entry.isChecked,
                                        onCheckedChange = if (isSelectionMode) null else { _ ->
                                            appHaptics.performToggle()
                                            onToggleChecklistItem(entry.lineIndex)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = entry.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = entryTextColor,
                                        textDecoration = if (entry.isChecked) {
                                            TextDecoration.LineThrough
                                        } else {
                                            TextDecoration.None
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (item.checklist.size > 5) {
                                Text(
                                    text = "+${item.checklist.size - 5} more tasks. Tap to open note.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 6.dp, top = 2.dp)
                                )
                            }
                        }
                    } else {
                        val previewBody = remember(item.bodyMarkdown, item.plainText, item.previewText) {
                            if (item.bodyMarkdown.isNotBlank()) {
                                MarkdownFormatter.buildPreviewSummary(item.bodyMarkdown, maxChars = 280)
                            } else {
                                item.plainText.ifBlank { item.previewText }
                            }
                        }
                        if (previewBody.isNotBlank()) {
                            SmartText(
                                text = previewBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis,
                                highlightQuery = searchQuery.takeIf { it.isNotBlank() },
                                onMentionClicked = onTagClick,
                                externalLinkWarningEnabled = externalLinkWarningEnabled,
                                clickableLink = !isSelectionMode
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.checklist.isNotEmpty()) {
                            val doneCount = item.checklist.count { it.isChecked }
                            val totalCount = item.checklist.size
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "$doneCount/$totalCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LinearProgressIndicator(
                                        progress = { doneCount.toFloat() / totalCount.toFloat() },
                                        modifier = Modifier.width(36.dp)
                                    )
                                }
                            }
                        }
                        if (item.wordCount > 0) {
                            Text(
                                text = "${item.wordCount} words",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        if (item.attachments.isNotEmpty()) {
                            Text(
                                text = "• ${item.attachments.size} attachment(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                } else {
                    if (!item.title.isNullOrBlank()) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    val bodyText = item.plainText.ifBlank { item.previewText }
                    if (bodyText.isNotBlank()) {
                        SmartText(
                            text = bodyText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            highlightQuery = searchQuery.takeIf { it.isNotBlank() },
                            onMentionClicked = onTagClick,
                            externalLinkWarningEnabled = externalLinkWarningEnabled,
                            clickableLink = !isSelectionMode
                        )

                        val linkUrl = remember(bodyText) { bodyText.getFirstLinkOrNull() }
                        if (linkUrl != null && (item.itemType == ItemType.LINK || item.itemType == ItemType.TEXT)) {
                            LinkPreviewCard(
                                url = linkUrl,
                                externalLinkWarningEnabled = externalLinkWarningEnabled
                            )
                        }
                    }
                }

                // Image attachments grid
                if (imageAttachments.isNotEmpty()) {
                    StaggeredImageGrid(
                        images = imageAttachments.map { it.localPath },
                        onImageClick = { path ->
                            if (!isSelectionMode) onOpenImagePreview(path) else onClick()
                        },
                        onImageLongClick = { onLongClick() },
                        hapticFeedbackEnabled = hapticFeedbackEnabled
                    )
                }

                // Voice / Audio attachments
                voiceAttachments.forEach { audioAttachment ->
                    val isPlaying = playingAudioPath == audioAttachment.localPath
                    val waveform = remember(audioAttachment.id, audioAttachment.waveform) {
                        if (audioAttachment.waveform.isNotEmpty()) {
                            audioAttachment.waveform.toPersistentList()
                        } else {
                            List(20) { index ->
                                if (index % 3 == 0) 0.7f else 0.35f
                            }.toPersistentList()
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        VoiceMessageBubbleContent(
                            duration = audioAttachment.durationMs ?: 0L,
                            waveformData = waveform,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            isPlaying = isPlaying,
                            progress = if (isPlaying) audioPlaybackProgress else 0f,
                            onTogglePlay = { onToggleAudioPlayback(audioAttachment.localPath) },
                            playbackSpeed = audioPlaybackSpeed,
                            onCycleSpeed = onCycleAudioSpeed,
                            onSeekToFraction = onSeekAudioToFraction?.let { callback ->
                                { fraction -> callback(audioAttachment.localPath, fraction) }
                            }
                        )
                    }
                }

                // Document / Video / PDF / File attachments
                fileAttachments.forEach { fileAttachment ->
                    FileAttachmentRow(
                        attachment = fileAttachment,
                        onClick = {
                            if (!isSelectionMode) onOpenAttachment(fileAttachment) else onClick()
                        }
                    )
                }

                // Cross-space @mention link chips
                val mentions = remember(item.plainText, item.bodyMarkdown, item.previewText) {
                    val combined = listOf(item.plainText, item.bodyMarkdown, item.previewText)
                        .firstOrNull { it.isNotBlank() }.orEmpty()
                    MentionAndTagParser.extractSpaceMentions(combined)
                }
                if (mentions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        mentions.forEach { mention ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "↗ @$mention",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // Tag chips
                if (item.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item.tags.forEach { tag ->
                            Surface(
                                onClick = { if (!isSelectionMode) onTagClick(tag.name) },
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "#${tag.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Emoji / status reaction pills
                if (!isSelectionMode) {
                    var showReactionPicker by remember(item.id) { mutableStateOf(false) }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.animateContentSize()
                    ) {
                        reactions.forEach { key ->
                            val option = com.iremindme.app.common.pref.ItemReactionsStore.optionFor(key)
                                ?: return@forEach
                            Surface(
                                onClick = {
                                    appHaptics.performSelection()
                                    onToggleReaction(key)
                                },
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = androidx.compose.foundation.shape.CircleShape
                            ) {
                                Text(
                                    text = "${option.emoji} ${option.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (showReactionPicker) {
                            com.iremindme.app.common.pref.ItemReactionsStore.presets
                                .filter { it.key !in reactions }
                                .forEach { option ->
                                    Surface(
                                        onClick = {
                                            appHaptics.performSelection()
                                            onToggleReaction(option.key)
                                            showReactionPicker = false
                                        },
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = androidx.compose.foundation.shape.CircleShape
                                    ) {
                                        Text(
                                            text = option.emoji,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                        }

                        Surface(
                            onClick = {
                                appHaptics.performSelection()
                                showReactionPicker = !showReactionPicker
                            },
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = androidx.compose.foundation.shape.CircleShape
                        ) {
                            Text(
                                text = if (showReactionPicker) "×" else "＋",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Footer timestamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.editedAt != null) {
                        Text(
                            text = "edited · ",
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Text(
                        text = dateFormatter.formatMessageTime(item.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun PriorityPill(priority: String) {
    val (bg, fg, label) = when (priority) {
        ItemPriority.CRITICAL -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            "Critical"
        )
        ItemPriority.HIGH -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            "High"
        )
        ItemPriority.LOW -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Low"
        )
        else -> return
    }
    Surface(
        color = bg,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun FileAttachmentRow(
    attachment: AttachmentModel,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var thumbnailFile by remember(attachment.id, attachment.localPath) { mutableStateOf<File?>(null) }

    LaunchedEffect(attachment.id, attachment.kind, attachment.localPath) {
        if (attachment.kind == AttachmentKind.PDF || attachment.kind == AttachmentKind.VIDEO) {
            thumbnailFile = AttachmentThumbnailGenerator.getOrCreateThumbnail(context, attachment)
        }
    }

    val iconRes = when (attachment.kind) {
        AttachmentKind.VIDEO -> R.drawable.round_videocam_24
        AttachmentKind.PDF -> R.drawable.round_description_24
        AttachmentKind.DOCUMENT -> R.drawable.round_docs_24
        else -> R.drawable.round_folder_24
    }
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            val currentThumbnail = thumbnailFile
            if (currentThumbnail != null) {
                AsyncImage(
                    model = runCatching {
                        ImageRequest.Builder(context)
                            .data(AttachmentContentUris.forFile(context, currentThumbnail))
                            .diskCachePolicy(CachePolicy.DISABLED)
                            .build()
                    }.getOrNull(),
                    contentDescription = attachment.displayName ?: attachment.kind,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(MaterialTheme.shapes.small)
                )
            } else {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.displayName ?: attachment.kind,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(attachment.kind)
                        if (attachment.sizeBytes != null) {
                            append(" · ")
                            append(SpaceIconMapper.formatFileSize(attachment.sizeBytes))
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Icon(
                painter = painterResource(R.drawable.round_visibility_24),
                contentDescription = "Open file",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
