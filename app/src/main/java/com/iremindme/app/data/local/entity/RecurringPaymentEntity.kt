package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

object PaymentCadence {
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"
    const val QUARTERLY = "QUARTERLY"
    const val YEARLY = "YEARLY"
    const val CUSTOM = "CUSTOM"
    const val ONE_TIME = "ONE_TIME"
}

/**
 * Tracks a subscription, bill, or recurring renewal purely locally.
 * Never stores card numbers, CVVs, PINs, bank credentials, or OTPs.
 */
@Keep
@Serializable
@Entity(
    tableName = "recurring_payments",
    indices = [
        Index(value = ["isActive", "nextRenewalAt"])
    ]
)
data class RecurringPaymentEntity(
    @PrimaryKey val id: String,
    val serviceName: String,
    val amountMinor: Long? = null,
    val currencyCode: String? = null,
    val cadence: String = PaymentCadence.MONTHLY,
    val customIntervalDays: Int? = null,
    val nextRenewalAt: Long? = null,
    val trialEndsAt: Long? = null,
    val sourceApp: String? = null,
    val paymentMethodLabel: String? = null,
    val linkedItemId: String? = null,
    val reminderDaysBefore: String = "7,1",
    val isActive: Boolean = true,
    val notes: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
