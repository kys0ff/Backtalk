package com.iremindme.app.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Protects the local 256-bit vault master key inside Android Keystore (hardware-backed
 * where available) and pairs with [RecoveryEnvelopeCrypto] for cross-device recovery.
 */
object KeystoreMasterKeyManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "iremindme_vault_wrapping_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH = 12
    private const val TAG_LENGTH_BITS = 128
    private const val MASTER_KEY_BYTES = 32

    private val secureRandom = SecureRandom()

    fun generateMasterKey(): ByteArray =
        ByteArray(MASTER_KEY_BYTES).apply { secureRandom.nextBytes(this) }

    fun wrapMasterKeyWithKeystore(masterKey: ByteArray): ByteArray {
        require(masterKey.size == MASTER_KEY_BYTES) { "Master key must be 256 bits" }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateWrappingKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(masterKey)
        return byteArrayOf(iv.size.toByte()) + iv + ciphertext
    }

    fun unwrapMasterKeyWithKeystore(wrappedBlob: ByteArray): ByteArray {
        require(wrappedBlob.size > 1 + IV_LENGTH) { "Wrapped master key blob is truncated" }
        val ivLen = wrappedBlob[0].toInt() and 0xFF
        require(wrappedBlob.size > 1 + ivLen) { "Invalid IV length in wrapped key" }
        val iv = wrappedBlob.copyOfRange(1, 1 + ivLen)
        val ciphertext = wrappedBlob.copyOfRange(1 + ivLen, wrappedBlob.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateWrappingKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun wrapKeyWithKeystore(key: ByteArray, purpose: String): ByteArray {
        require(key.size == MASTER_KEY_BYTES) { "Key must be 256 bits" }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateWrappingKey())
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        return byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(key)
    }

    fun unwrapKeyWithKeystore(wrappedBlob: ByteArray, purpose: String): ByteArray {
        require(wrappedBlob.size > 1 + IV_LENGTH) { "Wrapped key blob is truncated" }
        val ivLen = wrappedBlob[0].toInt() and 0xFF
        require(ivLen == IV_LENGTH && wrappedBlob.size > 1 + ivLen) {
            "Invalid IV length in wrapped key"
        }
        val iv = wrappedBlob.copyOfRange(1, 1 + ivLen)
        val ciphertext = wrappedBlob.copyOfRange(1 + ivLen, wrappedBlob.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateWrappingKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(ciphertext)
    }

    fun encryptWithMasterKey(masterKey: ByteArray, plaintext: ByteArray): ByteArray {
        require(masterKey.size == MASTER_KEY_BYTES) { "Master key must be 256 bits" }
        val iv = ByteArray(IV_LENGTH).apply { secureRandom.nextBytes(this) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(masterKey, "AES"), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return iv + cipher.doFinal(plaintext)
    }

    fun decryptWithMasterKey(masterKey: ByteArray, payload: ByteArray): ByteArray {
        require(masterKey.size == MASTER_KEY_BYTES) { "Master key must be 256 bits" }
        require(payload.size > IV_LENGTH + (TAG_LENGTH_BITS / 8)) { "Payload is truncated" }
        val iv = payload.copyOfRange(0, IV_LENGTH)
        val ciphertext = payload.copyOfRange(IV_LENGTH, payload.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(masterKey, "AES"), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getOrCreateWrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
