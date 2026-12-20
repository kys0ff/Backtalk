package com.iremindme.app.presentation.state.messages

import androidx.compose.runtime.Immutable
import com.iremindme.app.domain.model.MessageId

@Immutable
data class LinkItemUiModel(
    val id: MessageId,
    val url: String
)