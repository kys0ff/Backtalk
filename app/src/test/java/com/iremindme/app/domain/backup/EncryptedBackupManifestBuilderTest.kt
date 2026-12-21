package com.iremindme.app.domain.backup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EncryptedBackupManifestBuilderTest {

    private val testIterations = 10_000
    private val password = "recovery-passphrase-2026".toCharArray()

    @Test
    fun `create and verify round-trip succeeds with matching manifest`() {
        val payload = "{\"spaces\":6,\"items\":42}".toByteArray(Charsets.UTF_8)
        val bundle = EncryptedBackupManifestBuilder.createEncryptedBundle(
            plaintextPayload = payload,
            password = password,
            appVersionName = "0.4.1",
            itemCount = 42,
            attachmentCount = 5,
            createdAt = 1_700_000_000_000L,
            kdfIterations = testIterations
        )

        assertEquals(DriveBackupManifest.CURRENT_VERSION, bundle.manifest.manifestVersion)
        assertEquals(42, bundle.manifest.itemCount)
        assertEquals(5, bundle.manifest.attachmentCount)

        val restored = EncryptedBackupManifestBuilder.verifyAndDecryptBundle(
            encryptedPayload = bundle.encryptedPayload,
            manifest = bundle.manifest,
            password = password,
            kdfIterations = testIterations
        ).getOrThrow()

        assertArrayEquals(payload, restored)
    }

    @Test
    fun `verify rejects corrupted payload before decryption`() {
        val bundle = EncryptedBackupManifestBuilder.createEncryptedBundle(
            plaintextPayload = "hello".toByteArray(),
            password = password,
            appVersionName = "0.4.1",
            itemCount = 1,
            attachmentCount = 0,
            kdfIterations = testIterations
        )
        val tampered = bundle.encryptedPayload.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0x01).toByte()

        val result = EncryptedBackupManifestBuilder.verifyAndDecryptBundle(
            encryptedPayload = tampered,
            manifest = bundle.manifest,
            password = password,
            kdfIterations = testIterations
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("checksum", ignoreCase = true) == true)
    }

    @Test
    fun `verify rejects size mismatch`() {
        val bundle = EncryptedBackupManifestBuilder.createEncryptedBundle(
            plaintextPayload = "hello".toByteArray(),
            password = password,
            appVersionName = "0.4.1",
            itemCount = 1,
            attachmentCount = 0,
            kdfIterations = testIterations
        )
        val badManifest = bundle.manifest.copy(encryptedSizeBytes = bundle.manifest.encryptedSizeBytes + 1)

        val result = EncryptedBackupManifestBuilder.verifyAndDecryptBundle(
            encryptedPayload = bundle.encryptedPayload,
            manifest = badManifest,
            password = password,
            kdfIterations = testIterations
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `unconfigured offline client operates safely without crashing`() = runBlocking {
        val client = OfflineUnconfiguredDriveBackupClient()
        assertEquals(DriveAuthState.Unconfigured, client.checkAuthState())
        assertTrue(client.listBackups().getOrThrow().isEmpty())
        assertTrue(client.downloadEncryptedBackup("remote_1").isFailure)
    }
}
