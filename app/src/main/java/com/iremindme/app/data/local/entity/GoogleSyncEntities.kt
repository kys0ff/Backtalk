package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

object GoogleSyncTarget {
    const val NONE = "NONE"
    const val TASKS = "TASKS"
    const val CALENDAR = "CALENDAR"
    const val BOTH = "BOTH"
}

object GoogleSyncState {
    const val QUEUED = "QUEUED"
    const val SYNCED = "SYNCED"
    const val NEEDS_ATTENTION = "NEEDS_ATTENTION"
    const val RECONNECT = "RECONNECT"
    const val REMOTE_MISSING = "REMOTE_MISSING"
}

@Keep
@Serializable
@Entity(
    tableName = "google_sync_links",
    indices = [
        Index(value = ["targetType", "targetId"], unique = true)
    ]
)
data class GoogleSyncLinkEntity(
    @PrimaryKey val id: String,
    val targetType: String,
    val targetId: String,
    val providerTarget: String = GoogleSyncTarget.NONE,
    val remoteTaskListId: String? = null,
    val remoteTaskId: String? = null,
    val remoteCalendarId: String? = null,
    val remoteEventId: String? = null,
    val includePaymentDetails: Boolean = false,
    val lastSyncedAt: Long? = null,
    val lastSyncedHash: String? = null,
    val syncState: String = GoogleSyncState.SYNCED,
    val lastError: String? = null,
    val updatedAt: Long = 0L
)

@Keep
@Serializable
@Entity(
    tableName = "google_sync_outbox",
    indices = [
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["status", "createdAt"])
    ]
)
data class GoogleSyncOutboxEntity(
    @PrimaryKey val id: String,
    val idempotencyKey: String,
    val itemId: String,
    val operation: String,
    val providerTarget: String,
    val payloadJson: String,
    val status: String = GoogleSyncState.QUEUED,
    val attemptCount: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
