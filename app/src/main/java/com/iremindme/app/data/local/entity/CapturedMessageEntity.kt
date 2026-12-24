package com.iremindme.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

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
    val rawPackage: String? = null
)
