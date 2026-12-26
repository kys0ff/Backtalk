package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.ItemStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Deterministic, local-calendar scheduler for the four confirmed reminder tiers.
 *
 * Uses `java.time` (core library desugaring enabled for minSdk 24+) so DST
 * gaps/overlaps and month-end clamping behave predictably in the user's zone.
 */
object TieredReminderScheduler {

    fun scheduleForTier(
        tier: ReminderTier,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        config: ReminderWindowConfig = ReminderWindowConfig(),
        customDate: LocalDate? = null,
        laterPreset: LaterPreset = LaterPreset.TWO_WEEKS
    ): ScheduledWindow {
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val normalized = config.normalizedFor(tier)
        val preferredTime = LocalTime.of(normalized.preferredHour, normalized.preferredMinute)

        return when (tier) {
            ReminderTier.TODAY -> scheduleToday(nowZoned, zoneId, normalized, preferredTime)
            ReminderTier.THIS_WEEK -> scheduleThisWeek(nowZoned, zoneId, normalized, preferredTime, customDate)
            ReminderTier.LATER -> scheduleLater(nowZoned, zoneId, preferredTime, customDate, laterPreset)
            ReminderTier.MONTHLY_REVIEW -> scheduleMonthlyReview(nowZoned, zoneId, preferredTime)
        }
    }

    /**
     * Computes the next schedule after an explicit "Remind Later" or missed window:
     * - Today → This week (next local morning, default 09:00)
     * - This week → Later (+14 calendar days, default 09:00)
     * - Later → Monthly review (+1 calendar month, default 09:00)
     * - Monthly review → Monthly review (+1 calendar month, default 09:00)
     */
    fun nextDemotionSchedule(
        fromTier: ReminderTier,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        preferredHour: Int = ReminderWindowConfig.DEFAULT_HOUR,
        preferredMinute: Int = ReminderWindowConfig.DEFAULT_MINUTE
    ): ScheduledWindow {
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val preferredTime = LocalTime.of(preferredHour.coerceIn(0, 23), preferredMinute.coerceIn(0, 59))
        val targetTier = fromTier.nextDemotion()

        val targetDate = when (fromTier) {
            ReminderTier.TODAY -> nowZoned.toLocalDate().plusDays(1)
            ReminderTier.THIS_WEEK -> nowZoned.toLocalDate().plusDays(14)
            ReminderTier.LATER, ReminderTier.MONTHLY_REVIEW -> nowZoned.toLocalDate().plusMonths(1)
        }

        val triggerZoned = atLocalDateTimeSafe(targetDate, preferredTime, zoneId)
        val windowEndZoned = endOfLocalDay(targetDate, zoneId)
        return ScheduledWindow(
            tier = targetTier,
            triggerTimesMillis = listOf(triggerZoned.toInstant().toEpochMilli()),
            nextTriggerAt = triggerZoned.toInstant().toEpochMilli(),
            windowEndAt = windowEndZoned.toInstant().toEpochMilli(),
            windowKey = "${targetTier.storageValue}:$targetDate"
        )
    }

    /**
     * Returns true if [triggerAtMillis] falls inside the user's optional quiet hours.
     */
    fun isInQuietHours(
        triggerAtMillis: Long,
        quietHours: QuietHoursConfig,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (!quietHours.enabled) return false
        val localTime = Instant.ofEpochMilli(triggerAtMillis).atZone(zoneId).toLocalTime()
        val minuteOfDay = localTime.hour * 60 + localTime.minute
        val start = quietHours.startMinute.coerceIn(0, ReminderWindowConfig.MINUTES_PER_DAY - 1)
        val end = quietHours.endMinute.coerceIn(0, ReminderWindowConfig.MINUTES_PER_DAY - 1)
        if (start == end) return false
        return if (start < end) {
            minuteOfDay in start until end
        } else {
            minuteOfDay >= start || minuteOfDay < end
        }
    }

