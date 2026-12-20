package com.iremindme.app.domain.use_case

import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.repository.MessagesRepository

/**
 * Use case to retrieve a single message by its unique identifier.
 *
 * @property repository The [MessagesRepository] used to fetch the message.
 */
class GetMessageById(
    private val repository: MessagesRepository
) {
    /**
     * Executes the use case to fetch a message.
     *
     * @param id The [MessageId] of the message to retrieve.
     * @return The message with the given [id], or null if no such message exists.
     */
    suspend operator fun invoke(id: MessageId) = repository.getMessageById(id)
}