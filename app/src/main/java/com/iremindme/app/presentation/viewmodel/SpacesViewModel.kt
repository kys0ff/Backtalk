package com.iremindme.app.presentation.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.domain.markdown.MarkdownFormatter
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.StatusMessage
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.spaces.QuickCaptureSheetState
import com.iremindme.app.presentation.state.spaces.SpaceEditorDialogState
import com.iremindme.app.presentation.state.spaces.SpacesUiState
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.AudioRecorder
import java.io.File
import java.util.Locale
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SpacesViewModel(
    private val application: Application,
    private val spaceUseCases: SpaceUseCases,
    private val captureUseCases: CaptureUseCases,
    private val audioPlayer: AudioPlayer
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(SpacesUiState())
    val uiState: StateFlow<SpacesUiState> = _uiState.asStateFlow()

    private val audioRecorder by lazy { AudioRecorder(application) }
    private var recordingTimerJob: Job? = null
    private var recordingStartTimeMs: Long = 0L
    private var statusDismissJob: Job? = null
    private var allRawSpaces: List<SpaceModel> = emptyList()

    init {
        observeSpaces()
        observeAttachmentImport()
        observeAudio()
    }

    private fun observeSpaces() {
        viewModelScope.launch {
            spaceUseCases.observeSpaces(includeArchived = true).collect { spaces ->
                allRawSpaces = spaces
                recomputeSpaceSections()
            }
        }
    }

    private fun observeAttachmentImport() {
        viewModelScope.launch {
            captureUseCases.importState.collect { importState ->
                _uiState.update { state ->
                    val sheet = state.quickCaptureSheet ?: return@update state
                    state.copy(quickCaptureSheet = sheet.copy(importState = importState))
                }
            }
        }
    }

    private fun observeAudio() {
        viewModelScope.launch {
            audioRecorder.amplitudes.collect { amplitudes ->
                _uiState.update { state ->
                    val sheet = state.quickCaptureSheet ?: return@update state
                    if (!sheet.isRecording) return@update state
                    state.copy(
                        quickCaptureSheet = sheet.copy(
                            recordingAmplitudes = amplitudes.toPersistentList()
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            audioPlayer.isPlaying.collect { playing ->
                val currentPath = audioPlayer.currentPath.value
                _uiState.update { state ->
                    val sheet = state.quickCaptureSheet ?: return@update state
                    state.copy(
                        quickCaptureSheet = sheet.copy(
                            playingVoicePath = if (playing) currentPath else null
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            audioPlayer.progress.collect { progress ->
                _uiState.update { state ->
                    val sheet = state.quickCaptureSheet ?: return@update state
                    if (sheet.playingVoicePath == null) return@update state
                    state.copy(
                        quickCaptureSheet = sheet.copy(voicePlaybackProgress = progress)
                    )
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        recomputeSpaceSections()
    }

    fun toggleArchivedSection() {
        _uiState.update { it.copy(showArchivedSection = !it.showArchivedSection) }
    }

    fun openCreateSpaceDialog() {
        _uiState.update {
            it.copy(editorDialog = SpaceEditorDialogState())
        }
    }

    fun openEditSpaceDialog(space: SpaceModel) {
        _uiState.update {
            it.copy(
                editorDialog = SpaceEditorDialogState(
                    editingSpaceId = space.id,
                    isDefaultSpace = space.isDefault,
                    name = space.name,
                    description = space.description.orEmpty(),
                    icon = space.icon,
                    colorToken = space.colorToken,
                    isBiometricLocked = space.isBiometricLocked,
                    reminderDefault = space.reminderDefault ?: SpaceReminderDefault()
                )
            )
        }
    }

    fun updateEditorName(name: String) {
        _uiState.update { state ->
            val dialog = state.editorDialog ?: return@update state
            state.copy(editorDialog = dialog.copy(name = name, nameError = null))
        }
    }

    fun updateEditorDescription(description: String) {
        _uiState.update { state ->
            val dialog = state.editorDialog ?: return@update state
            state.copy(editorDialog = dialog.copy(description = description))
        }
    }

    fun updateEditorIcon(icon: String) {
        _uiState.update { state ->
            val dialog = state.editorDialog ?: return@update state
            state.copy(editorDialog = dialog.copy(icon = icon))
        }
    }

    fun updateEditorColor(colorToken: String) {
        _uiState.update { state ->
            val dialog = state.editorDialog ?: return@update state
            state.copy(editorDialog = dialog.copy(colorToken = colorToken))
        }
    }

    fun updateEditorBiometricLock(enabled: Boolean) {
        _uiState.update { state ->
            val dialog = state.editorDialog ?: return@update state
            state.copy(editorDialog = dialog.copy(isBiometricLocked = enabled))
        }
    }

    fun updateEditorReminderDefault(reminderDefault: SpaceReminderDefault?) {
        _uiState.update { state ->
            val dialog = state.editorDialog ?: return@update state
            state.copy(
                editorDialog = dialog.copy(
                    reminderDefault = reminderDefault ?: SpaceReminderDefault()
                )
            )
        }
    }

    fun saveSpaceEditor() {
        val dialog = _uiState.value.editorDialog ?: return
        val trimmedName = dialog.name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update {
                it.copy(editorDialog = dialog.copy(nameError = "Space name cannot be empty"))
            }
            return
        }
        _uiState.update { it.copy(editorDialog = dialog.copy(isSaving = true)) }
        viewModelScope.launch {
            val result = if (dialog.editingSpaceId == null) {
                spaceUseCases.createSpace(
                    name = trimmedName,
                    description = dialog.description,
                    icon = dialog.icon,
                    colorToken = dialog.colorToken,
                    reminderDefault = dialog.reminderDefault
                ).onSuccess { created ->
                    if (dialog.isBiometricLocked) {
                        spaceUseCases.setBiometricLocked(created.id, true)
                    }
                }.map { Unit }
            } else {
                spaceUseCases.updateSpace(
                    id = dialog.editingSpaceId,
                    name = trimmedName,
                    description = dialog.description,
                    icon = dialog.icon,
                    colorToken = dialog.colorToken,
                    reminderDefault = dialog.reminderDefault
                ).onSuccess {
                    spaceUseCases.setBiometricLocked(dialog.editingSpaceId, dialog.isBiometricLocked)
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(editorDialog = null) }
                showStatus(
                    ScaffoldStatus.Info,
                    if (dialog.editingSpaceId == null) "Space created" else "Space updated"
                )
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        editorDialog = dialog.copy(
                            isSaving = false,
                            nameError = error.message ?: "Failed to save space"
                        )
                    )
                }
            }
        }
    }

    fun dismissSpaceEditor() {
        _uiState.update { it.copy(editorDialog = null) }
    }

    fun togglePinSpace(spaceId: String) {
        viewModelScope.launch {
            spaceUseCases.togglePinSpace(spaceId)
        }
    }

    fun setSpaceArchived(spaceId: String, archived: Boolean) {
        viewModelScope.launch {
            spaceUseCases.setArchived(spaceId, archived)
                .onSuccess {
                    showStatus(
                        ScaffoldStatus.Info,
                        if (archived) "Space archived" else "Space restored"
                    )
                }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Unable to update space")
                }
        }
    }

    fun moveSpaceOrder(spaceId: String, moveUp: Boolean) {
        val activeIds = allRawSpaces
            .filter { !it.isArchived }
            .sortedWith(compareBy<SpaceModel> { it.sortOrder }.thenBy { it.createdAt })
            .map { it.id }
            .toMutableList()
        val index = activeIds.indexOf(spaceId)
        if (index == -1) return
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in activeIds.indices) return
        activeIds.removeAt(index)
        activeIds.add(targetIndex, spaceId)
        viewModelScope.launch {
            spaceUseCases.reorderSpaces(activeIds)
        }
    }

    fun requestDeleteSpace(space: SpaceModel) {
        _uiState.update { it.copy(spacePendingDelete = space) }
    }

    fun confirmDeleteSpace() {
        val space = _uiState.value.spacePendingDelete ?: return
        _uiState.update { it.copy(spacePendingDelete = null) }
        viewModelScope.launch {
            spaceUseCases.deleteCustomSpace(space.id)
                .onSuccess {
                    showStatus(ScaffoldStatus.Info, "Space deleted; items moved to Inbox")
                }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Cannot delete space")
                }
        }
    }

    fun dismissDeleteSpace() {
        _uiState.update { it.copy(spacePendingDelete = null) }
    }

    fun updateSpaceReminderDefault(spaceId: String, reminderDefault: SpaceReminderDefault?) {
        viewModelScope.launch {
            val space = spaceUseCases.getSpaceById(spaceId)
            if (space == null) {
                showStatus(ScaffoldStatus.Error, "Space not found")
                return@launch
            }
            spaceUseCases.updateSpace(
                id = space.id,
                name = space.name,
                description = space.description,
                icon = space.icon,
                colorToken = space.colorToken,
                reminderDefault = reminderDefault
            ).onSuccess {
                showStatus(ScaffoldStatus.Info, "Space reminder defaults saved")
            }.onFailure { error ->
                showStatus(ScaffoldStatus.Error, error.message ?: "Failed to update space defaults")
            }
        }
    }

    fun openQuickCaptureSheet(targetSpaceId: String = "inbox") {
        captureUseCases.resetImportState()
        val resolvedSpaceId = if (allRawSpaces.any { it.id == targetSpaceId && !it.isArchived }) {
            targetSpaceId
        } else {
            allRawSpaces.firstOrNull { !it.isArchived }?.id ?: "inbox"
        }
        _uiState.update {
            it.copy(quickCaptureSheet = QuickCaptureSheetState(targetSpaceId = resolvedSpaceId))
        }
    }

    fun dismissQuickCaptureSheet() {
        val sheet = _uiState.value.quickCaptureSheet ?: return
        if (sheet.isRecording) {
            recordingTimerJob?.cancel()
            audioRecorder.cancelRecording()
        }
        captureUseCases.cancelActiveImport()
        captureUseCases.resetImportState()
        audioPlayer.stop()
        val stagedPaths = sheet.stagedAttachments.map { it.localPath }.distinct()
        _uiState.update { it.copy(quickCaptureSheet = null) }
        if (stagedPaths.isNotEmpty()) {
            viewModelScope.launch {
                stagedPaths.forEach { captureUseCases.deleteManagedFileIfOrphaned(it) }
            }
        }
    }

    fun setQuickCaptureSpace(spaceId: String) {
        _uiState.update { state ->
            val sheet = state.quickCaptureSheet ?: return@update state
            state.copy(quickCaptureSheet = sheet.copy(targetSpaceId = spaceId))
        }
    }

    fun updateQuickCaptureText(text: String) {
        _uiState.update { state ->
            val sheet = state.quickCaptureSheet ?: return@update state
            state.copy(quickCaptureSheet = sheet.copy(text = text))
        }
    }

    fun updateQuickCaptureTitle(title: String) {
        _uiState.update { state ->
            val sheet = state.quickCaptureSheet ?: return@update state
            state.copy(quickCaptureSheet = sheet.copy(title = title))
        }
    }

    fun updateQuickCapturePriority(priority: String) {
        _uiState.update { state ->
            val sheet = state.quickCaptureSheet ?: return@update state
            state.copy(quickCaptureSheet = sheet.copy(priority = priority))
        }
    }

    fun addQuickCaptureTag(tag: String) {
        val clean = tag.trim().removePrefix("#").lowercase(Locale.ROOT)
        if (clean.isEmpty()) return
        _uiState.update { state ->
            val sheet = state.quickCaptureSheet ?: return@update state
            if (clean in sheet.tags) return@update state
            state.copy(quickCaptureSheet = sheet.copy(tags = (sheet.tags + clean).toPersistentList()))
        }
    }

    fun removeQuickCaptureTag(tag: String) {
        _uiState.update { state ->
            val sheet = state.quickCaptureSheet ?: return@update state
            state.copy(quickCaptureSheet = sheet.copy(tags = (sheet.tags - tag).toPersistentList()))
        }
    }

    fun setQuickCaptureReminder(triggerAtMillis: Long?) {
        _uiState.update { state ->
            val sheet = state.quickCaptureSheet ?: return@update state
            state.copy(quickCaptureSheet = sheet.copy(reminderTriggerAt = triggerAtMillis))
        }
    }

    fun importQuickCaptureAttachments(uris: List<Uri>, mimeTypeHint: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            try {
                captureUseCases.importUris(uris, mimeTypeHint)
                    .onSuccess { result ->
                        _uiState.update { state ->
                            val sheet = state.quickCaptureSheet ?: return@update state
                            val merged = (sheet.stagedAttachments + result.attachments)
                                .distinctBy { it.id }
                                .toPersistentList()
                            state.copy(quickCaptureSheet = sheet.copy(stagedAttachments = merged))
                        }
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
                // Handled by importState = Cancelled
            }
        }
    }

    fun cancelQuickCaptureImport() {
        captureUseCases.cancelActiveImport()
    }

    fun removeQuickCaptureAttachment(attachmentId: String) {
        val sheet = _uiState.value.quickCaptureSheet ?: return
        val removed = sheet.stagedAttachments.firstOrNull { it.id == attachmentId } ?: return
        if (sheet.playingVoicePath == removed.localPath) {
            audioPlayer.stop()
        }
        _uiState.update { state ->
            val currentSheet = state.quickCaptureSheet ?: return@update state
            state.copy(
                quickCaptureSheet = currentSheet.copy(
                    stagedAttachments = currentSheet.stagedAttachments
                        .filterNot { it.id == attachmentId }
                        .toPersistentList()
                )
            )
        }
        viewModelScope.launch {
            captureUseCases.deleteManagedFileIfOrphaned(removed.localPath)
        }
    }

    fun startQuickCaptureVoiceRecording() {
        val sheet = _uiState.value.quickCaptureSheet ?: return
        if (sheet.isRecording) return
        audioPlayer.stop()
        recordingStartTimeMs = System.currentTimeMillis()
        runCatching { audioRecorder.startRecording() }
            .onFailure { error ->
                showStatus(ScaffoldStatus.Error, error.message ?: "Unable to start recording")
                return
            }
        _uiState.update { state ->
            val current = state.quickCaptureSheet ?: return@update state
            state.copy(
                quickCaptureSheet = current.copy(
                    isRecording = true,
                    recordingSeconds = 0,
                    recordingAmplitudes = emptyList<Float>().toPersistentList()
                )
            )
        }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (_uiState.value.quickCaptureSheet?.isRecording == true) {
                delay(1_000L)
                _uiState.update { state ->
                    val current = state.quickCaptureSheet ?: return@update state
                    if (!current.isRecording) return@update state
                    state.copy(
                        quickCaptureSheet = current.copy(
                            recordingSeconds = current.recordingSeconds + 1
                        )
                    )
                }
            }
        }
    }

    fun stopQuickCaptureVoiceRecording() {
        val sheet = _uiState.value.quickCaptureSheet ?: return
        if (!sheet.isRecording) return
        recordingTimerJob?.cancel()
        val amplitudes = sheet.recordingAmplitudes.toList()
        val file = audioRecorder.stopRecording()
        val durationMs = (System.currentTimeMillis() - recordingStartTimeMs).coerceAtLeast(1L)
        _uiState.update { state ->
            val current = state.quickCaptureSheet ?: return@update state
            state.copy(
                quickCaptureSheet = current.copy(
                    isRecording = false,
                    recordingSeconds = 0
                )
            )
        }
        if (file == null) return
        viewModelScope.launch {
            captureUseCases.importVoiceRecording(file, durationMs, amplitudes)
                .onSuccess { voiceAttachment ->
                    _uiState.update { state ->
                        val current = state.quickCaptureSheet ?: return@update state
                        state.copy(
                            quickCaptureSheet = current.copy(
                                stagedAttachments = (current.stagedAttachments + voiceAttachment)
                                    .toPersistentList()
                            )
                        )
                    }
                }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Failed to save voice recording")
                }
        }
    }

    fun cancelQuickCaptureVoiceRecording() {
        recordingTimerJob?.cancel()
        audioRecorder.cancelRecording()
        _uiState.update { state ->
            val current = state.quickCaptureSheet ?: return@update state
            state.copy(
                quickCaptureSheet = current.copy(
                    isRecording = false,
                    recordingSeconds = 0,
                    recordingAmplitudes = emptyList<Float>().toPersistentList()
                )
            )
        }
    }

    fun toggleVoicePlayback(localPath: String) {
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

    fun prepareExpandToNoteEditor(onReady: (NoteEditorArgs) -> Unit) {
        val sheet = _uiState.value.quickCaptureSheet ?: return
        if (sheet.isRecording) {
            recordingTimerJob?.cancel()
            audioRecorder.cancelRecording()
        }
        captureUseCases.cancelActiveImport()
        captureUseCases.resetImportState()
        audioPlayer.stop()

        val initialTitle = sheet.title.trim().ifBlank { null }
        val baseText = sheet.text
        val attachmentTokens = sheet.stagedAttachments
            .filterNot { att -> baseText.contains("attachment://${att.id}") }
            .joinToString("\n") { att -> MarkdownFormatter.attachmentToken(att) }
        val body = listOfNotNull(
            baseText.takeIf { it.isNotBlank() },
            attachmentTokens.takeIf { it.isNotBlank() }
        ).joinToString("\n\n")
        val attachments = sheet.stagedAttachments.toList()
        val targetSpaceId = sheet.targetSpaceId

        viewModelScope.launch {
            if (initialTitle != null || body.isNotBlank() || attachments.isNotEmpty()) {
                captureUseCases.saveDraft(
                    DraftModel(
                        id = DraftRepositoryImpl.noteDraftId(targetSpaceId, targetItemId = null),
                        spaceId = targetSpaceId,
                        targetItemId = null,
                        title = initialTitle,
                        bodyText = body,
                        attachments = attachments,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            _uiState.update { it.copy(quickCaptureSheet = null) }
            onReady(
                NoteEditorArgs(
                    spaceId = targetSpaceId,
                    itemId = null,
                    initialTitle = initialTitle,
                    initialBody = body.ifBlank { null }
                )
            )
        }
    }

    fun submitQuickCapture(onSaved: (InformationItemModel) -> Unit = {}) {
        val sheet = _uiState.value.quickCaptureSheet ?: return
        if (sheet.isSaving) return
        if (sheet.text.isBlank() && sheet.title.isBlank() && sheet.stagedAttachments.isEmpty()) {
            return
        }
        _uiState.update { it.copy(quickCaptureSheet = sheet.copy(isSaving = true)) }
        viewModelScope.launch {
            captureUseCases.captureQuickItem(
                spaceId = sheet.targetSpaceId,
                text = sheet.text,
                title = sheet.title.takeIf { it.isNotBlank() },
                priority = sheet.priority,
                explicitTags = sheet.tags.toList(),
                attachments = sheet.stagedAttachments.toList(),
                reminderTriggerAt = sheet.reminderTriggerAt
            ).onSuccess { savedItem ->
                captureUseCases.resetImportState()
                _uiState.update { it.copy(quickCaptureSheet = null) }
                showStatus(ScaffoldStatus.Info, "Captured to space")
                onSaved(savedItem)
            }.onFailure { error ->
                _uiState.update { state ->
                    val current = state.quickCaptureSheet ?: return@update state
                    state.copy(quickCaptureSheet = current.copy(isSaving = false))
                }
                showStatus(ScaffoldStatus.Error, error.message ?: "Capture failed")
            }
        }
    }

    fun dismissStatus() {
        statusDismissJob?.cancel()
        _uiState.update { it.copy(scaffoldStatus = ScaffoldStatus.None, scaffoldMessage = null) }
    }

    private fun recomputeSpaceSections() {
        val query = _uiState.value.searchQuery.trim().lowercase(Locale.ROOT)
        val filtered = if (query.isEmpty()) {
            allRawSpaces
        } else {
            allRawSpaces.filter { space ->
                space.name.lowercase(Locale.ROOT).contains(query) ||
                    space.description?.lowercase(Locale.ROOT)?.contains(query) == true ||
                    space.latestPreviewText?.lowercase(Locale.ROOT)?.contains(query) == true
            }
        }
        val active = filtered
            .filter { !it.isArchived }
            .sortedWith(compareBy<SpaceModel> { it.sortOrder }.thenBy { it.createdAt })
        val pinned = active.filter { it.isPinned }
        val recent = active
            .filter { it.itemCount > 0 && it.latestItemAt != null }
            .sortedByDescending { it.latestItemAt ?: 0L }
            .take(MAX_RECENT_SPACES)
        val archived = filtered
            .filter { it.isArchived }
            .sortedWith(compareBy<SpaceModel> { it.sortOrder }.thenBy { it.createdAt })

        _uiState.update {
            it.copy(
                isLoading = false,
                pinnedSpaces = pinned.toPersistentList(),
                recentSpaces = recent.toPersistentList(),
                allSpaces = active.toPersistentList(),
                archivedSpaces = archived.toPersistentList()
            )
        }
    }

    private fun showStatus(status: ScaffoldStatus, message: String, autoDismissMs: Long = 3_000L) {
        statusDismissJob?.cancel()
        _uiState.update {
            it.copy(
                scaffoldStatus = status,
                scaffoldMessage = StatusMessage.Text(message)
            )
        }
        if (autoDismissMs > 0L) {
            statusDismissJob = viewModelScope.launch {
                delay(autoDismissMs)
                dismissStatus()
            }
        }
    }

    override fun onCleared() {
        recordingTimerJob?.cancel()
        statusDismissJob?.cancel()
        runCatching { audioRecorder.dispose() }
        audioPlayer.stop()
        super.onCleared()
    }

    private companion object {
        const val MAX_RECENT_SPACES = 5
    }
}
