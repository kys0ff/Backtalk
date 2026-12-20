package com.iremindme.app.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CryptoUtilsTest {

    private val password = "correct horse battery staple".toCharArray()

    @Test
    fun `binary payload round trips`() {
        val data = "the journal entry body".toByteArray()

        val decrypted = CryptoUtils.decrypt(CryptoUtils.encrypt(data, password), password)

        assertArrayEquals(data, decrypted)
    }

    @Test
    fun `truncated payload is rejected instead of crashing the parser`() {
        assertThrows(IllegalArgumentException::class.java) {
            CryptoUtils.decrypt(ByteArray(10), password)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CryptoUtils.decrypt(ByteArray(32), password)
        }
    }
}
