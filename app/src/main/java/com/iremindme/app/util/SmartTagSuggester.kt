package com.iremindme.app.util

import java.util.Locale

/**
 * 100% offline deterministic tag suggester based on URLs and text keywords.
 * Zero network requests are made.
 */
object SmartTagSuggester {

    private data class Rule(val tag: String, val pattern: Regex)

    private val URL_AND_TEXT_RULES = listOf(
        Rule("youtube", Regex("""(youtube\.com|youtu\.be)""", RegexOption.IGNORE_CASE)),
        Rule("github", Regex("""(github\.com|gitlab\.com|bitbucket\.org)""", RegexOption.IGNORE_CASE)),
        Rule("reddit", Regex("""(reddit\.com|redd\.it)""", RegexOption.IGNORE_CASE)),
        Rule("docs", Regex("""(docs\.google\.com|developer\.android\.com|kotlinlang\.org|stackoverflow\.com|wikipedia\.org|\bdocumentation\b|\bapi docs\b)""", RegexOption.IGNORE_CASE)),
        Rule("receipt", Regex("""(\breceipt\b|\border\s*#|\bsubtotal\b|\bpaid\b|\btransaction\b)""", RegexOption.IGNORE_CASE)),
        Rule("invoice", Regex("""(\binvoice\b|\bdue date\b|\bbill\b|\bgst\b)""", RegexOption.IGNORE_CASE)),
        Rule("recipe", Regex("""(\brecipe\b|\bingredients\b|\bpreheat\b|\btablespoons?\b)""", RegexOption.IGNORE_CASE)),
        Rule("meeting", Regex("""(\bmeeting\b|\bagenda\b|\bzoom\.us\b|\bmeet\.google\.com\b|\bteams\.microsoft\.com\b)""", RegexOption.IGNORE_CASE)),
        Rule("video", Regex("""(\bvimeo\.com\b|\btwitch\.tv\b|\bwatch later\b)""", RegexOption.IGNORE_CASE)),
        Rule("shopping", Regex("""(amazon\.|flipkart\.|ebay\.|\bwishlist\b|\bbuy\b)""", RegexOption.IGNORE_CASE)),
        Rule("article", Regex("""(medium\.com|substack\.com|dev\.to|\bblog\b|\bnewsletter\b)""", RegexOption.IGNORE_CASE))
    )

    fun suggest(text: String, existingTags: Set<String> = emptySet(), maxSuggestions: Int = 4): List<String> {
        if (text.isBlank() || maxSuggestions <= 0) return emptyList()
        val normalizedExisting = existingTags.map { it.trim().removePrefix("#").lowercase(Locale.ROOT) }.toSet()
        val suggestions = LinkedHashSet<String>()

        for (rule in URL_AND_TEXT_RULES) {
            if (rule.tag in normalizedExisting) continue
            if (rule.pattern.containsMatchIn(text)) {
                suggestions.add(rule.tag)
                if (suggestions.size >= maxSuggestions) break
            }
        }
        return suggestions.toList()
    }
}
