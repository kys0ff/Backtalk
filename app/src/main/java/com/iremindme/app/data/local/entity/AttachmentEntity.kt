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
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = InformationItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["itemId"]),
        Index(value = ["sha256"]),
        Index(value = ["localPath"])
    ]
)
data class AttachmentEntity(
    @PrimaryKey
    val id: String,
    val itemId: String,
    val kind: String,
    val localPath: String,
    val mimeType: String? = null,
    val displayName: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
    val waveformJson: String? = null,
    val sha256: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long
)
