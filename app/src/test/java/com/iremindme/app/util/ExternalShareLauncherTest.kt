package com.iremindme.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalShareLauncherTest {

    @Test
    fun `sanitizePhoneDigits preserves leading plus and strips separators`() {
        assertEquals("+919876543210", ExternalShareLauncher.sanitizePhoneDigits("+91 98765-43210"))
        assertEquals("4155550100", ExternalShareLauncher.sanitizePhoneDigits("(415) 555-0100"))
        assertEquals("", ExternalShareLauncher.sanitizePhoneDigits("   "))
    }

    @Test
    fun `buildWhatsAppUrl encodes text and handles missing phone`() {
        val withPhone = ExternalShareLauncher.buildWhatsAppUrl("+1 415 555 0100", "Hello world!")
        assertEquals("https://wa.me/14155550100?text=Hello%20world%21", withPhone)

        val withoutPhone = ExternalShareLauncher.buildWhatsAppUrl("", "Saved note")
        assertEquals("https://wa.me/?text=Saved%20note", withoutPhone)
    }

    @Test
    fun `resolveCommonMimeType merges same top level type and falls back to wildcard`() {
        assertEquals("text/plain", ExternalShareLauncher.resolveCommonMimeType(emptyList()))
        assertEquals("image/jpeg", ExternalShareLauncher.resolveCommonMimeType(listOf("image/jpeg")))
        assertEquals("image/*", ExternalShareLauncher.resolveCommonMimeType(listOf("image/jpeg", "image/png")))
        assertEquals("*/*", ExternalShareLauncher.resolveCommonMimeType(listOf("image/jpeg", "application/pdf")))
    }

    @Test
    fun `SharePayload formats plain and markdown text cleanly`() {
        val payload = SharePayload(
            title = "Grocery List",
            body = "- Milk\n- Eggs",
            markdownBody = "- [ ] Milk\n- [ ] Eggs"
        )
        assertTrue(payload.toPlainShareText().startsWith("Grocery List\n\n- Milk"))
        assertTrue(payload.toMarkdownShareText().startsWith("# Grocery List\n\n- [ ] Milk"))
    }
}
