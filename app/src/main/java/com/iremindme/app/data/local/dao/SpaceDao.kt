package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.SpaceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SpaceDao {
    @Query("SELECT * FROM spaces WHERE isArchived = 0 ORDER BY sortOrder ASC, createdAt ASC")
    fun getActiveSpaces(): Flow<List<SpaceEntity>>

    @Query("SELECT * FROM spaces ORDER BY sortOrder ASC, createdAt ASC")
    fun getAllSpaces(): Flow<List<SpaceEntity>>

    @Query("SELECT * FROM spaces ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAllSpacesSync(): List<SpaceEntity>

    @Query("SELECT * FROM spaces WHERE id = :id")
    suspend fun getSpaceById(id: String): SpaceEntity?

    @Query("SELECT * FROM spaces WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultSpace(): SpaceEntity?

    @Upsert
    suspend fun upsertSpace(space: SpaceEntity)

    @Upsert
    suspend fun upsertSpaces(spaces: List<SpaceEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSpacesIgnore(spaces: List<SpaceEntity>)

    @Query(
        "UPDATE spaces SET name = :name, description = :description, icon = :icon, " +
            "colorToken = :colorToken, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateSpaceMetadata(
        id: String,
        name: String,
        description: String?,
        icon: String?,
        colorToken: String?,
        updatedAt: Long
    )

    @Query("UPDATE spaces SET sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int, updatedAt: Long)

    @Query("SELECT MAX(sortOrder) FROM spaces")
    suspend fun getMaxSortOrder(): Int?

    @Transaction
    suspend fun reorderSpaces(orderedIds: List<String>, updatedAt: Long) {
        orderedIds.forEachIndexed { index, id ->
            updateSortOrder(id = id, sortOrder = index, updatedAt = updatedAt)
        }
    }

    @Query("UPDATE spaces SET isArchived = :isArchived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateArchived(id: String, isArchived: Boolean, updatedAt: Long)

    @Query("DELETE FROM spaces WHERE id = :id")
    suspend fun deleteSpaceById(id: String)
}
