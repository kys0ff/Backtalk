package com.iremindme.app.presentation.state.share

import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.PendingSharePayload
import com.iremindme.app.domain.model.SpaceModel
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf

data class PendingDeepLink(
    val spaceId: String,
    val itemId: String? = null
)

data class ShareCaptureUiState(
    val pendingShare: PendingSharePayload? = null,
    val spaces: PersistentList<SpaceModel> = persistentListOf(),
    val selectedSpaceId: String = "inbox",
    val caption: String = "",
    val importState: AttachmentImportState = AttachmentImportState.Idle,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)
