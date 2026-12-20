package com.iremindme.app.presentation.event

import com.iremindme.app.presentation.state.messages.VoiceItemUiModel

/**
 * Sealed interface representing UI events for the shared media screen.
 */
sealed interface SharedMediaUiEvent {
    /**
     * UI event to toggle playback of a voice message.
     *
     * @param voiceItem The voice message item to toggle.
     */
    data class ToggleVoicePlay(val voiceItem: VoiceItemUiModel) : SharedMediaUiEvent
}
