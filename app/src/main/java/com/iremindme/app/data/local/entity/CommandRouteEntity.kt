package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Explicit opt-in route for live leading P1/P2/P3 message commands.
 * - For SMS: a single default route with [conversationKey] = "*".
 * - For WhatsApp / WhatsApp Business: individually allowlisted conversations only.
 */
@Keep
@Serializable
@Entity(
    tableName = "command_routes",
    indices = [
        Index(value = ["source", "conversationKey"], unique = true)
    ]
)
data class CommandRouteEntity(
    @PrimaryKey val id: String,
    val source: String,
    val conversationKey: String = "*",
    val destinationSpaceId: String = "inbox",
    val isEnabled: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
