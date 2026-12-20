package com.iremindme.app.data.repository

import kotlinx.coroutines.flow.Flow
import com.iremindme.app.data.local.dao.MessagesDao
import com.iremindme.app.data.local.dao.ScheduledMessagesDao
import com.iremindme.app.data.local.entity.MessageEntity
import com.iremindme.app.data.local.entity.ScheduledMessageEntity
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.repository.MessagesRepository

/**
 * Implementation of the [MessagesRepository] interface that uses [MessagesDao] and [ScheduledMessagesDao] to interact with the database.
 * @param messagesDao The [MessagesDao] used to access the messages table.
 * @param scheduledMessagesDao The [ScheduledMessagesDao] used to access the scheduled_messages table.
 */
class MessagesRepositoryImpl(
    private val messagesDao: MessagesDao,
    private val scheduledMessagesDao: ScheduledMessagesDao
) : MessagesRepository {

    /**
     * Get all messages from the database.
     * @return Flow of a list of [MessageEntity] objects.
     */
    override fun getAllMessages(): Flow<List<MessageEntity>> = messagesDao.getAllMessages()

    /**
     * Get a specific message from the database by its ID.
     * @param id The ID of the message to retrieve.
     */
    override suspend fun getMessageById(id: MessageId): MessageEntity? = messagesDao.getMessage(id)

    /**
     * Get a set of messages from the database by their IDs.
     * @param ids The set of IDs of the messages to retrieve.
     */
    override fun getMessagesByIds(ids: Set<MessageId>): Flow<List<MessageEntity>> = messagesDao.getMessagesByIds(ids)

    /**
     * Insert a new message into the database.
     * @param messageEntity The [MessageEntity] object to insert.
     */
    override suspend fun insertMessage(messageEntity: MessageEntity) = messagesDao.insertMessage(messageEntity)

    /**
     * Delete a message from the database by its ID.
     * @param id The ID of the message to delete.
     */
    override suspend fun deleteMessageById(id: MessageId) = messagesDao.deleteMessageById(id)

    override suspend fun insertScheduledMessage(scheduledMessageEntity: ScheduledMessageEntity) {
        scheduledMessagesDao.insertScheduledMessage(scheduledMessageEntity)
    }

    override fun getAllScheduledMessages(): Flow<List<ScheduledMessageEntity>> {
        return scheduledMessagesDao.getAllScheduledMessages()
    }

    override suspend fun getScheduledMessageById(id: MessageId): ScheduledMessageEntity? {
        return scheduledMessagesDao.getScheduledMessage(id)
    }

    override suspend fun deleteScheduledMessageById(id: MessageId) {
        scheduledMessagesDao.deleteScheduledMessageById(id)
    }

    override suspend fun getAllScheduledMessagesSync(): List<ScheduledMessageEntity> {
        return scheduledMessagesDao.getAllScheduledMessagesSync()
    }

    override suspend fun getAllMessagesSync(): List<MessageEntity> {
        return messagesDao.getAllMessagesSync()
    }

    override suspend fun updatePinnedStatus(id: MessageId, isPinned: Boolean) {
        messagesDao.updatePinnedStatus(id, isPinned)
    }

    override suspend fun getLastMessageTimestamp(): Long? {
        return messagesDao.getLastMessageTimestamp()
    }

    override suspend fun isPathReferenced(path: String): Boolean {
        val countInMessages = messagesDao.getPathUsageCount(path)
        val countInScheduled = scheduledMessagesDao.getPathUsageCount(path)
        return (countInMessages + countInScheduled) > 0
    }
}