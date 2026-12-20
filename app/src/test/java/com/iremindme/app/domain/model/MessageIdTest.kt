package com.iremindme.app.domain.model

import org.junit.Assert.assertTrue
import org.junit.Test

class MessageIdTest {

    @Test
    fun `generated ids stay unique across a large journal`() {
        val ids = List(20_000) { MessageId.generate().value }.toSet()
        assertTrue("duplicate id among 20k entries", ids.size == 20_000)
    }

    @Test
    fun `generated ids are positive and use more than eight digits`() {
        val ids = List(1_000) { MessageId.generate().value }
        assertTrue(ids.all { it > 0L })
        assertTrue(
            "ids must not be confined to a single eight digit block",
            ids.count { it > 99_999_999L } > 900
        )
    }
}
