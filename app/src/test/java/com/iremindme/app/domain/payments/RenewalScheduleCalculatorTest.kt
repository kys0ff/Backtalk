package com.iremindme.app.domain.payments

import com.iremindme.app.data.local.entity.PaymentCadence
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenewalScheduleCalculatorTest {

    @Test
    fun nextRenewalDate_monthly_clampsMonthEnd_nonLeapYear() {
        val jan31 = LocalDate.of(2025, 1, 31)
        assertEquals(
            LocalDate.of(2025, 2, 28),
            RenewalScheduleCalculator.nextRenewalDate(jan31, PaymentCadence.MONTHLY),
        )
    }

    @Test
    fun nextRenewalDate_monthly_clampsMonthEnd_leapYear() {
        val jan31 = LocalDate.of(2024, 1, 31)
        assertEquals(
            LocalDate.of(2024, 2, 29),
            RenewalScheduleCalculator.nextRenewalDate(jan31, PaymentCadence.MONTHLY),
        )
    }

    @Test
    fun nextRenewalDate_monthly_marchToApril_clampsTo30() {
        val mar31 = LocalDate.of(2025, 3, 31)
        assertEquals(
            LocalDate.of(2025, 4, 30),
            RenewalScheduleCalculator.nextRenewalDate(mar31, PaymentCadence.MONTHLY),
        )
    }

    @Test
    fun nextRenewalDate_supportsAllCadences() {
        val base = LocalDate.of(2025, 5, 10)
        assertEquals(
            LocalDate.of(2025, 5, 17),
            RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.WEEKLY),
        )
        assertEquals(
            LocalDate.of(2025, 6, 10),
            RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.MONTHLY),
        )
        assertEquals(
            LocalDate.of(2025, 8, 10),
            RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.QUARTERLY),
        )
        assertEquals(
            LocalDate.of(2026, 5, 10),
            RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.YEARLY),
        )
        assertEquals(
            LocalDate.of(2025, 5, 24),
            RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.CUSTOM, customIntervalDays = 14),
        )
        assertNull(RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.CUSTOM, customIntervalDays = 0))
        assertNull(RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.CUSTOM, customIntervalDays = null))
        assertNull(RenewalScheduleCalculator.nextRenewalDate(base, PaymentCadence.ONE_TIME))
        assertNull(RenewalScheduleCalculator.nextRenewalDate(base, "UNKNOWN_CADENCE"))
    }

    @Test
    fun nextRenewalDate_yearly_clampsLeapDay() {
        val feb29 = LocalDate.of(2024, 2, 29)
        assertEquals(
            LocalDate.of(2025, 2, 28),
            RenewalScheduleCalculator.nextRenewalDate(feb29, PaymentCadence.YEARLY),
        )
    }

    @Test
    fun parseReminderDays_defaultsWhenBlankOrInvalid() {
        assertEquals(listOf(7, 1), RenewalScheduleCalculator.parseReminderDays(""))
        assertEquals(listOf(7, 1), RenewalScheduleCalculator.parseReminderDays("   "))
        assertEquals(listOf(7, 1), RenewalScheduleCalculator.parseReminderDays("abc, -3, 999"))
    }

    @Test
    fun parseReminderDays_deduplicatesAndSortsDescending() {
        assertEquals(
            listOf(30, 7, 3, 1, 0),
            RenewalScheduleCalculator.parseReminderDays("1, 7, 30, 7, 3, 0, bad"),
        )
    }

    @Test
    fun computeReminderDates_usesZoneAndParsedLeadDays() {
        val renewalMs = LocalDate.of(2026, 3, 15)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val dates = RenewalScheduleCalculator.computeReminderDates(
            nextRenewalAt = renewalMs,
            daysBeforeRaw = "1, 7, 14",
            zoneId = ZoneOffset.UTC,
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 8),
                LocalDate.of(2026, 3, 14),
            ),
            dates,
        )
    }

    @Test
    fun formatAmount_handlesNullCurrencyAndFractionDigits() {
        assertNull(RenewalScheduleCalculator.formatAmount(null, "USD"))
        assertEquals("12.99", RenewalScheduleCalculator.formatAmount(1299L, null))
        assertEquals("$12.99", RenewalScheduleCalculator.formatAmount(1299L, "USD", Locale.US))
        val jpyFormatted = RenewalScheduleCalculator.formatAmount(500L, "JPY", Locale.JAPAN)
        assertEquals(true, jpyFormatted == "¥500" || jpyFormatted == "￥500")
        assertEquals("XYZ 10.50", RenewalScheduleCalculator.formatAmount(1050L, "XYZ", Locale.US))
    }

    @Test
    fun parseAmountToMinor_handlesStandardAndZeroDecimalCurrencies() {
        assertEquals(1299L, RenewalScheduleCalculator.parseAmountToMinor("12.99", "USD"))
        assertEquals(500L, RenewalScheduleCalculator.parseAmountToMinor("500", "JPY"))
        assertNull(RenewalScheduleCalculator.parseAmountToMinor("", "USD"))
        assertNull(RenewalScheduleCalculator.parseAmountToMinor("-5.00", "USD"))
        assertNull(RenewalScheduleCalculator.parseAmountToMinor("abc", "USD"))
    }

    @Test
    fun validateNoSensitiveCredentials_acceptsSafeLabels() {
        assertTrue(RenewalScheduleCalculator.validateNoSensitiveCredentials(null))
        assertTrue(RenewalScheduleCalculator.validateNoSensitiveCredentials(""))
        assertTrue(RenewalScheduleCalculator.validateNoSensitiveCredentials("Personal card"))
        assertTrue(RenewalScheduleCalculator.validateNoSensitiveCredentials("Checking autopay ending 1234"))
        assertTrue(RenewalScheduleCalculator.validateNoSensitiveCredentials("Renewed 2026-01-01 to 2026-02-01"))
    }

    @Test
    fun validateNoSensitiveCredentials_rejectsCardLikeNumbers() {
        assertFalse(RenewalScheduleCalculator.validateNoSensitiveCredentials("4111111111111"))
        assertFalse(RenewalScheduleCalculator.validateNoSensitiveCredentials("4111111111111111"))
        assertFalse(RenewalScheduleCalculator.validateNoSensitiveCredentials("4111 1111 1111 1111"))
        assertFalse(RenewalScheduleCalculator.validateNoSensitiveCredentials("4111-1111-1111-1111"))
        assertFalse(RenewalScheduleCalculator.validateNoSensitiveCredentials("3782 822463 10005"))
        assertFalse(RenewalScheduleCalculator.validateNoSensitiveCredentials("Card 1234567890123456789 saved"))
    }
}
