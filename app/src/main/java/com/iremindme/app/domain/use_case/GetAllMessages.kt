package com.iremindme.app.domain.use_case

import com.iremindme.app.domain.repository.MessagesRepository

/**
 * Use case to retrieve all messages.
 */
class GetAllMessages(
    private val repository: MessagesRepository
) {
    /**
     * Executes the use case and returns a flow of all messages.
     */
    operator fun invoke() = repository.getAllMessages()
}