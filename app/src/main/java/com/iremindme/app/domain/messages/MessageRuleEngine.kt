package com.iremindme.app.domain.messages

import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.data.local.entity.MessageRuleEntity
import com.iremindme.app.domain.reminder.ReminderTier

/**
 * Result of matching a captured message against an enabled [MessageRuleEntity].
 */
data class RuleMatchResult(
    val rule: MessageRuleEntity,
    val reason: String
)

/**
 * Pure Kotlin deterministic rule evaluator for captured messages.
 *
 * Evaluation guarantees:
 * - Only enabled rules (`isEnabled == true`) are evaluated.
 * - Rules are evaluated in ascending [MessageRuleEntity.priorityOrder]
 *   (deterministic tie-break by `createdAt`, then `id`); the first match wins.
 * - All string comparisons are case-insensitive.
 * - `includePhrases`, `excludePhrases`, `senderFilter`, and `conversationFilter`
 *   accept comma, newline, or pipe (`|`) separated tokens.
 * - Exclusions ALWAYS override includes.
 * - Rules with no active criteria (blank source, sender, conversation, and includes)
 *   are skipped so they cannot accidentally match every message.
 */
object MessageRuleEngine {

    private val TOKEN_DELIMITERS = Regex("[,|\\r\\n]+")

    fun evaluate(
        source: String,
        sender: String,
        conversationTitle: String,
        body: String,
        rules: List<MessageRuleEntity>
    ): RuleMatchResult? {
        if (rules.isEmpty()) return null

        val normalizedSource = source.trim().uppercase()
        val normalizedSender = sender.trim().lowercase()
        val normalizedConversation = conversationTitle.trim().lowercase()
        val normalizedBody = body.lowercase()

        val orderedEnabled = rules
            .asSequence()
            .filter { it.isEnabled }
            .sortedWith(
                compareBy<MessageRuleEntity> { it.priorityOrder }
                    .thenBy { it.createdAt }
                    .thenBy { it.id }
            )

        for (rule in orderedEnabled) {
            val match = evaluateSingle(
                rule = rule,
                normalizedSource = normalizedSource,
                normalizedSender = normalizedSender,
                normalizedConversation = normalizedConversation,
                normalizedBody = normalizedBody
            )
            if (match != null) return match
        }
        return null
    }

    private fun evaluateSingle(
        rule: MessageRuleEntity,
        normalizedSource: String,
        normalizedSender: String,
        normalizedConversation: String,
        normalizedBody: String
    ): RuleMatchResult? {
        val ruleSource = rule.sourceApp?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val senderTokens = parseTokens(rule.senderFilter)
        val conversationTokens = parseTokens(rule.conversationFilter)
        val includeTokens = parseTokens(rule.includePhrases)
        val excludeTokens = parseTokens(rule.excludePhrases)

        if (
            ruleSource == null &&
            senderTokens.isEmpty() &&
            conversationTokens.isEmpty() &&
            includeTokens.isEmpty()
        ) {
            return null
        }

        // Exclusions ALWAYS override includes and other positive criteria.
        if (excludeTokens.any { normalizedBody.contains(it) }) {
            return null
        }

        val reasons = mutableListOf<String>()

        if (ruleSource != null) {
            if (ruleSource != normalizedSource) return null
            reasons += "source $ruleSource"
        }

        if (senderTokens.isNotEmpty()) {
            val matchedSender = senderTokens.firstOrNull { normalizedSender.contains(it) }
                ?: return null
            reasons += "sender \"$matchedSender\""
        }

        if (conversationTokens.isNotEmpty()) {
            val matchedConversation = conversationTokens.firstOrNull { normalizedConversation.contains(it) }
                ?: return null
            reasons += "chat \"$matchedConversation\""
        }

        if (includeTokens.isNotEmpty()) {
            val matchedPhrase = includeTokens.firstOrNull { normalizedBody.contains(it) }
                ?: return null
            reasons += "phrase \"$matchedPhrase\""
        }

        val summary = if (reasons.isNotEmpty()) {
            "Matched \"${rule.name}\" (${reasons.joinToString(", ")})"
        } else {
            "Matched \"${rule.name}\""
        }
        return RuleMatchResult(rule = rule, reason = summary)
    }

    fun parseTokens(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(TOKEN_DELIMITERS)
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
    }

    /**
     * Three disabled starter examples so users can see how local message rules work
     * without silently routing anything before they opt in.
     */
    fun defaultExampleRules(nowMs: Long): List<MessageRuleEntity> = listOf(
        MessageRuleEntity(
            id = "example_rule_bills_due",
            name = "Bills & Invoices",
            sourceApp = CapturedMessageSource.SMS,
            senderFilter = null,
            conversationFilter = null,
            includePhrases = "invoice, bill due, payment due, overdue",
            excludePhrases = "paid, receipt, otp, promo",
            destinationSpaceId = "inbox",
            tier = ReminderTier.TODAY.storageValue,
            priorityOrder = 0,
            isEnabled = false,
            isExample = true,
            createdAt = nowMs,
            updatedAt = nowMs
        ),
        MessageRuleEntity(
            id = "example_rule_deliveries",
            name = "Deliveries & Orders",
            sourceApp = null,
            senderFilter = null,
            conversationFilter = null,
            includePhrases = "out for delivery, arrived, parcel, pickup",
            excludePhrases = "delivered, cancelled, promotional",
            destinationSpaceId = "inbox",
            tier = ReminderTier.TODAY.storageValue,
            priorityOrder = 1,
            isEnabled = false,
            isExample = true,
            createdAt = nowMs,
            updatedAt = nowMs
        ),
        MessageRuleEntity(
            id = "example_rule_family_followups",
            name = "Family Follow-ups",
            sourceApp = CapturedMessageSource.WHATSAPP,
            senderFilter = null,
            conversationFilter = "Family",
            includePhrases = "remind, remember, don't forget, weekend",
            excludePhrases = "joke, meme, forwarded",
            destinationSpaceId = "inbox",
            tier = ReminderTier.THIS_WEEK.storageValue,
            priorityOrder = 2,
            isEnabled = false,
            isExample = true,
            createdAt = nowMs,
            updatedAt = nowMs
        )
    )
}
