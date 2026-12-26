package com.iremindme.app.data.local.attachments

import android.content.Context
import com.iremindme.app.util.KeystoreMasterKeyManager
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

internal class AttachmentKeyStore(
    context: Context,
    keyFileName: String = KEY_FILE_NAME
) {
    private val keyFile = File(context.noBackupFilesDir, keyFileName)

    fun exists(): Boolean = keyFile.exists()

    @Synchronized
    fun load(): ByteArray {
        if (keyFile.length() != EXPECTED_FILE_SIZE.toLong()) {
            throw AttachmentEncryptionException("The attachment encryption key file is invalid.")
        }
        val wrapped = keyFile.readBytes()
        if (wrapped.size <= HEADER.size || !wrapped.copyOfRange(0, HEADER.size).contentEquals(HEADER)) {
            throw AttachmentEncryptionException("The attachment encryption key file is invalid.")
        }
        if (wrapped[HEADER.size] != FORMAT_VERSION) {
            throw AttachmentEncryptionException("The attachment encryption key format is unsupported.")
        }

        return try {
            KeystoreMasterKeyManager.unwrapKeyWithKeystore(
                wrappedBlob = wrapped.copyOfRange(HEADER.size + 1, wrapped.size),
                purpose = KEY_PURPOSE
            ).also { key ->
                if (key.size != KEY_LENGTH_BYTES) {
                    key.fill(0)
                    throw AttachmentEncryptionException("The attachment encryption key has an invalid length.")
                }
            }
        } catch (exception: AttachmentEncryptionException) {
            throw exception
        } catch (exception: Exception) {
            throw AttachmentEncryptionException("Unable to unlock the attachment encryption key.", exception)
        }
    }

    @Synchronized
    fun create(): ByteArray {
        if (keyFile.exists()) return load()

        val key = KeystoreMasterKeyManager.generateMasterKey()
        try {
            val wrapped = KeystoreMasterKeyManager.wrapKeyWithKeystore(key, KEY_PURPOSE)
            writeAtomically(HEADER + byteArrayOf(FORMAT_VERSION) + wrapped)
            return key
        } catch (exception: Exception) {
            key.fill(0)
            throw AttachmentEncryptionException("Unable to protect the attachment encryption key.", exception)
        }
    }

    private fun writeAtomically(contents: ByteArray) {
        val parent = keyFile.parentFile
            ?: throw IOException("The attachment key directory is unavailable.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("Unable to create the attachment key directory.")
        }

        val temporaryFile = File(parent, "${keyFile.name}.tmp")
        try {
            FileOutputStream(temporaryFile).use { output ->
                output.write(contents)
                output.fd.sync()
            }
            if (!temporaryFile.renameTo(keyFile)) {
                throw IOException("Unable to save the attachment encryption key.")
            }
        } finally {
            if (temporaryFile.exists() && !temporaryFile.delete()) {
                throw IOException("Unable to remove the temporary attachment key file.")
            }
        }
    }

    private companion object {
        const val KEY_FILE_NAME = "iremindme_attachment_key_v1"
        const val KEY_PURPOSE = "iremindme/attachment-content-key/v1"
        const val KEY_LENGTH_BYTES = 32
        const val EXPECTED_FILE_SIZE = 4 + 1 + 1 + 12 + KEY_LENGTH_BYTES + 16
        const val FORMAT_VERSION: Byte = 1
        val HEADER = byteArrayOf('I'.code.toByte(), 'R'.code.toByte(), 'A'.code.toByte(), 'K'.code.toByte())
    }
}

internal class AttachmentEncryptionException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)
