package com.iremindme.app.presentation.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.StatusAction
import com.iremindme.app.presentation.components.status_scaffold.StatusMessage
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.timeline.SpaceTimelineArgs
import com.iremindme.app.presentation.state.timeline.SpaceTimelineUiState
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.AudioRecorder
import java.io.File
import java.util.Locale
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SpaceTimelineViewModel(
    private val args: SpaceTimelineArgs,
    private val application: Application,
    private val spaceUseCases: SpaceUseCases,
    private val captureUseCases: CaptureUseCases,
    private val audioPlayer: AudioPlayer,
    private val preferences: AppPreferences
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        SpaceTimelineUiState(
            externalLinkWarningEnabled = preferences.externalLinkWarningEnabled,
            hapticFeedbackEnabled = preferences.hapticFeedbackEnabled,
            sendWithEnter = preferences.sendWithEnter
        )
    )
    val uiState: StateFlow<SpaceTimelineUiState> = _uiState.asStateFlow()

    private val audioRecorder by lazy { AudioRecorder(application) }
    private var draftSaveJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var recordingStartTimeMs: Long = 0L
    private var blinkJob: Job? = null
    private var statusJob: Job? = null
    private var pendingHighlightItemId: String? = args.highlightItemId
    private var pendingPurgePaths: List<String> = emptyList()
    private var rawChronologicalItems: List<InformationItemModel> = emptyList()

    init {
        observeSpaceAndAvailableSpaces()
        observeTimelineItems()
        observeAttachmentImport()
        observeAudio()
        observeReactions()
        restoreComposerDraft()
    }

    private fun observeSpaceAndAvailableSpaces() {
        viewModelScope.launch {
            spaceUseCases.observeSpaces(includeArchived = false).collect { spaces ->
                val currentSpace = spaces.firstOrNull { it.id == args.spaceId }
                    ?: spaceUseCases.getSpaceById(args.spaceId)
                _uiState.update {
                    it.copy(
                        space = currentSpace,
                        availableSpaces = spaces.toPersistentList()
                    )
                }
            }
        }
    }

    private fun observeTimelineItems() {
        viewModelScope.launch {
            captureUseCases.observeTimelineItems(args.spaceId).collect { ascItems ->
                // LazyColumn(reverseLayout = true) places index 0 at the bottom (newest).
                rawChronologicalItems = ascItems.sortedByDescending { it.createdAt }
                recomputeTimelineDerivedState()

                val targetHighlight = pendingHighlightItemId
                if (targetHighlight != null &&
                    rawChronologicalItems.any { it.id == targetHighlight }
                ) {
                    pendingHighlightItemId = null
                    scrollToItem(targetHighlight)
                }
            }
        }
    }

    private fun observeAttachmentImport() {
        viewModelScope.launch {
            captureUseCases.importState.collect { state ->
                _uiState.update { it.copy(importState = state) }
            }
        }
    }

    private fun observeAudio() {
        viewModelScope.launch {
            audioRecorder.amplitudes.collect { list ->
                if (_uiState.value.isRecording) {
                    _uiState.update { it.copy(recordingAmplitudes = list.toPersistentList()) }
                }
            }
        }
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
        viewModelScope.launch {
            audioPlayer.playbackSpeed.collect { speed ->
                _uiState.update { it.copy(audioPlaybackSpeed = speed) }
            }
        }
    }

    private fun observeReactions() {
        viewModelScope.launch {
            com.iremindme.app.common.pref.ItemReactionsStore
                .observeReactions(preferences)
                .collect { map ->
                    _uiState.update { it.copy(itemReactions = map) }
                }
        }
    }

    private fun restoreComposerDraft() {
        viewModelScope.launch {
            val draft = captureUseCases.getComposerDraft(args.spaceId) ?: return@launch
            val hasContent = draft.bodyText.isNotBlank() ||
                !draft.title.isNullOrBlank() ||
                draft.attachments.isNotEmpty()
            if (!hasContent) return@launch
            _uiState.update { state ->
                // Only populate if user hasn't already started typing
                if (state.composerText.isNotBlank() ||
                    state.composerTitle.isNotBlank() ||
                    state.stagedAttachments.isNotEmpty()
                ) {
                    state
                } else {
                    state.copy(
                        composerText = draft.bodyText,
                        composerTitle = draft.title.orEmpty(),
                        stagedAttachments = draft.attachments.toPersistentList(),
                        restoredDraftBanner = true
                    )
                }
            }
        }
    }

    fun dismissRestoredDraftBanner() {
        _uiState.update { it.copy(restoredDraftBanner = false) }
    }

    fun updateComposerText(text: String) {
        _uiState.update { it.copy(composerText = text) }
        scheduleComposerDraftSave()
    }

    fun updateComposerTitle(title: String) {
        _uiState.update { it.copy(composerTitle = title) }
        scheduleComposerDraftSave()
    }

    fun updateComposerPriority(priority: String) {
        _uiState.update { it.copy(composerPriority = priority) }
    }

    fun addComposerTag(tag: String) {
        val clean = tag.trim().removePrefix("#").lowercase(Locale.ROOT)
        if (clean.isEmpty()) return
        _uiState.update { state ->
            if (clean in state.composerTags) return@update state
            state.copy(composerTags = (state.composerTags + clean).toPersistentList())
        }
    }

    fun removeComposerTag(tag: String) {
        _uiState.update { state ->
            state.copy(composerTags = (state.composerTags - tag).toPersistentList())
        }
    }

    fun toggleMetadataExpanded() {
        _uiState.update { it.copy(isMetadataExpanded = !it.isMetadataExpanded) }
    }

    fun setComposerReminder(triggerAtMillis: Long?) {
        _uiState.update { it.copy(composerReminderTriggerAt = triggerAtMillis) }
    }

    fun setReplyToItem(item: InformationItemModel?) {
        _uiState.update { it.copy(replyToItem = item, contextMenuItem = null) }
    }

    fun importAttachments(uris: List<Uri>, mimeTypeHint: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            try {
                captureUseCases.importUris(uris, mimeTypeHint)
                    .onSuccess { result ->
                        _uiState.update { state ->
                            val merged = (state.stagedAttachments + result.attachments)
                                .distinctBy { it.id }
                                .toPersistentList()
                            state.copy(stagedAttachments = merged)
                        }
                        scheduleComposerDraftSave()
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

    fun removeStagedAttachment(attachmentId: String) {
        val removed = _uiState.value.stagedAttachments.firstOrNull { it.id == attachmentId } ?: return
        if (audioPlayer.currentPath.value == removed.localPath) {
            audioPlayer.stop()
        }
        _uiState.update { state ->
            state.copy(
                stagedAttachments = state.stagedAttachments
                    .filterNot { it.id == attachmentId }
                    .toPersistentList()
            )
        }
        scheduleComposerDraftSave()
        viewModelScope.launch {
            captureUseCases.deleteManagedFileIfOrphaned(removed.localPath)
        }
    }

    fun startVoiceRecording() {
        if (_uiState.value.isRecording) return
        audioPlayer.stop()
        recordingStartTimeMs = System.currentTimeMillis()
        runCatching { audioRecorder.startRecording() }
            .onFailure { error ->
                showStatus(ScaffoldStatus.Error, error.message ?: "Unable to start recording")
                return
            }
        _uiState.update {
            it.copy(
                isRecording = true,
                recordingSeconds = 0,
                recordingAmplitudes = persistentListOf()
            )
        }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (_uiState.value.isRecording) {
                delay(1_000L)
                _uiState.update { state ->
                    if (!state.isRecording) state else state.copy(recordingSeconds = state.recordingSeconds + 1)
                }
            }
        }
    }

    fun stopVoiceRecording() {
        val state = _uiState.value
        if (!state.isRecording) return
        recordingTimerJob?.cancel()
        val amplitudes = state.recordingAmplitudes.toList()
        val recordedFile = audioRecorder.stopRecording()
        val durationMs = (System.currentTimeMillis() - recordingStartTimeMs).coerceAtLeast(1L)
        _uiState.update { it.copy(isRecording = false, recordingSeconds = 0) }
        if (recordedFile == null) return

        viewModelScope.launch {
            captureUseCases.importVoiceRecording(recordedFile, durationMs, amplitudes)
                .onSuccess { voiceAttachment ->
                    _uiState.update { current ->
                        current.copy(
                            stagedAttachments = (current.stagedAttachments + voiceAttachment)
                                .toPersistentList()
                        )
                    }
                    scheduleComposerDraftSave()
                }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Failed to save voice note")
                }
        }
    }

    fun cancelVoiceRecording() {
        recordingTimerJob?.cancel()
        audioRecorder.cancelRecording()
        _uiState.update {
            it.copy(
                isRecording = false,
                recordingSeconds = 0,
                recordingAmplitudes = persistentListOf()
            )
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

    fun cycleAudioPlaybackSpeed() {
        audioPlayer.cyclePlaybackSpeed()
    }

    fun seekAudioTo(localPath: String, fraction: Float) {
        if (audioPlayer.currentPath.value == localPath) {
            audioPlayer.seekToFraction(fraction)
        }
    }

    fun toggleItemReaction(itemId: String, reactionKey: String) {
        val updated = com.iremindme.app.common.pref.ItemReactionsStore.toggleReaction(
            preferences = preferences,
            itemId = itemId,
            reactionKey = reactionKey
        )
        _uiState.update { it.copy(itemReactions = updated) }
    }

    fun sendQuickCapture() {
        val state = _uiState.value
        if (!state.canSendQuickCapture) return
        _uiState.update { it.copy(isSending = true) }
        draftSaveJob?.cancel()
        audioPlayer.stop()

        viewModelScope.launch {
            val inlineHashtags = com.iremindme.app.util.MentionAndTagParser.extractHashtags(state.composerText)
            val mergedTags = (state.composerTags.toList() + inlineHashtags).distinct()
            val mentions = com.iremindme.app.util.MentionAndTagParser.extractSpaceMentions(state.composerText)
            var targetSpaceId = args.spaceId
            var routedNotice: String? = null

            if (mentions.isNotEmpty()) {
                val firstMention = mentions.first()
                val targetSlug = com.iremindme.app.util.MentionAndTagParser.normalizeSpaceSlug(firstMention)
                val existingSpace = state.availableSpaces.firstOrNull { space ->
                    com.iremindme.app.util.MentionAndTagParser.normalizeSpaceSlug(space.name) == targetSlug ||
                        space.id.equals(targetSlug, ignoreCase = true)
                }
                if (existingSpace != null) {
                    targetSpaceId = existingSpace.id
                    if (targetSpaceId != args.spaceId) {
                        routedNotice = "Sent to @${existingSpace.name}"
                    }
                } else {
                    val newName = com.iremindme.app.util.MentionAndTagParser.displayNameFromMention(firstMention)
                    val created = spaceUseCases.createSpace(
                        name = newName,
                        description = "Created via @$firstMention mention"
                    ).getOrNull()
                    if (created != null) {
                        targetSpaceId = created.id
                        routedNotice = "Created @$newName and saved"
                    }
                }
            }

            captureUseCases.captureQuickItem(
                spaceId = targetSpaceId,
                text = state.composerText,
                title = state.composerTitle.takeIf { it.isNotBlank() },
                priority = state.composerPriority,
                explicitTags = mergedTags,
                attachments = state.stagedAttachments.toList(),
                replyToItemId = state.replyToItem?.takeIf { targetSpaceId == args.spaceId }?.id,
                reminderTriggerAt = state.composerReminderTriggerAt
            ).onSuccess {
                // Keep committed attachment files on disk!
                captureUseCases.deleteComposerDraft(args.spaceId, cleanupOrphanFiles = false)
                captureUseCases.resetImportState()
                _uiState.update { current ->
                    current.copy(
                        composerText = "",
                        composerTitle = "",
                        composerPriority = ItemPriority.NORMAL,
                        composerTags = persistentListOf(),
                        composerReminderTriggerAt = null,
                        isMetadataExpanded = false,
                        replyToItem = null,
                        stagedAttachments = persistentListOf(),
                        restoredDraftBanner = false,
                        isSending = false,
                        scrollToBottomTrigger = System.currentTimeMillis()
                    )
                }
                if (routedNotice != null) {
                    showStatus(ScaffoldStatus.Info, routedNotice)
                }
            }.onFailure { error ->
                _uiState.update { it.copy(isSending = false) }
                showStatus(ScaffoldStatus.Error, error.message ?: "Failed to save item")
            }
        }
    }

    fun discardComposerDraft() {
        draftSaveJob?.cancel()
        val stagedPaths = _uiState.value.stagedAttachments.map { it.localPath }.distinct()
        _uiState.update {
            it.copy(
                composerText = "",
                composerTitle = "",
                composerPriority = ItemPriority.NORMAL,
                composerTags = persistentListOf(),
                composerReminderTriggerAt = null,
                replyToItem = null,
                stagedAttachments = persistentListOf(),
                restoredDraftBanner = false
            )
        }
        viewModelScope.launch {
            captureUseCases.deleteComposerDraft(args.spaceId, cleanupOrphanFiles = true)
            stagedPaths.forEach { captureUseCases.deleteManagedFileIfOrphaned(it) }
        }
    }

    fun saveComposerDraftNow() {
        draftSaveJob?.cancel()
        val state = _uiState.value
        viewModelScope.launch {
            persistComposerDraftSnapshot(state)
        }
    }

    fun prepareExpandToNoteEditor(onReady: (NoteEditorArgs) -> Unit) {
        val state = _uiState.value
        val title = state.composerTitle.trim().takeIf { it.isNotEmpty() }
        val body = state.composerText
        val attachments = state.stagedAttachments.toList()
        draftSaveJob?.cancel()

        viewModelScope.launch {
            if (title != null || body.isNotBlank() || attachments.isNotEmpty()) {
                captureUseCases.saveDraft(
                    DraftModel(
                        id = DraftRepositoryImpl.noteDraftId(args.spaceId, targetItemId = null),
                        spaceId = args.spaceId,
                        targetItemId = null,
                        title = title,
                        bodyText = body,
                        attachments = attachments,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                captureUseCases.deleteComposerDraft(args.spaceId, cleanupOrphanFiles = false)
            } else {
                captureUseCases.deleteComposerDraft(args.spaceId, cleanupOrphanFiles = true)
            }

            _uiState.update {
                it.copy(
                    composerText = "",
                    composerTitle = "",
                    composerPriority = ItemPriority.NORMAL,
                    composerTags = persistentListOf(),
                    composerReminderTriggerAt = null,
                    replyToItem = null,
                    stagedAttachments = persistentListOf(),
                    restoredDraftBanner = false
                )
            }

            onReady(
                NoteEditorArgs(
                    spaceId = args.spaceId,
                    itemId = null,
                    initialTitle = title,
                    initialBody = body.ifBlank { null }
                )
            )
        }
    }

    fun toggleSearch(active: Boolean) {
        _uiState.update {
            it.copy(
                isSearchActive = active,
                searchQuery = if (active) it.searchQuery else "",
                searchResultIds = if (active) it.searchResultIds else persistentListOf(),
                currentSearchResultIndex = if (active) it.currentSearchResultIndex else -1
            )
        }
        if (active) {
            recomputeSearchResults()
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        recomputeSearchResults()
    }

    fun navigateSearch(moveToOlder: Boolean) {
        val results = _uiState.value.searchResultIds
        if (results.isEmpty()) return
        val current = _uiState.value.currentSearchResultIndex
        val next = if (moveToOlder) {
            if (current + 1 < results.size) current + 1 else 0
        } else {
            if (current - 1 >= 0) current - 1 else results.lastIndex
        }
        val targetId = results[next]
        _uiState.update { it.copy(currentSearchResultIndex = next) }
        scrollToAndBlinkItem(targetId)
    }

    fun selectTag(tag: String?) {
        val current = _uiState.value.selectedTag
        val resolved = if (current == tag) null else tag
        _uiState.update { it.copy(selectedTag = resolved) }
        recomputeTimelineDerivedState()
    }

    fun navigatePinned() {
        val pinned = _uiState.value.pinnedItems
        if (pinned.isEmpty()) return
        val nextIndex = (_uiState.value.activePinnedIndex + 1) % pinned.size
        val targetId = pinned[nextIndex].id
        _uiState.update {
            it.copy(
                activePinnedIndex = nextIndex,
                selectedTag = null
            )
        }
        recomputeTimelineDerivedState()
        scrollToAndBlinkItem(targetId)
    }

    fun onHighlightItemRequested(itemId: String?) {
        if (itemId.isNullOrBlank()) return
        if (rawChronologicalItems.any { it.id == itemId }) {
            pendingHighlightItemId = null
            scrollToItem(itemId)
        } else {
            pendingHighlightItemId = itemId
        }
    }

    fun scrollToItem(itemId: String) {
        _uiState.update { it.copy(selectedTag = null) }
        recomputeTimelineDerivedState()
        scrollToAndBlinkItem(itemId)
    }

    fun consumedScrollTarget() {
        _uiState.update { it.copy(scrollTargetItemId = null) }
    }

    fun toggleSelection(itemId: String) {
        _uiState.update { state ->
            val updated = if (itemId in state.selectedItemIds) {
                state.selectedItemIds - itemId
            } else {
                state.selectedItemIds + itemId
            }
            state.copy(selectedItemIds = updated.toPersistentSet())
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedItemIds = persistentSetOf()) }
    }

    fun showContextMenu(item: InformationItemModel?) {
        _uiState.update { it.copy(contextMenuItem = item) }
    }

    fun togglePinItem(itemId: String, isPinned: Boolean) {
        _uiState.update { it.copy(contextMenuItem = null, selectedItemIds = persistentSetOf()) }
        viewModelScope.launch {
            captureUseCases.togglePinItem(itemId, isPinned)
        }
    }

    fun toggleFavoriteItem(itemId: String, isFavorite: Boolean) {
        _uiState.update { it.copy(contextMenuItem = null) }
        viewModelScope.launch {
            captureUseCases.toggleFavoriteItem(itemId, isFavorite)
        }
    }

    fun toggleChecklistItem(itemId: String, lineIndex: Int) {
        viewModelScope.launch {
            captureUseCases.toggleChecklistItem(itemId, lineIndex)
        }
    }

    fun copyItems(itemIds: List<String>) {
        val itemsToCopy = rawChronologicalItems
            .filter { it.id in itemIds }
            .sortedBy { it.createdAt }
        if (itemsToCopy.isEmpty()) return
        val combined = itemsToCopy.joinToString("\n\n") { item ->
            val title = item.title?.takeIf { it.isNotBlank() }
            val body = item.plainText.ifBlank { item.previewText }
            listOfNotNull(title, body.takeIf { it.isNotBlank() }).joinToString("\n")
        }
        if (combined.isNotBlank()) {
            val clipboard = application.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("iRemindMe", combined))
            showStatus(ScaffoldStatus.Info, "Copied to clipboard")
        }
        _uiState.update { it.copy(contextMenuItem = null, selectedItemIds = persistentSetOf()) }
    }

    fun openMoveToSpaceSheet(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        _uiState.update {
            it.copy(
                showMoveToSpaceSheet = true,
                moveTargetItemIds = itemIds.toPersistentList(),
                contextMenuItem = null
            )
        }
    }

    fun dismissMoveToSpaceSheet() {
        _uiState.update {
            it.copy(showMoveToSpaceSheet = false, moveTargetItemIds = persistentListOf())
        }
    }

    fun moveItemsToSpace(targetSpaceId: String) {
        val ids = _uiState.value.moveTargetItemIds.toList()
        if (ids.isEmpty()) {
            dismissMoveToSpaceSheet()
            return
        }
        _uiState.update {
            it.copy(
                showMoveToSpaceSheet = false,
                moveTargetItemIds = persistentListOf(),
                selectedItemIds = persistentSetOf()
            )
        }
        viewModelScope.launch {
            captureUseCases.moveItemsToSpace(ids, targetSpaceId)
                .onSuccess {
                    val targetName = _uiState.value.availableSpaces
                        .firstOrNull { it.id == targetSpaceId }?.name ?: "space"
                    showStatus(ScaffoldStatus.Info, "Moved ${ids.size} item(s) to $targetName")
                }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Failed to move items")
                }
        }
    }

    fun requestDeleteItems(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        _uiState.update {
            it.copy(
                showDeleteConfirmation = true,
                pendingDeleteItemIds = itemIds.toPersistentList(),
                contextMenuItem = null
            )
        }
    }

    fun confirmDeleteItems() {
        val ids = _uiState.value.pendingDeleteItemIds.toList()
        _uiState.update {
            it.copy(
                showDeleteConfirmation = false,
                pendingDeleteItemIds = persistentListOf(),
                selectedItemIds = persistentSetOf()
            )
        }
        if (ids.isEmpty()) return
        val stalePurge = pendingPurgePaths
        pendingPurgePaths = emptyList()
        viewModelScope.launch {
            if (stalePurge.isNotEmpty()) {
                captureUseCases.purgeOrphanedFiles(stalePurge)
            }
            captureUseCases.deleteItems(ids, deleteOrphanFiles = false)
                .onSuccess { deletedSnapshots ->
                    pendingPurgePaths = deletedSnapshots
                        .flatMap { it.attachments }
                        .map { it.localPath }
                        .distinct()
                    _uiState.update {
                        it.copy(recentlyDeletedItems = deletedSnapshots.toPersistentList())
                    }
                    showStatus(
                        status = ScaffoldStatus.Info,
                        message = "Deleted ${deletedSnapshots.size} item(s)",
                        action = StatusAction(label = "Undo") { undoDeleteItems() },
                        autoDismissMs = 5_000L
                    )
                }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Delete failed")
                }
        }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update {
            it.copy(showDeleteConfirmation = false, pendingDeleteItemIds = persistentListOf())
        }
    }

    fun undoDeleteItems() {
        val snapshots = _uiState.value.recentlyDeletedItems.toList()
        if (snapshots.isEmpty()) return
        pendingPurgePaths = emptyList()
        _uiState.update { it.copy(recentlyDeletedItems = persistentListOf()) }
        dismissStatus()
        viewModelScope.launch {
            captureUseCases.restoreItems(snapshots)
                .onSuccess { showStatus(ScaffoldStatus.Info, "Restored") }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Restore failed")
                }
        }
    }

    fun openQuickReminderDialog(itemId: String) {
        _uiState.update {
            it.copy(quickReminderTargetItemId = itemId, contextMenuItem = null)
        }
    }

    fun dismissQuickReminderDialog() {
        _uiState.update { it.copy(quickReminderTargetItemId = null) }
    }

    fun setItemQuickReminder(itemId: String, triggerAtMillis: Long?) {
        _uiState.update { it.copy(quickReminderTargetItemId = null) }
        viewModelScope.launch {
            captureUseCases.setQuickReminder(itemId, triggerAtMillis)
                .onSuccess {
                    showStatus(
                        ScaffoldStatus.Info,
                        if (triggerAtMillis != null) "Reminder scheduled" else "Reminder cleared"
                    )
                }
                .onFailure { error ->
                    showStatus(ScaffoldStatus.Error, error.message ?: "Failed to update reminder")
                }
        }
    }

    fun openSpaceReminderDefaultDialog() {
        _uiState.update { it.copy(showSpaceReminderDefaultDialog = true) }
    }

    fun dismissSpaceReminderDefaultDialog() {
        _uiState.update { it.copy(showSpaceReminderDefaultDialog = false) }
    }

    fun updateSpaceReminderDefault(reminderDefault: SpaceReminderDefault?) {
        val space = _uiState.value.space ?: return
        _uiState.update { it.copy(showSpaceReminderDefaultDialog = false) }
        viewModelScope.launch {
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

    fun dismissStatus() {
        statusJob?.cancel()
        val toPurge = pendingPurgePaths
        pendingPurgePaths = emptyList()
        _uiState.update {
            it.copy(
                recentlyDeletedItems = persistentListOf(),
                scaffoldStatus = ScaffoldStatus.None,
                scaffoldMessage = null,
                scaffoldAction = null
            )
        }
        if (toPurge.isNotEmpty()) {
            viewModelScope.launch {
                captureUseCases.purgeOrphanedFiles(toPurge)
            }
        }
    }

    private fun scheduleComposerDraftSave() {
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(DRAFT_AUTOSAVE_DEBOUNCE_MS)
            persistComposerDraftSnapshot(_uiState.value)
        }
    }

    private suspend fun persistComposerDraftSnapshot(state: SpaceTimelineUiState) {
        val hasContent = state.composerText.isNotBlank() ||
            state.composerTitle.isNotBlank() ||
            state.stagedAttachments.isNotEmpty()
        if (!hasContent) {
            captureUseCases.deleteComposerDraft(args.spaceId, cleanupOrphanFiles = false)
            return
        }
        captureUseCases.saveDraft(
            DraftModel(
                id = DraftRepositoryImpl.composerDraftId(args.spaceId),
                spaceId = args.spaceId,
                targetItemId = null,
                title = state.composerTitle.takeIf { it.isNotBlank() },
                bodyText = state.composerText,
                attachments = state.stagedAttachments.toList(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun recomputeTimelineDerivedState() {
        val selectedTag = _uiState.value.selectedTag
        val tags = rawChronologicalItems
            .flatMap { it.tags }
            .map { it.name }
            .distinct()
            .sorted()
        val pinned = rawChronologicalItems.filter { it.isPinned }
        val filtered = if (selectedTag == null) {
            rawChronologicalItems
        } else {
            rawChronologicalItems.filter { item -> item.tags.any { it.name == selectedTag } }
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                timelineItems = rawChronologicalItems.toPersistentList(),
                filteredItems = filtered.toPersistentList(),
                pinnedItems = pinned.toPersistentList(),
                availableTags = tags.toPersistentList()
            )
        }
        if (_uiState.value.isSearchActive) {
            recomputeSearchResults()
        }
    }

    private fun recomputeSearchResults() {
        val query = _uiState.value.searchQuery.trim().lowercase(Locale.ROOT)
        if (query.isEmpty()) {
            _uiState.update {
                it.copy(searchResultIds = persistentListOf(), currentSearchResultIndex = -1)
            }
            return
        }
        val matches = _uiState.value.filteredItems.filter { item ->
            item.title?.lowercase(Locale.ROOT)?.contains(query) == true ||
                item.plainText.lowercase(Locale.ROOT).contains(query) ||
                item.bodyMarkdown.lowercase(Locale.ROOT).contains(query) ||
                item.tags.any { tag -> tag.name.lowercase(Locale.ROOT).contains(query) } ||
                item.attachments.any { att -> att.displayName?.lowercase(Locale.ROOT)?.contains(query) == true }
        }.map { it.id }

        _uiState.update {
            it.copy(
                searchResultIds = matches.toPersistentList(),
                currentSearchResultIndex = if (matches.isNotEmpty()) 0 else -1
            )
        }
    }

    private fun scrollToAndBlinkItem(itemId: String) {
        blinkJob?.cancel()
        _uiState.update {
            it.copy(
                scrollTargetItemId = itemId,
                scrollToTrigger = System.currentTimeMillis(),
                blinkItemId = itemId
            )
        }
        blinkJob = viewModelScope.launch {
            delay(1_800L)
            _uiState.update { current ->
                if (current.blinkItemId == itemId) current.copy(blinkItemId = null) else current
            }
        }
    }

    private fun showStatus(
        status: ScaffoldStatus,
        message: String,
        action: StatusAction? = null,
        autoDismissMs: Long = 3_000L
    ) {
        statusJob?.cancel()
        _uiState.update {
            it.copy(
                scaffoldStatus = status,
                scaffoldMessage = StatusMessage.Text(message),
                scaffoldAction = action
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
        draftSaveJob?.cancel()
        recordingTimerJob?.cancel()
        blinkJob?.cancel()
        statusJob?.cancel()
        val toPurge = pendingPurgePaths
        pendingPurgePaths = emptyList()
        if (toPurge.isNotEmpty()) {
            CoroutineScope(Dispatchers.IO).launch {
                captureUseCases.purgeOrphanedFiles(toPurge)
            }
        }
        runCatching { audioRecorder.dispose() }
        audioPlayer.stop()
        super.onCleared()
    }

    private companion object {
        const val DRAFT_AUTOSAVE_DEBOUNCE_MS = 500L
    }
}
