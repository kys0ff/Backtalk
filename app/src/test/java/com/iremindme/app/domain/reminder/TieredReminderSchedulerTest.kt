package com.iremindme.app.domain.reminder

import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class TieredReminderSchedulerTest {

    private val utc = ZoneId.of("UTC")
    private val ny = ZoneId.of("America/New_York")

    private fun epochMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: ZoneId = utc): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun todayRepeatsNeverRollIntoTomorrow() {
        val now = epochMillis(2026, 12, 26, 21, 0)
        val result = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.TODAY,
            nowMillis = now,
            zoneId = utc,
            config = ReminderWindowConfig(
                preferredHour = 21,
                preferredMinute = 0,
                repeatCount = 5,
                repeatSpacingMinutes = 120
            )
        )
        assertTrue(result.canSchedule)
        // 21:01 and 23:01 fit; 01:01 next day must NOT be included.
        assertEquals(2, result.triggerTimesMillis.size)
        result.triggerTimesMillis.forEach { trigger ->
            val date = Instant.ofEpochMilli(trigger).atZone(utc).toLocalDate()
            assertEquals(LocalDate.of(2026, 12, 26), date)
        }
    }

    @Test
    fun todayReportsCouldNotFitWhenWindowAlreadyPassed() {
        val now = epochMillis(2026, 12, 26, 18, 0)
        val result = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.TODAY,
            nowMillis = now,
            zoneId = utc,
            config = ReminderWindowConfig(
                windowStartMinute = 9 * 60,
                windowEndMinute = 17 * 60,
                repeatCount = 1
            )
        )
        assertFalse(result.canSchedule)
        assertNull(result.nextTriggerAt)
        assertNotNull(result.couldNotFitReason)
    }

    @Test
    fun thisWeekClampsWithinSevenDaysAndThreeRepeats() {
        val now = epochMillis(2026, 12, 26, 10, 0)
        val result = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.THIS_WEEK,
            nowMillis = now,
            zoneId = utc,
            config = ReminderWindowConfig(preferredHour = 9, preferredMinute = 0, repeatCount = 5),
            customDate = LocalDate.of(2027, 1, 20)
        )
        assertTrue(result.canSchedule)
        assertEquals(3, result.triggerTimesMillis.size)
        val scheduledDate = Instant.ofEpochMilli(result.nextTriggerAt!!).atZone(utc).toLocalDate()
        assertEquals(LocalDate.of(2027, 1, 2), scheduledDate)
    }

    @Test
    fun laterPresetsComputeExactDates() {
        val now = epochMillis(2026, 12, 1, 8, 0)
        val twoWeeks = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.LATER,
            nowMillis = now,
            zoneId = utc,
            laterPreset = LaterPreset.TWO_WEEKS
        )
        assertEquals(
            LocalDate.of(2026, 12, 15),
            Instant.ofEpochMilli(twoWeeks.nextTriggerAt!!).atZone(utc).toLocalDate()
        )

        val threeWeeks = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.LATER,
            nowMillis = now,
            zoneId = utc,
            laterPreset = LaterPreset.THREE_WEEKS
        )
        assertEquals(
            LocalDate.of(2026, 12, 22),
            Instant.ofEpochMilli(threeWeeks.nextTriggerAt!!).atZone(utc).toLocalDate()
        )

        val oneMonth = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.LATER,
            nowMillis = now,
            zoneId = utc,
            laterPreset = LaterPreset.ONE_MONTH
        )
        assertEquals(
            LocalDate.of(2027, 1, 1),
            Instant.ofEpochMilli(oneMonth.nextTriggerAt!!).atZone(utc).toLocalDate()
        )
    }

    @Test
    fun monthlyReviewClampsMonthEndInNonLeapAndLeapYears() {
        val jan31NonLeap = epochMillis(2026, 1, 31, 9, 0)
        val febNonLeap = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.MONTHLY_REVIEW,
            nowMillis = jan31NonLeap,
            zoneId = utc
        )
        assertEquals(
            LocalDate.of(2026, 2, 28),
            Instant.ofEpochMilli(febNonLeap.nextTriggerAt!!).atZone(utc).toLocalDate()
        )

        val jan31Leap = epochMillis(2024, 1, 31, 9, 0)
        val febLeap = TieredReminderScheduler.scheduleForTier(
            tier = ReminderTier.MONTHLY_REVIEW,
            nowMillis = jan31Leap,
            zoneId = utc
        )
        assertEquals(
            LocalDate.of(2024, 2, 29),
            Instant.ofEpochMilli(febLeap.nextTriggerAt!!).atZone(utc).toLocalDate()
        )
    }

    @Test
    fun demotionFollowsSingleStageDefaults() {
        val now = epochMillis(2026, 5, 10, 15, 30)

        val fromToday = TieredReminderScheduler.nextDemotionSchedule(ReminderTier.TODAY, now, utc)
        assertEquals(ReminderTier.THIS_WEEK, fromToday.tier)
        assertEquals(
            LocalDateTime.of(2026, 5, 11, 9, 0),
            Instant.ofEpochMilli(fromToday.nextTriggerAt!!).atZone(utc).toLocalDateTime()
        )

        val fromWeek = TieredReminderScheduler.nextDemotionSchedule(ReminderTier.THIS_WEEK, now, utc)
        assertEquals(ReminderTier.LATER, fromWeek.tier)
        assertEquals(
            LocalDateTime.of(2026, 5, 24, 9, 0),
            Instant.ofEpochMilli(fromWeek.nextTriggerAt!!).atZone(utc).toLocalDateTime()
        )

        val fromLater = TieredReminderScheduler.nextDemotionSchedule(ReminderTier.LATER, now, utc)
        assertEquals(ReminderTier.MONTHLY_REVIEW, fromLater.tier)
        assertEquals(
            LocalDateTime.of(2026, 6, 10, 9, 0),
            Instant.ofEpochMilli(fromLater.nextTriggerAt!!).atZone(utc).toLocalDateTime()
        )

        val fromMonthly = TieredReminderScheduler.nextDemotionSchedule(ReminderTier.MONTHLY_REVIEW, now, utc)
        assertEquals(ReminderTier.MONTHLY_REVIEW, fromMonthly.tier)
        assertEquals(
            LocalDateTime.of(2026, 6, 10, 9, 0),
            Instant.ofEpochMilli(fromMonthly.nextTriggerAt!!).atZone(utc).toLocalDateTime()
        )
    }

    @Test
    fun dstSpringForwardGapResolvesToValidInstant() {
        // 2026-03-08 02:30 does not exist in America/New_York (jumps 02:00 -> 03:00).
        val resolved = TieredReminderScheduler.atLocalDateTimeSafe(
            LocalDate.of(2026, 3, 8),
            LocalTime.of(2, 30),
            ny
        )
        assertEquals(LocalTime.of(3, 30), resolved.toLocalTime())
    }

    @Test
    fun quietHoursSupportsOvernightSpan() {
        val quiet = QuietHoursConfig(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60)
        assertTrue(TieredReminderScheduler.isInQuietHours(epochMillis(2026, 12, 26, 23, 15), quiet, utc))
        assertTrue(TieredReminderScheduler.isInQuietHours(epochMillis(2026, 12, 27, 6, 45), quiet, utc))
        assertFalse(TieredReminderScheduler.isInQuietHours(epochMillis(2026, 12, 26, 12, 0), quiet, utc))
    }

    @Test
    fun bulkApplyPreviewExcludesOverridesAndScheduledItems() {
        val items = listOf(
            InformationItemEntity("a", "work", null, "NOTE", "A", "a", null, ItemPriority.NORMAL, ItemStatus.ACTIVE, createdAt = 1, updatedAt = 1),
            InformationItemEntity("b", "work", null, "NOTE", "B", "b", null, ItemPriority.NORMAL, ItemStatus.ACTIVE, createdAt = 1, updatedAt = 1),
            InformationItemEntity("c", "work", null, "NOTE", "C", "c", null, ItemPriority.NORMAL, ItemStatus.ACTIVE, createdAt = 1, updatedAt = 1),
            InformationItemEntity("d", "other", null, "NOTE", "D", "d", null, ItemPriority.NORMAL, ItemStatus.ACTIVE, createdAt = 1, updatedAt = 1),
            InformationItemEntity("e", "work", null, "NOTE", "E", "e", null, ItemPriority.NORMAL, ItemStatus.PAST, createdAt = 1, updatedAt = 1)
        )
        val policies = mapOf(
            "b" to ReminderPolicyEntity("pb", "b", "ONE_SHOT", nextTriggerAt = 999L, priority = ItemPriority.HIGH, isUserOverride = true, createdAt = 1, updatedAt = 1),
            "c" to ReminderPolicyEntity("pc", "c", "ONE_SHOT", nextTriggerAt = 999L, priority = ItemPriority.NORMAL, isEnabled = true, isUserOverride = false, createdAt = 1, updatedAt = 1)
        )
        val preview = TieredReminderScheduler.buildBulkApplyPreview(
            spaceId = "work",
            items = items,
            policiesByItemId = policies,
            targetTier = ReminderTier.TODAY,
            config = ReminderWindowConfig(repeatCount = 2)
        )
        assertEquals(1, preview.eligibleItemCount)
        assertEquals(1, preview.excludedOverrideCount)
        assertEquals(1, preview.excludedScheduledCount)
        assertEquals(2, preview.estimatedDailyReminders)
    }
}
