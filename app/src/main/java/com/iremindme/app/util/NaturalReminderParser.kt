package com.iremindme.app.util

import java.util.Calendar
import java.util.Locale

data class ParsedReminderSuggestion(
    val label: String,
    val triggerAtMillis: Long
)

/**
 * 100% offline regex parser detecting simple natural-language reminder phrases inside
 * quick-capture text (e.g., "tomorrow at 9am", "in 2 hours", "tonight", "in 30 min").
 */
object NaturalReminderParser {

    private val IN_MINUTES = Regex("""\bin\s+(\d{1,3})\s*(?:min|mins|minute|minutes)\b""", RegexOption.IGNORE_CASE)
    private val IN_HOURS = Regex("""\bin\s+(\d{1,2})\s*(?:hr|hrs|hour|hours)\b""", RegexOption.IGNORE_CASE)
    private val TOMORROW_AT = Regex("""\btomorrow(?:\s+at)?\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""", RegexOption.IGNORE_CASE)
    private val TOMORROW_ONLY = Regex("""\btomorrow\b""", RegexOption.IGNORE_CASE)
    private val TONIGHT = Regex("""\btonight\b""", RegexOption.IGNORE_CASE)
    private val TODAY_AT = Regex("""\btoday(?:\s+at)?\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""", RegexOption.IGNORE_CASE)

    fun parse(text: String, nowMillis: Long = System.currentTimeMillis()): ParsedReminderSuggestion? {
        if (text.isBlank()) return null

        IN_MINUTES.find(text)?.let { match ->
            val mins = match.groupValues[1].toIntOrNull()?.coerceIn(1, 720) ?: return null
            return ParsedReminderSuggestion(
                label = "Remind in ${mins}m",
                triggerAtMillis = nowMillis + mins * 60_000L
            )
        }

        IN_HOURS.find(text)?.let { match ->
            val hours = match.groupValues[1].toIntOrNull()?.coerceIn(1, 72) ?: return null
            return ParsedReminderSuggestion(
                label = "Remind in ${hours}h",
                triggerAtMillis = nowMillis + hours * 3_600_000L
            )
        }

        TOMORROW_AT.find(text)?.let { match ->
            val hour = resolveHour24(match.groupValues[1], match.groupValues[3]) ?: return null
            val minute = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return ParsedReminderSuggestion(
                label = "Tomorrow ${formatClock(hour, minute)}",
                triggerAtMillis = cal.timeInMillis
            )
        }

        TODAY_AT.find(text)?.let { match ->
            val hour = resolveHour24(match.groupValues[1], match.groupValues[3]) ?: return null
            val minute = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_YEAR, 1)
            }
            return ParsedReminderSuggestion(
                label = "Remind at ${formatClock(hour, minute)}",
                triggerAtMillis = cal.timeInMillis
            )
        }

        if (TONIGHT.containsMatchIn(text)) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_YEAR, 1)
            }
            return ParsedReminderSuggestion(
                label = "Tonight 8:00 PM",
                triggerAtMillis = cal.timeInMillis
            )
        }

        if (TOMORROW_ONLY.containsMatchIn(text)) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return ParsedReminderSuggestion(
                label = "Tomorrow 9:00 AM",
                triggerAtMillis = cal.timeInMillis
            )
        }

        return null
    }

    private fun resolveHour24(hourStr: String, meridiemRaw: String): Int? {
        val raw = hourStr.toIntOrNull() ?: return null
        val meridiem = meridiemRaw.lowercase(Locale.ROOT)
        return when (meridiem) {
            "am" -> if (raw == 12) 0 else raw.coerceIn(0, 11)
            "pm" -> if (raw == 12) 12 else (raw + 12).coerceIn(12, 23)
            else -> raw.coerceIn(0, 23)
        }
    }

    private fun formatClock(hour24: Int, minute: Int): String {
        val suffix = if (hour24 >= 12) "PM" else "AM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, minute, suffix)
    }
}
