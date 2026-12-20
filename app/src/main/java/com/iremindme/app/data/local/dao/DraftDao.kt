package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.DraftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DraftDao {
    @Query("SELECT * FROM drafts WHERE spaceId = :spaceId ORDER BY updatedAt DESC")
    fun observeDraftsForSpace(spaceId: String): Flow<List<DraftEntity>>

    @Query("SELECT * FROM drafts WHERE spaceId = :spaceId AND targetItemId IS NULL ORDER BY updatedAt DESC LIMIT 1")
    fun observeComposerDraftForSpace(spaceId: String): Flow<DraftEntity?>

    @Query("SELECT * FROM drafts WHERE spaceId = :spaceId AND targetItemId IS NULL ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getComposerDraftForSpace(spaceId: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE id = :id")
    fun observeDraftById(id: String): Flow<DraftEntity?>

    @Query("SELECT * FROM drafts WHERE id = :id")
    suspend fun getDraftById(id: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE targetItemId = :targetItemId LIMIT 1")
    suspend fun getDraftForTargetItem(targetItemId: String): DraftEntity?

    @Query("SELECT * FROM drafts")
    suspend fun getAllDraftsSync(): List<DraftEntity>

    @Upsert
    suspend fun upsertDraft(draft: DraftEntity)

    @Query("UPDATE drafts SET spaceId = :targetSpaceId, updatedAt = :updatedAt WHERE spaceId = :sourceSpaceId")
    suspend fun moveDraftsToSpace(sourceSpaceId: String, targetSpaceId: String, updatedAt: Long)

    @Query("DELETE FROM drafts WHERE id = :id")
    suspend fun deleteDraftById(id: String)

    @Query("DELETE FROM drafts WHERE spaceId = :spaceId")
    suspend fun deleteDraftsForSpace(spaceId: String)
}
