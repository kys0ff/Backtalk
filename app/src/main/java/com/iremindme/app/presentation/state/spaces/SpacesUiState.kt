package com.iremindme.app.presentation.state.spaces

import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.StatusMessage
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf

data class SpaceEditorDialogState(
    val editingSpaceId: String? = null,
    val isDefaultSpace: Boolean = false,
    val name: String = "",
    val description: String = "",
    val icon: String = "folder",
    val colorToken: String = "primary",
    val isBiometricLocked: Boolean = false,
    val reminderDefault: SpaceReminderDefault = SpaceReminderDefault(),
    val nameError: String? = null,
    val isSaving: Boolean = false
)

data class QuickCaptureSheetState(
    val targetSpaceId: String = "inbox",
    val text: String = "",
    val title: String = "",
    val priority: String = ItemPriority.NORMAL,
    val tags: PersistentList<String> = persistentListOf(),
    val reminderTriggerAt: Long? = null,
    val stagedAttachments: PersistentList<AttachmentModel> = persistentListOf(),
    val importState: AttachmentImportState = AttachmentImportState.Idle,
    val isRecording: Boolean = false,
    val recordingSeconds: Int = 0,
    val recordingAmplitudes: PersistentList<Float> = persistentListOf(),
    val playingVoicePath: String? = null,
    val voicePlaybackProgress: Float = 0f,
    val isSaving: Boolean = false
)

data class SpacesUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val pinnedSpaces: PersistentList<SpaceModel> = persistentListOf(),
    val recentSpaces: PersistentList<SpaceModel> = persistentListOf(),
    val allSpaces: PersistentList<SpaceModel> = persistentListOf(),
    val archivedSpaces: PersistentList<SpaceModel> = persistentListOf(),
    val showArchivedSection: Boolean = false,
    val editorDialog: SpaceEditorDialogState? = null,
    val spacePendingDelete: SpaceModel? = null,
    val quickCaptureSheet: QuickCaptureSheetState? = null,
    val scaffoldStatus: ScaffoldStatus = ScaffoldStatus.None,
    val scaffoldMessage: StatusMessage? = null
)