    /**
     * Computes a non-destructive preview for applying a Space default policy to
     * existing unscheduled items only. Explicit overrides and already-scheduled items
     * are excluded.
     */
    fun buildBulkApplyPreview(
        spaceId: String,
        items: List<InformationItemEntity>,
        policiesByItemId: Map<String, ReminderPolicyEntity>,
        targetTier: ReminderTier,
        config: ReminderWindowConfig = ReminderWindowConfig()
    ): BulkApplyPreview {
        val normalized = config.normalizedFor(targetTier)
        val activeSpaceItems = items.filter { it.spaceId == spaceId && it.status == ItemStatus.ACTIVE }
        var eligible = 0
        var excludedOverrides = 0
        var excludedScheduled = 0

        for (item in activeSpaceItems) {
            val policy = policiesByItemId[item.id]
            when {
                policy == null -> eligible++
                policy.isUserOverride -> excludedOverrides++
                policy.isEnabled && policy.nextTriggerAt != null -> excludedScheduled++
                else -> eligible++
            }
        }

        val perItemDailyEstimate = when (targetTier) {
            ReminderTier.TODAY -> normalized.repeatCount
            ReminderTier.THIS_WEEK -> normalized.repeatCount
            ReminderTier.LATER, ReminderTier.MONTHLY_REVIEW -> 1
        }
        return BulkApplyPreview(
            spaceId = spaceId,
            eligibleItemCount = eligible,
            excludedOverrideCount = excludedOverrides,
            excludedScheduledCount = excludedScheduled,
            targetTier = targetTier,
            effectiveHour = normalized.preferredHour,
            effectiveMinute = normalized.preferredMinute,
            estimatedDailyReminders = eligible * perItemDailyEstimate
        )
    }

    private fun scheduleToday(
        nowZoned: ZonedDateTime,
        zoneId: ZoneId,
        config: ReminderWindowConfig,
        preferredTime: LocalTime
    ): ScheduledWindow {
        val today = nowZoned.toLocalDate()
        val windowEndZoned = endOfLocalDay(today, zoneId)
        val windowEndMillis = windowEndZoned.toInstant().toEpochMilli()
        val nowMillis = nowZoned.toInstant().toEpochMilli()

        val startTime = config.windowStartMinute?.let { LocalTime.of(it / 60, it % 60) } ?: preferredTime
        val endTime = config.windowEndMinute?.let {
            if (it >= ReminderWindowConfig.MINUTES_PER_DAY) LocalTime.of(23, 59) else LocalTime.of(it / 60, it % 60)
        } ?: LocalTime.of(23, 59)

        val dayBoundEndMillis = atLocalDateTimeSafe(today, endTime, zoneId).toInstant().toEpochMilli()
            .coerceAtMost(windowEndMillis)

        val candidateStartMillis = atLocalDateTimeSafe(today, startTime, zoneId).toInstant().toEpochMilli()
        val firstStartMillis = if (candidateStartMillis > nowMillis) {
            candidateStartMillis
        } else {
            val roundedNextMinute = nowZoned.plusMinutes(1).withSecond(0).withNano(0)
            roundedNextMinute.toInstant().toEpochMilli()
        }

        if (firstStartMillis > dayBoundEndMillis) {
            return ScheduledWindow(
                tier = ReminderTier.TODAY,
                triggerTimesMillis = emptyList(),
                nextTriggerAt = null,
                windowEndAt = windowEndMillis,
                windowKey = "${ReminderTier.TODAY.storageValue}:$today",
                couldNotFitReason = "No time remains today for this reminder window."
            )
        }

        val triggers = mutableListOf<Long>()
        val spacingMillis = config.repeatSpacingMinutes * 60_000L
        var cursor = firstStartMillis
        repeat(config.repeatCount) {
            if (cursor <= dayBoundEndMillis) {
                triggers.add(cursor)
                cursor += spacingMillis
            }
        }

        return ScheduledWindow(
            tier = ReminderTier.TODAY,
            triggerTimesMillis = triggers,
            nextTriggerAt = triggers.firstOrNull(),
            windowEndAt = windowEndMillis,
            windowKey = "${ReminderTier.TODAY.storageValue}:$today"
        )
    }

