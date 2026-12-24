package com.iremindme.app.common.manager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSchedulerRequestCodeTest {

    @Test
    fun `request codes are deterministic and strictly positive`() {
        val code1 = AlarmScheduler.itemReminderRequestCode("item-alpha-123")
        val code2 = AlarmScheduler.itemReminderRequestCode("item-alpha-123")
        assertEquals(code1, code2)
        assertTrue(code1 > 0)
    }

    @Test
    fun `different namespaces produce distinct request codes for same id`() {
        val itemCode = AlarmScheduler.itemReminderRequestCode("same-id")
        val msgCode = AlarmScheduler.scheduledMessageRequestCode("same-id")
        assertNotEquals(itemCode, msgCode)
        assertTrue(itemCode > 0 && msgCode > 0)
    }

    @Test
    fun `many distinct ids produce unique request codes`() {
        val codes = (1..500).map { AlarmScheduler.itemReminderRequestCode("item-$it") }.toSet()
        assertEquals(500, codes.size)
        assertTrue(codes.all { it > 0 })
    }
}
