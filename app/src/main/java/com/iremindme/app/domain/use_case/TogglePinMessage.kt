package com.iremindme.app.domain.use_case

import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.repository.MessagesRepository

/**
 * Use case for toggling the pinned status of a message.
 */
class TogglePinMessage(
    private val repository: MessagesRepository
) {
    /**
     * Toggles the pinned status of a message.
     *
     * @param id The ID of the message to toggle.
     * @param isPinned The new pinned status.
     */
    suspend operator fun invoke(id: MessageId, isPinned: Boolean) {
        repository.updatePinnedStatus(id, isPinned)
    }
}
