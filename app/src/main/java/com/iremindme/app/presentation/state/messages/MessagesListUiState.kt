package com.iremindme.app.presentation.state.messages

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.util.emptyString

@Immutable
data class MessagesListUiState(
    val items: PersistentList<MessageItemUiState> = persistentListOf(),
    val selectionMode: Boolean = false,
    val searchQuery: String = emptyString(),
    val contextMenuEntityId: MessageId? = null,
    val hapticFeedbackEnabled: Boolean = true,
    val externalLinkWarningEnabled: Boolean = true,
    val disableContextMenuOnLongClick: Boolean = false
)