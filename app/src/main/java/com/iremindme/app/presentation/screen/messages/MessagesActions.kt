package com.iremindme.app.presentation.screen.messages

import androidx.compose.runtime.staticCompositionLocalOf
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.presentation.event.MessagesUiEvent
import com.iremindme.app.util.AudioPlayer

/**
 * Data class representing the actions that can be performed on the messages screen.
 */
data class MessagesActions(
    val onEvent: (MessagesUiEvent) -> Unit = {},
    val onSettingsClick: () -> Unit = {},
    val onRemindersClick: () -> Unit = {},
    val onStatisticsClick: () -> Unit = {},
    val onOpenCamera: () -> Unit = {},
    val onOpenImagePreview: (String) -> Unit = {},
    val onStopAudio: () -> Unit = {},
    val onScrollToMessage: (MessageId) -> Unit = {},
    val onPinSelected: () -> Unit = {},
    val onDeleteSelected: () -> Unit = {},
    val onCopySelected: () -> Unit = {},
    val onCloseSelection: () -> Unit = {},
    val onNavigatePinned: () -> Unit = {},
    val onNavigateToOnboarding: () -> Unit = {}
)

/**
 * CompositionLocal to provide [MessagesActions] down the layout tree.
 */
val LocalMessagesActions = staticCompositionLocalOf { MessagesActions() }

/**
 * CompositionLocal to provide [AudioPlayer] down the layout tree.
 */
val LocalAudioPlayer = staticCompositionLocalOf { AudioPlayer() }
