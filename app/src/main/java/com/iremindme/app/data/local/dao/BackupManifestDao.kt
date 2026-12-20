package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.BackupManifestEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BackupManifestDao {
    @Query("SELECT * FROM backup_manifests ORDER BY createdAt DESC")
    fun observeAllManifests(): Flow<List<BackupManifestEntity>>

    @Query("SELECT * FROM backup_manifests WHERE id = :id")
    suspend fun getManifestById(id: String): BackupManifestEntity?

    @Query("SELECT * FROM backup_manifests WHERE status = :status ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestByStatus(status: String): BackupManifestEntity?

    @Upsert
    suspend fun upsertManifest(manifest: BackupManifestEntity)

    @Query("DELETE FROM backup_manifests WHERE id = :id")
    suspend fun deleteManifestById(id: String)
}
