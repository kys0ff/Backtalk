package com.iremindme.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MentionAndTagParserTest {

    @Test
    fun `extracts hashtags cleanly without duplicates`() {
        val tags = MentionAndTagParser.extractHashtags("Buy milk #Shopping #todo and #shopping today")
        assertEquals(listOf("shopping", "todo"), tags)
    }

    @Test
    fun `extracts space mentions and ignores emails`() {
        val mentions = MentionAndTagParser.extractSpaceMentions("Send this to @Work and @new-project, not a@b.com")
        assertEquals(listOf("Work", "new-project"), mentions)
    }

    @Test
    fun `detects active mention and replaces trailing token`() {
        assertEquals("pro", MentionAndTagParser.activeMentionQuery("Note for @pro"))
        assertNull(MentionAndTagParser.activeMentionQuery("Done @pro "))
        assertEquals(
            "Note for @Side-Projects ",
            MentionAndTagParser.replaceTrailingMention("Note for @si", "Side Projects")
        )
    }

    @Test
    fun `formats display name from mention slug`() {
        assertEquals("Side Projects", MentionAndTagParser.displayNameFromMention("@side_projects"))
    }
}
