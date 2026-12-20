package com.iremindme.app.presentation.state.media

import android.net.Uri
import com.iremindme.app.domain.model.MediaFolder
import com.iremindme.app.domain.model.MediaItem
import com.iremindme.app.util.emptyString

data class MediaPickerState(
    val mediaItems: List<MediaItem> = emptyList(),
    val folders: List<MediaFolder> = emptyList(),
    val filteredMediaItems: List<MediaItem> = emptyList(),
    val selectedFolderId: String = "all",
    val selectedUris: Set<Uri> = emptySet(),
    val selectedType: String = "image/jpeg",
    val captionText: String = emptyString(),
    val hasCameraPermission: Boolean = false,
    val hasMediaPermission: Boolean = false,
    val isLoading: Boolean = false
)