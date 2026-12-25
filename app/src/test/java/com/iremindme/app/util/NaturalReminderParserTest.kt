package com.iremindme.app.util

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalReminderParserTest {

    private val baseNow = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 25, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun `parses relative minutes and hours`() {
        val mins = NaturalReminderParser.parse("check oven in 30 mins", baseNow)
        assertNotNull(mins)
        assertEquals(baseNow + 30 * 60_000L, mins!!.triggerAtMillis)

        val hrs = NaturalReminderParser.parse("call back in 2 hours", baseNow)
        assertNotNull(hrs)
        assertEquals(baseNow + 2 * 3_600_000L, hrs!!.triggerAtMillis)
    }

    @Test
    fun `parses tomorrow at specific time and tonight`() {
        val tmr = NaturalReminderParser.parse("call dentist tomorrow at 9am", baseNow)
        assertNotNull(tmr)
        assertTrue(tmr!!.label.contains("9:00 AM"))

        val tonight = NaturalReminderParser.parse("read chapter tonight", baseNow)
        assertNotNull(tonight)
        assertEquals("Tonight 8:00 PM", tonight!!.label)
    }

    @Test
    fun `returns null when no time phrase present`() {
        assertNull(NaturalReminderParser.parse("just a normal note about kotlin", baseNow))
    }
}
