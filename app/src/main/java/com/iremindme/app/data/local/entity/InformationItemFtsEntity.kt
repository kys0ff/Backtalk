package com.iremindme.app.data.local.entity

import androidx.room.Entity
import androidx.room.Fts4

@Fts4(contentEntity = InformationItemEntity::class)
@Entity(tableName = "information_items_fts")
data class InformationItemFtsEntity(
    val title: String?,
    val previewText: String
)
