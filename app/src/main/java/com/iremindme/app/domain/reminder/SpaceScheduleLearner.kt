package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.SpacePolicyEntity
import kotlin.math.abs

/**
 * On-device Space schedule learner.
 *
 * Only promotes a learned preferred time once at least [MIN_PATTERNS_FOR_LEARNING]
 * consistent explicit user choices have been recorded for that Space.
 * Never uploads learning history.
 */
object SpaceScheduleLearner {
    const val MIN_PATTERNS_FOR_LEARNING = 3
    const val CONSISTENCY_TOLERANCE_MINUTES = 30

    /**
     * Records one explicit user-selected scheduling time for a Space policy.
     * If learning is paused (`learningEnabled == false`), returns [policy] unchanged.
     */
    fun recordChoice(
        policy: SpacePolicyEntity,
        chosenHour: Int,
        chosenMinute: Int,
        nowMillis: Long
    ): SpacePolicyEntity {
        if (!policy.learningEnabled) return policy

        val safeHour = chosenHour.coerceIn(0, 23)
        val safeMinute = chosenMinute.coerceIn(0, 59)
        val chosenTotal = safeHour * 60 + safeMinute

        val previousHour = policy.candidateHour
        val previousMinute = policy.candidateMinute
        if (previousHour == null || previousMinute == null) {
            return policy.copy(
                candidateHour = safeHour,
                candidateMinute = safeMinute,
                candidatePatternCount = 1,
                updatedAt = nowMillis
            )
        }

        val previousTotal = previousHour * 60 + previousMinute
        val distance = circularMinuteDistance(chosenTotal, previousTotal)

        return if (distance <= CONSISTENCY_TOLERANCE_MINUTES) {
            val nextCount = policy.candidatePatternCount + 1
            if (nextCount >= MIN_PATTERNS_FOR_LEARNING) {
                policy.copy(
                    candidateHour = safeHour,
                    candidateMinute = safeMinute,
                    candidatePatternCount = nextCount,
                    learnedHour = safeHour,
                    learnedMinute = safeMinute,
                    learnedPatternCount = nextCount,
                    updatedAt = nowMillis
                )
            } else {
                policy.copy(
                    candidateHour = safeHour,
                    candidateMinute = safeMinute,
                    candidatePatternCount = nextCount,
                    updatedAt = nowMillis
                )
            }
        } else {
            // Pattern broke — reset candidate streak without wiping an already-accepted learned time.
            policy.copy(
                candidateHour = safeHour,
                candidateMinute = safeMinute,
                candidatePatternCount = 1,
                updatedAt = nowMillis
            )
        }
    }

    /**
     * Returns the effective preferred hour/minute: learned time if available and enabled,
     * otherwise the Space policy's configured default.
     */
    fun effectivePreferredTime(policy: SpacePolicyEntity): Pair<Int, Int> {
        val learnedH = policy.learnedHour
        val learnedM = policy.learnedMinute
        return if (policy.learningEnabled && learnedH != null && learnedM != null &&
            policy.learnedPatternCount >= MIN_PATTERNS_FOR_LEARNING
        ) {
            learnedH to learnedM
        } else {
            policy.preferredHour to policy.preferredMinute
        }
    }

    fun setLearningEnabled(
        policy: SpacePolicyEntity,
        enabled: Boolean,
        nowMillis: Long
    ): SpacePolicyEntity = policy.copy(learningEnabled = enabled, updatedAt = nowMillis)

    fun resetLearning(
        policy: SpacePolicyEntity,
        nowMillis: Long
    ): SpacePolicyEntity = policy.copy(
        candidateHour = null,
        candidateMinute = null,
        candidatePatternCount = 0,
        learnedHour = null,
        learnedMinute = null,
        learnedPatternCount = 0,
        updatedAt = nowMillis
    )

    fun overrideLearnedTime(
        policy: SpacePolicyEntity,
        hour: Int,
        minute: Int,
        nowMillis: Long
    ): SpacePolicyEntity = policy.copy(
        preferredHour = hour.coerceIn(0, 23),
        preferredMinute = minute.coerceIn(0, 59),
        learnedHour = hour.coerceIn(0, 23),
        learnedMinute = minute.coerceIn(0, 59),
        learnedPatternCount = maxOf(policy.learnedPatternCount, MIN_PATTERNS_FOR_LEARNING),
        updatedAt = nowMillis
    )

    private fun circularMinuteDistance(a: Int, b: Int): Int {
        val diff = abs(a - b)
        return minOf(diff, ReminderWindowConfig.MINUTES_PER_DAY - diff)
    }
}
