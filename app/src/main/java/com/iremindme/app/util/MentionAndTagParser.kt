package com.iremindme.app.util

import java.util.Locale

/**
 * Pure Kotlin parser for `#hashtag` filters and `@space` cross-chat mentions.
 */
object MentionAndTagParser {

    private val HASHTAG_REGEX = Regex("""(?:^|\s)#([A-Za-z0-9][A-Za-z0-9_-]{0,31})""")
    private val MENTION_REGEX = Regex("""(?:^|\s)@([A-Za-z0-9][A-Za-z0-9_-]{0,31})""")
    private val ACTIVE_MENTION_REGEX = Regex("""(?:^|\s)@([A-Za-z0-9_-]*)$""")
    private val ACTIVE_HASHTAG_REGEX = Regex("""(?:^|\s)#([A-Za-z0-9_-]*)$""")

    fun extractHashtags(text: String): List<String> =
        HASHTAG_REGEX.findAll(text)
            .map { it.groupValues[1].lowercase(Locale.ROOT) }
            .distinct()
            .toList()

    fun extractSpaceMentions(text: String): List<String> =
        MENTION_REGEX.findAll(text)
            .map { it.groupValues[1] }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .toList()

    fun activeMentionQuery(text: String): String? =
        ACTIVE_MENTION_REGEX.find(text)?.groupValues?.get(1)

    fun activeHashtagQuery(text: String): String? =
        ACTIVE_HASHTAG_REGEX.find(text)?.groupValues?.get(1)

    fun normalizeSpaceSlug(raw: String): String =
        raw.trim()
            .removePrefix("@")
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')

    fun displayNameFromMention(raw: String): String =
        raw.trim()
            .removePrefix("@")
            .split(Regex("""[-_]+"""))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                }
            }
            .ifBlank { "New Space" }

    fun replaceTrailingMention(text: String, replacementSpaceName: String): String {
        val slug = replacementSpaceName.trim().replace(Regex("""\s+"""), "-")
        return text.replace(ACTIVE_MENTION_REGEX) { match ->
            val leadingSpace = if (match.value.startsWith("@")) "" else match.value.first().toString()
            "$leadingSpace@$slug "
        }
    }
}
