package com.iremindme.app.domain.payments

import com.iremindme.app.data.local.entity.PaymentCadence
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.util.Locale

data class ReceiptDraftPrefill(
    val serviceName: String? = null,
    val amountInput: String? = null,
    val currencyCode: String? = null,
    val nextRenewalDate: LocalDate? = null,
    val cadence: String? = null,
)

/**
 * Privacy-safe local helper for payment/subscription entry:
 * - Curated local service suggestions (no `QUERY_ALL_PACKAGES` scanning).
 * - Best-effort regex extractor for pasted receipt/renewal text.
 * Never extracts, logs, or retains card numbers, CVVs, PINs, or OTPs.
 */
object PaymentSuggestionHelper {

    val CURATED_SERVICES: List<String> = listOf(
        "Netflix",
        "Spotify",
        "YouTube Premium",
        "Apple iCloud+",
        "Google One",
        "Amazon Prime",
        "Microsoft 365",
        "Adobe Creative Cloud",
        "Disney+",
        "Dropbox",
        "GitHub Pro",
        "ChatGPT Plus",
        "Notion",
        "1Password",
        "Bitwarden",
        "Internet Bill",
        "Mobile Plan",
        "Electricity",
        "Rent",
        "Insurance",
        "Gym Membership",
    )

    private val SYMBOL_TO_CURRENCY = mapOf(
        "$" to "USD",
        "€" to "EUR",
        "£" to "GBP",
        "₹" to "INR",
        "¥" to "JPY",
        "CA$" to "CAD",
        "A$" to "AUD",
    )

    private val AMOUNT_SYMBOL_REGEX = Regex(
        """(CA\$|A\$|[\$€£₹¥])\s?(\d{1,6}(?:,\d{3})*(?:\.\d{1,2})?)"""
    )
    private val AMOUNT_CODE_REGEX = Regex(
        """\b(USD|EUR|GBP|INR|JPY|CAD|AUD|SGD|CHF|NZD|SEK|NOK|DKK)\s+(\d{1,6}(?:,\d{3})*(?:\.\d{1,2})?)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val AMOUNT_TRAILING_CODE_REGEX = Regex(
        """\b(\d{1,6}(?:,\d{3})*(?:\.\d{1,2})?)\s+(USD|EUR|GBP|INR|JPY|CAD|AUD|SGD|CHF|NZD|SEK|NOK|DKK)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val ISO_DATE_REGEX = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
    private val SLASH_DATE_REGEX = Regex("""\b(\d{1,2}/\d{1,2}/\d{4})\b""")
    private val MONTH_NAME_DATE_REGEX = Regex(
        """\b([A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4})\b"""
    )
    private val DAY_MONTH_NAME_DATE_REGEX = Regex(
        """\b(\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{4})\b"""
    )

    private val SERVICE_LABEL_REGEX = Regex(
        """(?im)^(?:service|merchant|from|vendor|subscription|plan|billed by)\s*[:\-]\s*([^\n]{2,50})$"""
    )

    private val PAN_SCRUB_REGEX = Regex(
        """(?:\d{13,19}|(?<!\d)\d{4}(?:[ -]\d{4}){2,3}(?!\d)|(?<!\d)\d{4}[ -]\d{6}[ -]\d{4,5}(?!\d))"""
    )

    private val DATE_FORMATTERS: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d, uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMMM uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatter.ofPattern("M/d/uuuu", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ENGLISH),
    )

    /**
     * Returns curated local suggestions matching [query] (case-insensitive substring match).
     * Never scans installed apps or infers subscriptions.
     */
    fun commonServiceSuggestions(query: String, limit: Int = 8): List<String> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return CURATED_SERVICES.take(limit)
        return CURATED_SERVICES
            .filter { it.contains(trimmed, ignoreCase = true) }
            .take(limit)
    }

    /**
     * Extracts likely draft fields from pasted subscription or renewal receipt text.
     * Returns `null` if [rawText] is blank or no draft fields could be identified.
     * Scrubs card-like digit sequences before parsing so sensitive numbers are never echoed back.
     */
    fun parseReceiptText(rawText: String): ReceiptDraftPrefill? {
        if (rawText.isBlank()) return null

        val sanitized = rawText.replace(PAN_SCRUB_REGEX, "")
        val serviceName = extractServiceName(sanitized)
            ?.takeIf { RenewalScheduleCalculator.validateNoSensitiveCredentials(it) }
        val (currencyCode, amountInput) = extractAmountAndCurrency(sanitized)
        val nextRenewalDate = extractDate(sanitized)
        val cadence = extractCadence(sanitized)

        if (serviceName == null && amountInput == null && currencyCode == null && nextRenewalDate == null && cadence == null) {
            return null
        }

        return ReceiptDraftPrefill(
            serviceName = serviceName,
            amountInput = amountInput,
            currencyCode = currencyCode,
            nextRenewalDate = nextRenewalDate,
            cadence = cadence,
        )
    }

    private fun extractServiceName(text: String): String? {
        val lower = text.lowercase(Locale.ROOT)
        val curatedMatch = CURATED_SERVICES.firstOrNull { service ->
            lower.contains(service.lowercase(Locale.ROOT))
        }
        if (curatedMatch != null) return curatedMatch

        val labeled = SERVICE_LABEL_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
        return labeled?.takeIf { it.isNotEmpty() }
    }

    private fun extractAmountAndCurrency(text: String): Pair<String?, String?> {
        AMOUNT_SYMBOL_REGEX.find(text)?.let { match ->
            val symbol = match.groupValues[1]
            val amount = match.groupValues[2].replace(",", "")
            return SYMBOL_TO_CURRENCY[symbol] to amount
        }
        AMOUNT_CODE_REGEX.find(text)?.let { match ->
            val code = match.groupValues[1].uppercase(Locale.ROOT)
            val amount = match.groupValues[2].replace(",", "")
            return code to amount
        }
        AMOUNT_TRAILING_CODE_REGEX.find(text)?.let { match ->
            val amount = match.groupValues[1].replace(",", "")
            val code = match.groupValues[2].uppercase(Locale.ROOT)
            return code to amount
        }
        return null to null
    }

    private fun extractDate(text: String): LocalDate? {
        val candidates = buildList {
            ISO_DATE_REGEX.findAll(text).forEach { add(it.groupValues[1]) }
            MONTH_NAME_DATE_REGEX.findAll(text).forEach { add(it.groupValues[1]) }
            DAY_MONTH_NAME_DATE_REGEX.findAll(text).forEach { add(it.groupValues[1]) }
            SLASH_DATE_REGEX.findAll(text).forEach { add(it.groupValues[1]) }
        }
        for (candidate in candidates) {
            val normalized = candidate.replace(Regex("\\s+"), " ").trim()
            for (formatter in DATE_FORMATTERS) {
                try {
                    return LocalDate.parse(normalized, formatter)
                } catch (_: DateTimeParseException) {
                    // try next formatter
                }
            }
        }
        return null
    }

    private fun extractCadence(text: String): String? {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("quarterly") || lower.contains("every 3 months") -> PaymentCadence.QUARTERLY
            lower.contains("yearly") || lower.contains("annual") || lower.contains("per year") -> PaymentCadence.YEARLY
            lower.contains("weekly") || lower.contains("per week") -> PaymentCadence.WEEKLY
            lower.contains("monthly") || lower.contains("per month") || lower.contains("/mo") -> PaymentCadence.MONTHLY
            lower.contains("one-time") || lower.contains("one time") -> PaymentCadence.ONE_TIME
            else -> null
        }
    }
}
