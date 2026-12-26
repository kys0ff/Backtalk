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
    tableName = "review_events",
    foreignKeys = [
        ForeignKey(
            entity = InformationItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ReminderPolicyEntity::class,
            parentColumns = ["id"],
            childColumns = ["policyId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["itemId"]),
        Index(value = ["policyId"]),
        Index(value = ["occurredAt"]),
        Index(value = ["idempotencyKey"], unique = true)
    ]
)
data class ReviewEventEntity(
    @PrimaryKey
    val id: String,
    val itemId: String,
    val policyId: String? = null,
    val action: String,
    val previousPriority: String? = null,
    val newPriority: String? = null,
    val scheduledForAt: Long? = null,
    val occurredAt: Long,
    val note: String? = null,
    val idempotencyKey: String? = null
)
