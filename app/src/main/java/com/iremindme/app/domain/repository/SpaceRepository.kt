package com.iremindme.app.domain.repository

import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.domain.model.SpaceReminderDefault
import kotlinx.coroutines.flow.Flow

interface SpaceRepository {
    fun observeSpaces(includeArchived: Boolean = false): Flow<List<SpaceModel>>

    suspend fun getSpaceById(id: String): SpaceModel?

    suspend fun createSpace(
        name: String,
        description: String? = null,
        icon: String = "folder",
        colorToken: String = "primary",
        reminderDefault: SpaceReminderDefault? = null
    ): Result<SpaceModel>

    suspend fun updateSpace(
        id: String,
        name: String,
        description: String? = null,
        icon: String = "folder",
        colorToken: String = "primary",
        reminderDefault: SpaceReminderDefault? = null
    ): Result<Unit>

    suspend fun togglePinSpace(id: String)

    suspend fun setBiometricLocked(id: String, locked: Boolean): Result<Unit>

    suspend fun setArchived(id: String, archived: Boolean): Result<Unit>

    suspend fun reorderSpaces(orderedIds: List<String>)

    suspend fun deleteCustomSpace(id: String): Result<Unit>
}
