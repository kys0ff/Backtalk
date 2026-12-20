package com.iremindme.app.presentation.state.editor

import androidx.compose.ui.text.input.TextFieldValue
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ChecklistEntry
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.StatusMessage
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf

data class NoteEditorArgs(
    val spaceId: String,
    val itemId: String? = null,
    val initialTitle: String? = null,
    val initialBody: String? = null
)

enum class NoteSaveStatus {
    Idle,
    Saving,
    Saved,
    Error
}

data class NoteEditorUiState(
    val spaceId: String = "inbox",
    val itemId: String? = null,
    val isLoading: Boolean = true,
    val title: String = "",
    val bodyValue: TextFieldValue = TextFieldValue(""),
    val priority: String = ItemPriority.NORMAL,
    val reminderTriggerAt: Long? = null,
    val attachments: PersistentList<AttachmentModel> = persistentListOf(),
    val checklistEntries: PersistentList<ChecklistEntry> = persistentListOf(),
    val importState: AttachmentImportState = AttachmentImportState.Idle,
    val isReadingMode: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isDirty: Boolean = false,
    val restoredFromDraft: Boolean = false,
    val saveStatus: NoteSaveStatus = NoteSaveStatus.Idle,
    val showDiscardConfirmation: Boolean = false,
    val showDeleteConfirmation: Boolean = false,
    val showLinkDialog: Boolean = false,
    val showReminderDialog: Boolean = false,
    val playingAudioPath: String? = null,
    val audioPlaybackProgress: Float = 0f,
    val scaffoldStatus: ScaffoldStatus = ScaffoldStatus.None,
    val scaffoldMessage: StatusMessage? = null
) {
    val hasContent: Boolean
        get() = title.isNotBlank() || bodyValue.text.isNotBlank() || attachments.isNotEmpty()
}
