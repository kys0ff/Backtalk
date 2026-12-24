package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.model.InformationItemWithDetails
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

    @Transaction
    @Query("SELECT * FROM information_items WHERE spaceId = :spaceId AND status = :status ORDER BY createdAt ASC")
    fun observeSpaceItemsWithDetails(
        spaceId: String,
        status: String = "ACTIVE"
    ): Flow<List<InformationItemWithDetails>>

    @Transaction
    @Query("SELECT * FROM information_items WHERE id = :itemId")
    fun observeItemWithDetails(itemId: String): Flow<InformationItemWithDetails?>

    @Transaction
    @Query("SELECT * FROM information_items WHERE id = :itemId")
    suspend fun getItemWithDetailsSync(itemId: String): InformationItemWithDetails?

    @Transaction
    @Query("SELECT * FROM information_items ORDER BY createdAt DESC")
    fun observeAllItemsWithDetails(): Flow<List<InformationItemWithDetails>>

    @Query("SELECT * FROM information_items WHERE status = 'ACTIVE' ORDER BY createdAt DESC")
    fun observeAllActiveItems(): Flow<List<InformationItemEntity>>

    @Query("SELECT * FROM information_items WHERE spaceId = :spaceId AND status = 'ACTIVE'")
    suspend fun getActiveItemsForSpaceSync(spaceId: String): List<InformationItemEntity>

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

    @Query("UPDATE information_items SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateFavorite(id: String, isFavorite: Boolean, updatedAt: Long)

    @Query("UPDATE information_items SET priority = :priority, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePriority(id: String, priority: String, updatedAt: Long)

    @Query("UPDATE information_items SET status = :status, updatedAt = :updatedAt, trashedAt = :trashedAt WHERE id IN (:itemIds)")
    suspend fun updateStatusForIds(itemIds: List<String>, status: String, updatedAt: Long, trashedAt: Long? = null)

    @Query("UPDATE information_items SET spaceId = :targetSpaceId, updatedAt = :updatedAt WHERE id IN (:itemIds)")
    suspend fun moveItemsToSpace(itemIds: List<String>, targetSpaceId: String, updatedAt: Long)

    @Query("UPDATE information_items SET spaceId = :targetSpaceId, updatedAt = :updatedAt WHERE spaceId = :sourceSpaceId")
    suspend fun moveAllItemsToSpace(sourceSpaceId: String, targetSpaceId: String, updatedAt: Long)

    @Query(
        "UPDATE information_items SET title = :title, previewText = :previewText, " +
            "priority = :priority, itemType = :itemType, updatedAt = :updatedAt, editedAt = :editedAt " +
            "WHERE id = :id"
    )
    suspend fun updateItemSummary(
        id: String,
        title: String?,
        previewText: String,
        priority: String,
        itemType: String,
        updatedAt: Long,
        editedAt: Long?
    )

    @Query(
        "SELECT i.id FROM information_items i " +
            "JOIN information_items_fts fts ON i.rowid = fts.docid " +
            "WHERE information_items_fts MATCH :ftsQuery"
    )
    suspend fun searchItemIdsFts(ftsQuery: String): List<String>

    @Query("DELETE FROM information_items WHERE id = :id")
    suspend fun deleteItemById(id: String)

    @Query("DELETE FROM information_items WHERE id IN (:itemIds)")
    suspend fun deleteItemsByIds(itemIds: List<String>)
}
