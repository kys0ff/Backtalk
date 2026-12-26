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
    tableName = "reminder_policies",
    foreignKeys = [
        ForeignKey(
            entity = InformationItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["itemId"], unique = true),
        Index(value = ["isEnabled", "nextTriggerAt"]),
        Index(value = ["isDormant"])
    ]
)
data class ReminderPolicyEntity(
    @PrimaryKey
    val id: String,
    val itemId: String,
    val scheduleType: String,
    val nextTriggerAt: Long? = null,
    val recurrenceRule: String? = null,
    val priority: String,
    val deferralCount: Int = 0,
    val reviewCount: Int = 0,
    val dismissalCount: Int = 0,
    val isDormant: Boolean = false,
    val isEnabled: Boolean = true,
    val lastTriggeredAt: Long? = null,
    val lastReviewedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val tier: String? = null,
    val isUserOverride: Boolean = false,
    val windowStartMinute: Int? = null,
    val windowEndMinute: Int? = null,
    val repeatCountInWindow: Int = 1,
    val repeatSpacingMinutes: Int = 120,
    val windowEndAt: Long? = null,
    val lastDemotedWindowKey: String? = null,
    val keepInLibrary: Boolean = false
)
