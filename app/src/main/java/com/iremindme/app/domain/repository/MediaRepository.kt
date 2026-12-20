package com.iremindme.app.domain.repository

import com.iremindme.app.domain.model.MediaItem

interface MediaRepository {
    suspend fun fetchGalleryMedia(): List<MediaItem>
}