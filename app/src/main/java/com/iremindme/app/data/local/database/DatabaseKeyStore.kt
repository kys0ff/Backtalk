package com.iremindme.app.data.local.database

import android.content.Context
import android.util.Base64
import com.iremindme.app.util.KeystoreMasterKeyManager
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

internal class DatabaseKeyStore(
    context: Context,
    keyFileName: String = KEY_FILE_NAME
) {
    private val keyFile = File(context.noBackupFilesDir, keyFileName)

    fun exists(): Boolean = keyFile.exists()

    fun load(): ByteArray {
        if (keyFile.length() != EXPECTED_FILE_SIZE.toLong()) {
            throw DatabaseEncryptionException("The local database key file is invalid.")
        }
        val wrapped = keyFile.readBytes()
        if (wrapped.size <= HEADER.size || !wrapped.copyOfRange(0, HEADER.size).contentEquals(HEADER)) {
            throw DatabaseEncryptionException("The local database key file is invalid.")
        }
        if (wrapped[HEADER.size] != FORMAT_VERSION) {
            throw DatabaseEncryptionException("The local database key format is unsupported.")
        }

        return KeystoreMasterKeyManager.unwrapKeyWithKeystore(
            wrappedBlob = wrapped.copyOfRange(HEADER.size + 1, wrapped.size),
            purpose = KEY_PURPOSE
        ).also {
            if (it.size != KEY_LENGTH_BYTES) {
                it.fill(0)
                throw DatabaseEncryptionException("The local database key has an invalid length.")
            }
        }
    }

    fun create(): ByteArray {
        if (keyFile.exists()) return load()
        val key = KeystoreMasterKeyManager.generateMasterKey()
        try {
            val wrapped = KeystoreMasterKeyManager.wrapKeyWithKeystore(key, KEY_PURPOSE)
            writeAtomically(HEADER + byteArrayOf(FORMAT_VERSION) + wrapped)
            return key
        } catch (exception: Exception) {
            key.fill(0)
            throw DatabaseEncryptionException("Unable to protect the local database key.", exception)
        }
    }

    fun sqlCipherPassphrase(key: ByteArray): ByteArray {
        if (key.size != KEY_LENGTH_BYTES) {
            throw DatabaseEncryptionException("The local database key has an invalid length.")
        }
        return Base64.encode(
            key,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
    }

    private fun writeAtomically(contents: ByteArray) {
        val parent = keyFile.parentFile
            ?: throw IOException("The local database key directory is unavailable.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("Unable to create the local database key directory.")
        }

        val temporaryFile = File(parent, "${keyFile.name}.tmp")
        try {
            FileOutputStream(temporaryFile).use { output ->
                output.write(contents)
                output.fd.sync()
            }
            if (!temporaryFile.renameTo(keyFile)) {
                throw IOException("Unable to save the local database key.")
            }
        } finally {
            if (temporaryFile.exists() && !temporaryFile.delete()) {
                throw IOException("Unable to remove the temporary database key file.")
            }
        }
    }

    private companion object {
        const val KEY_FILE_NAME = "iremindme_database_key_v1"
        const val KEY_PURPOSE = "iremindme/sqlcipher-database-key/v1"
        const val KEY_LENGTH_BYTES = 32
        const val EXPECTED_FILE_SIZE = 4 + 1 + 1 + 12 + KEY_LENGTH_BYTES + 16
        const val FORMAT_VERSION: Byte = 1
        val HEADER = byteArrayOf('I'.code.toByte(), 'R'.code.toByte(), 'D'.code.toByte(), 'K'.code.toByte())
    }
}

internal class DatabaseEncryptionException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)
