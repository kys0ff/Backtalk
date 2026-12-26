package com.iremindme.app.presentation.state.timeline

import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.StatusAction
import com.iremindme.app.presentation.components.status_scaffold.StatusMessage
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

data class SpaceTimelineArgs(
    val spaceId: String,
    val highlightItemId: String? = null
)

data class SpaceTimelineUiState(
    val space: SpaceModel? = null,
    val availableSpaces: PersistentList<SpaceModel> = persistentListOf(),
    val isLoading: Boolean = true,
    val timelineItems: PersistentList<InformationItemModel> = persistentListOf(),
    val filteredItems: PersistentList<InformationItemModel> = persistentListOf(),
    val pinnedItems: PersistentList<InformationItemModel> = persistentListOf(),
    val activePinnedIndex: Int = 0,
    val availableTags: PersistentList<String> = persistentListOf(),
    val selectedTag: String? = null,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val searchResultIds: PersistentList<String> = persistentListOf(),
    val currentSearchResultIndex: Int = -1,
    val scrollTargetItemId: String? = null,
    val scrollToTrigger: Long = 0L,
    val scrollToBottomTrigger: Long = 0L,
    val blinkItemId: String? = null,
    val selectedItemIds: PersistentSet<String> = persistentSetOf(),
    val contextMenuItem: InformationItemModel? = null,
    val showMoveToSpaceSheet: Boolean = false,
    val moveTargetItemIds: PersistentList<String> = persistentListOf(),
    val showDeleteConfirmation: Boolean = false,
    val pendingDeleteItemIds: PersistentList<String> = persistentListOf(),
    val recentlyDeletedItems: PersistentList<InformationItemModel> = persistentListOf(),
    val quickReminderTargetItemId: String? = null,
    val showSpaceReminderDefaultDialog: Boolean = false,
    // Quick Capture Composer
    val composerText: String = "",
    val composerTitle: String = "",
    val composerPriority: String = ItemPriority.NORMAL,
    val composerTags: PersistentList<String> = persistentListOf(),
    val composerReminderTriggerAt: Long? = null,
    val isMetadataExpanded: Boolean = false,
    val replyToItem: InformationItemModel? = null,
    val stagedAttachments: PersistentList<AttachmentModel> = persistentListOf(),
    val importState: AttachmentImportState = AttachmentImportState.Idle,
    val restoredDraftBanner: Boolean = false,
    val isSending: Boolean = false,
    // Voice recording & playback
    val isRecording: Boolean = false,
    val recordingSeconds: Int = 0,
    val recordingAmplitudes: PersistentList<Float> = persistentListOf(),
    val playingAudioPath: String? = null,
    val audioPlaybackProgress: Float = 0f,
    val audioPlaybackSpeed: Float = 1.0f,
    val itemReactions: Map<String, List<String>> = emptyMap(),
    // Preferences & status
    val externalLinkWarningEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val sendWithEnter: Boolean = false,
    val scaffoldStatus: ScaffoldStatus = ScaffoldStatus.None,
    val scaffoldMessage: StatusMessage? = null,
    val scaffoldAction: StatusAction? = null
) {
    val isSelectionMode: Boolean
        get() = selectedItemIds.isNotEmpty()

    val canSendQuickCapture: Boolean
        get() = !isSending &&
            (composerText.isNotBlank() || composerTitle.isNotBlank() || stagedAttachments.isNotEmpty())
}
