package com.iremindme.app.util

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Versioned authenticated encryption utility for iRemindMe vault backups.
 *
 * Binary format (v1):
 *   [4 bytes MAGIC "IRMB"] [1 byte VERSION 0x01] [16 bytes SALT] [12 bytes GCM IV] [N bytes CIPHERTEXT + 16-byte TAG]
 *
 * The header (MAGIC || VERSION || SALT) is bound as GCM Additional Authenticated Data (AAD),
 * so any tampering with header metadata, salt, IV, or ciphertext fails authentication.
 */
object VaultCrypto {
    val MAGIC: ByteArray = byteArrayOf('I'.code.toByte(), 'R'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte())
    const val VERSION_1: Byte = 0x01

    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATION_COUNT = 210_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val TAG_LENGTH_BITS = 128

    private val HEADER_LENGTH = MAGIC.size + 1 + SALT_LENGTH
    private val MIN_PAYLOAD_LENGTH = HEADER_LENGTH + IV_LENGTH + (TAG_LENGTH_BITS / 8)

    private val secureRandom = SecureRandom()

    fun isVersionedEncrypted(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC.size + 1) return false
        return MAGIC.indices.all { i -> bytes[i] == MAGIC[i] }
    }

    fun encrypt(
        plaintext: ByteArray,
        password: CharArray,
        iterations: Int = ITERATION_COUNT
    ): ByteArray {
        val salt = ByteArray(SALT_LENGTH).apply { secureRandom.nextBytes(this) }
        val iv = ByteArray(IV_LENGTH).apply { secureRandom.nextBytes(this) }

        val header = ByteArray(HEADER_LENGTH)
        System.arraycopy(MAGIC, 0, header, 0, MAGIC.size)
        header[MAGIC.size] = VERSION_1
        System.arraycopy(salt, 0, header, MAGIC.size + 1, SALT_LENGTH)

        val key = deriveKey(password, salt, iterations)
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        cipher.updateAAD(header)

        val cipherText = cipher.doFinal(plaintext)
        return header + iv + cipherText
    }

    fun decrypt(
        encryptedData: ByteArray,
        password: CharArray,
        iterations: Int = ITERATION_COUNT
    ): ByteArray {
        require(encryptedData.size >= MIN_PAYLOAD_LENGTH) { "Encrypted payload is truncated" }
        require(isVersionedEncrypted(encryptedData)) { "Unsupported backup header" }

        val version = encryptedData[MAGIC.size]
        require(version == VERSION_1) { "Unsupported backup encryption version: $version" }

        val header = encryptedData.copyOfRange(0, HEADER_LENGTH)
        val salt = encryptedData.copyOfRange(MAGIC.size + 1, HEADER_LENGTH)
        val iv = encryptedData.copyOfRange(HEADER_LENGTH, HEADER_LENGTH + IV_LENGTH)
        val cipherText = encryptedData.copyOfRange(HEADER_LENGTH + IV_LENGTH, encryptedData.size)

        val key = deriveKey(password, salt, iterations)
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        cipher.updateAAD(header)

        return cipher.doFinal(cipherText)
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        try {
            val encoded = factory.generateSecret(spec).encoded
            return SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
