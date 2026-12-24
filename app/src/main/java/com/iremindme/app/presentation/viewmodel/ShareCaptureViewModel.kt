package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.domain.markdown.MarkdownFormatter
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.PendingSharePayload
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.share.PendingDeepLink
import com.iremindme.app.presentation.state.share.ShareCaptureUiState
import java.io.IOException
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShareCaptureViewModel(
    private val spaceUseCases: SpaceUseCases,
    private val captureUseCases: CaptureUseCases
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShareCaptureUiState())
    val uiState: StateFlow<ShareCaptureUiState> = _uiState.asStateFlow()

    private val _pendingDeepLink = MutableStateFlow<PendingDeepLink?>(null)
    val pendingDeepLink: StateFlow<PendingDeepLink?> = _pendingDeepLink.asStateFlow()

    private val _pendingNavAction = MutableStateFlow<String?>(null)
    val pendingNavAction: StateFlow<String?> = _pendingNavAction.asStateFlow()

    init {
        observeSpaces()
        observeImportState()
    }

    private fun observeSpaces() {
        viewModelScope.launch {
            spaceUseCases.observeSpaces(includeArchived = false).collect { spaces ->
                _uiState.update { state ->
                    val resolvedSelected = if (spaces.any { it.id == state.selectedSpaceId }) {
                        state.selectedSpaceId
                    } else {
                        spaces.firstOrNull { it.id == DEFAULT_SPACE_ID }?.id
                            ?: spaces.firstOrNull()?.id
                            ?: DEFAULT_SPACE_ID
                    }
                    state.copy(
                        spaces = spaces.toPersistentList(),
                        selectedSpaceId = resolvedSelected
                    )
                }
            }
        }
    }

    private fun observeImportState() {
        viewModelScope.launch {
            captureUseCases.importState.collect { importState ->
                _uiState.update { it.copy(importState = importState) }
            }
        }
    }

    fun onShareIntentReceived(payload: PendingSharePayload?) {
        if (payload == null) return
        captureUseCases.cancelActiveImport()
        captureUseCases.resetImportState()
        _uiState.update { state ->
            val defaultTarget = if (state.spaces.any { it.id == DEFAULT_SPACE_ID }) {
                DEFAULT_SPACE_ID
            } else {
                state.spaces.firstOrNull()?.id ?: DEFAULT_SPACE_ID
            }
            state.copy(
                pendingShare = payload,
                selectedSpaceId = defaultTarget,
                caption = "",
                isSaving = false,
                errorMessage = null
            )
        }
    }

    fun onDeepLinkReceived(spaceId: String, itemId: String? = null) {
        if (spaceId.isBlank()) return
        _pendingDeepLink.value = PendingDeepLink(spaceId = spaceId, itemId = itemId)
    }

    fun consumeDeepLink() {
        _pendingDeepLink.value = null
    }

    fun onNavActionReceived(action: String) {
        if (action.isNotBlank()) {
            _pendingNavAction.value = action
        }
    }

    fun consumeNavAction() {
        _pendingNavAction.value = null
    }

    fun selectSpace(spaceId: String) {
        _uiState.update { it.copy(selectedSpaceId = spaceId) }
    }

    fun updateCaption(caption: String) {
        _uiState.update { it.copy(caption = caption) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun cancelActiveImport() {
        captureUseCases.cancelActiveImport()
        _uiState.update { it.copy(isSaving = false) }
    }

    fun dismissShare() {
        captureUseCases.cancelActiveImport()
        captureUseCases.resetImportState()
        _uiState.update {
            it.copy(
                pendingShare = null,
                caption = "",
                isSaving = false,
                errorMessage = null
            )
        }
    }

    fun saveShareToSpace(onSaved: (spaceId: String, itemId: String) -> Unit = { _, _ -> }) {
        val state = _uiState.value
        val payload = state.pendingShare ?: return
        if (state.isSaving) return

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            val importedAttachments = importSharedUrisOrReportError(payload) ?: return@launch
            val combinedText = buildCombinedText(
                sharedText = payload.text,
                caption = state.caption
            )

            if (combinedText.isBlank() && payload.title.isNullOrBlank() && importedAttachments.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Nothing to save from shared content."
                    )
                }
                return@launch
            }

            captureUseCases.captureQuickItem(
                spaceId = state.selectedSpaceId,
                text = combinedText,
                title = payload.title,
                attachments = importedAttachments
            ).onSuccess { savedItem ->
                captureUseCases.resetImportState()
                _uiState.update {
                    it.copy(
                        pendingShare = null,
                        caption = "",
                        isSaving = false,
                        errorMessage = null
                    )
                }
                onSaved(savedItem.spaceId, savedItem.id)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = toRecoverableMessage(error)
                    )
                }
            }
        }
    }

    fun openInNoteEditor(onReady: (NoteEditorArgs) -> Unit) {
        val state = _uiState.value
        val payload = state.pendingShare ?: return
        if (state.isSaving) return

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            val importedAttachments = importSharedUrisOrReportError(payload) ?: return@launch
            val baseText = buildCombinedText(
                sharedText = payload.text,
                caption = state.caption
            )
            val attachmentTokens = importedAttachments.joinToString("\n") { attachment ->
                MarkdownFormatter.attachmentToken(attachment)
            }
            val initialBody = listOfNotNull(
                baseText.takeIf { it.isNotBlank() },
                attachmentTokens.takeIf { it.isNotBlank() }
            ).joinToString("\n\n")

            if (importedAttachments.isNotEmpty()) {
                captureUseCases.saveDraft(
                    DraftModel(
                        id = DraftRepositoryImpl.noteDraftId(state.selectedSpaceId, targetItemId = null),
                        spaceId = state.selectedSpaceId,
                        targetItemId = null,
                        title = payload.title,
                        bodyText = initialBody,
                        attachments = importedAttachments,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }

            val editorArgs = NoteEditorArgs(
                spaceId = state.selectedSpaceId,
                itemId = null,
                initialTitle = payload.title,
                initialBody = initialBody
            )
            captureUseCases.resetImportState()
            _uiState.update {
                it.copy(
                    pendingShare = null,
                    caption = "",
                    isSaving = false,
                    errorMessage = null
                )
            }
            onReady(editorArgs)
        }
    }

    private suspend fun importSharedUrisOrReportError(
        payload: PendingSharePayload
    ): List<AttachmentModel>? {
        if (payload.uris.isEmpty()) return emptyList()
        return try {
            val uris = payload.uris.map { it.uri }
            val result = captureUseCases.importUris(uris, payload.rawMimeType)
            result.fold(
                onSuccess = { importResult ->
                    if (importResult.attachments.isEmpty() && importResult.failedCount > 0) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = importResult.errors.firstOrNull()
                                    ?: "Permission or I/O error reading shared file."
                            )
                        }
                        null
                    } else {
                        importResult.attachments
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = toRecoverableMessage(error)
                        )
                    }
                    null
                }
            )
        } catch (ce: CancellationException) {
            _uiState.update { it.copy(isSaving = false) }
            throw ce
        } catch (se: SecurityException) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    errorMessage = "Permission to read the shared file expired. Please share it again."
                )
            }
            null
        } catch (io: IOException) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    errorMessage = io.message ?: "Unable to read shared file."
                )
            }
            null
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    errorMessage = toRecoverableMessage(e)
                )
            }
            null
        }
    }

    private fun buildCombinedText(sharedText: String?, caption: String): String {
        val cleanShared = sharedText?.trim().orEmpty()
        val cleanCaption = caption.trim()
        return when {
            cleanShared.isNotEmpty() && cleanCaption.isNotEmpty() -> "$cleanShared\n\n$cleanCaption"
            cleanShared.isNotEmpty() -> cleanShared
            else -> cleanCaption
        }
    }

    private fun toRecoverableMessage(error: Throwable): String {
        return when (error) {
            is SecurityException -> "Permission to access the shared content was revoked."
            is IOException -> error.message ?: "Unable to import shared content."
            else -> error.message ?: "Failed to process shared content."
        }
    }

    companion object {
        const val DEFAULT_SPACE_ID = "inbox"
        const val EXTRA_NAV_ACTION = "EXTRA_NAV_ACTION"
        const val NAV_ACTION_QUICK_CAPTURE = "quick_capture"
        const val NAV_ACTION_OPEN_REVIEW = "open_review"
        const val NAV_ACTION_SEARCH_LIBRARY = "search_library"
    }
}
