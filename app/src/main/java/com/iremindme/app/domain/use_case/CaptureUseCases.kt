package com.iremindme.app.domain.use_case

import android.net.Uri
import com.iremindme.app.domain.model.AttachmentImportResult
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.domain.repository.DraftRepository
import com.iremindme.app.domain.repository.InformationItemRepository
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class CaptureUseCases(
    private val itemRepository: InformationItemRepository,
    private val attachmentStorageRepository: AttachmentStorageRepository,
    private val draftRepository: DraftRepository
) {
    val importState: StateFlow<AttachmentImportState>
        get() = attachmentStorageRepository.importState

    fun observeTimelineItems(spaceId: String): Flow<List<InformationItemModel>> =
        itemRepository.observeTimelineItems(spaceId)

    fun observeItem(itemId: String): Flow<InformationItemModel?> =
        itemRepository.observeItem(itemId)

    suspend fun getItemSync(itemId: String): InformationItemModel? =
        itemRepository.getItemSync(itemId)

    suspend fun captureQuickItem(
        spaceId: String,
        text: String,
        title: String? = null,
        priority: String = ItemPriority.NORMAL,
        explicitTags: List<String> = emptyList(),
        attachments: List<AttachmentModel> = emptyList(),
        replyToItemId: String? = null,
        reminderTriggerAt: Long? = null,
        recurrenceRule: String? = null
    ): Result<InformationItemModel> = itemRepository.captureQuickItem(
        spaceId = spaceId,
        text = text,
        title = title,
        priority = priority,
        explicitTags = explicitTags,
        attachments = attachments,
        replyToItemId = replyToItemId,
        reminderTriggerAt = reminderTriggerAt,
        recurrenceRule = recurrenceRule
    )

    suspend fun saveNote(
        itemId: String? = null,
        spaceId: String,
        title: String? = null,
        bodyMarkdown: String,
        priority: String = ItemPriority.NORMAL,
        attachments: List<AttachmentModel> = emptyList(),
        reminderTriggerAt: Long? = null
    ): Result<InformationItemModel> = itemRepository.saveNote(
        itemId = itemId,
        spaceId = spaceId,
        title = title,
        bodyMarkdown = bodyMarkdown,
        priority = priority,
        attachments = attachments,
        reminderTriggerAt = reminderTriggerAt
    )

    suspend fun toggleChecklistItem(itemId: String, lineIndex: Int): Result<Unit> =
        itemRepository.toggleChecklistItem(itemId, lineIndex)

    suspend fun moveItemsToSpace(itemIds: List<String>, targetSpaceId: String): Result<Unit> =
        itemRepository.moveItemsToSpace(itemIds, targetSpaceId)

    suspend fun togglePinItem(itemId: String, isPinned: Boolean) {
        itemRepository.togglePinItem(itemId, isPinned)
    }

    suspend fun toggleFavoriteItem(itemId: String, isFavorite: Boolean) {
        itemRepository.toggleFavoriteItem(itemId, isFavorite)
    }

    suspend fun setQuickReminder(
        itemId: String,
        triggerAtMillis: Long?,
        priority: String? = null
    ): Result<Unit> = itemRepository.setQuickReminder(
        itemId = itemId,
        triggerAtMillis = triggerAtMillis,
        priority = priority
    )

    suspend fun deleteItems(
        itemIds: List<String>,
        deleteOrphanFiles: Boolean = true
    ): Result<List<InformationItemModel>> =
        itemRepository.deleteItems(itemIds, deleteOrphanFiles)

    suspend fun purgeOrphanedFiles(localPaths: List<String>) {
        itemRepository.purgeOrphanedFiles(localPaths)
    }

    suspend fun restoreItems(items: List<InformationItemModel>): Result<Unit> =
        itemRepository.restoreItems(items)

    suspend fun importUris(
        uris: List<Uri>,
        mimeTypeHint: String? = null
    ): Result<AttachmentImportResult> = attachmentStorageRepository.importUris(uris, mimeTypeHint)

    suspend fun importVoiceRecording(
        tempFile: File,
        durationMs: Long,
        amplitudes: List<Float>
    ): Result<AttachmentModel> = attachmentStorageRepository.importVoiceRecording(
        tempFile = tempFile,
        durationMs = durationMs,
        amplitudes = amplitudes
    )

    fun cancelActiveImport() {
        attachmentStorageRepository.cancelActiveImport()
    }

    fun resetImportState() {
        attachmentStorageRepository.resetImportState()
    }

    suspend fun deleteManagedFileIfOrphaned(localPath: String) {
        attachmentStorageRepository.deleteManagedFileIfOrphaned(localPath)
    }

    fun observeComposerDraft(spaceId: String): Flow<DraftModel?> =
        draftRepository.observeComposerDraft(spaceId)

    fun observeNoteDraft(spaceId: String, targetItemId: String?): Flow<DraftModel?> =
        draftRepository.observeNoteDraft(spaceId, targetItemId)

    suspend fun getComposerDraft(spaceId: String): DraftModel? =
        draftRepository.getComposerDraft(spaceId)

    suspend fun getNoteDraft(spaceId: String, targetItemId: String?): DraftModel? =
        draftRepository.getNoteDraft(spaceId, targetItemId)

    suspend fun saveDraft(draft: DraftModel) {
        draftRepository.saveDraft(draft)
    }

    suspend fun deleteDraft(draftId: String, cleanupOrphanFiles: Boolean = true) {
        draftRepository.deleteDraft(draftId, cleanupOrphanFiles)
    }

    suspend fun deleteComposerDraft(spaceId: String, cleanupOrphanFiles: Boolean = true) {
        draftRepository.deleteComposerDraft(spaceId, cleanupOrphanFiles)
    }
}
