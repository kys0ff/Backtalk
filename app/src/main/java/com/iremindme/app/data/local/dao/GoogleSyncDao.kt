package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.iremindme.app.data.local.entity.GoogleSyncLinkEntity
import com.iremindme.app.data.local.entity.GoogleSyncOutboxEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GoogleSyncDao {
    @Query("SELECT * FROM google_sync_links ORDER BY targetType ASC, updatedAt DESC")
    fun observeAllLinks(): Flow<List<GoogleSyncLinkEntity>>

    @Query("SELECT * FROM google_sync_links WHERE targetType = :targetType AND targetId = :targetId LIMIT 1")
    suspend fun getLink(targetType: String, targetId: String): GoogleSyncLinkEntity?

    @Query("SELECT * FROM google_sync_links WHERE targetType = 'SPACE'")
    suspend fun getSpaceLinksSync(): List<GoogleSyncLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLink(link: GoogleSyncLinkEntity)

    @Query("DELETE FROM google_sync_links WHERE targetType = :targetType AND targetId = :targetId")
    suspend fun deleteLink(targetType: String, targetId: String)

    @Query("SELECT * FROM google_sync_outbox WHERE status IN ('QUEUED', 'NEEDS_ATTENTION', 'RECONNECT') ORDER BY createdAt ASC")
    fun observePendingOutbox(): Flow<List<GoogleSyncOutboxEntity>>

    @Query("SELECT * FROM google_sync_outbox WHERE status = 'QUEUED' ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getQueuedOutbox(limit: Int = 50): List<GoogleSyncOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueOutbox(entry: GoogleSyncOutboxEntity): Long

    @Query("UPDATE google_sync_outbox SET status = :status, attemptCount = :attemptCount, lastError = :lastError, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateOutboxStatus(
        id: String,
        status: String,
        attemptCount: Int,
        lastError: String?,
        updatedAt: Long
    )

    @Query("DELETE FROM google_sync_outbox WHERE status = 'DONE'")
    suspend fun pruneCompletedOutbox()

    @Query("DELETE FROM google_sync_links")
    suspend fun deleteAllLinks()

    @Query("DELETE FROM google_sync_outbox")
    suspend fun deleteAllOutbox()
}
