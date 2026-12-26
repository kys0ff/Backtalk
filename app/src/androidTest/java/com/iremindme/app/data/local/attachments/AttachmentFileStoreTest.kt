package com.iremindme.app.data.local.attachments

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iremindme.app.util.AttachmentContentUris
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AttachmentFileStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val directory = File(context.cacheDir, "attachment_encryption_test").apply { mkdirs() }
    private val keyFile = File(context.noBackupFilesDir, TEST_KEY_FILE_NAME)
    private val store = AttachmentFileStore(context, TEST_KEY_FILE_NAME)

    @After
    fun tearDown() {
        directory.deleteRecursively()
        keyFile.delete()
    }

    @Test
    fun encryptsAndReadsRandomRangesAcrossChunkBoundaries() {
        val original = ByteArray(CHUNK_SIZE * 2 + 137) { (it % 251).toByte() }
        val plaintext = File(directory, "source.bin").apply { writeBytes(original) }
        val encrypted = File(directory, "source.bin.enc")

        store.encryptFile(plaintext, encrypted)

        assertTrue(store.isEncrypted(encrypted))
        store.openReader(encrypted).use { reader ->
            val offset = CHUNK_SIZE - 23L
            val result = ByteArray(91)
            assertEquals(result.size, reader.read(offset, result.size, result))
            assertArrayEquals(original.copyOfRange(offset.toInt(), offset.toInt() + result.size), result)
        }
        val decrypted = ByteArrayOutputStream()
        store.copyPlaintextToOutput(encrypted, decrypted)
        assertArrayEquals(original, decrypted.toByteArray())
    }

    @Test
    fun authenticatesEmptyFilesAndRejectsTamperedCiphertext() {
        val empty = File(directory, "empty.bin").apply { writeBytes(byteArrayOf()) }
        val encryptedEmpty = File(directory, "empty.bin.enc")
        store.encryptFile(empty, encryptedEmpty)
        val emptyOutput = ByteArrayOutputStream()
        store.copyPlaintextToOutput(encryptedEmpty, emptyOutput)
        assertArrayEquals(byteArrayOf(), emptyOutput.toByteArray())

        val payload = File(directory, "tamper.bin").apply { writeBytes(ByteArray(128) { it.toByte() }) }
        val encryptedPayload = File(directory, "tamper.bin.enc")
        store.encryptFile(payload, encryptedPayload)
        RandomAccessFile(encryptedPayload, "rw").use { file ->
            val position = HEADER_SIZE + NONCE_SIZE + 12L
            file.seek(position)
            val value = file.read()
            file.seek(position)
            file.write(value xor 0x40)
        }

        assertTrue(runCatching {
            store.openReader(encryptedPayload).use { it.read(0, 64, ByteArray(64)) }
        }.isFailure)
    }

    @Test
    fun migrationKeepsDataAndRemovesPlaintextOnlyAfterVerification() {
        val content = ByteArray(CHUNK_SIZE + 31) { (it % 199).toByte() }
        val managedFile = File(directory, "managed.bin").apply { writeBytes(content) }

        store.migrateInPlace(managedFile)

        assertTrue(store.isEncrypted(managedFile))
        assertFalse(File(directory, ".managed.bin.iremindme-plaintext.bak").exists())
        val output = ByteArrayOutputStream()
        store.copyPlaintextToOutput(managedFile, output)
        assertArrayEquals(content, output.toByteArray())
    }

    @Test
    fun missingWrappedKeyFailsClosedWithoutChangingEncryptedFile() {
        val source = File(directory, "secured.bin").apply { writeBytes(ByteArray(64) { it.toByte() }) }
        val encrypted = File(directory, "secured.bin.enc")
        store.encryptFile(source, encrypted)
        val originalEncryptedBytes = encrypted.readBytes()
        assertTrue(keyFile.delete())

        assertTrue(runCatching { store.openReader(encrypted) }.isFailure)
        assertArrayEquals(originalEncryptedBytes, encrypted.readBytes())
    }

    @Test
    fun contentProviderStreamsManagedEncryptedFilesAsPlaintext() {
        val managedDirectory = File(
            context.filesDir,
            "attachments/provider_test_${UUID.randomUUID()}"
        ).apply { mkdirs() }
        try {
            val content = ByteArray(CHUNK_SIZE + 53) { (it % 239).toByte() }
            val source = File(managedDirectory, "source.bin").apply { writeBytes(content) }
            val encrypted = File(managedDirectory, "source.bin.enc")
            AttachmentFileStore(context).encryptFile(source, encrypted)

            val uri = AttachmentContentUris.forFile(context, encrypted)
            val providedContent = context.contentResolver.openInputStream(uri)!!
                .use { it.readBytes() }

            assertArrayEquals(content, providedContent)
        } finally {
            managedDirectory.deleteRecursively()
        }
    }

    private companion object {
        const val TEST_KEY_FILE_NAME = "iremindme_test_attachment_key"
        const val CHUNK_SIZE = 64 * 1024
        const val HEADER_SIZE = 4 + 1 + Int.SIZE_BYTES + Long.SIZE_BYTES
        const val NONCE_SIZE = 12
    }
}
