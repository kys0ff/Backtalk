package com.iremindme.app.domain.repository

import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import kotlinx.coroutines.flow.Flow

interface InformationItemRepository {
    fun observeTimelineItems(spaceId: String): Flow<List<InformationItemModel>>

    fun observeItem(itemId: String): Flow<InformationItemModel?>

    suspend fun getItemSync(itemId: String): InformationItemModel?

    suspend fun captureQuickItem(
        spaceId: String,
        text: String,
        title: String? = null,
        priority: String = ItemPriority.NORMAL,
        explicitTags: List<String> = emptyList(),
        attachments: List<AttachmentModel> = emptyList(),
        replyToItemId: String? = null,
        reminderTriggerAt: Long? = null,
        recurrenceRule: String? = null
    ): Result<InformationItemModel>

    suspend fun saveNote(
        itemId: String? = null,
        spaceId: String,
        title: String? = null,
        bodyMarkdown: String,
        priority: String = ItemPriority.NORMAL,
        attachments: List<AttachmentModel> = emptyList(),
        reminderTriggerAt: Long? = null
    ): Result<InformationItemModel>

    suspend fun toggleChecklistItem(itemId: String, lineIndex: Int): Result<Unit>

    suspend fun moveItemsToSpace(itemIds: List<String>, targetSpaceId: String): Result<Unit>

    suspend fun togglePinItem(itemId: String, isPinned: Boolean)

    suspend fun toggleFavoriteItem(itemId: String, isFavorite: Boolean)

    suspend fun setQuickReminder(
        itemId: String,
        triggerAtMillis: Long?,
        priority: String? = null
    ): Result<Unit>

    suspend fun deleteItems(
        itemIds: List<String>,
        deleteOrphanFiles: Boolean = true
    ): Result<List<InformationItemModel>>

    suspend fun purgeOrphanedFiles(localPaths: List<String>)

    suspend fun restoreItems(items: List<InformationItemModel>): Result<Unit>

    fun observeAllItemsWithDetails(): Flow<List<InformationItemModel>>

    suspend fun setItemPriority(itemId: String, priority: String)

    suspend fun archiveItems(itemIds: List<String>): Result<Unit>

    suspend fun unarchiveItems(itemIds: List<String>): Result<Unit>

    suspend fun trashItems(itemIds: List<String>): Result<Unit>

    suspend fun restoreFromTrash(itemIds: List<String>): Result<Unit>

    fun observeAllTags(): Flow<List<com.iremindme.app.domain.model.TagModel>>

    suspend fun renameTag(tagId: String, newName: String): Result<Unit>

    suspend fun deleteTag(tagId: String): Result<Unit>
}
