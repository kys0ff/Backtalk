package com.iremindme.app.domain.use_case

import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.local.entity.ScheduledMessageEntity
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.repository.MessagesRepository

/**
 * Use case to schedule a message for delivery at a future time.
 */
class ScheduleMessageUseCase(
    private val repository: MessagesRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend operator fun invoke(text: String, scheduledTime: Long, repliedToId: MessageId? = null) {
        val scheduledMessage = ScheduledMessageEntity(
            id = MessageId.generate(),
            text = text,
            creationTimestamp = System.currentTimeMillis(),
            scheduledTimestamp = scheduledTime,
            repliedToId = repliedToId
        )
        
        repository.insertScheduledMessage(scheduledMessage)
        alarmScheduler.schedule(scheduledMessage)
    }
}
