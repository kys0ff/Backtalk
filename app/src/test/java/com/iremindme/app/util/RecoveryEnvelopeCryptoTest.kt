package com.iremindme.app.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryEnvelopeCryptoTest {

    @Test
    fun `generated recovery phrase has expected word count and seals and opens master key`() {
        val phrase = RecoveryEnvelopeCrypto.generateRecoveryPhrase(12)
        assertEquals(12, phrase.split(" ").size)

        val masterKey = KeystoreMasterKeyManager.generateMasterKey()
        assertEquals(32, masterKey.size)

        val envelope = RecoveryEnvelopeCrypto.sealMasterKey(
            masterKey = masterKey,
            recoveryCredential = phrase.toCharArray(),
            hint = "Notebook safe",
            kdfIterations = 10_000
        )
        val serialized = RecoveryEnvelopeCrypto.serialize(envelope)
        val restoredEnvelope = RecoveryEnvelopeCrypto.deserialize(serialized)

        val unwrapped = RecoveryEnvelopeCrypto.openMasterKey(
            envelope = restoredEnvelope,
            recoveryCredential = phrase.toCharArray(),
            kdfIterations = 10_000
        ).getOrThrow()

        assertArrayEquals(masterKey, unwrapped)

        val payload = "Secret note encrypted under master key".toByteArray()
        val encryptedPayload = KeystoreMasterKeyManager.encryptWithMasterKey(unwrapped, payload)
        val decryptedPayload = KeystoreMasterKeyManager.decryptWithMasterKey(masterKey, encryptedPayload)
        assertArrayEquals(payload, decryptedPayload)
    }

    @Test
    fun `wrong recovery credential fails cleanly`() {
        val masterKey = KeystoreMasterKeyManager.generateMasterKey()
        val envelope = RecoveryEnvelopeCrypto.sealMasterKey(
            masterKey = masterKey,
            recoveryCredential = "alpha beta gamma delta".toCharArray(),
            kdfIterations = 10_000
        )
        val result = RecoveryEnvelopeCrypto.openMasterKey(
            envelope = envelope,
            recoveryCredential = "wrong phrase".toCharArray(),
            kdfIterations = 10_000
        )
        assertTrue(result.isFailure)
    }
}
