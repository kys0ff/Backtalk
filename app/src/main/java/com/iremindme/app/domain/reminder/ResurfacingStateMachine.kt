package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ReviewEventEntity
import com.iremindme.app.domain.model.ItemPriority
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

enum class ReviewDecision {
    KEEP,
    REMIND_LATER,
    MARK_REVIEWED,
    DISMISS_NOTIFICATION,
    DISABLE_REMINDERS,
    CHANGE_PRIORITY,
    /** Stops reminders while preserving the item as active in the normal Library. Not completion. */
    KEEP_IN_LIBRARY,
    /** Explicit user completion: moves the item to Past and disables active reminders. */
    MARK_DONE,
    /** Reopens a Past item into its prior Space without reactivating any expired alarm. */
    REOPEN_FROM_PAST,
    /** Automated single-stage demotion when a schedule window closes unresolved (idempotent). */
    MISSED_WINDOW_DEMOTION
}

data class ResurfacingTransition(
    val updatedPolicy: ReminderPolicyEntity,
    val event: ReviewEventEntity,
    val demotedToDormant: Boolean = false
)

data class TieredTransition(
    val updatedPolicy: ReminderPolicyEntity,
    val event: ReviewEventEntity,
    val demotedFromTier: ReminderTier? = null,
    val demotedToTier: ReminderTier? = null,
    val movedToPast: Boolean = false,
    val skippedAsDuplicate: Boolean = false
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

            ReviewDecision.KEEP_IN_LIBRARY -> policy.copy(
                isEnabled = false,
                nextTriggerAt = null,
                keepInLibrary = true,
                updatedAt = nowMillis
            )

            ReviewDecision.MARK_DONE -> policy.copy(
                reviewCount = policy.reviewCount + 1,
                isEnabled = false,
                nextTriggerAt = null,
                lastReviewedAt = nowMillis,
                updatedAt = nowMillis
            )

            ReviewDecision.REOPEN_FROM_PAST -> policy.copy(
                isEnabled = false,
                nextTriggerAt = null,
                keepInLibrary = false,
                updatedAt = nowMillis
            )

            ReviewDecision.MISSED_WINDOW_DEMOTION -> policy.copy(
                deferralCount = policy.deferralCount + 1,
                updatedAt = nowMillis
            )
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

    /**
     * Applies a confirmed tiered reminder decision using local-calendar math,
     * single-stage demotion, and idempotent window keys.
     *
     * Viewing, notification dismissal, or inactivity never marks Done.
     */
    fun applyTiered(
        policy: ReminderPolicyEntity,
        decision: ReviewDecision,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        windowKey: String? = null,
        targetTier: ReminderTier? = null,
        preferredHour: Int = ReminderWindowConfig.DEFAULT_HOUR,
        preferredMinute: Int = ReminderWindowConfig.DEFAULT_MINUTE,
        eventId: String = "rev_${UUID.randomUUID()}"
    ): TieredTransition {
        val currentTier = ReminderTier.resolveExplicit(policy.tier)
            ?: ReminderTier.fromLegacyPriorityForDisplay(policy.priority)
            ?: ReminderTier.THIS_WEEK

        // Idempotency guard: prevent duplicate missed-window demotions across reboots/time shifts.
        if (decision == ReviewDecision.MISSED_WINDOW_DEMOTION) {
            val effectiveKey = windowKey ?: "${currentTier.storageValue}:${
                Instant.ofEpochMilli(policy.windowEndAt ?: policy.nextTriggerAt ?: nowMillis)
                    .atZone(zoneId)
                    .toLocalDate()
            }"
            if (policy.lastDemotedWindowKey == effectiveKey) {
                val noopEvent = ReviewEventEntity(
                    id = eventId,
                    itemId = policy.itemId,
                    policyId = policy.id,
                    action = decision.name,
                    previousPriority = currentTier.storageValue,
                    newPriority = currentTier.storageValue,
                    scheduledForAt = policy.nextTriggerAt,
                    occurredAt = nowMillis,
                    note = "Duplicate missed-window demotion skipped ($effectiveKey)",
                    idempotencyKey = "${policy.id}:demote:$effectiveKey"
                )
                return TieredTransition(
                    updatedPolicy = policy,
                    event = noopEvent,
                    skippedAsDuplicate = true
                )
            }

            val demotedSchedule = TieredReminderScheduler.nextDemotionSchedule(
                fromTier = currentTier,
                nowMillis = nowMillis,
                zoneId = zoneId,
                preferredHour = preferredHour,
                preferredMinute = preferredMinute
            )
            val updated = policy.copy(
                tier = demotedSchedule.tier.storageValue,
                deferralCount = policy.deferralCount + 1,
                nextTriggerAt = demotedSchedule.nextTriggerAt,
                windowEndAt = demotedSchedule.windowEndAt,
                lastDemotedWindowKey = effectiveKey,
                isEnabled = true,
                keepInLibrary = false,
                isDormant = demotedSchedule.tier == ReminderTier.MONTHLY_REVIEW,
                updatedAt = nowMillis
            )
            val event = ReviewEventEntity(
                id = eventId,
                itemId = policy.itemId,
                policyId = policy.id,
                action = decision.name,
                previousPriority = currentTier.storageValue,
                newPriority = demotedSchedule.tier.storageValue,
                scheduledForAt = demotedSchedule.nextTriggerAt,
                occurredAt = nowMillis,
                note = "Missed ${currentTier.displayLabel} window -> ${demotedSchedule.tier.displayLabel}",
                idempotencyKey = "${policy.id}:demote:$effectiveKey"
            )
            return TieredTransition(
                updatedPolicy = updated,
                event = event,
                demotedFromTier = currentTier,
                demotedToTier = demotedSchedule.tier
            )
        }

        return when (decision) {
            ReviewDecision.REMIND_LATER -> {
                val nextSchedule = TieredReminderScheduler.nextDemotionSchedule(
                    fromTier = currentTier,
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    preferredHour = preferredHour,
                    preferredMinute = preferredMinute
                )
                val updated = policy.copy(
                    tier = nextSchedule.tier.storageValue,
                    deferralCount = policy.deferralCount + 1,
                    nextTriggerAt = nextSchedule.nextTriggerAt,
                    windowEndAt = nextSchedule.windowEndAt,
                    isEnabled = true,
                    keepInLibrary = false,
                    isDormant = nextSchedule.tier == ReminderTier.MONTHLY_REVIEW,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = nextSchedule.tier.storageValue,
                        scheduledForAt = nextSchedule.nextTriggerAt,
                        occurredAt = nowMillis
                    ),
                    demotedFromTier = currentTier,
                    demotedToTier = nextSchedule.tier
                )
            }

            ReviewDecision.KEEP_IN_LIBRARY -> {
                val updated = policy.copy(
                    isEnabled = false,
                    nextTriggerAt = null,
                    windowEndAt = null,
                    keepInLibrary = true,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = currentTier.storageValue,
                        scheduledForAt = null,
                        occurredAt = nowMillis,
                        note = "Kept in Library; reminders stopped"
                    )
                )
            }

            ReviewDecision.MARK_DONE -> {
                val updated = policy.copy(
                    reviewCount = policy.reviewCount + 1,
                    deferralCount = 0,
                    isEnabled = false,
                    nextTriggerAt = null,
                    windowEndAt = null,
                    lastReviewedAt = nowMillis,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = currentTier.storageValue,
                        scheduledForAt = null,
                        occurredAt = nowMillis,
                        note = "Marked Done; moved to Past"
                    ),
                    movedToPast = true
                )
            }

            ReviewDecision.REOPEN_FROM_PAST -> {
                val updated = policy.copy(
                    isEnabled = false,
                    nextTriggerAt = null,
                    windowEndAt = null,
                    keepInLibrary = false,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = currentTier.storageValue,
                        scheduledForAt = null,
                        occurredAt = nowMillis,
                        note = "Reopened from Past; awaiting fresh reminder choice"
                    )
                )
            }

            ReviewDecision.DISMISS_NOTIFICATION -> {
                val updated = policy.copy(
                    dismissalCount = policy.dismissalCount + 1,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = currentTier.storageValue,
                        scheduledForAt = policy.nextTriggerAt,
                        occurredAt = nowMillis
                    )
                )
            }

            ReviewDecision.CHANGE_PRIORITY -> {
                val chosenTier = targetTier ?: currentTier
                val schedule = TieredReminderScheduler.scheduleForTier(
                    tier = chosenTier,
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    config = ReminderWindowConfig(
                        preferredHour = preferredHour,
                        preferredMinute = preferredMinute
                    )
                )
                val updated = policy.copy(
                    tier = chosenTier.storageValue,
                    isUserOverride = true,
                    isEnabled = schedule.canSchedule,
                    nextTriggerAt = schedule.nextTriggerAt,
                    windowEndAt = schedule.windowEndAt,
                    keepInLibrary = false,
                    isDormant = chosenTier == ReminderTier.MONTHLY_REVIEW,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = chosenTier.storageValue,
                        scheduledForAt = schedule.nextTriggerAt,
                        occurredAt = nowMillis
                    )
                )
            }

            ReviewDecision.DISABLE_REMINDERS -> {
                val updated = policy.copy(
                    isEnabled = false,
                    nextTriggerAt = null,
                    windowEndAt = null,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = currentTier.storageValue,
                        scheduledForAt = null,
                        occurredAt = nowMillis
                    )
                )
            }

            ReviewDecision.KEEP, ReviewDecision.MARK_REVIEWED -> {
                val updated = policy.copy(
                    reviewCount = if (decision == ReviewDecision.MARK_REVIEWED) {
                        policy.reviewCount + 1
                    } else {
                        policy.reviewCount
                    },
                    lastReviewedAt = nowMillis,
                    updatedAt = nowMillis
                )
                TieredTransition(
                    updatedPolicy = updated,
                    event = ReviewEventEntity(
                        id = eventId,
                        itemId = policy.itemId,
                        policyId = policy.id,
                        action = decision.name,
                        previousPriority = currentTier.storageValue,
                        newPriority = currentTier.storageValue,
                        scheduledForAt = policy.nextTriggerAt,
                        occurredAt = nowMillis
                    )
                )
            }

            ReviewDecision.MISSED_WINDOW_DEMOTION -> error("Handled above")
        }
    }
}
