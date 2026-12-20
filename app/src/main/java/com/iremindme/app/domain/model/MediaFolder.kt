package com.iremindme.app.domain.model

import android.net.Uri

data class MediaFolder(
    val id: String,
    val name: String,
    val firstItemUri: Uri? = null
)