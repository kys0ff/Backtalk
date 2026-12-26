package com.iremindme.app.domain.messages

import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.data.local.entity.CommandRouteEntity
import com.iremindme.app.domain.reminder.ReminderTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MessageCommandParserTest {

    @Test
    fun `parses leading P1 P2 P3 with colon or whitespace and preserves originalBody`() {
        val p1Raw = "P1: Pay electricity bill"
        val p1 = MessageCommandParser.parse(p1Raw)
        assertNotNull(p1)
        assertEquals(ReminderTier.TODAY, p1?.tier)
        assertEquals(p1Raw, p1?.originalBody)
        assertEquals("Pay electricity bill", p1?.reminderBody)

        val p2Raw = "p2   Review lease renewal"
        val p2 = MessageCommandParser.parse(p2Raw)
        assertEquals(ReminderTier.THIS_WEEK, p2?.tier)
        assertEquals(p2Raw, p2?.originalBody)
        assertEquals("Review lease renewal", p2?.reminderBody)

        val p3Raw = "  P3\nBook dentist"
        val p3 = MessageCommandParser.parse(p3Raw)
        assertEquals(ReminderTier.LATER, p3?.tier)
        assertEquals(p3Raw, p3?.originalBody)
        assertEquals("Book dentist", p3?.reminderBody)
    }

    @Test
    fun `ignores inline or malformed priority tokens and empty bodies`() {
        assertNull(MessageCommandParser.parse("Meet me at P1 gate"))
        assertNull(MessageCommandParser.parse("Reminder: P2 review"))
        assertNull(MessageCommandParser.parse("P10 call bank"))
        assertNull(MessageCommandParser.parse("P1x test"))
        assertNull(MessageCommandParser.parse("P1"))
        assertNull(MessageCommandParser.parse("P1:   "))
        assertNull(MessageCommandParser.parse(""))
    }

    @Test
    fun `resolveRoute requires exact conversation match for WhatsApp and star for SMS`() {
        val routes = listOf(
            CommandRouteEntity(
                id = "wa_wildcard",
                source = CapturedMessageSource.WHATSAPP,
                conversationKey = "*",
                destinationSpaceId = "work",
                isEnabled = true
            ),
            CommandRouteEntity(
                id = "wa_exact",
                source = CapturedMessageSource.WHATSAPP,
                conversationKey = "Self Notes",
                destinationSpaceId = "personal",
                isEnabled = true
            ),
            CommandRouteEntity(
                id = "wa_biz_disabled",
                source = CapturedMessageSource.WHATSAPP_BUSINESS,
                conversationKey = "Clients",
                destinationSpaceId = "work",
                isEnabled = false
            ),
            CommandRouteEntity(
                id = "sms_default",
                source = CapturedMessageSource.SMS,
                conversationKey = "*",
                destinationSpaceId = "inbox",
                isEnabled = true
            )
        )

        // WhatsApp never uses wildcard; requires exact conversation match
        assertNull(
            MessageCommandParser.resolveRoute(
                source = CapturedMessageSource.WHATSAPP,
                conversationTitle = "Random Group",
                routes = routes
            )
        )
        assertEquals(
            "wa_exact",
            MessageCommandParser.resolveRoute(
                source = CapturedMessageSource.WHATSAPP,
                conversationTitle = "self notes",
                routes = routes
            )?.id
        )

        // Disabled route is ignored
        assertNull(
            MessageCommandParser.resolveRoute(
                source = CapturedMessageSource.WHATSAPP_BUSINESS,
                conversationTitle = "Clients",
                routes = routes
            )
        )

        // SMS matches default '*' route
        assertEquals(
            "sms_default",
            MessageCommandParser.resolveRoute(
                source = CapturedMessageSource.SMS,
                conversationTitle = "+15551234567",
                routes = routes
            )?.id
        )

        // Imported messages are never eligible for live command routing
        assertNull(
            MessageCommandParser.resolveRoute(
                source = CapturedMessageSource.IMPORTED_WHATSAPP,
                conversationTitle = "Self Notes",
                routes = routes
            )
        )
    }
}
