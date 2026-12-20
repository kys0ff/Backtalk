package com.iremindme.app.domain.use_case

import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.TagModel
import com.iremindme.app.domain.repository.InformationItemRepository
import kotlinx.coroutines.flow.Flow

class OrganizationUseCases(
    private val itemRepository: InformationItemRepository
) {
    fun observeAllItemsWithDetails(): Flow<List<InformationItemModel>> =
        itemRepository.observeAllItemsWithDetails()

    fun observeAllTags(): Flow<List<TagModel>> =
        itemRepository.observeAllTags()

    suspend fun toggleFavorite(itemId: String, isFavorite: Boolean) =
        itemRepository.toggleFavoriteItem(itemId, isFavorite)

    suspend fun setPriority(itemId: String, priority: String) =
        itemRepository.setItemPriority(itemId, priority)

    suspend fun archiveItems(itemIds: List<String>): Result<Unit> =
        itemRepository.archiveItems(itemIds)

    suspend fun unarchiveItems(itemIds: List<String>): Result<Unit> =
        itemRepository.unarchiveItems(itemIds)

    suspend fun trashItems(itemIds: List<String>): Result<Unit> =
        itemRepository.trashItems(itemIds)

    suspend fun restoreFromTrash(itemIds: List<String>): Result<Unit> =
        itemRepository.restoreFromTrash(itemIds)

    suspend fun permanentlyDeleteItems(itemIds: List<String>): Result<List<InformationItemModel>> =
        itemRepository.deleteItems(itemIds, deleteOrphanFiles = true)

    suspend fun renameTag(tagId: String, newName: String): Result<Unit> =
        itemRepository.renameTag(tagId, newName)

    suspend fun deleteTag(tagId: String): Result<Unit> =
        itemRepository.deleteTag(tagId)
}
