package com.iremindme.app.presentation.state.messages

import androidx.compose.runtime.Immutable
import com.iremindme.app.domain.model.MessageId

@Immutable
data class MediaItemUiModel(
    val id: MessageId,
    val path: String
)