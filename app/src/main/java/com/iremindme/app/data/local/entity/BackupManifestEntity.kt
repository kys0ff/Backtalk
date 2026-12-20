package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Keep
@Serializable
@Entity(
    tableName = "backup_manifests",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["destinationType"]),
        Index(value = ["status"])
    ]
)
data class BackupManifestEntity(
    @PrimaryKey
    val id: String,
    val destinationType: String,
    val formatVersion: Int,
    val encryptionScheme: String,
    val checksumSha256: String,
    val itemCount: Int,
    val attachmentCount: Int,
    val totalBytes: Long,
    val remoteFileId: String? = null,
    val localUri: String? = null,
    val status: String,
    val createdAt: Long
)
