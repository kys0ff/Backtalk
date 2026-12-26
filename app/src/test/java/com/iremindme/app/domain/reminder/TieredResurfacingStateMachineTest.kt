package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.ItemPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TieredResurfacingStateMachineTest {

    private val utc = ZoneId.of("UTC")
    private val now = LocalDateTime.of(2026, 12, 26, 10, 0).atZone(utc).toInstant().toEpochMilli()

    private fun basePolicy(tier: ReminderTier = ReminderTier.TODAY) = ReminderPolicyEntity(
        id = "pol_1",
        itemId = "item_1",
        scheduleType = "ONE_SHOT",
        nextTriggerAt = now,
        priority = ItemPriority.NORMAL,
        tier = tier.storageValue,
        isEnabled = true,
        createdAt = now - 10_000,
        updatedAt = now - 10_000
    )

    @Test
    fun missedWindowDemotionIsIdempotentForSameWindowKey() {
        val first = ResurfacingStateMachine.applyTiered(
            policy = basePolicy(ReminderTier.TODAY),
            decision = ReviewDecision.MISSED_WINDOW_DEMOTION,
            nowMillis = now,
            zoneId = utc,
            windowKey = "TODAY:2026-12-26"
        )
        assertFalse(first.skippedAsDuplicate)
        assertEquals(ReminderTier.TODAY, first.demotedFromTier)
        assertEquals(ReminderTier.THIS_WEEK, first.demotedToTier)
        assertEquals(ReminderTier.THIS_WEEK.storageValue, first.updatedPolicy.tier)
        assertNotNull(first.event.idempotencyKey)

        val duplicate = ResurfacingStateMachine.applyTiered(
            policy = first.updatedPolicy,
            decision = ReviewDecision.MISSED_WINDOW_DEMOTION,
            nowMillis = now + 60_000,
            zoneId = utc,
            windowKey = "TODAY:2026-12-26"
        )
        assertTrue(duplicate.skippedAsDuplicate)
        assertEquals(ReminderTier.THIS_WEEK.storageValue, duplicate.updatedPolicy.tier)
        assertEquals(first.updatedPolicy.deferralCount, duplicate.updatedPolicy.deferralCount)
    }

    @Test
    fun remindLaterMovesDownExactlyOneStage() {
        val toWeek = ResurfacingStateMachine.applyTiered(basePolicy(ReminderTier.TODAY), ReviewDecision.REMIND_LATER, now, utc)
        assertEquals(ReminderTier.THIS_WEEK.storageValue, toWeek.updatedPolicy.tier)

        val toLater = ResurfacingStateMachine.applyTiered(toWeek.updatedPolicy, ReviewDecision.REMIND_LATER, now, utc)
        assertEquals(ReminderTier.LATER.storageValue, toLater.updatedPolicy.tier)

        val toMonthly = ResurfacingStateMachine.applyTiered(toLater.updatedPolicy, ReviewDecision.REMIND_LATER, now, utc)
        assertEquals(ReminderTier.MONTHLY_REVIEW.storageValue, toMonthly.updatedPolicy.tier)
        assertTrue(toMonthly.updatedPolicy.isEnabled)
    }

    @Test
    fun keepInLibraryStopsRemindersWithoutMarkingDone() {
        val result = ResurfacingStateMachine.applyTiered(
            policy = basePolicy(ReminderTier.MONTHLY_REVIEW),
            decision = ReviewDecision.KEEP_IN_LIBRARY,
            nowMillis = now,
            zoneId = utc
        )
        assertFalse(result.updatedPolicy.isEnabled)
        assertNull(result.updatedPolicy.nextTriggerAt)
        assertTrue(result.updatedPolicy.keepInLibrary)
        assertFalse(result.movedToPast)
    }

    @Test
    fun markDoneMovesToPastAndReopenDoesNotReactivateExpiredAlarm() {
        val done = ResurfacingStateMachine.applyTiered(
            policy = basePolicy(ReminderTier.TODAY),
            decision = ReviewDecision.MARK_DONE,
            nowMillis = now,
            zoneId = utc
        )
        assertTrue(done.movedToPast)
        assertFalse(done.updatedPolicy.isEnabled)
        assertNull(done.updatedPolicy.nextTriggerAt)

        val reopened = ResurfacingStateMachine.applyTiered(
            policy = done.updatedPolicy,
            decision = ReviewDecision.REOPEN_FROM_PAST,
            nowMillis = now + 1000,
            zoneId = utc
        )
        assertFalse(reopened.updatedPolicy.isEnabled)
        assertNull(reopened.updatedPolicy.nextTriggerAt)
        assertFalse(reopened.updatedPolicy.keepInLibrary)
    }

    @Test
    fun dismissNotificationNeverCompletesOrDemotes() {
        val result = ResurfacingStateMachine.applyTiered(
            policy = basePolicy(ReminderTier.TODAY),
            decision = ReviewDecision.DISMISS_NOTIFICATION,
            nowMillis = now,
            zoneId = utc
        )
        assertEquals(1, result.updatedPolicy.dismissalCount)
        assertEquals(ReminderTier.TODAY.storageValue, result.updatedPolicy.tier)
        assertTrue(result.updatedPolicy.isEnabled)
        assertFalse(result.movedToPast)
    }
}
