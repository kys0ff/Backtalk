package com.iremindme.app.data.repository

import androidx.room.withTransaction
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.DraftDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.SpaceEntity
import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.model.SpaceSettingsEntry
import com.iremindme.app.domain.repository.SpaceRepository
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json

class SpaceRepositoryImpl(
    private val spaceDao: SpaceDao,
    private val informationItemDao: InformationItemDao,
    private val reminderPolicyDao: ReminderPolicyDao,
    private val draftDao: DraftDao,
    private val preferences: AppPreferences,
    private val database: MessagesDatabase? = null
) : SpaceRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeSpaces(includeArchived: Boolean): Flow<List<SpaceModel>> {
        val spacesFlow = if (includeArchived) {
            spaceDao.getAllSpaces()
        } else {
            spaceDao.getActiveSpaces()
        }
        return combine(
            spacesFlow,
            informationItemDao.observeAllActiveItems(),
            reminderPolicyDao.observeEnabledPolicies(),
            preferences.spaceSettingsFlow
        ) { spaces, activeItems, enabledPolicies, settingsRaw ->
            val settingsMap = decodeSettings(settingsRaw)
            val itemsBySpace = activeItems.groupBy { it.spaceId }
            val enabledPolicyItemIds = enabledPolicies
                .asSequence()
                .filter { !it.isDormant }
                .map { it.itemId }
                .toHashSet()

            spaces.map { entity ->
                val spaceItems = itemsBySpace[entity.id].orEmpty()
                val latestItem = spaceItems.maxByOrNull { it.createdAt }
                val pendingCount = spaceItems.count { it.id in enabledPolicyItemIds }
                val settings = settingsMap[entity.id]
                entity.toDomainModel(
                    itemCount = spaceItems.size,
                    pendingReviewCount = pendingCount,
                    latestPreviewText = latestItem?.let {
                        it.previewText.ifBlank { it.title.orEmpty() }.takeIf { text -> text.isNotBlank() }
                    },
                    latestItemAt = latestItem?.createdAt,
                    settings = settings
                )
            }.sortedWith(compareBy<SpaceModel> { it.sortOrder }.thenBy { it.createdAt })
        }
    }

    override suspend fun getSpaceById(id: String): SpaceModel? {
        val entity = spaceDao.getSpaceById(id) ?: return null
        val spaceItems = informationItemDao.getActiveItemsForSpaceSync(id)
        val enabledPolicyItemIds = reminderPolicyDao.getEnabledPoliciesSync()
            .asSequence()
            .filter { !it.isDormant }
            .map { it.itemId }
            .toHashSet()
        val settings = decodeSettings(preferences.spaceSettingsJson ?: "{}")[id]
        val latestItem = spaceItems.maxByOrNull { it.createdAt }
        return entity.toDomainModel(
            itemCount = spaceItems.size,
            pendingReviewCount = spaceItems.count { it.id in enabledPolicyItemIds },
            latestPreviewText = latestItem?.let {
                it.previewText.ifBlank { it.title.orEmpty() }.takeIf { text -> text.isNotBlank() }
            },
            latestItemAt = latestItem?.createdAt,
            settings = settings
        )
    }

    override suspend fun createSpace(
        name: String,
        description: String?,
        icon: String,
        colorToken: String,
        reminderDefault: SpaceReminderDefault?
    ): Result<SpaceModel> {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return Result.failure(IllegalArgumentException("Space name cannot be blank"))
        }
        val now = System.currentTimeMillis()
        val nextSortOrder = (spaceDao.getMaxSortOrder() ?: -1) + 1
        val entity = SpaceEntity(
            id = "space_${UUID.randomUUID()}",
            name = trimmedName,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            icon = icon,
            colorToken = colorToken,
            sortOrder = nextSortOrder,
            isDefault = false,
            isArchived = false,
            createdAt = now,
            updatedAt = now
        )
        spaceDao.upsertSpace(entity)
        if (reminderDefault != null) {
            updateSpaceSettings(entity.id) { current ->
                current.copy(reminderDefault = reminderDefault)
            }
        }
        return Result.success(
            entity.toDomainModel(
                itemCount = 0,
                pendingReviewCount = 0,
                latestPreviewText = null,
                latestItemAt = null,
                settings = reminderDefault?.let { SpaceSettingsEntry(reminderDefault = it) }
            )
        )
    }

    override suspend fun updateSpace(
        id: String,
        name: String,
        description: String?,
        icon: String,
        colorToken: String,
        reminderDefault: SpaceReminderDefault?
    ): Result<Unit> {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return Result.failure(IllegalArgumentException("Space name cannot be blank"))
        }
        spaceDao.getSpaceById(id)
            ?: return Result.failure(IllegalArgumentException("Space not found"))
        val now = System.currentTimeMillis()
        spaceDao.updateSpaceMetadata(
            id = id,
            name = trimmedName,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            icon = icon,
            colorToken = colorToken,
            updatedAt = now
        )
        updateSpaceSettings(id) { current ->
            current.copy(reminderDefault = reminderDefault)
        }
        return Result.success(Unit)
    }

    override suspend fun togglePinSpace(id: String) {
        updateSpaceSettings(id) { current ->
            current.copy(isPinned = !current.isPinned)
        }
    }

    override suspend fun setBiometricLocked(id: String, locked: Boolean): Result<Unit> {
        spaceDao.getSpaceById(id)
            ?: return Result.failure(IllegalArgumentException("Space not found"))
        updateSpaceSettings(id) { current ->
            current.copy(isBiometricLocked = locked)
        }
        return Result.success(Unit)
    }

    override suspend fun setArchived(id: String, archived: Boolean): Result<Unit> {
        val existing = spaceDao.getSpaceById(id)
            ?: return Result.failure(IllegalArgumentException("Space not found"))
        if (archived && (existing.id == INBOX_SPACE_ID || existing.isDefault)) {
            return Result.failure(IllegalStateException("Default Inbox space cannot be archived"))
        }
        spaceDao.updateArchived(id = id, isArchived = archived, updatedAt = System.currentTimeMillis())
        return Result.success(Unit)
    }

    override suspend fun reorderSpaces(orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        spaceDao.reorderSpaces(orderedIds = orderedIds, updatedAt = System.currentTimeMillis())
    }

    override suspend fun deleteCustomSpace(id: String): Result<Unit> {
        val existing = spaceDao.getSpaceById(id)
            ?: return Result.failure(IllegalArgumentException("Space not found"))
        if (existing.isDefault || id == INBOX_SPACE_ID) {
            return Result.failure(IllegalStateException("Default spaces cannot be deleted"))
        }
        val now = System.currentTimeMillis()
        val performDelete: suspend () -> Unit = {
            informationItemDao.moveAllItemsToSpace(
                sourceSpaceId = id,
                targetSpaceId = INBOX_SPACE_ID,
                updatedAt = now
            )
            draftDao.moveDraftsToSpace(
                sourceSpaceId = id,
                targetSpaceId = INBOX_SPACE_ID,
                updatedAt = now
            )
            spaceDao.deleteSpaceById(id)
        }
        if (database != null) {
            database.withTransaction { performDelete() }
        } else {
            performDelete()
        }
        removeSpaceSettings(id)
        return Result.success(Unit)
    }

    private fun decodeSettings(raw: String): Map<String, SpaceSettingsEntry> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, SpaceSettingsEntry>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun updateSpaceSettings(
        spaceId: String,
        transform: (SpaceSettingsEntry) -> SpaceSettingsEntry
    ) {
        val map = decodeSettings(preferences.spaceSettingsJson ?: "{}").toMutableMap()
        val updated = transform(map[spaceId] ?: SpaceSettingsEntry())
        if (!updated.isPinned && !updated.isBiometricLocked && updated.reminderDefault == null) {
            map.remove(spaceId)
        } else {
            map[spaceId] = updated
        }
        preferences.spaceSettingsJson = json.encodeToString(map)
    }

    private fun removeSpaceSettings(spaceId: String) {
        val map = decodeSettings(preferences.spaceSettingsJson ?: "{}").toMutableMap()
        if (map.remove(spaceId) != null) {
            preferences.spaceSettingsJson = json.encodeToString(map)
        }
    }

    private fun SpaceEntity.toDomainModel(
        itemCount: Int,
        pendingReviewCount: Int,
        latestPreviewText: String?,
        latestItemAt: Long?,
        settings: SpaceSettingsEntry?
    ): SpaceModel = SpaceModel(
        id = id,
        name = name,
        description = description,
        icon = icon ?: "folder",
        colorToken = colorToken ?: "primary",
        sortOrder = sortOrder,
        isDefault = isDefault,
        isArchived = isArchived,
        isPinned = settings?.isPinned ?: false,
        isBiometricLocked = settings?.isBiometricLocked ?: false,
        reminderDefault = settings?.reminderDefault,
        itemCount = itemCount,
        pendingReviewCount = pendingReviewCount,
        latestPreviewText = latestPreviewText,
        latestItemAt = latestItemAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        const val INBOX_SPACE_ID = "inbox"
    }
}
