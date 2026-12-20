package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Keep
@Serializable
@Entity(
    tableName = "information_items",
    foreignKeys = [
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["spaceId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = InformationItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["replyToItemId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["spaceId"]),
        Index(value = ["replyToItemId"]),
        Index(value = ["legacyMessageId"]),
        Index(value = ["spaceId", "status", "createdAt"]),
        Index(value = ["status", "priority"]),
        Index(value = ["isPinned"])
    ]
)
data class InformationItemEntity(
    @PrimaryKey
    val id: String,
    val spaceId: String,
    val legacyMessageId: Long? = null,
    val itemType: String,
    val title: String? = null,
    val previewText: String,
    val replyToItemId: String? = null,
    val priority: String,
    val status: String,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val editedAt: Long? = null,
    val trashedAt: Long? = null
)
