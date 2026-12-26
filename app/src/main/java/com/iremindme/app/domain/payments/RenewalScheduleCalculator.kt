package com.iremindme.app.domain.payments

import com.iremindme.app.data.local.entity.PaymentCadence
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale

/**
 * Pure Kotlin `java.time` calculator for recurring payments and subscriptions.
 * Performs schedule advancement, reminder date computation, amount formatting,
 * and defensive validation against accidental card-number/PAN entry.
 */
object RenewalScheduleCalculator {

    val DEFAULT_REMINDER_DAYS: List<Int> = listOf(7, 1)
    private const val MAX_REMINDER_DAYS = 365

    private val CONTIGUOUS_PAN_REGEX = Regex("\\d{13,19}")
    private val GROUPED_4_PAN_REGEX = Regex("(?<!\\d)\\d{4}(?:[ -]\\d{4}){2,3}(?!\\d)")
    private val AMEX_PAN_REGEX = Regex("(?<!\\d)\\d{4}[ -]\\d{6}[ -]\\d{4,5}(?!\\d)")
    private val LONG_GROUPED_PAN_REGEX = Regex("(?<!\\d)\\d{4}(?:[ -]\\d{4}){3}[ -]\\d{1,3}(?!\\d)")

    /**
     * Computes the next renewal date from [fromDate] for the given [cadence].
     *
     * Month-end and leap-day clamping follow [LocalDate] calendar semantics
     * (e.g., Jan 31 + 1 month -> Feb 28 / Feb 29; Feb 29 + 1 year -> Feb 28).
     * Returns `null` for [PaymentCadence.ONE_TIME], unknown cadences, or invalid custom intervals.
     */
    fun nextRenewalDate(
        fromDate: LocalDate,
        cadence: String,
        customIntervalDays: Int? = null,
    ): LocalDate? = when (cadence.uppercase(Locale.ROOT)) {
        PaymentCadence.WEEKLY -> fromDate.plusWeeks(1)
        PaymentCadence.MONTHLY -> fromDate.plusMonths(1)
        PaymentCadence.QUARTERLY -> fromDate.plusMonths(3)
        PaymentCadence.YEARLY -> fromDate.plusYears(1)
        PaymentCadence.CUSTOM -> customIntervalDays
            ?.takeIf { it > 0 }
            ?.let { fromDate.plusDays(it.toLong()) }
        PaymentCadence.ONE_TIME -> null
        else -> null
    }

    /**
     * Computes the next renewal epoch milliseconds (start of day in [zoneId]) from [fromEpochMillis].
     */
    fun nextRenewalEpochMillis(
        fromEpochMillis: Long,
        cadence: String,
        customIntervalDays: Int? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val currentDate = Instant.ofEpochMilli(fromEpochMillis).atZone(zoneId).toLocalDate()
        return nextRenewalDate(currentDate, cadence, customIntervalDays)
            ?.atStartOfDay(zoneId)
            ?.toInstant()
            ?.toEpochMilli()
    }

    /**
     * Returns calendar days from `nowMs` until `nextRenewalAt` in [zoneId].
     * Negative values indicate overdue renewals; `0` means due today.
     */
    fun daysUntilRenewal(
        nextRenewalAt: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val renewalDate = Instant.ofEpochMilli(nextRenewalAt).atZone(zoneId).toLocalDate()
        return ChronoUnit.DAYS.between(today, renewalDate)
    }

    /**
     * Parses a comma-separated list of reminder lead days (e.g. `"14, 7, 1"`).
     * Defaults to `[7, 1]` when blank or containing no valid entries.
     * Results are deduplicated and sorted descending.
     */
    fun parseReminderDays(raw: String): List<Int> {
        if (raw.isBlank()) return DEFAULT_REMINDER_DAYS
        val parsed = raw.split(',')
            .mapNotNull { token ->
                token.trim().toIntOrNull()?.takeIf { it in 0..MAX_REMINDER_DAYS }
            }
            .distinct()
            .sortedDescending()
        return parsed.ifEmpty { DEFAULT_REMINDER_DAYS }
    }

    /**
     * Computes reminder trigger dates before [nextRenewalAt] using [daysBeforeRaw].
     * Returned dates follow the descending lead-day order (i.e., chronologically earliest first).
     */
    fun computeReminderDates(
        nextRenewalAt: Long,
        daysBeforeRaw: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<LocalDate> {
        val renewalDate = Instant.ofEpochMilli(nextRenewalAt).atZone(zoneId).toLocalDate()
        return parseReminderDays(daysBeforeRaw).map { daysBefore ->
            renewalDate.minusDays(daysBefore.toLong())
        }
    }

    /**
     * Formats an amount stored in minor units (e.g. cents) using [currencyCode] when valid.
     * Returns `null` when [amountMinor] is `null`.
     */
    fun formatAmount(
        amountMinor: Long?,
        currencyCode: String?,
        locale: Locale = Locale.getDefault(),
    ): String? {
        if (amountMinor == null) return null
        val normalizedCode = currencyCode?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        if (normalizedCode == null) {
            return BigDecimal.valueOf(amountMinor, 2).toPlainString()
        }

        val resolvedCurrency = runCatching { Currency.getInstance(normalizedCode) }.getOrNull()
        if (resolvedCurrency != null) {
            val fractionDigits = resolvedCurrency.defaultFractionDigits.coerceAtLeast(0)
            val value = BigDecimal.valueOf(amountMinor, fractionDigits)
            val formatter = NumberFormat.getCurrencyInstance(locale).apply {
                currency = resolvedCurrency
                minimumFractionDigits = fractionDigits
                maximumFractionDigits = fractionDigits
            }
            return formatter.format(value)
        }

        val fallbackValue = BigDecimal.valueOf(amountMinor, 2).toPlainString()
        return "$normalizedCode $fallbackValue"
    }

    /**
     * Parses a user-entered decimal amount string into minor units for [currencyCode].
     * Returns `null` if [raw] is blank or invalid.
     */
    fun parseAmountToMinor(
        raw: String,
        currencyCode: String? = null,
    ): Long? {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        val decimal = cleaned.toBigDecimalOrNull() ?: return null
        if (decimal < BigDecimal.ZERO) return null
        val fractionDigits = currencyCode
            ?.trim()
            ?.uppercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?.let { code -> runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrNull() }
            ?.coerceAtLeast(0)
            ?: 2
        return runCatching {
            decimal.setScale(fractionDigits, RoundingMode.HALF_UP)
                .movePointRight(fractionDigits)
                .longValueExact()
        }.getOrNull()
    }

    /**
     * Guards against accidentally storing card numbers / PANs in free-text labels or notes.
     * Returns `true` if [label] is safe (null, blank, or free of card-like digit sequences),
     * and `false` if it contains 13–19 contiguous digits or common spaced/hyphenated PAN patterns.
     */
    fun validateNoSensitiveCredentials(label: String?): Boolean {
        if (label.isNullOrBlank()) return true
        if (CONTIGUOUS_PAN_REGEX.containsMatchIn(label)) return false
        if (GROUPED_4_PAN_REGEX.containsMatchIn(label)) return false
        if (AMEX_PAN_REGEX.containsMatchIn(label)) return false
        if (LONG_GROUPED_PAN_REGEX.containsMatchIn(label)) return false
        return true
    }

    /**
     * Converts a [LocalDate] to epoch milliseconds at the start of day in [zoneId].
     */
    fun localDateToEpochMillis(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long = date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    /**
     * Converts epoch milliseconds to a [LocalDate] in [zoneId].
     */
    fun epochMillisToLocalDate(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
}
