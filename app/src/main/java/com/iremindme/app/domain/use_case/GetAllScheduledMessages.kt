package com.iremindme.app.domain.use_case

import kotlinx.coroutines.flow.Flow
import com.iremindme.app.data.local.entity.ScheduledMessageEntity
import com.iremindme.app.domain.repository.MessagesRepository

/**
 * Use case to retrieve all scheduled messages.
 */
class GetAllScheduledMessages(
    private val repository: MessagesRepository
) {
    operator fun invoke(): Flow<List<ScheduledMessageEntity>> {
        return repository.getAllScheduledMessages()
    }
}
