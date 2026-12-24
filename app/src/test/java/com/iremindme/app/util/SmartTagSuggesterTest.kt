package com.iremindme.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTagSuggesterTest {

    @Test
    fun `suggests tags for common URLs`() {
        assertTrue(SmartTagSuggester.suggest("Watch https://youtu.be/abc123").contains("youtube"))
        assertTrue(SmartTagSuggester.suggest("Check https://github.com/kotlin/kotlinx").contains("github"))
        assertTrue(SmartTagSuggester.suggest("Read https://developer.android.com/compose").contains("docs"))
    }

    @Test
    fun `excludes already selected tags case-insensitively`() {
        val result = SmartTagSuggester.suggest(
            text = "https://github.com/foo/bar receipt paid",
            existingTags = setOf("#GitHub")
        )
        assertFalse(result.contains("github"))
        assertTrue(result.contains("receipt"))
    }

    @Test
    fun `respects maxSuggestions limit and blank input`() {
        assertTrue(SmartTagSuggester.suggest("   ").isEmpty())
        val limited = SmartTagSuggester.suggest(
            text = "youtube.com github.com reddit.com receipt invoice recipe meeting",
            maxSuggestions = 2
        )
        assertEquals(2, limited.size)
    }
}
