package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Deterministic, user-configurable local rule for routing captured messages
 * into a destination Space and reminder tier.
 *
 * Matching is case-insensitive; any matching exclusion phrase overrides includes.
 * Rules are evaluated in ascending [priorityOrder] (first match wins).
 */
@Keep
@Serializable
@Entity(
    tableName = "message_rules",
    indices = [
        Index(value = ["isEnabled", "priorityOrder"])
    ]
)
data class MessageRuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sourceApp: String? = null,
    val senderFilter: String? = null,
    val conversationFilter: String? = null,
    val includePhrases: String = "",
    val excludePhrases: String = "",
    val destinationSpaceId: String = "inbox",
    val tier: String = "TODAY",
    val priorityOrder: Int = 0,
    val isEnabled: Boolean = true,
    val isExample: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
