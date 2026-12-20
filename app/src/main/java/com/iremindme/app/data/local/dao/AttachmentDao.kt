package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.AttachmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE itemId = :itemId ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAttachmentsForItem(itemId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE itemId = :itemId ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAttachmentsForItemSync(itemId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE id = :id")
    suspend fun getAttachmentById(id: String): AttachmentEntity?

    @Query("SELECT COUNT(*) FROM attachments WHERE localPath = :localPath")
    suspend fun getLocalPathUsageCount(localPath: String): Int

    @Query("SELECT * FROM attachments WHERE sha256 = :sha256 LIMIT 1")
    suspend fun findBySha256(sha256: String): AttachmentEntity?

    @Query("SELECT COUNT(*) FROM attachments WHERE sha256 = :sha256")
    suspend fun getSha256UsageCount(sha256: String): Int

    @Upsert
    suspend fun upsertAttachment(attachment: AttachmentEntity)

    @Upsert
    suspend fun upsertAttachments(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun deleteAttachmentById(id: String)

    @Query("DELETE FROM attachments WHERE itemId = :itemId")
    suspend fun deleteAttachmentsForItem(itemId: String)
}
