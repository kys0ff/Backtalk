package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InformationItemDao {
    @Query("SELECT * FROM information_items WHERE id = :id")
    suspend fun getItemById(id: String): InformationItemEntity?

    @Query("SELECT * FROM information_items WHERE legacyMessageId = :legacyMessageId LIMIT 1")
    suspend fun getItemByLegacyMessageId(legacyMessageId: Long): InformationItemEntity?

    @Query(
        "SELECT * FROM information_items " +
            "WHERE spaceId = :spaceId AND status = :status " +
            "ORDER BY isPinned DESC, createdAt DESC"
    )
    fun getItemsBySpaceAndStatus(
        spaceId: String,
        status: String = "ACTIVE"
    ): Flow<List<InformationItemEntity>>

    @Query("SELECT * FROM information_items ORDER BY createdAt DESC")
    fun getAllItems(): Flow<List<InformationItemEntity>>

    @Query("SELECT * FROM information_items ORDER BY createdAt DESC")
    suspend fun getAllItemsSync(): List<InformationItemEntity>

    @Upsert
    suspend fun upsertItem(item: InformationItemEntity)

    @Upsert
    suspend fun upsertItems(items: List<InformationItemEntity>)

    @Upsert
    suspend fun upsertNoteContent(noteContent: NoteContentEntity)

    @Upsert
    suspend fun upsertAttachments(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE itemId = :itemId")
    suspend fun deleteAttachmentsForItem(itemId: String)

    @Upsert
    suspend fun upsertReminderPolicy(policy: ReminderPolicyEntity)

    @Transaction
    suspend fun upsertItemWithDetails(
        item: InformationItemEntity,
        noteContent: NoteContentEntity? = null,
        attachments: List<AttachmentEntity> = emptyList(),
        reminderPolicy: ReminderPolicyEntity? = null
    ) {
        upsertItem(item)
        if (noteContent != null) {
            upsertNoteContent(noteContent)
        }
        deleteAttachmentsForItem(item.id)
        if (attachments.isNotEmpty()) {
            upsertAttachments(attachments)
        }
        if (reminderPolicy != null) {
            upsertReminderPolicy(reminderPolicy)
        }
    }

    @Query("UPDATE information_items SET status = :status, updatedAt = :updatedAt, trashedAt = :trashedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAt: Long, trashedAt: Long? = null)

    @Query("UPDATE information_items SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePinned(id: String, isPinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM information_items WHERE id = :id")
    suspend fun deleteItemById(id: String)
}
