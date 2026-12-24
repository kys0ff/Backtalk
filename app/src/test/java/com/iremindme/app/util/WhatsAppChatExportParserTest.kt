package com.iremindme.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppChatExportParserTest {

    @Test
    fun `parses Android format with multiline message`() {
        val raw = """
            24/12/2026, 10:30 am - Alice: Don't forget the invoice
            Line two of the message
            24/12/2026, 10:31 am - Bob: Got it! 👍
        """.trimIndent()

        val items = WhatsAppChatExportParser.parse(raw, "Project Chat", mySenderName = "Bob")
        assertEquals(2, items.size)
        assertEquals("Alice", items[0].sender)
        assertTrue(items[0].body.contains("Line two"))
        assertEquals("Bob", items[1].sender)
        assertTrue(items[1].isFromMe)
    }

    @Test
    fun `parses iOS bracket format`() {
        val raw = "[24/12/26, 10:30:15 AM] Priya: Call plumber at 5pm"
        val items = WhatsAppChatExportParser.parse(raw, "Home")
        assertEquals(1, items.size)
        assertEquals("Priya", items[0].sender)
        assertEquals("Call plumber at 5pm", items[0].body)
    }
}
