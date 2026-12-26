package com.iremindme.app.domain.messages

import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.data.local.entity.MessageRuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageRuleEngineTest {

    @Test
    fun `matches case-insensitively on source sender conversation and include phrase`() {
        val rule = MessageRuleEntity(
            id = "r1",
            name = "Work Invoices",
            sourceApp = "whatsapp",
            senderFilter = "Alice | finance",
            conversationFilter = "project",
            includePhrases = "invoice, payment due",
            excludePhrases = "paid",
            priorityOrder = 1,
            isEnabled = true
        )

        val match = MessageRuleEngine.evaluate(
            source = CapturedMessageSource.WHATSAPP,
            sender = "Alice Smith",
            conversationTitle = "Project Alpha",
            body = "Please review the INVOICE before Friday",
            rules = listOf(rule)
        )

        assertNotNull(match)
        assertEquals("r1", match?.rule?.id)
        assertTrue(match?.reason?.contains("Work Invoices") == true)
        assertTrue(match?.reason?.contains("invoice") == true)
    }

    @Test
    fun `exclusion phrase always overrides include match`() {
        val rule = MessageRuleEntity(
            id = "r_bill",
            name = "Bills",
            sourceApp = CapturedMessageSource.SMS,
            includePhrases = "bill\ninvoice|due",
            excludePhrases = "paid, receipt\nauto-pay",
            priorityOrder = 0,
            isEnabled = true
        )

        val match = MessageRuleEngine.evaluate(
            source = CapturedMessageSource.SMS,
            sender = "Bank",
            conversationTitle = "Bank",
            body = "Your invoice is PAID. Thank you.",
            rules = listOf(rule)
        )

        assertNull(match)
    }

    @Test
    fun `first enabled rule in ascending priorityOrder wins`() {
        val disabledHigh = MessageRuleEntity(
            id = "r0",
            name = "Disabled",
            includePhrases = "urgent",
            priorityOrder = 0,
            isEnabled = false
        )
        val lowPriority = MessageRuleEntity(
            id = "r2",
            name = "Later Match",
            includePhrases = "urgent",
            priorityOrder = 2,
            isEnabled = true
        )
        val highPriority = MessageRuleEntity(
            id = "r1",
            name = "Winner",
            includePhrases = "urgent",
            priorityOrder = 1,
            isEnabled = true
        )

        val match = MessageRuleEngine.evaluate(
            source = CapturedMessageSource.WHATSAPP,
            sender = "Bob",
            conversationTitle = "Ops",
            body = "URGENT server check",
            rules = listOf(lowPriority, disabledHigh, highPriority)
        )

        assertEquals("r1", match?.rule?.id)
        assertTrue(match?.reason?.contains("Winner") == true)
    }

    @Test
    fun `skips rule with all criteria blank`() {
        val emptyRule = MessageRuleEntity(
            id = "empty",
            name = "Empty",
            sourceApp = "  ",
            senderFilter = "",
            conversationFilter = null,
            includePhrases = ", | \n",
            priorityOrder = 0,
            isEnabled = true
        )

        val match = MessageRuleEngine.evaluate(
            source = CapturedMessageSource.SMS,
            sender = "Anyone",
            conversationTitle = "Anyone",
            body = "Hello world",
            rules = listOf(emptyRule)
        )

        assertNull(match)
    }

    @Test
    fun `defaultExampleRules returns three disabled example rules`() {
        val now = 1_700_000_000_000L
        val defaults = MessageRuleEngine.defaultExampleRules(now)

        assertEquals(3, defaults.size)
        assertTrue(defaults.all { !it.isEnabled })
        assertTrue(defaults.all { it.isExample })
        assertTrue(defaults.all { it.createdAt == now && it.updatedAt == now })
        assertFalse(defaults.map { it.id }.toSet().size != 3)
    }
}
