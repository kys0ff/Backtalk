package com.iremindme.app.domain.repository

import com.iremindme.app.domain.model.DraftModel
import kotlinx.coroutines.flow.Flow

interface DraftRepository {
    fun observeComposerDraft(spaceId: String): Flow<DraftModel?>

    fun observeNoteDraft(spaceId: String, targetItemId: String?): Flow<DraftModel?>

    suspend fun getComposerDraft(spaceId: String): DraftModel?

    suspend fun getNoteDraft(spaceId: String, targetItemId: String?): DraftModel?

    suspend fun saveDraft(draft: DraftModel)

    suspend fun deleteDraft(draftId: String, cleanupOrphanFiles: Boolean = true)

    suspend fun deleteComposerDraft(spaceId: String, cleanupOrphanFiles: Boolean = true)
}
