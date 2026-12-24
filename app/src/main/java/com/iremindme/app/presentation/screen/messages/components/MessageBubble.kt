package com.iremindme.app.presentation.screen.messages.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.presentation.model.MessageUiModel
import com.iremindme.app.presentation.screen.components.size_observer.SizeRegistryScope
import com.iremindme.app.presentation.screen.components.size_observer.applyWidth
import com.iremindme.app.presentation.screen.components.size_observer.observeSize
import com.iremindme.app.presentation.screen.messages.LocalAudioPlayer
import com.iremindme.app.util.getFirstLinkOrNull
import java.io.File

@Composable
fun MessageBubble(
    message: MessageUiModel,
    repliedMessage: MessageUiModel?,
    blinkMessageId: MessageId?,
    isTop: Boolean,
    isBottom: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    selectedImagePaths: Set<String> = emptySet(),
    onReplyPreviewClick: () -> Unit,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit = {},
    onLongClick: () -> Unit,
    onToggleImageSelect: (String) -> Unit = {},
    onImageClick: (String) -> Unit = {},
    highlightQuery: String? = null,
    onTagClick: (String) -> Unit = {},
    hapticFeedbackEnabled: Boolean,
    externalLinkWarningEnabled: Boolean = true
) {
    MessageBubbleContent(
        message = message,
        repliedMessage = repliedMessage,
        blinkMessageId = blinkMessageId,
        isTop = isTop,
        isBottom = isBottom,
        selectMode = selectMode,
        isSelected = isSelected,
        selectedImagePaths = selectedImagePaths,
        onReplyPreviewClick = onReplyPreviewClick,
        onClick = onClick,
        onDoubleClick = onDoubleClick,
        onLongClick = onLongClick,
        onToggleImageSelect = onToggleImageSelect,
        onImageClick = onImageClick,
        highlightQuery = highlightQuery,
        onTagClick = onTagClick,
        hapticFeedbackEnabled = hapticFeedbackEnabled,
        externalLinkWarningEnabled = externalLinkWarningEnabled
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleContent(
    message: MessageUiModel,
    repliedMessage: MessageUiModel?,
    blinkMessageId: MessageId?,
    isTop: Boolean,
    isBottom: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    selectedImagePaths: Set<String> = emptySet(),
    onReplyPreviewClick: () -> Unit,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit = {},
    onLongClick: () -> Unit,
    onToggleImageSelect: (String) -> Unit = {},
    onImageClick: (String) -> Unit = {},
    highlightQuery: String? = null,
    onTagClick: (String) -> Unit = {},
    hapticFeedbackEnabled: Boolean,
    externalLinkWarningEnabled: Boolean = true
) {
    var showExtraInfo by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()

    val isBlinking = blinkMessageId == message.id
    val scale = remember { Animatable(1f) }
    val blinkAlpha = remember { Animatable(0f) }

    LaunchedEffect(isBlinking) {
        if (isBlinking) {
            repeat(2) {
                launch { scale.animateTo(1.05f, tween(180)); scale.animateTo(1f, tween(300)) }
                blinkAlpha.animateTo(1f, tween(180))
                blinkAlpha.animateTo(0f, tween(300))
            }
        } else {
            scale.snapTo(1f)
            blinkAlpha.snapTo(0f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (isTop) 4.dp else 1.dp, bottom = if (isBottom) 4.dp else 1.dp),
        horizontalAlignment = Alignment.End
    ) {

        MessageSurface(
            isSelected = isSelected,
            isTop = isTop,
            isBottom = isBottom,
            isReminder = message.isReminder,
            blinkAlpha = blinkAlpha.value,
            scale = scale.value,
            isImageOnly = message.isImageOnly,
            modifier = Modifier
                .wrapContentWidth()
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        if (!selectMode) showExtraInfo = !showExtraInfo
                        onClick()
                    },
                    onDoubleClick = {
                        if (!selectMode) {
                            scope.launch {
                                scale.animateTo(
                                    0.92f,
                                    spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)
                                )
                                scale.animateTo(
                                    1f,
                                    spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium)
                                )
                            }
                            if (hapticFeedbackEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onDoubleClick()
                        }
                    },
                    onLongClick = if (selectMode) null else {
                        {
                            if (hapticFeedbackEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onLongClick()
                        }
                    }
                )
        ) {
            MessageInnerContent(
                message = message,
                repliedMessage = repliedMessage,
                onReplyClick = onReplyPreviewClick,
                showOriginal = showExtraInfo,
                selectMode = selectMode,
                highlightQuery = highlightQuery,
                onTagClick = onTagClick,
                selectedImagePaths = selectedImagePaths,
                onToggleImageSelect = onToggleImageSelect,
                onImageClick = onImageClick,
                hapticFeedbackEnabled = hapticFeedbackEnabled,
                externalLinkWarningEnabled = externalLinkWarningEnabled
            )
        }

        MessageFooter(
            isVisible = showExtraInfo,
            timestamp = message.timestamp,
            editedAt = message.editedAt,
            isReminder = message.isReminder,
            originalTimestamp = message.originalCreationTimestamp,
            targetTimestamp = message.scheduledTimestamp,
            isLocked = message.isLocked
        )
    }
}

@Composable
private fun MessageSurface(
    isSelected: Boolean,
    isTop: Boolean,
    isBottom: Boolean,
    isReminder: Boolean,
    blinkAlpha: Float,
    scale: Float,
    isImageOnly: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val baseColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.primary

    val bubbleColor = if (isReminder && !isSelected) {
        baseColor.copy(alpha = 0.9f)
    } else {
        baseColor
    }

    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = if (isTop) 18.dp else 4.dp,
        bottomEnd = if (isBottom) 18.dp else 4.dp,
        bottomStart = 18.dp
    )

    val border = if (isReminder) {
        BorderStroke(
            width = 1.dp,
            color = contentColorFor(baseColor).copy(alpha = 0.5f)
        )
    } else null

    val horizontalPadding = if (isImageOnly) 4.dp else 12.dp
    val verticalPadding = if (isImageOnly) 4.dp else 8.dp

    Surface(
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        color = bubbleColor,
        shape = shape,
        border = border,
    ) {
        Box {
            Surface(
                color = Color.White.copy(alpha = 0.3f * blinkAlpha),
                modifier = Modifier.matchParentSize()
            ) {}
            Column(
                modifier = Modifier.padding(
                    horizontal = horizontalPadding,
                    vertical = verticalPadding
                )
            ) {
                content()
            }
        }
    }
}

