package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ReviewEventEntity
import com.iremindme.app.domain.model.ItemPriority
import java.util.UUID

enum class ReviewDecision {
    KEEP,
    REMIND_LATER,
    MARK_REVIEWED,
    DISMISS_NOTIFICATION,
    DISABLE_REMINDERS,
    CHANGE_PRIORITY
}

data class ResurfacingTransition(
    val updatedPolicy: ReminderPolicyEntity,
    val event: ReviewEventEntity,
    val demotedToDormant: Boolean = false
)

object ResurfacingStateMachine {
    const val DEFERRALS_BEFORE_DORMANT = 6
    const val MILLIS_PER_DAY = 86_400_000L
    const val WEEKLY_INTERVAL_MILLIS = 7L * MILLIS_PER_DAY

    fun apply(
        policy: ReminderPolicyEntity,
        decision: ReviewDecision,
        nowMillis: Long,
        nextTriggerAtMillis: Long? = null,
        newPriority: String? = null,
        protectCritical: Boolean = true,
        deferralThreshold: Int = DEFERRALS_BEFORE_DORMANT,
        eventId: String = "rev_${UUID.randomUUID()}"
    ): ResurfacingTransition {
        val prevPriority = policy.priority
        val prevTrigger = policy.nextTriggerAt
        var demotedToDormant = false

        val updated = when (decision) {
            ReviewDecision.KEEP -> policy.copy(
                lastReviewedAt = nowMillis,
                nextTriggerAt = nextTriggerAtMillis ?: (nowMillis + MILLIS_PER_DAY),
                updatedAt = nowMillis
            )

            ReviewDecision.MARK_REVIEWED -> policy.copy(
                reviewCount = policy.reviewCount + 1,
                deferralCount = 0,
                isDormant = false,
                lastReviewedAt = nowMillis,
                nextTriggerAt = nextTriggerAtMillis,
                updatedAt = nowMillis
            )

            ReviewDecision.REMIND_LATER -> {
                val nextDeferrals = policy.deferralCount + 1
                val isCriticalProtected = protectCritical && policy.priority == ItemPriority.CRITICAL
                val shouldMoveToDormant = !isCriticalProtected && nextDeferrals >= deferralThreshold
                if (shouldMoveToDormant) {
                    demotedToDormant = true
                    policy.copy(
                        deferralCount = nextDeferrals,
                        isDormant = true,
                        priority = ItemPriority.DORMANT,
                        nextTriggerAt = nowMillis + WEEKLY_INTERVAL_MILLIS,
                        updatedAt = nowMillis
                    )
                } else {
                    policy.copy(
                        deferralCount = nextDeferrals,
                        nextTriggerAt = nextTriggerAtMillis ?: (nowMillis + MILLIS_PER_DAY),
                        updatedAt = nowMillis
                    )
                }
            }

            ReviewDecision.DISMISS_NOTIFICATION -> policy.copy(
                dismissalCount = policy.dismissalCount + 1,
                updatedAt = nowMillis
            )

            ReviewDecision.DISABLE_REMINDERS -> policy.copy(
                isEnabled = false,
                nextTriggerAt = null,
                updatedAt = nowMillis
            )

            ReviewDecision.CHANGE_PRIORITY -> {
                val targetPriority = newPriority ?: policy.priority
                policy.copy(
                    priority = targetPriority,
                    isDormant = targetPriority == ItemPriority.DORMANT,
                    updatedAt = nowMillis
                )
            }
        }

        val event = ReviewEventEntity(
            id = eventId,
            itemId = policy.itemId,
            policyId = policy.id,
            action = decision.name,
            previousPriority = prevPriority,
            newPriority = updated.priority,
            scheduledForAt = updated.nextTriggerAt,
            occurredAt = nowMillis
        )

        return ResurfacingTransition(
            updatedPolicy = updated,
            event = event,
            demotedToDormant = demotedToDormant
        )
    }
}
