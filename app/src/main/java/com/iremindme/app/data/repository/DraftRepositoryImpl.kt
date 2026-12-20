package com.iremindme.app.data.repository

import com.iremindme.app.data.local.dao.DraftDao
import com.iremindme.app.data.local.entity.DraftEntity
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.DraftAttachment
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.domain.repository.DraftRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class DraftRepositoryImpl(
    private val draftDao: DraftDao,
    private val attachmentStorageRepository: AttachmentStorageRepository
) : DraftRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeComposerDraft(spaceId: String): Flow<DraftModel?> {
        return draftDao.observeDraftsForSpace(spaceId).map { drafts ->
            drafts.firstOrNull { entity ->
                entity.targetItemId == null && !entity.id.startsWith(NOTE_DRAFT_PREFIX)
            }?.toDomainModel()
        }
    }

    override fun observeNoteDraft(spaceId: String, targetItemId: String?): Flow<DraftModel?> {
        return if (targetItemId != null) {
            draftDao.observeDraftsForSpace(spaceId).map { drafts ->
                drafts.firstOrNull { it.targetItemId == targetItemId }?.toDomainModel()
            }
        } else {
            draftDao.observeDraftById(noteDraftId(spaceId, targetItemId = null))
                .map { it?.toDomainModel() }
        }
    }

    override suspend fun getComposerDraft(spaceId: String): DraftModel? {
        val explicit = draftDao.getDraftById(composerDraftId(spaceId))
        if (explicit != null) return explicit.toDomainModel()
        val fallback = draftDao.getComposerDraftForSpace(spaceId)
        return fallback?.takeIf { !it.id.startsWith(NOTE_DRAFT_PREFIX) }?.toDomainModel()
    }

    override suspend fun getNoteDraft(spaceId: String, targetItemId: String?): DraftModel? {
        val entity = if (targetItemId != null) {
            draftDao.getDraftForTargetItem(targetItemId)
                ?: draftDao.getDraftById(noteDraftId(spaceId, targetItemId))
        } else {
            draftDao.getDraftById(noteDraftId(spaceId, targetItemId = null))
        }
        return entity?.toDomainModel()
    }

    override suspend fun saveDraft(draft: DraftModel) {
        val serializedAttachments = if (draft.attachments.isEmpty()) {
            null
        } else {
            json.encodeToString(draft.attachments.map { it.toDraftAttachment() })
        }
        val entity = DraftEntity(
            id = draft.id.ifBlank { composerDraftId(draft.spaceId) },
            spaceId = draft.spaceId,
            targetItemId = draft.targetItemId,
            title = draft.title,
            bodyText = draft.bodyText,
            attachmentsJson = serializedAttachments,
            updatedAt = draft.updatedAt
        )
        draftDao.upsertDraft(entity)
    }

    override suspend fun deleteDraft(draftId: String, cleanupOrphanFiles: Boolean) {
        val existing = draftDao.getDraftById(draftId)
        val stagedPaths = if (cleanupOrphanFiles && existing?.attachmentsJson != null) {
            decodeAttachments(existing.attachmentsJson).map { it.localPath }.distinct()
        } else {
            emptyList()
        }
        draftDao.deleteDraftById(draftId)
        if (cleanupOrphanFiles) {
            stagedPaths.forEach { path ->
                attachmentStorageRepository.deleteManagedFileIfOrphaned(path)
            }
        }
    }

    override suspend fun deleteComposerDraft(spaceId: String, cleanupOrphanFiles: Boolean) {
        val existing = getComposerDraft(spaceId) ?: return
        deleteDraft(existing.id, cleanupOrphanFiles = cleanupOrphanFiles)
    }

    private fun DraftEntity.toDomainModel(): DraftModel = DraftModel(
        id = id,
        spaceId = spaceId,
        targetItemId = targetItemId,
        title = title,
        bodyText = bodyText,
        attachments = attachmentsJson?.let(::decodeAttachments).orEmpty(),
        updatedAt = updatedAt
    )

    private fun decodeAttachments(raw: String): List<AttachmentModel> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DraftAttachment>>(raw).mapIndexed { index, att ->
                AttachmentModel(
                    id = att.id,
                    kind = att.kind,
                    localPath = att.localPath,
                    mimeType = att.mimeType,
                    displayName = att.displayName,
                    sizeBytes = att.sizeBytes,
                    durationMs = att.durationMs,
                    waveform = att.waveform.orEmpty(),
                    sha256 = att.sha256,
                    sortOrder = index
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun AttachmentModel.toDraftAttachment(): DraftAttachment = DraftAttachment(
        id = id,
        kind = kind,
        localPath = localPath,
        mimeType = mimeType,
        displayName = displayName,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        waveform = waveform.takeIf { it.isNotEmpty() },
        sha256 = sha256
    )

    companion object {
        private const val COMPOSER_DRAFT_PREFIX = "draft_composer_"
        private const val NOTE_DRAFT_PREFIX = "draft_note_"

        fun composerDraftId(spaceId: String): String = "$COMPOSER_DRAFT_PREFIX$spaceId"

        fun noteDraftId(spaceId: String, targetItemId: String? = null): String {
            return if (targetItemId != null) {
                "${NOTE_DRAFT_PREFIX}${spaceId}_$targetItemId"
            } else {
                "${NOTE_DRAFT_PREFIX}${spaceId}_new"
            }
        }
    }
}