@Composable
private fun MessageInnerContent(
    message: MessageUiModel,
    repliedMessage: MessageUiModel?,
    onReplyClick: () -> Unit,
    showOriginal: Boolean,
    selectMode: Boolean,
    selectedImagePaths: Set<String>,
    onToggleImageSelect: (String) -> Unit,
    onImageClick: (String) -> Unit = {},
    highlightQuery: String? = null,
    onTagClick: (String) -> Unit = {},
    hapticFeedbackEnabled: Boolean,
    externalLinkWarningEnabled: Boolean = true
) {
    val audioPlayer = LocalAudioPlayer.current
    val innerContentId = "message_inner_content"
    val contentColor = contentColorFor(MaterialTheme.colorScheme.primary)

    SizeRegistryScope {
        Column(modifier = Modifier.observeSize(innerContentId)) {
            AnimatedVisibility(
                visible = message.isReminder || message.isPinned,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (message.isReminder) {
                            ReminderTag(contentColor)
                        }
                        AnimatedVisibility(
                            visible = message.isPinned,
                            enter = fadeIn() + scaleIn(
                                initialScale = 0.7f,
                                animationSpec = spring(Spring.DampingRatioMediumBouncy)
                            ),
                            exit = fadeOut() + scaleOut()
                        ) {
                            PinTag(contentColor)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            if (repliedMessage != null) {
                ReplyPreview(
                    modifier = Modifier.applyWidth(innerContentId, minWidth = 150.dp),
                    text = if (repliedMessage.voicePath != null) stringResource(R.string.chat_voice_message)
                    else if (repliedMessage.hasImages) stringResource(R.string.chat_reply_image_preview)
                    else repliedMessage.visibleText,
                    voicePath = repliedMessage.voicePath,
                    onPreviewClick = onReplyClick
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            val images = remember(message) {
                val list = mutableListOf<String>()
                message.mediaPath?.let { list.add(it) }
                message.mediaPaths?.let { list.addAll(it) }
                list
            }

            if (images.isNotEmpty()) {
                StaggeredImageGrid(
                    images = images,
                    selectedImages = selectedImagePaths,
                    isGif = message.mediaType == "image/gif",
                    onImageClick = { imagePath ->
                        if (selectMode) {
                            onToggleImageSelect(imagePath)
                        } else {
                            onImageClick(imagePath)
                        }
                    },
                    onImageLongClick = { imagePath -> onToggleImageSelect(imagePath) },
                    hapticFeedbackEnabled = hapticFeedbackEnabled
                )
                if (message.hasText || message.hasVoice) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            if (message.hasVoice && message.voicePath != null) {
                val isPlayingState by audioPlayer.isPlaying.collectAsStateWithLifecycle()
                val progressState by audioPlayer.progress.collectAsStateWithLifecycle()
                val currentPathState by audioPlayer.currentPath.collectAsStateWithLifecycle()

                val isThisPlaying = isPlayingState && currentPathState == message.voicePath

                Surface(
                    color = if (message.hasText) contentColor.copy(alpha = 0.1f) else Color.Transparent,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    VoiceMessageBubbleContent(
                        duration = message.voiceDuration ?: 0L,
                        waveformData = message.waveformData ?: persistentListOf(),
                        contentColor = contentColor,
                        isPlaying = isThisPlaying,
                        progress = if (isThisPlaying) progressState else 0f,
                        onTogglePlay = {
                            if (isThisPlaying) {
                                audioPlayer.pause()
                            } else {
                                if (currentPathState == message.voicePath) {
                                    audioPlayer.resume()
                                } else {
                                    audioPlayer.playFile(File(message.voicePath))
                                }
                            }
                        }
                    )
                }
            }

            if (message.hasText) {
                if (message.hasVoice) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
                val textContent = @Composable {
                    Column {
                        if (message.editedText != null && showOriginal) {
                            SmartText(
                                text = message.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor.copy(alpha = 0.6f),
                                textDecoration = TextDecoration.LineThrough,
                                highlightQuery = highlightQuery,
                                onMentionClicked = onTagClick,
                                externalLinkWarningEnabled = externalLinkWarningEnabled,
                                clickableLink = !selectMode
                            )
                        }

                        SmartText(
                            text = message.visibleText,
                            color = contentColor,
                            style = MaterialTheme.typography.bodyLarge,
                            highlightQuery = highlightQuery,
                            onMentionClicked = onTagClick,
                            externalLinkWarningEnabled = externalLinkWarningEnabled,
                            clickableLink = !selectMode
                        )
                    }
                }

                if (selectMode) {
                    SelectionContainer {
                        textContent()
                    }
                } else {
                    textContent()
                }

                val firstUrl =
                    remember(message.visibleText) { message.visibleText.getFirstLinkOrNull() }
                if (firstUrl != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinkPreviewCard(
                        url = firstUrl,
                        externalLinkWarningEnabled = externalLinkWarningEnabled,
                        modifier = Modifier.applyWidth(innerContentId, minWidth = 220.dp)
                    )
                }
            }

            if (message.editedText != null) {
                Text(
                    text = stringResource(R.string.chat_status_edited),
                    style = MaterialTheme.typography.labelSmall,
                    fontStyle = FontStyle.Italic,
                    color = contentColor.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
fun StaggeredImageGrid(
    modifier: Modifier = Modifier,
    images: List<String>,
    selectedImages: Set<String> = emptySet(),
    isGif: Boolean = false,
    onImageClick: (String) -> Unit,
    onImageLongClick: (String) -> Unit = {},
    hapticFeedbackEnabled: Boolean
) {
    if (images.isEmpty()) return

    val maxGridWidth = 280.dp
    val spacing = 4.dp
    val gridShape = MaterialTheme.shapes.large

    Box(
        modifier = modifier
            .widthIn(max = maxGridWidth)
            .fillMaxWidth()
            .clip(gridShape)
    ) {
        when (images.size) {
            1 -> {
                GridImage(
                    path = images[0],
                    isSelected = images[0] in selectedImages,
                    isGif = isGif,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 320.dp),
                    onClick = onImageClick,
                    onLongClick = onImageLongClick,
                    contentScale = ContentScale.Crop,
                    hapticFeedbackEnabled = hapticFeedbackEnabled
                )
            }

            2 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    images.take(2).forEach { path ->
                        GridImage(
                            path = path,
                            isSelected = path in selectedImages,
                            isGif = isGif,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.8f),
                            onClick = onImageClick,
                            onLongClick = onImageLongClick,
                            hapticFeedbackEnabled = hapticFeedbackEnabled
                        )
                    }
                }
            }

            3 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    GridImage(
                        path = images[0],
                        isSelected = images[0] in selectedImages,
                        isGif = isGif,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        onClick = onImageClick,
                        onLongClick = onImageLongClick,
                        hapticFeedbackEnabled = hapticFeedbackEnabled
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing)
                    ) {
                        GridImage(
                            path = images[1],
                            isSelected = images[1] in selectedImages,
                            isGif = isGif,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            onClick = onImageClick,
                            onLongClick = onImageLongClick,
                            hapticFeedbackEnabled = hapticFeedbackEnabled
                        )
                        GridImage(
                            path = images[2],
                            isSelected = images[2] in selectedImages,
                            isGif = isGif,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            onClick = onImageClick,
                            onLongClick = onImageLongClick,
                            hapticFeedbackEnabled = hapticFeedbackEnabled
                        )
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                        GridImage(
                            path = images[0],
                            isSelected = images[0] in selectedImages,
                            isGif = isGif,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            onClick = onImageClick,
                            onLongClick = onImageLongClick,
                            hapticFeedbackEnabled = hapticFeedbackEnabled
                        )
                        GridImage(
                            path = images[1],
                            isSelected = images[1] in selectedImages,
                            isGif = isGif,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            onClick = onImageClick,
                            onLongClick = onImageLongClick,
                            hapticFeedbackEnabled = hapticFeedbackEnabled
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                        GridImage(
                            path = images[2],
                            isSelected = images[2] in selectedImages,
                            isGif = isGif,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            onClick = onImageClick,
                            onLongClick = onImageLongClick,
                            hapticFeedbackEnabled = hapticFeedbackEnabled
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            GridImage(
                                path = images[3],
                                isSelected = images[3] in selectedImages,
                                isGif = isGif,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                                onClick = onImageClick,
                                onLongClick = onImageLongClick,
                                hapticFeedbackEnabled = hapticFeedbackEnabled
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridImage(
    modifier: Modifier = Modifier,
    path: String,
    isSelected: Boolean = false,
    isGif: Boolean = false,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit = {},
    contentScale: ContentScale = ContentScale.Crop,
    hapticFeedbackEnabled: Boolean
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    val imageScale by animateFloatAsState(
        targetValue = if (isSelected) 1.1f else 1.0f,
        animationSpec = tween(durationMillis = 300),
        label = "ImageScaleAnimation"
    )

    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(
                onClick = { onClick(path) },
                onLongClick = {
                    if (hapticFeedbackEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onLongClick(path)
                }
            )
    ) {
        AsyncImage(
            modifier = Modifier
                .fillMaxSize()
                .scale(imageScale),
            model = ImageRequest.Builder(context)
                .data(path)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(150)
                .build(),
            contentDescription = null,
            error = painterResource(id = R.drawable.round_broken_image_24),
            contentScale = contentScale,
        )

        if (isSelected) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.fillMaxSize()
            ) {}
        }

        if (isGif) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
                color = Color.Black.copy(alpha = 0.5f),
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.common_gif),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        AnimatedVisibility(
            visible = isSelected,
            enter = fadeIn(animationSpec = tween(100)) + scaleIn(
                initialScale = 0.8f,
                animationSpec = tween(100)
            ),
            exit = fadeOut(animationSpec = tween(100)) + scaleOut(
                targetScale = 0.8f,
                animationSpec = tween(100)
            ),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Surface(
                modifier = Modifier.padding(6.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                tonalElevation = 2.dp
            ) {
                Box(
                    modifier = Modifier.size(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_check_24),
                        contentDescription = stringResource(R.string.common_selected),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderTag(contentColor: Color) {
    Surface(
        color = contentColor.copy(alpha = 0.15f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.round_access_alarm_24),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = contentColor
            )
            Text(
                text = stringResource(R.string.chat_reminder_tag),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun PinTag(contentColor: Color) {
    Surface(
        color = contentColor.copy(alpha = 0.15f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.round_push_pin_24),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = contentColor
            )
            Text(
                text = stringResource(R.string.chat_pinned_tag),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun MessageFooter(
    isVisible: Boolean,
    timestamp: Long,
    editedAt: Long?,
    isReminder: Boolean = false,
    originalTimestamp: Long? = null,
    targetTimestamp: Long? = null,
    isLocked: Boolean = false
) {
    val dateFormatter = LocalDateFormatter.current

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.padding(end = 8.dp, top = 2.dp)
        ) {
            if (isReminder && originalTimestamp != null && targetTimestamp != null) {
                Text(
                    text = stringResource(
                        R.string.chat_reminder_original_time,
                        dateFormatter.formatMessageTime(originalTimestamp)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    text = stringResource(
                        R.string.chat_reminder_target_time,
                        dateFormatter.formatMessageTime(targetTimestamp)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            } else {
                if (editedAt != null) {
                    Text(
                        text = stringResource(R.string.chat_sent_at, dateFormatter.formatMessageTime(timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Text(
                        text = dateFormatter.formatMessageTime(timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            editedAt?.let {
                Text(
                    text = stringResource(
                        R.string.chat_edited_at,
                        dateFormatter.formatMessageTime(it)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            if (isLocked) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chat_editing_locked),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        fontStyle = FontStyle.Italic
                    )
                    Icon(
                        painter = painterResource(R.drawable.round_lock_24),
                        contentDescription = null,
                        modifier = Modifier.size(10.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}
