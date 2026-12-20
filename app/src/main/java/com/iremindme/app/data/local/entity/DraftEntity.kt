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
    tableName = "drafts",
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
            childColumns = ["targetItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["spaceId"]),
        Index(value = ["targetItemId"]),
        Index(value = ["updatedAt"])
    ]
)
data class DraftEntity(
    @PrimaryKey
    val id: String,
    val spaceId: String,
    val targetItemId: String? = null,
    val title: String? = null,
    val bodyText: String,
    val attachmentsJson: String? = null,
    val updatedAt: Long
)
