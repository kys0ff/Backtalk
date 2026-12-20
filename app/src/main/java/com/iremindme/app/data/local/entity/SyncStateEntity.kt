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
    tableName = "sync_state",
    foreignKeys = [
        ForeignKey(
            entity = BackupManifestEntity::class,
            parentColumns = ["id"],
            childColumns = ["lastBackupManifestId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["lastBackupManifestId"])
    ]
)
data class SyncStateEntity(
    @PrimaryKey
    val provider: String,
    val accountIdentifier: String? = null,
    val lastBackupManifestId: String? = null,
    val lastSyncedAt: Long? = null,
    val status: String,
    val lastError: String? = null,
    val cursorToken: String? = null,
    val updatedAt: Long
)
