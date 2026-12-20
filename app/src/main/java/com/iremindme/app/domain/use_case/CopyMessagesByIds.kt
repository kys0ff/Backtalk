package com.iremindme.app.domain.use_case

import android.content.Context
import kotlinx.coroutines.flow.firstOrNull
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.repository.MessagesRepository
import com.iremindme.app.util.copyToClipboard

/**
 * Use case to copy the text content of multiple messages to the system clipboard.
 *
 * @property context The [Context] used to access clipboard services.
 * @property repository The [MessagesRepository] used to retrieve message data.
 */
class CopyMessagesByIds(
    private val context: Context,
    private val repository: MessagesRepository
) {
    /**
     * Fetches messages corresponding to the provided [ids], sorts them chronologically by timestamp,
     * and copies their combined text content to the system clipboard.
     *
     * @param ids The set of [MessageId]s identifying the messages to be copied.
     */
    suspend operator fun invoke(ids: Set<MessageId>) {
        val messages = repository.getMessagesByIds(ids).firstOrNull()?.toSet()?.sortedBy { it.timestamp }.orEmpty()
        val messagesBody = messages.joinToString("\n\n") { it.editedText ?: it.text }
        context.copyToClipboard(messagesBody)
    }
}