    private fun scheduleThisWeek(
        nowZoned: ZonedDateTime,
        zoneId: ZoneId,
        config: ReminderWindowConfig,
        preferredTime: LocalTime,
        customDate: LocalDate?
    ): ScheduledWindow {
        val today = nowZoned.toLocalDate()
        val maxDate = today.plusDays(7)
        val rawDate = customDate ?: today.plusDays(1)
        val targetDate = when {
            rawDate.isBefore(today) -> today
            rawDate.isAfter(maxDate) -> maxDate
            else -> rawDate
        }

        val windowEndZoned = endOfLocalDay(targetDate, zoneId)
        val windowEndMillis = windowEndZoned.toInstant().toEpochMilli()
        val nowMillis = nowZoned.toInstant().toEpochMilli()

        val startTime = config.windowStartMinute?.let { LocalTime.of(it / 60, it % 60) } ?: preferredTime
        val endTime = config.windowEndMinute?.let {
            if (it >= ReminderWindowConfig.MINUTES_PER_DAY) LocalTime.of(23, 59) else LocalTime.of(it / 60, it % 60)
        } ?: LocalTime.of(23, 59)

        val effectiveDate = if (targetDate == today &&
            atLocalDateTimeSafe(targetDate, startTime, zoneId).toInstant().toEpochMilli() <= nowMillis
        ) {
            today.plusDays(1).coerceAtMost(maxDate)
        } else {
            targetDate
        }

        val effectiveWindowEnd = endOfLocalDay(effectiveDate, zoneId).toInstant().toEpochMilli()
        val boundEnd = atLocalDateTimeSafe(effectiveDate, endTime, zoneId).toInstant().toEpochMilli()
            .coerceAtMost(effectiveWindowEnd)
        val startMillis = atLocalDateTimeSafe(effectiveDate, startTime, zoneId).toInstant().toEpochMilli()

        val triggers = mutableListOf<Long>()
        val spacingMillis = config.repeatSpacingMinutes * 60_000L
        var cursor = startMillis
        repeat(config.repeatCount) {
            if (cursor <= boundEnd) {
                triggers.add(cursor)
                cursor += spacingMillis
            }
        }
        if (triggers.isEmpty()) {
            triggers.add(startMillis.coerceAtMost(effectiveWindowEnd))
        }

        return ScheduledWindow(
            tier = ReminderTier.THIS_WEEK,
            triggerTimesMillis = triggers,
            nextTriggerAt = triggers.first(),
            windowEndAt = effectiveWindowEnd,
            windowKey = "${ReminderTier.THIS_WEEK.storageValue}:$effectiveDate"
        )
    }

    private fun scheduleLater(
        nowZoned: ZonedDateTime,
        zoneId: ZoneId,
        preferredTime: LocalTime,
        customDate: LocalDate?,
        laterPreset: LaterPreset
    ): ScheduledWindow {
        val today = nowZoned.toLocalDate()
        val targetDate = customDate?.takeIf { it.isAfter(today) } ?: when (laterPreset) {
            LaterPreset.TWO_WEEKS -> today.plusDays(14)
            LaterPreset.THREE_WEEKS -> today.plusDays(21)
            LaterPreset.ONE_MONTH -> today.plusMonths(1)
        }
        val triggerZoned = atLocalDateTimeSafe(targetDate, preferredTime, zoneId)
        val windowEndZoned = endOfLocalDay(targetDate, zoneId)
        val triggerMillis = triggerZoned.toInstant().toEpochMilli()
        return ScheduledWindow(
            tier = ReminderTier.LATER,
            triggerTimesMillis = listOf(triggerMillis),
            nextTriggerAt = triggerMillis,
            windowEndAt = windowEndZoned.toInstant().toEpochMilli(),
            windowKey = "${ReminderTier.LATER.storageValue}:$targetDate"
        )
    }

    private fun scheduleMonthlyReview(
        nowZoned: ZonedDateTime,
        zoneId: ZoneId,
        preferredTime: LocalTime
    ): ScheduledWindow {
        val targetDate = nowZoned.toLocalDate().plusMonths(1)
        val triggerZoned = atLocalDateTimeSafe(targetDate, preferredTime, zoneId)
        val windowEndZoned = endOfLocalDay(targetDate, zoneId)
        val triggerMillis = triggerZoned.toInstant().toEpochMilli()
        return ScheduledWindow(
            tier = ReminderTier.MONTHLY_REVIEW,
            triggerTimesMillis = listOf(triggerMillis),
            nextTriggerAt = triggerMillis,
            windowEndAt = windowEndZoned.toInstant().toEpochMilli(),
            windowKey = "${ReminderTier.MONTHLY_REVIEW.storageValue}:$targetDate"
        )
    }

    /**
     * Resolves a local date/time in [zoneId]:
     * - DST gap: `ZonedDateTime.of` automatically shifts forward to the next valid instant.
     * - DST overlap: `ZonedDateTime.of` selects the earlier (standard-offset-first) valid instant.
     */
    internal fun atLocalDateTimeSafe(
        date: LocalDate,
        time: LocalTime,
        zoneId: ZoneId
    ): ZonedDateTime = LocalDateTime.of(date, time).atZone(zoneId)

    internal fun endOfLocalDay(date: LocalDate, zoneId: ZoneId): ZonedDateTime =
        atLocalDateTimeSafe(date, LocalTime.of(23, 59, 59), zoneId)
}
