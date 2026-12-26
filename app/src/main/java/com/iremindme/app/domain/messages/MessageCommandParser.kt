package com.iremindme.app.domain.messages

import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.data.local.entity.CommandRouteEntity
import com.iremindme.app.domain.reminder.ReminderTier

/**
 * Parsed result of a live leading `P1`/`P2`/`P3` message command.
 *
 * [originalBody] is always preserved verbatim; only [reminderBody] has the
 * leading command marker stripped.
 */
data class ParsedMessageCommand(
    val tier: ReminderTier,
    val originalBody: String,
    val reminderBody: String
)

/**
 * Pure Kotlin opt-in live-only parser for leading `P1`, `P2`, or `P3` commands.
 *
 * Grammar:
 * - Optional leading whitespace
 * - `P1`, `P2`, or `P3` (case-insensitive)
 * - Followed immediately by `:` (with optional whitespace after) OR at least one whitespace char
 * - Followed by a non-blank reminder body
 *
 * Inline/mid-sentence occurrences of `P1`/`P2`/`P3` are never treated as commands.
 */
object MessageCommandParser {

    private val LEADING_COMMAND_REGEX = Regex(
        pattern = "^\\s*(p[123])(?:\\s*:\\s*|\\s+)(.+)$",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun parse(rawBody: String): ParsedMessageCommand? {
        if (rawBody.isBlank()) return null
        val match = LEADING_COMMAND_REGEX.matchEntire(rawBody) ?: return null
        val token = match.groupValues[1].uppercase()
        val reminderBody = match.groupValues[2].trim()
        if (reminderBody.isEmpty()) return null

        val tier = when (token) {
            "P1" -> ReminderTier.TODAY
            "P2" -> ReminderTier.THIS_WEEK
            "P3" -> ReminderTier.LATER
            else -> return null
        }
        return ParsedMessageCommand(
            tier = tier,
            originalBody = rawBody,
            reminderBody = reminderBody
        )
    }

    /**
     * Resolves an explicit opt-in route for a live message command.
     * - WhatsApp / WhatsApp Business: exact [CommandRouteEntity.conversationKey] match only
     *   (never matches `*`).
     * - SMS: default route with [CommandRouteEntity.conversationKey] == `*`.
     * - Any other source (e.g. imported transcripts): returns `null`.
     */
    fun resolveRoute(
        source: String,
        conversationTitle: String,
        routes: List<CommandRouteEntity>
    ): CommandRouteEntity? {
        if (routes.isEmpty()) return null
        val normalizedSource = source.trim().uppercase()
        val normalizedConversation = conversationTitle.trim()

        return when (normalizedSource) {
            CapturedMessageSource.WHATSAPP,
            CapturedMessageSource.WHATSAPP_BUSINESS -> {
                if (normalizedConversation.isEmpty()) return null
                routes.firstOrNull { route ->
                    route.isEnabled &&
                        route.source.trim().equals(normalizedSource, ignoreCase = true) &&
                        route.conversationKey.trim() != "*" &&
                        route.conversationKey.trim().equals(normalizedConversation, ignoreCase = true)
                }
            }

            CapturedMessageSource.SMS -> {
                routes.firstOrNull { route ->
                    route.isEnabled &&
                        route.source.trim().equals(CapturedMessageSource.SMS, ignoreCase = true) &&
                        route.conversationKey.trim() == "*"
                }
            }

            else -> null
        }
    }
}
