package com.iremindme.app.common.pref

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class ReactionOption(
    val key: String,
    val emoji: String,
    val label: String
)

/**
 * Lightweight preference-backed store for timeline item emoji/status reaction pills.
 * Persists a JSON map of itemId -> ordered reaction keys inside [AppPreferences]
 * with zero Room schema migration required.
 */
object ItemReactionsStore {
    private val json = Json { ignoreUnknownKeys = true }

    val presets: List<ReactionOption> = listOf(
        ReactionOption(key = "done", emoji = "✅", label = "Done"),
        ReactionOption(key = "star", emoji = "⭐", label = "Star"),
        ReactionOption(key = "urgent", emoji = "🔥", label = "Urgent"),
        ReactionOption(key = "idea", emoji = "💡", label = "Idea"),
        ReactionOption(key = "keep", emoji = "📌", label = "Keep")
    )

    private val presetsByKey: Map<String, ReactionOption> = presets.associateBy { it.key }

    fun optionFor(key: String): ReactionOption? = presetsByKey[key]

    fun observeReactions(preferences: AppPreferences): Flow<Map<String, List<String>>> =
        preferences.itemReactionsFlow.map(::decode)

    fun toggleReaction(preferences: AppPreferences, itemId: String, reactionKey: String): Map<String, List<String>> {
        val current = decode(preferences.itemReactionsJson ?: "{}").toMutableMap()
        val itemReactions = current[itemId].orEmpty().toMutableList()
        if (reactionKey in itemReactions) {
            itemReactions.remove(reactionKey)
        } else {
            itemReactions.add(reactionKey)
        }
        if (itemReactions.isEmpty()) {
            current.remove(itemId)
        } else {
            current[itemId] = itemReactions
        }
        preferences.itemReactionsJson = json.encodeToString(current)
        return current
    }

    internal fun decode(raw: String): Map<String, List<String>> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, List<String>>>(raw)
        }.getOrDefault(emptyMap())
    }
}
