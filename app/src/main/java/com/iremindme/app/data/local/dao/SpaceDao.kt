package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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

    @Query("UPDATE spaces SET isArchived = :isArchived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateArchived(id: String, isArchived: Boolean, updatedAt: Long)

    @Query("DELETE FROM spaces WHERE id = :id")
    suspend fun deleteSpaceById(id: String)
}
