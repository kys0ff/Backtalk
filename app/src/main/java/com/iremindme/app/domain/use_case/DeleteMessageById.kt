package com.iremindme.app.domain.use_case

import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.repository.MessagesRepository

/**
 * Use case for deleting a message by its identifier from the database.
 *
 * @property repository The [MessagesRepository] used to interact with message data.
 */
class DeleteMessageById(
    private val repository: MessagesRepository
) {
    /**
     * Executes the use case to delete a message with the given [id].
     *
     * @param id The identifier of the message to be deleted.
     */
    suspend operator fun invoke(id: MessageId) {
        val message = repository.getMessageById(id) ?: return
        repository.deleteMessageById(id)

        val paths = mutableListOf<String>()
        message.voicePath?.let { paths.add(it) }
        message.mediaPath?.let { paths.add(it) }
        message.mediaPaths?.let { paths.addAll(it) }

        // NOTE: File deletion is temporarily disabled to support Undo functionality.
        // A background cleanup task should be implemented for permanent deletion.
        /*
        paths.forEach { path ->
            if (!repository.isPathReferenced(path)) {
                File(path).let { file ->
                    if (file.exists()) file.delete()
                }
            }
        }
        */
    }
}
