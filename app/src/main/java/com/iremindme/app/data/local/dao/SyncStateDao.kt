package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state ORDER BY updatedAt DESC")
    fun observeAllSyncStates(): Flow<List<SyncStateEntity>>

    @Query("SELECT * FROM sync_state WHERE provider = :provider")
    suspend fun getSyncState(provider: String): SyncStateEntity?

    @Upsert
    suspend fun upsertSyncState(syncState: SyncStateEntity)

    @Query("DELETE FROM sync_state WHERE provider = :provider")
    suspend fun deleteSyncState(provider: String)
}
