package com.iremindme.app.domain.use_case

import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.repository.SpaceRepository
import kotlinx.coroutines.flow.Flow

class SpaceUseCases(
    private val spaceRepository: SpaceRepository
) {
    fun observeSpaces(includeArchived: Boolean = false): Flow<List<SpaceModel>> =
        spaceRepository.observeSpaces(includeArchived = includeArchived)

    suspend fun getSpaceById(id: String): SpaceModel? =
        spaceRepository.getSpaceById(id)

    suspend fun createSpace(
        name: String,
        description: String? = null,
        icon: String = "folder",
        colorToken: String = "primary",
        reminderDefault: SpaceReminderDefault? = null
    ): Result<SpaceModel> = spaceRepository.createSpace(
        name = name,
        description = description,
        icon = icon,
        colorToken = colorToken,
        reminderDefault = reminderDefault
    )

    suspend fun updateSpace(
        id: String,
        name: String,
        description: String? = null,
        icon: String = "folder",
        colorToken: String = "primary",
        reminderDefault: SpaceReminderDefault? = null
    ): Result<Unit> = spaceRepository.updateSpace(
        id = id,
        name = name,
        description = description,
        icon = icon,
        colorToken = colorToken,
        reminderDefault = reminderDefault
    )

    suspend fun togglePinSpace(id: String) {
        spaceRepository.togglePinSpace(id)
    }

    suspend fun setBiometricLocked(id: String, locked: Boolean): Result<Unit> =
        spaceRepository.setBiometricLocked(id = id, locked = locked)

    suspend fun setArchived(id: String, archived: Boolean): Result<Unit> =
        spaceRepository.setArchived(id = id, archived = archived)

    suspend fun reorderSpaces(orderedIds: List<String>) {
        spaceRepository.reorderSpaces(orderedIds)
    }

    suspend fun deleteCustomSpace(id: String): Result<Unit> =
        spaceRepository.deleteCustomSpace(id)
}
