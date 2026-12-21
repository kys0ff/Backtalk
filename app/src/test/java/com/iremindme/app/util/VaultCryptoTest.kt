package com.iremindme.app.util

import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoTest {

    private val testIterations = 10_000
    private val password = "correct-horse-battery-staple".toCharArray()
    private val wrongPassword = "wrong-password".toCharArray()

    @Test
    fun `encrypt and decrypt round-trip preserves plaintext`() {
        val plaintext = "Sensitive vault note content #secret".toByteArray(Charsets.UTF_8)
        val encrypted = VaultCrypto.encrypt(plaintext, password, iterations = testIterations)

        assertTrue(VaultCrypto.isVersionedEncrypted(encrypted))
        val decrypted = VaultCrypto.decrypt(encrypted, password, iterations = testIterations)
        assertArrayEquals(plaintext, decrypted)
    }

    @Test
    fun `encrypting identical plaintext produces unique ciphertexts due to random salt and nonce`() {
        val plaintext = "repeat me".toByteArray(Charsets.UTF_8)
        val first = VaultCrypto.encrypt(plaintext, password, iterations = testIterations)
        val second = VaultCrypto.encrypt(plaintext, password, iterations = testIterations)

        assertFalse(first.contentEquals(second))
    }

    @Test(expected = AEADBadTagException::class)
    fun `decrypt rejects wrong password`() {
        val encrypted = VaultCrypto.encrypt("vault".toByteArray(), password, iterations = testIterations)
        VaultCrypto.decrypt(encrypted, wrongPassword, iterations = testIterations)
    }

    @Test(expected = AEADBadTagException::class)
    fun `decrypt rejects tampered ciphertext`() {
        val encrypted = VaultCrypto.encrypt("integrity check".toByteArray(), password, iterations = testIterations)
        val tampered = encrypted.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0xFF).toByte()
        VaultCrypto.decrypt(tampered, password, iterations = testIterations)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `decrypt rejects truncated payload`() {
        VaultCrypto.decrypt(byteArrayOf('I'.code.toByte(), 'R'.code.toByte()), password, iterations = testIterations)
    }

    @Test
    fun `isVersionedEncrypted returns false for legacy json or zip headers`() {
        assertFalse(VaultCrypto.isVersionedEncrypted("{\"items\":[]}".toByteArray()))
        assertFalse(VaultCrypto.isVersionedEncrypted(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
    }
}
