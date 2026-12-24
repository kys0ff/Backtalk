package com.iremindme.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryPhraseGeneratorTest {

    @Test
    fun `generates valid 12-word phrase and validates normalized input`() {
        val words = RecoveryPhraseGenerator.generatePhrase(12)
        assertEquals(12, words.size)
        val messy = "  ${words.joinToString("   ").uppercase()}  "
        assertTrue(RecoveryPhraseGenerator.isValidFormat(messy))
    }

    @Test
    fun `rejects wrong length or unknown words`() {
        assertFalse(RecoveryPhraseGenerator.isValidFormat("amber anchor apple"))
        val bad = List(12) { "notawordxyz" }.joinToString(" ")
        assertFalse(RecoveryPhraseGenerator.isValidFormat(bad))
    }
}
