package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Keep
@Serializable
@Entity(
    tableName = "note_contents",
    foreignKeys = [
        ForeignKey(
            entity = InformationItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class NoteContentEntity(
    @PrimaryKey
    val itemId: String,
    val bodyMarkdown: String,
    val plainText: String,
    val checklistJson: String? = null,
    val wordCount: Int,
    val updatedAt: Long
)
