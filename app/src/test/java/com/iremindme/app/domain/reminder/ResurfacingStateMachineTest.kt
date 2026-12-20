package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ReminderScheduleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResurfacingStateMachineTest {

    private fun basePolicy(
        priority: String = ItemPriority.NORMAL,
        deferralCount: Int = 0
    ) = ReminderPolicyEntity(
        id = "pol_1",
        itemId = "item_1",
        scheduleType = ReminderScheduleType.ONE_SHOT,
        nextTriggerAt = 10_000L,
        priority = priority,
        deferralCount = deferralCount,
        reviewCount = 0,
        dismissalCount = 0,
        isDormant = false,
        isEnabled = true,
        createdAt = 1_000L,
        updatedAt = 1_000L
    )

    @Test
    fun `sixth qualifying deferral moves non-critical item to dormant weekly queue`() {
        var policy = basePolicy(priority = ItemPriority.NORMAL, deferralCount = 0)
        val now = 1_000_000L

        repeat(5) {
            val step = ResurfacingStateMachine.apply(policy, ReviewDecision.REMIND_LATER, now)
            assertFalse(step.demotedToDormant)
            assertFalse(step.updatedPolicy.isDormant)
            assertEquals(ItemPriority.NORMAL, step.updatedPolicy.priority)
            policy = step.updatedPolicy
        }

        val sixth = ResurfacingStateMachine.apply(policy, ReviewDecision.REMIND_LATER, now)
        assertTrue(sixth.demotedToDormant)
        assertTrue(sixth.updatedPolicy.isDormant)
        assertEquals(ItemPriority.DORMANT, sixth.updatedPolicy.priority)
        assertEquals(6, sixth.updatedPolicy.deferralCount)
        assertEquals(now + ResurfacingStateMachine.WEEKLY_INTERVAL_MILLIS, sixth.updatedPolicy.nextTriggerAt)
        assertEquals(ItemPriority.NORMAL, sixth.event.previousPriority)
        assertEquals(ItemPriority.DORMANT, sixth.event.newPriority)
    }

    @Test
    fun `critical items are protected from automatic demotion`() {
        val policy = basePolicy(priority = ItemPriority.CRITICAL, deferralCount = 5)
        val result = ResurfacingStateMachine.apply(
            policy = policy,
            decision = ReviewDecision.REMIND_LATER,
            nowMillis = 2_000_000L,
            protectCritical = true
        )
        assertFalse(result.demotedToDormant)
        assertFalse(result.updatedPolicy.isDormant)
        assertEquals(ItemPriority.CRITICAL, result.updatedPolicy.priority)
        assertEquals(6, result.updatedPolicy.deferralCount)
    }

    @Test
    fun `dismissing notification increments dismissal count without demoting priority`() {
        val policy = basePolicy(priority = ItemPriority.HIGH, deferralCount = 5)
        val result = ResurfacingStateMachine.apply(
            policy = policy,
            decision = ReviewDecision.DISMISS_NOTIFICATION,
            nowMillis = 3_000_000L
        )
        assertFalse(result.demotedToDormant)
        assertEquals(1, result.updatedPolicy.dismissalCount)
        assertEquals(5, result.updatedPolicy.deferralCount)
        assertEquals(ItemPriority.HIGH, result.updatedPolicy.priority)
    }

    @Test
    fun `mark reviewed resets deferrals and clears dormant flag`() {
        val policy = basePolicy(priority = ItemPriority.DORMANT, deferralCount = 6).copy(isDormant = true)
        val result = ResurfacingStateMachine.apply(
            policy = policy,
            decision = ReviewDecision.MARK_REVIEWED,
            nowMillis = 4_000_000L,
            nextTriggerAtMillis = 5_000_000L
        )
        assertEquals(0, result.updatedPolicy.deferralCount)
        assertEquals(1, result.updatedPolicy.reviewCount)
        assertFalse(result.updatedPolicy.isDormant)
        assertEquals(4_000_000L, result.updatedPolicy.lastReviewedAt)
        assertEquals(5_000_000L, result.updatedPolicy.nextTriggerAt)
    }

    @Test
    fun `disable reminders clears next trigger and preserves history`() {
        val policy = basePolicy(priority = ItemPriority.NORMAL, deferralCount = 2)
        val result = ResurfacingStateMachine.apply(
            policy = policy,
            decision = ReviewDecision.DISABLE_REMINDERS,
            nowMillis = 5_000_000L
        )
        assertFalse(result.updatedPolicy.isEnabled)
        assertNull(result.updatedPolicy.nextTriggerAt)
        assertEquals(ReviewDecision.DISABLE_REMINDERS.name, result.event.action)
    }

    @Test
    fun `change priority updates dormant flag and records previous priority`() {
        val policy = basePolicy(priority = ItemPriority.DORMANT).copy(isDormant = true)
        val result = ResurfacingStateMachine.apply(
            policy = policy,
            decision = ReviewDecision.CHANGE_PRIORITY,
            nowMillis = 6_000_000L,
            newPriority = ItemPriority.HIGH
        )
        assertFalse(result.updatedPolicy.isDormant)
        assertEquals(ItemPriority.HIGH, result.updatedPolicy.priority)
        assertEquals(ItemPriority.DORMANT, result.event.previousPriority)
        assertEquals(ItemPriority.HIGH, result.event.newPriority)
    }
}
