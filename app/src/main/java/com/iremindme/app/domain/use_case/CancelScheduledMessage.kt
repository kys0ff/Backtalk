package com.iremindme.app.domain.use_case

import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.repository.MessagesRepository
import java.io.File

/**
 * Use case to cancel a scheduled message and its associated alarm.
 */
class CancelScheduledMessage(
    private val repository: MessagesRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend operator fun invoke(id: MessageId) {
        val scheduledMessage = repository.getScheduledMessageById(id) ?: return
        repository.deleteScheduledMessageById(id)
        alarmScheduler.cancel(id)

        val paths = mutableListOf<String>()
        scheduledMessage.mediaPath?.let { paths.add(it) }
        scheduledMessage.mediaPaths?.let { paths.addAll(it) }

        paths.forEach { path ->
            if (!repository.isPathReferenced(path)) {
                File(path).let { file ->
                    if (file.exists()) file.delete()
                }
            }
        }
    }
}
