package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

object CapturedMessageSource {
    const val WHATSAPP = "WHATSAPP"
    const val WHATSAPP_BUSINESS = "WHATSAPP_BUSINESS"
    const val SMS = "SMS"
    const val IMPORTED_WHATSAPP = "IMPORTED_WHATSAPP"
}

/**
 * Local consent-based record of a captured WhatsApp/SMS notification, imported WhatsApp
 * chat transcript line, or optional READ_SMS inbox message.
 */
@Keep
@Serializable
@Entity(
    tableName = "captured_messages",
    indices = [
        Index(value = ["source", "receivedAt"]),
        Index(value = ["conversationTitle"])
    ]
)
data class CapturedMessageEntity(
    @PrimaryKey val id: String,
    val source: String,
    val sender: String,
    val conversationTitle: String,
    val body: String,
    val receivedAt: Long,
    val isFromMe: Boolean = false,
    val isSavedToVault: Boolean = false,
    val savedItemId: String? = null,
    val reminderItemId: String? = null,
    val rawPackage: String? = null,
    val isStarred: Boolean = false,
    val matchedRuleId: String? = null,
    val matchReason: String? = null,
    val commandTier: String? = null
)
