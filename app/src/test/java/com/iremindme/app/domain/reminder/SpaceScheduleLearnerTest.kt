package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.SpacePolicyEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpaceScheduleLearnerTest {

    private fun basePolicy(learningEnabled: Boolean = true) = SpacePolicyEntity(
        spaceId = "work",
        defaultTier = ReminderTier.TODAY.storageValue,
        preferredHour = 9,
        preferredMinute = 0,
        learningEnabled = learningEnabled
    )

    @Test
    fun learnsOnlyAfterThreeConsistentChoices() {
        var policy = basePolicy()
        policy = SpaceScheduleLearner.recordChoice(policy, 18, 0, 1L)
        assertNull(policy.learnedHour)
        assertEquals(9 to 0, SpaceScheduleLearner.effectivePreferredTime(policy))

        policy = SpaceScheduleLearner.recordChoice(policy, 18, 15, 2L)
        assertNull(policy.learnedHour)
        assertEquals(9 to 0, SpaceScheduleLearner.effectivePreferredTime(policy))

        policy = SpaceScheduleLearner.recordChoice(policy, 18, 20, 3L)
        assertEquals(18, policy.learnedHour)
        assertEquals(20, policy.learnedMinute)
        assertEquals(18 to 20, SpaceScheduleLearner.effectivePreferredTime(policy))
    }

    @Test
    fun inconsistentChoicesResetCandidateStreak() {
        var policy = basePolicy()
        policy = SpaceScheduleLearner.recordChoice(policy, 8, 0, 1L)
        policy = SpaceScheduleLearner.recordChoice(policy, 8, 10, 2L)
        policy = SpaceScheduleLearner.recordChoice(policy, 14, 0, 3L)
        assertNull(policy.learnedHour)
        assertEquals(1, policy.candidatePatternCount)
    }

    @Test
    fun pauseAndResetControlsWork() {
        var policy = basePolicy(learningEnabled = false)
        policy = SpaceScheduleLearner.recordChoice(policy, 20, 0, 1L)
        assertNull(policy.candidateHour)

        policy = SpaceScheduleLearner.setLearningEnabled(policy, true, 2L)
        repeat(3) { idx ->
            policy = SpaceScheduleLearner.recordChoice(policy, 20, 0, 3L + idx)
        }
        assertEquals(20 to 0, SpaceScheduleLearner.effectivePreferredTime(policy))

        policy = SpaceScheduleLearner.resetLearning(policy, 10L)
        assertNull(policy.learnedHour)
        assertEquals(9 to 0, SpaceScheduleLearner.effectivePreferredTime(policy))
    }
}
