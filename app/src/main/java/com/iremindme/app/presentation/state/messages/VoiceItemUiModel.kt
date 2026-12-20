package com.iremindme.app.presentation.state.messages

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.PersistentList
import com.iremindme.app.domain.model.MessageId

@Immutable
data class VoiceItemUiModel(
    val id: MessageId,
    val path: String,
    val duration: Long,
    val waveformData: PersistentList<Float>,
    val isPlaying: Boolean,
    val progress: Float
)