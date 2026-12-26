package com.iremindme.app.domain.reminder

import com.iremindme.app.domain.model.ItemPriority

/**
 * Plain-language reminder priority tiers governing resurface cadence and
 * single-stage demotion. Existing legacy priority strings (`CRITICAL`, `HIGH`,
 * `NORMAL`, `LOW`, `DORMANT`) remain preserved in storage for migration history.
 */
enum class ReminderTier(val storageValue: String, val displayLabel: String) {
    TODAY("TODAY", "Today"),
    THIS_WEEK("THIS_WEEK", "This week"),
    LATER("LATER", "Later"),
    MONTHLY_REVIEW("MONTHLY_REVIEW", "Monthly review");

    /**
     * Returns the next lower stage for explicit "Remind Later" or a missed window.
     * [MONTHLY_REVIEW] stays at [MONTHLY_REVIEW] until the user chooses Keep in Library.
     */
    fun nextDemotion(): ReminderTier = when (this) {
        TODAY -> THIS_WEEK
        THIS_WEEK -> LATER
        LATER -> MONTHLY_REVIEW
        MONTHLY_REVIEW -> MONTHLY_REVIEW
    }

    companion object {
        fun fromStorageOrNull(value: String?): ReminderTier? {
            if (value.isNullOrBlank()) return null
            return entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) }
        }

        /**
         * Resolves the effective tier from the typed [tier] column when set.
         * Never silently reinterprets legacy unscheduled items.
         */
        fun resolveExplicit(tier: String?): ReminderTier? = fromStorageOrNull(tier)

        /**
         * Best-effort display mapping from legacy priority values without mutating stored rows.
         */
        fun fromLegacyPriorityForDisplay(priority: String?): ReminderTier? = when (priority?.uppercase()) {
            ItemPriority.CRITICAL, ItemPriority.HIGH -> TODAY
            ItemPriority.NORMAL -> THIS_WEEK
            ItemPriority.LOW -> LATER
            ItemPriority.DORMANT -> MONTHLY_REVIEW
            else -> null
        }
    }
}

enum class LaterPreset(val displayLabel: String) {
    TWO_WEEKS("2 weeks"),
    THREE_WEEKS("3 weeks"),
    ONE_MONTH("1 month")
}

/**
 * Schedule configuration for a reminder tier or Space default.
 */
data class ReminderWindowConfig(
    val preferredHour: Int = DEFAULT_HOUR,
    val preferredMinute: Int = DEFAULT_MINUTE,
    val windowStartMinute: Int? = null,
    val windowEndMinute: Int? = null,
    val repeatCount: Int = 1,
    val repeatSpacingMinutes: Int = DEFAULT_TODAY_SPACING_MINUTES
) {
    fun normalizedFor(tier: ReminderTier): ReminderWindowConfig {
        val safeHour = preferredHour.coerceIn(0, 23)
        val safeMinute = preferredMinute.coerceIn(0, 59)
        val clampedRepeats = when (tier) {
            ReminderTier.TODAY -> repeatCount.coerceIn(1, MAX_TODAY_REPEATS)
            ReminderTier.THIS_WEEK -> repeatCount.coerceIn(1, MAX_THIS_WEEK_REPEATS)
            ReminderTier.LATER, ReminderTier.MONTHLY_REVIEW -> 1
        }
        val safeSpacing = repeatSpacingMinutes.coerceAtLeast(MIN_SPACING_MINUTES)
        val validWindow = if (
            windowStartMinute != null &&
            windowEndMinute != null &&
            windowStartMinute in 0..MINUTES_PER_DAY - 1 &&
            windowEndMinute in 1..MINUTES_PER_DAY &&
            windowEndMinute > windowStartMinute
        ) {
            windowStartMinute to windowEndMinute
        } else {
            null
        }
        return copy(
            preferredHour = safeHour,
            preferredMinute = safeMinute,
            windowStartMinute = validWindow?.first,
            windowEndMinute = validWindow?.second,
            repeatCount = clampedRepeats,
            repeatSpacingMinutes = safeSpacing
        )
    }

    companion object {
        const val DEFAULT_HOUR = 9
        const val DEFAULT_MINUTE = 0
        const val MAX_TODAY_REPEATS = 5
        const val MAX_THIS_WEEK_REPEATS = 3
        const val DEFAULT_TODAY_SPACING_MINUTES = 120
        const val MIN_SPACING_MINUTES = 15
        const val MINUTES_PER_DAY = 24 * 60
    }
}

/**
 * Computed local-calendar schedule result for a reminder tier.
 */
data class ScheduledWindow(
    val tier: ReminderTier,
    val triggerTimesMillis: List<Long>,
    val nextTriggerAt: Long?,
    val windowEndAt: Long,
    val windowKey: String,
    val couldNotFitReason: String? = null
) {
    val canSchedule: Boolean get() = nextTriggerAt != null && couldNotFitReason == null
}

/**
 * Preview shown before applying a Space policy change to existing unscheduled items.
 */
data class BulkApplyPreview(
    val spaceId: String,
    val eligibleItemCount: Int,
    val excludedOverrideCount: Int,
    val excludedScheduledCount: Int,
    val targetTier: ReminderTier,
    val effectiveHour: Int,
    val effectiveMinute: Int,
    val estimatedDailyReminders: Int
)

/**
 * Optional local quiet-hours window (minutes from midnight in device local time).
 * Supports overnight spans such as 22:00 (1320) → 07:00 (420).
 */
data class QuietHoursConfig(
    val enabled: Boolean = false,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60
)
