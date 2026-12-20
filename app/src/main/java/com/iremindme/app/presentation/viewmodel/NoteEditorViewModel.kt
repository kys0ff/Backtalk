package com.iremindme.app.presentation.viewmodel

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.domain.markdown.MarkdownFormatter
import com.iremindme.app.domain.markdown.MarkdownSnapshot
import com.iremindme.app.domain.markdown.MarkdownTransformResult
import com.iremindme.app.domain.markdown.MarkdownUndoRedoStack
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.StatusMessage
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.editor.NoteEditorUiState
import com.iremindme.app.presentation.state.editor.NoteSaveStatus
import com.iremindme.app.util.AudioPlayer
import java.io.File
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NoteEditorViewModel(
    private val args: NoteEditorArgs,
    private val captureUseCases: CaptureUseCases,
    private val audioPlayer: AudioPlayer
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NoteEditorUiState(
            spaceId = args.spaceId,
            itemId = args.itemId
        )
    )
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    private val undoRedoStack = MarkdownUndoRedoStack()
    private val draftId: String = DraftRepositoryImpl.noteDraftId(args.spaceId, args.itemId)

    private var baselineTitle: String = ""
    private var baselineBody: String = ""
    private var baselinePriority: String = ItemPriority.NORMAL
    private var baselineReminderTriggerAt: Long? = null
    private var baselineAttachmentIds: Set<String> = emptySet()
    private var sessionAddedPaths: MutableSet<String> = linkedSetOf()
    private var currentItemId: String? = args.itemId

    private var autosaveJob: Job? = null
    private var statusJob: Job? = null
    private var hasCommittedOrDiscarded: Boolean = false
    private var isNavigatingBack: Boolean = false

    init {
        observeAttachmentImport()
        observeAudioPlayer()
        loadInitialNote()
    }

    private fun observeAttachmentImport() {
        viewModelScope.launch {
            captureUseCases.importState.collect { importState ->
                _uiState.update { it.copy(importState = importState) }
            }
        }
    }

    private fun observeAudioPlayer() {
        viewModelScope.launch {
            audioPlayer.isPlaying.collect { playing ->
                val currentPath = audioPlayer.currentPath.value
                _uiState.update {
                    it.copy(
                        playingAudioPath = if (playing) currentPath else null,
                        audioPlaybackProgress = if (playing) it.audioPlaybackProgress else 0f
                    )
                }
            }
        }
        viewModelScope.launch {
            audioPlayer.progress.collect { progress ->
                if (audioPlayer.isPlaying.value) {
                    _uiState.update { it.copy(audioPlaybackProgress = progress) }
                }
            }
        }
    }

    private fun loadInitialNote() {
        viewModelScope.launch {
            val existingItem = args.itemId?.let { captureUseCases.getItemSync(it) }
            val existingDraft = captureUseCases.getNoteDraft(args.spaceId, args.itemId)

            val resolvedTitle: String
            val resolvedBody: String
            val resolvedAttachments: List<AttachmentModel>
            val resolvedPriority: String
            val resolvedReminder: Long?
            var restoredFromDraft = false

            if (existingItem != null) {
                baselineTitle = existingItem.title.orEmpty()
                baselineBody = existingItem.bodyMarkdown
                baselinePriority = existingItem.priority
                baselineReminder = existingItem.reminderPolicy?.takeIf { it.isEnabled }?.nextTriggerAt
                baselineAttachmentIds = existingItem.attachments.map { it.id }.toSet()

                resolvedPriority = existingItem.priority
                resolvedReminder = baselineReminder

                if (existingDraft != null && existingDraft.updatedAt >= existingItem.updatedAt) {
                    resolvedTitle = existingDraft.title.orEmpty()
                    resolvedBody = existingDraft.bodyText
                    resolvedAttachments = existingDraft.attachments
                    restoredFromDraft = true
                } else {
                    resolvedTitle = baselineTitle
                    resolvedBody = baselineBody
                    resolvedAttachments = existingItem.attachments
                }
            } else {
                baselineTitle = ""
                baselineBody = ""
                baselinePriority = ItemPriority.NORMAL
                baselineReminder = null
                baselineAttachmentIds = emptySet()
                resolvedPriority = ItemPriority.NORMAL
                resolvedReminder = null

                val hasDraftContent = existingDraft != null && (
                    !existingDraft.title.isNullOrBlank() ||
                        existingDraft.bodyText.isNotBlank() ||
                        existingDraft.attachments.isNotEmpty()
                    )
                if (hasDraftContent) {
                    val draft = existingDraft
                    resolvedTitle = draft.title.orEmpty()
                    resolvedBody = draft.bodyText
                    resolvedAttachments = draft.attachments
                    restoredFromDraft = true
                } else {
                    resolvedTitle = args.initialTitle.orEmpty()
                    resolvedBody = args.initialBody.orEmpty()
                    resolvedAttachments = emptyList()
                }
            }

            val initialSelection = TextRange(resolvedBody.length)
            undoRedoStack.reset(
                MarkdownSnapshot(
                    title = resolvedTitle,
                    body = resolvedBody,
                    selection = initialSelection
                )
            )

            val isDirty = computeIsDirty(
                title = resolvedTitle,
                body = resolvedBody,
                priority = resolvedPriority,
                reminder = resolvedReminder,
                attachments = resolvedAttachments
            )

            _uiState.update {
                it.copy(
                    isLoading = false,
                    itemId = existingItem?.id ?: args.itemId,
                    title = resolvedTitle,
                    bodyValue = TextFieldValue(text = resolvedBody, selection = initialSelection),
                    priority = resolvedPriority,
                    reminderTriggerAt = resolvedReminder,
                    attachments = resolvedAttachments.toPersistentList(),
                    checklistEntries = MarkdownFormatter.extractChecklistEntries(resolvedBody).toPersistentList(),
                    canUndo = undoRedoStack.canUndo,
                    canRedo = undoRedoStack.canRedo,
                    isDirty = isDirty,
                    restoredFromDraft = restoredFromDraft,
                    saveStatus = if (restoredFromDraft) NoteSaveStatus.Saved else NoteSaveStatus.Idle
                )
            }
        }
    }

    private var baselineReminder: Long?
        get() = baselineReminderTriggerAt
        set(value) {
            baselineReminderTriggerAt = value
        }

    fun onTitleChange(newTitle: String) {
        val currentBody = _uiState.value.bodyValue
        undoRedoStack.recordTypingEdit(
            title = newTitle,
            body = currentBody.text,
            selection = currentBody.selection
        )
        updateEditorContentState(
            title = newTitle,
            bodyValue = currentBody
        )
        scheduleDraftAutosave()
    }

    fun onBodyValueChange(newValue: TextFieldValue) {
        val currentTitle = _uiState.value.title
        val textChanged = newValue.text != _uiState.value.bodyValue.text
        if (textChanged) {
            undoRedoStack.recordTypingEdit(
                title = currentTitle,
                body = newValue.text,
                selection = newValue.selection
            )
        }
        updateEditorContentState(
            title = currentTitle,
            bodyValue = newValue
        )
        if (textChanged) {
            scheduleDraftAutosave()
        }
    }

    fun applyHeading(level: Int) = applyTransform { text, selection ->
        MarkdownFormatter.toggleHeading(text, selection, level)
    }

    fun toggleBold() = applyTransform { text, selection ->
        MarkdownFormatter.toggleBold(text, selection)
    }

    fun toggleItalic() = applyTransform { text, selection ->
        MarkdownFormatter.toggleItalic(text, selection)
    }

    fun toggleUnderline() = applyTransform { text, selection ->
        MarkdownFormatter.toggleUnderline(text, selection)
    }

    fun toggleStrikethrough() = applyTransform { text, selection ->
        MarkdownFormatter.toggleStrikethrough(text, selection)
    }

    fun toggleBulletList() = applyTransform { text, selection ->
        MarkdownFormatter.toggleBulletList(text, selection)
    }

    fun toggleNumberedList() = applyTransform { text, selection ->
        MarkdownFormatter.toggleNumberedList(text, selection)
    }

    fun toggleChecklist() = applyTransform { text, selection ->
        MarkdownFormatter.toggleChecklist(text, selection)
    }

    fun toggleInlineCode() = applyTransform { text, selection ->
        MarkdownFormatter.toggleInlineCode(text, selection)
    }

    fun insertCodeBlock(language: String = "") = applyTransform { text, selection ->
        MarkdownFormatter.insertCodeBlock(text, selection, language)
    }

    fun openLinkDialog() {
        _uiState.update { it.copy(showLinkDialog = true) }
    }

    fun dismissLinkDialog() {
        _uiState.update { it.copy(showLinkDialog = false) }
    }

    fun insertLink(url: String, label: String? = null) {
        _uiState.update { it.copy(showLinkDialog = false) }
        applyTransform { text, selection ->
            MarkdownFormatter.insertLink(text, selection, url, label)
        }
    }

    fun undo() {
        val snapshot = undoRedoStack.undo() ?: return
        val restoredValue = TextFieldValue(
            text = snapshot.body,
            selection = clampSelection(snapshot.selection, snapshot.body.length)
        )
        updateEditorContentState(
            title = snapshot.title,
            bodyValue = restoredValue
        )
        scheduleDraftAutosave()
    }

    fun redo() {
        val snapshot = undoRedoStack.redo() ?: return
        val restoredValue = TextFieldValue(
            text = snapshot.body,
            selection = clampSelection(snapshot.selection, snapshot.body.length)
        )
        updateEditorContentState(
            title = snapshot.title,
            bodyValue = restoredValue
        )
        scheduleDraftAutosave()
    }

    fun toggleReadingMode() {
        undoRedoStack.forceFlush()
        _uiState.update { it.copy(isReadingMode = !it.isReadingMode) }
    }

    fun setReadingMode(enabled: Boolean) {
        undoRedoStack.forceFlush()
        _uiState.update { it.copy(isReadingMode = enabled) }
    }

    fun toggleChecklistInReadingMode(lineIndex: Int) {
        val state = _uiState.value
        val updatedBody = MarkdownFormatter.toggleChecklistLine(state.bodyValue.text, lineIndex)
        if (updatedBody == state.bodyValue.text) return
        val clampedSel = clampSelection(state.bodyValue.selection, updatedBody.length)
        undoRedoStack.recordDiscreteEdit(
            title = state.title,
            body = updatedBody,
            selection = clampedSel
        )
        updateEditorContentState(
            title = state.title,
            bodyValue = TextFieldValue(text = updatedBody, selection = clampedSel)
        )
        scheduleDraftAutosave()
    }

    fun updatePriority(priority: String) {
        _uiState.update { state ->
            state.copy(
                priority = priority,
                isDirty = computeIsDirty(
                    title = state.title,
                    body = state.bodyValue.text,
                    priority = priority,
                    reminder = state.reminderTriggerAt,
                    attachments = state.attachments
                )
            )
        }
    }

    fun openReminderDialog() {
        _uiState.update { it.copy(showReminderDialog = true) }
    }

    fun dismissReminderDialog() {
        _uiState.update { it.copy(showReminderDialog = false) }
    }

    fun setReminder(triggerAtMillis: Long?) {
        _uiState.update { state ->
            state.copy(
                showReminderDialog = false,
                reminderTriggerAt = triggerAtMillis,
                isDirty = computeIsDirty(
                    title = state.title,
                    body = state.bodyValue.text,
                    priority = state.priority,
                    reminder = triggerAtMillis,
                    attachments = state.attachments
                )
            )
        }
    }

    fun importAttachments(
        uris: List<Uri>,
        insertInline: Boolean = true,
        mimeTypeHint: String? = null
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            try {
                captureUseCases.importUris(uris, mimeTypeHint)
                    .onSuccess { result ->
                        if (result.attachments.isEmpty()) return@onSuccess
                        result.attachments.forEach { sessionAddedPaths += it.localPath }
                        val state = _uiState.value
                        var updatedBody = state.bodyValue
                        if (insertInline) {
                            result.attachments.forEach { attachment ->
                                val res = MarkdownFormatter.insertAttachmentToken(
                                    text = updatedBody.text,
                                    selection = updatedBody.selection,
                                    attachment = attachment
                                )
                                updatedBody = TextFieldValue(res.text, res.selection)
                            }
                            undoRedoStack.recordDiscreteEdit(
                                title = state.title,
                                body = updatedBody.text,
                                selection = updatedBody.selection
                            )
                        }
                        val mergedAttachments = (state.attachments + result.attachments)
                            .distinctBy { it.id }
                            .toPersistentList()

                        _uiState.update { current ->
                            current.copy(
                                attachments = mergedAttachments,
                                bodyValue = updatedBody,
                                checklistEntries = MarkdownFormatter.extractChecklistEntries(updatedBody.text)
                                    .toPersistentList(),
                                canUndo = undoRedoStack.canUndo,
                                canRedo = undoRedoStack.canRedo,
                                isDirty = computeIsDirty(
                                    title = current.title,
                                    body = updatedBody.text,
                                    priority = current.priority,
                                    reminder = current.reminderTriggerAt,
                                    attachments = mergedAttachments
                                )
                            )
                        }
                        scheduleDraftAutosave()
                        if (result.failedCount > 0) {
                            showStatus(
                                ScaffoldStatus.Warning,
                                result.errors.firstOrNull() ?: "Some attachments failed to import"
                            )
                        }
                    }
                    .onFailure { error ->
                        showStatus(ScaffoldStatus.Error, error.message ?: "Attachment import failed")
                    }
            } catch (_: CancellationException) {
                // Reflected in importState = Cancelled
            }
        }
    }

    fun cancelAttachmentImport() {
        captureUseCases.cancelActiveImport()
    }

    fun insertAttachmentInline(attachment: AttachmentModel) {
        applyTransform { text, selection ->
            MarkdownFormatter.insertAttachmentToken(text, selection, attachment)
        }
    }

    fun removeAttachment(attachmentId: String) {
        val state = _uiState.value
        val removed = state.attachments.firstOrNull { it.id == attachmentId } ?: return
        if (audioPlayer.currentPath.value == removed.localPath) {
            audioPlayer.stop()
        }

        val updatedBodyText = MarkdownFormatter.stripAttachmentToken(state.bodyValue.text, attachmentId)
        val updatedSelection = clampSelection(state.bodyValue.selection, updatedBodyText.length)
        if (updatedBodyText != state.bodyValue.text) {
            undoRedoStack.recordDiscreteEdit(
                title = state.title,
                body = updatedBodyText,
                selection = updatedSelection
            )
        }
        val updatedAttachments = state.attachments
            .filterNot { it.id == attachmentId }
            .toPersistentList()

        _uiState.update { current ->
            current.copy(
                attachments = updatedAttachments,
                bodyValue = TextFieldValue(text = updatedBodyText, selection = updatedSelection),
                checklistEntries = MarkdownFormatter.extractChecklistEntries(updatedBodyText)
                    .toPersistentList(),
                canUndo = undoRedoStack.canUndo,
                canRedo = undoRedoStack.canRedo,
                isDirty = computeIsDirty(
                    title = current.title,
                    body = updatedBodyText,
                    priority = current.priority,
                    reminder = current.reminderTriggerAt,
                    attachments = updatedAttachments
                )
            )
        }
        viewModelScope.launch {
            persistDraftSnapshot(_uiState.value)
            captureUseCases.deleteManagedFileIfOrphaned(removed.localPath)
        }
    }

    fun toggleAudioPlayback(localPath: String) {
        if (audioPlayer.currentPath.value == localPath) {
            if (audioPlayer.isPlaying.value) {
                audioPlayer.pause()
            } else {
                audioPlayer.resume()
            }
        } else {
            audioPlayer.playFile(File(localPath))
        }
    }

    fun saveDraftNow() {
        if (_uiState.value.isLoading || hasCommittedOrDiscarded || isNavigatingBack) return
        autosaveJob?.cancel()
        val snapshot = _uiState.value
        viewModelScope.launch {
            persistDraftSnapshot(snapshot)
        }
    }

    fun saveNote(onSaved: (InformationItemModel) -> Unit = {}) {
        val state = _uiState.value
        if (!state.hasContent) {
            showStatus(ScaffoldStatus.Warning, "Note is empty")
            return
        }
        autosaveJob?.cancel()
        _uiState.update { it.copy(saveStatus = NoteSaveStatus.Saving) }

        viewModelScope.launch {
            captureUseCases.saveNote(
                itemId = currentItemId,
                spaceId = args.spaceId,
                title = state.title.takeIf { it.isNotBlank() },
                bodyMarkdown = state.bodyValue.text,
                priority = state.priority,
                attachments = state.attachments.toList(),
                reminderTriggerAt = state.reminderTriggerAt
            ).onSuccess { savedItem ->
                hasCommittedOrDiscarded = true
                currentItemId = savedItem.id
                baselineTitle = savedItem.title.orEmpty()
                baselineBody = savedItem.bodyMarkdown
                baselinePriority = savedItem.priority
                baselineReminderTriggerAt = savedItem.reminderPolicy?.takeIf { it.isEnabled }?.nextTriggerAt
                baselineAttachmentIds = savedItem.attachments.map { it.id }.toSet()
                sessionAddedPaths.clear()

                _uiState.update { current ->
                    current.copy(
                        itemId = savedItem.id,
                        attachments = savedItem.attachments.toPersistentList(),
                        isDirty = false,
                        restoredFromDraft = false,
                        saveStatus = NoteSaveStatus.Saved
                    )
                }
                onSaved(savedItem)
            }.onFailure { error ->
                _uiState.update { it.copy(saveStatus = NoteSaveStatus.Error) }
                showStatus(ScaffoldStatus.Error, error.message ?: "Failed to save note")
            }
        }
    }

    fun onNavigateBack(onComplete: () -> Unit) {
        val state = _uiState.value
        if (hasCommittedOrDiscarded || isNavigatingBack || state.saveStatus == NoteSaveStatus.Saving) return
        isNavigatingBack = true
        autosaveJob?.cancel()
        audioPlayer.stop()

        if (!state.hasContent) {
            viewModelScope.launch {
                hasCommittedOrDiscarded = true
                captureUseCases.deleteDraft(draftId, cleanupOrphanFiles = true)
                onComplete()
            }
            return
        }

        val shouldCommit = state.isDirty || (currentItemId == null && state.hasContent)
        if (!shouldCommit) {
            viewModelScope.launch {
                hasCommittedOrDiscarded = true
                captureUseCases.deleteDraft(draftId, cleanupOrphanFiles = false)
                onComplete()
            }
            return
        }

        _uiState.update { it.copy(saveStatus = NoteSaveStatus.Saving) }
        viewModelScope.launch {
            captureUseCases.saveNote(
                itemId = currentItemId,
                spaceId = args.spaceId,
                title = state.title.takeIf { it.isNotBlank() },
                bodyMarkdown = state.bodyValue.text,
                priority = state.priority,
                attachments = state.attachments.toList(),
                reminderTriggerAt = state.reminderTriggerAt
            ).onSuccess { savedItem ->
                hasCommittedOrDiscarded = true
                currentItemId = savedItem.id
                _uiState.update { it.copy(isDirty = false, saveStatus = NoteSaveStatus.Saved) }
                onComplete()
            }.onFailure { error ->
                isNavigatingBack = false
                _uiState.update { it.copy(saveStatus = NoteSaveStatus.Error) }
                showStatus(ScaffoldStatus.Error, error.message ?: "Failed to save note")
            }
        }
    }

    fun requestDiscardDraft() {
        val state = _uiState.value
        if (!state.isDirty && !state.restoredFromDraft) {
            _uiState.update { it.copy(showDiscardConfirmation = true) }
            return
        }
        _uiState.update { it.copy(showDiscardConfirmation = true) }
    }

    fun dismissDiscardConfirmation() {
        _uiState.update { it.copy(showDiscardConfirmation = false) }
    }

    fun discardDraft(onDiscarded: () -> Unit) {
        autosaveJob?.cancel()
        audioPlayer.stop()
        _uiState.update { it.copy(showDiscardConfirmation = false) }
        val extraPaths = sessionAddedPaths.toList()
        viewModelScope.launch {
            hasCommittedOrDiscarded = true
            captureUseCases.deleteDraft(draftId, cleanupOrphanFiles = true)
            extraPaths.forEach { captureUseCases.deleteManagedFileIfOrphaned(it) }
            onDiscarded()
        }
    }

    fun requestDeleteNote() {
        _uiState.update { it.copy(showDeleteConfirmation = true) }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update { it.copy(showDeleteConfirmation = false) }
    }

    fun deleteNote(onDeleted: () -> Unit) {
        autosaveJob?.cancel()
        audioPlayer.stop()
        _uiState.update { it.copy(showDeleteConfirmation = false) }
        val targetId = currentItemId
        if (targetId == null) {
            discardDraft(onDeleted)
            return
        }
        val extraPaths = sessionAddedPaths.toList()
        viewModelScope.launch {
            hasCommittedOrDiscarded = true
            captureUseCases.deleteDraft(draftId, cleanupOrphanFiles = true)
            extraPaths.forEach { captureUseCases.deleteManagedFileIfOrphaned(it) }
            captureUseCases.deleteItems(listOf(targetId))
                .onSuccess { onDeleted() }
                .onFailure { error ->
                    hasCommittedOrDiscarded = false
                    showStatus(ScaffoldStatus.Error, error.message ?: "Failed to delete note")
                }
        }
    }

    fun dismissStatus() {
        statusJob?.cancel()
        _uiState.update { it.copy(scaffoldStatus = ScaffoldStatus.None, scaffoldMessage = null) }
    }

    private inline fun applyTransform(
        transform: (String, TextRange) -> MarkdownTransformResult
    ) {
        val state = _uiState.value
        val result = transform(state.bodyValue.text, state.bodyValue.selection)
        val newValue = TextFieldValue(
            text = result.text,
            selection = clampSelection(result.selection, result.text.length)
        )
        undoRedoStack.recordDiscreteEdit(
            title = state.title,
            body = newValue.text,
            selection = newValue.selection
        )
        updateEditorContentState(
            title = state.title,
            bodyValue = newValue
        )
        scheduleDraftAutosave()
    }

    private fun updateEditorContentState(
        title: String,
        bodyValue: TextFieldValue
    ) {
        val state = _uiState.value
        val checklists = MarkdownFormatter.extractChecklistEntries(bodyValue.text).toPersistentList()
        val isDirty = computeIsDirty(
            title = title,
            body = bodyValue.text,
            priority = state.priority,
            reminder = state.reminderTriggerAt,
            attachments = state.attachments
        )
        _uiState.update {
            it.copy(
                title = title,
                bodyValue = bodyValue,
                checklistEntries = checklists,
                canUndo = undoRedoStack.canUndo,
                canRedo = undoRedoStack.canRedo,
                isDirty = isDirty,
                saveStatus = if (isDirty) NoteSaveStatus.Idle else it.saveStatus
            )
        }
    }

    private fun computeIsDirty(
        title: String,
        body: String,
        priority: String,
        reminder: Long?,
        attachments: List<AttachmentModel>
    ): Boolean {
        val attachmentIds = attachments.map { it.id }.toSet()
        return title != baselineTitle ||
            body != baselineBody ||
            priority != baselinePriority ||
            reminder != baselineReminderTriggerAt ||
            attachmentIds != baselineAttachmentIds
    }

    private fun scheduleDraftAutosave() {
        if (hasCommittedOrDiscarded) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            persistDraftSnapshot(_uiState.value)
        }
    }

    private suspend fun persistDraftSnapshot(state: NoteEditorUiState) {
        if (hasCommittedOrDiscarded) return
        if (!state.hasContent) {
            captureUseCases.deleteDraft(draftId, cleanupOrphanFiles = false)
            _uiState.update { it.copy(saveStatus = NoteSaveStatus.Idle) }
            return
        }
        _uiState.update { it.copy(saveStatus = NoteSaveStatus.Saving) }
        captureUseCases.saveDraft(
            DraftModel(
                id = draftId,
                spaceId = args.spaceId,
                targetItemId = currentItemId,
                title = state.title.takeIf { it.isNotBlank() },
                bodyText = state.bodyValue.text,
                attachments = state.attachments.toList(),
                updatedAt = System.currentTimeMillis()
            )
        )
        _uiState.update { it.copy(saveStatus = NoteSaveStatus.Saved) }
    }

    private fun clampSelection(selection: TextRange, maxLen: Int): TextRange {
        val start = selection.start.coerceIn(0, maxLen)
        val end = selection.end.coerceIn(0, maxLen)
        return TextRange(start, end)
    }

    private fun showStatus(status: ScaffoldStatus, message: String, autoDismissMs: Long = 3_000L) {
        statusJob?.cancel()
        _uiState.update {
            it.copy(
                scaffoldStatus = status,
                scaffoldMessage = StatusMessage.Text(message)
            )
        }
        if (autoDismissMs > 0L) {
            statusJob = viewModelScope.launch {
                delay(autoDismissMs)
                dismissStatus()
            }
        }
    }

    override fun onCleared() {
        autosaveJob?.cancel()
        statusJob?.cancel()
        audioPlayer.stop()
        super.onCleared()
    }

    private companion object {
        const val AUTOSAVE_DEBOUNCE_MS = 600L
    }
}
