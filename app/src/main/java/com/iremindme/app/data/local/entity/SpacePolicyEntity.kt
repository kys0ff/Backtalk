package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Typed per-Space reminder default policy and on-device learned timing state.
 * Inbox remains unscheduled unless the user explicitly configures a policy row.
 */
@Keep
@Serializable
@Entity(
    tableName = "space_policies",
    foreignKeys = [
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["spaceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["spaceId"], unique = true)
    ]
)
data class SpacePolicyEntity(
    @PrimaryKey
    val spaceId: String,
    /** One of `TODAY`, `THIS_WEEK`, `LATER`, `MONTHLY_REVIEW`, or `null` when unscheduled. */
    val defaultTier: String? = null,
    val preferredHour: Int = 9,
    val preferredMinute: Int = 0,
    val windowStartMinute: Int? = null,
    val windowEndMinute: Int? = null,
    val repeatCount: Int = 1,
    val repeatSpacingMinutes: Int = 120,
    val learningEnabled: Boolean = true,
    val candidateHour: Int? = null,
    val candidateMinute: Int? = null,
    val candidatePatternCount: Int = 0,
    val learnedHour: Int? = null,
    val learnedMinute: Int? = null,
    val learnedPatternCount: Int = 0,
    val updatedAt: Long = 0L
)
