package com.iremindme.app.data.local.attachments

import android.content.Context
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.min

interface AttachmentEncryptionStore {
    fun encryptFile(source: File, destination: File)
    fun copyPlaintextToOutput(file: File, output: OutputStream)
    fun calculatePlaintextSha256(file: File): String
}

class AttachmentFileStore(
    context: Context,
    keyFileName: String = "iremindme_attachment_key_v1"
) : AttachmentEncryptionStore {
    private val keyStore = AttachmentKeyStore(context.applicationContext, keyFileName)

    fun isEncrypted(file: File): Boolean {
        if (!file.isFile || file.length() < MAGIC.size) return false
        return file.inputStream().use { input ->
            val magic = ByteArray(MAGIC.size)
            var offset = 0
            while (offset < magic.size) {
                val read = input.read(magic, offset, magic.size - offset)
                if (read < 0) return@use false
                offset += read
            }
            magic.contentEquals(MAGIC)
        }
    }

    fun recoverInterruptedMigration(backup: File) {
        val suffix = ".iremindme-plaintext.bak"
        if (!backup.name.startsWith(".") || !backup.name.endsWith(suffix)) {
            throw AttachmentEncryptionException("The interrupted attachment backup name is invalid.")
        }
        val originalName = backup.name.removePrefix(".").removeSuffix(suffix)
        if (originalName.isBlank()) {
            throw AttachmentEncryptionException("The interrupted attachment backup name is invalid.")
        }
        migrateInPlace(File(backup.parentFile, originalName))
    }

    override fun encryptFile(source: File, destination: File) {
        if (!source.isFile) throw AttachmentEncryptionException("The source attachment is unavailable.")
        if (isEncrypted(source)) {
            throw AttachmentEncryptionException("The source attachment is already encrypted.")
        }
        if (destination.exists()) {
            throw AttachmentEncryptionException("The attachment destination already exists.")
        }
        val parent = destination.parentFile
            ?: throw AttachmentEncryptionException("The attachment destination is unavailable.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw AttachmentEncryptionException("Unable to create the attachment directory.")
        }
        val staging = File(parent, ".${destination.name}.${java.util.UUID.randomUUID()}.encrypting")
        val sourceHash = plaintextHash(source)
        val key = keyStore.create()
        var activated = false
        try {
            encryptToFile(source, staging, key)
            verifyFile(staging, key, sourceHash)
            if (!staging.renameTo(destination)) {
                throw AttachmentEncryptionException("Unable to activate the encrypted attachment.")
            }
            activated = true
            verifyFile(destination, key, sourceHash)
        } catch (exception: Exception) {
            if (activated && destination.exists() && !destination.delete()) {
                throw AttachmentEncryptionException(
                    "The encrypted attachment could not be verified and its temporary copy could not be removed.",
                    exception
                )
            }
            throw if (exception is AttachmentEncryptionException) {
                exception
            } else {
                AttachmentEncryptionException("Unable to encrypt the attachment.", exception)
            }
        } finally {
            key.fill(0)
            if (staging.exists() && !staging.delete()) {
                throw AttachmentEncryptionException("Unable to remove a temporary attachment copy.")
            }
        }
    }

    fun migrateInPlace(file: File) {
        val parent = file.parentFile
            ?: throw AttachmentEncryptionException("The attachment directory is unavailable.")
        val staging = File(file.parentFile, ".${file.name}.iremindme-encrypting")
        val backup = File(parent, ".${file.name}.iremindme-plaintext.bak")
        if (!file.exists() && !backup.exists()) return
        if (!file.exists() && backup.exists() && !backup.renameTo(file)) {
            throw AttachmentEncryptionException("Unable to restore an attachment after an interrupted migration.")
        }
        if (!file.isFile) return

        if (file.exists() && isEncrypted(file)) {
            val key = keyStore.load()
            try {
                if (backup.exists()) {
                    verifyFile(file, key, expectedHash = plaintextHash(backup))
                } else {
                    verifyFirstChunk(file, key)
                }
                if (backup.exists() && !backup.delete()) {
                    throw AttachmentEncryptionException("Unable to remove a verified plaintext attachment backup.")
                }
                if (staging.exists() && !staging.delete()) {
                    throw AttachmentEncryptionException("Unable to remove an interrupted attachment copy.")
                }
            } finally {
                key.fill(0)
            }
            return
        }

        if (backup.exists()) {
            val originalHash = plaintextHash(file)
            if (!originalHash.contentEquals(plaintextHash(backup))) {
                throw AttachmentEncryptionException(
                    "An interrupted attachment migration left two different originals; both were preserved."
                )
            }
            if (!backup.delete()) {
                throw AttachmentEncryptionException("Unable to remove a duplicate plaintext attachment backup.")
            }
        }
        if (staging.exists() && !staging.delete()) {
            throw AttachmentEncryptionException("Unable to clear an interrupted attachment copy.")
        }

        val originalHash = plaintextHash(file)
        val key = keyStore.create()
        try {
            encryptToFile(file, staging, key)
            verifyFile(staging, key, originalHash)
            if (!file.renameTo(backup)) {
                throw AttachmentEncryptionException("Unable to preserve an attachment during encryption.")
            }
            if (!staging.renameTo(file)) {
                if (!backup.renameTo(file)) {
                    throw AttachmentEncryptionException(
                        "The original attachment is preserved in its migration backup but could not be restored."
                    )
                }
                throw AttachmentEncryptionException("Unable to activate the encrypted attachment.")
            }
            try {
                verifyFile(file, key, originalHash)
            } catch (exception: Exception) {
                if (file.exists() && !file.delete()) {
                    throw AttachmentEncryptionException(
                        "The encrypted attachment failed verification; the original remains preserved.",
                        exception
                    )
                }
                if (!backup.renameTo(file)) {
                    throw AttachmentEncryptionException(
                        "The original attachment remains in its migration backup but could not be restored.",
                        exception
                    )
                }
                throw AttachmentEncryptionException(
                    "The encrypted attachment failed verification. The original was restored.",
                    exception
                )
            }
            if (!backup.delete()) {
                throw AttachmentEncryptionException("Unable to remove a verified plaintext attachment backup.")
            }
        } catch (exception: Exception) {
            if (file.exists() && !isEncrypted(file) && backup.exists()) {
                val original = plaintextHash(file)
                if (original.contentEquals(plaintextHash(backup))) backup.delete()
            }
            throw if (exception is AttachmentEncryptionException) {
                exception
            } else {
                AttachmentEncryptionException("Unable to encrypt the existing attachment.", exception)
            }
        } finally {
            key.fill(0)
            if (staging.exists() && !staging.delete()) {
                throw AttachmentEncryptionException("Unable to remove a temporary attachment copy.")
            }
        }
    }

    internal fun openReader(file: File): EncryptedAttachmentReader {
        val key = keyStore.load()
        return try {
            EncryptedAttachmentReader(file, key)
        } finally {
            key.fill(0)
        }
    }

    override fun copyPlaintextToOutput(file: File, output: OutputStream) {
        if (!isEncrypted(file)) {
            FileInputStream(file).use { it.copyTo(output, BUFFER_SIZE) }
            return
        }
        openReader(file).use { reader ->
            var offset = 0L
            val buffer = ByteArray(BUFFER_SIZE)
            try {
                while (offset < reader.plaintextSize) {
                    val read = reader.read(
                        offset,
                        min(buffer.size.toLong(), reader.plaintextSize - offset).toInt(),
                        buffer
                    )
                    if (read <= 0) throw AttachmentEncryptionException("Unable to read an encrypted attachment.")
                    output.write(buffer, 0, read)
                    offset += read
                }
            } finally {
                buffer.fill(0)
            }
        }
    }

    override fun calculatePlaintextSha256(file: File): String =
        plaintextHash(file).joinToString("") { byte -> "%02x".format(Locale.ROOT, byte) }

    fun decryptToFile(source: File, destination: File) {
        val parent = destination.parentFile
            ?: throw AttachmentEncryptionException("The attachment destination is unavailable.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw AttachmentEncryptionException("Unable to create the attachment directory.")
        }
        val staging = File(parent, ".${destination.name}.${java.util.UUID.randomUUID()}.decrypting")
        try {
            FileOutputStream(staging).use { output -> copyPlaintextToOutput(source, output) }
            if (!staging.renameTo(destination)) {
                throw AttachmentEncryptionException("Unable to activate a temporary attachment access copy.")
            }
        } catch (exception: Exception) {
            throw if (exception is AttachmentEncryptionException) {
                exception
            } else {
                AttachmentEncryptionException("Unable to open the encrypted attachment.", exception)
            }
        } finally {
            if (staging.exists() && !staging.delete()) {
                throw AttachmentEncryptionException("Unable to remove a temporary attachment copy.")
            }
        }
    }

    private fun encryptToFile(source: File, destination: File, key: ByteArray) {
        val plaintextSize = source.length()
        val header = createHeader(plaintextSize)
        val chunkCount = chunkCount(plaintextSize)
        FileInputStream(source).use { input ->
            FileOutputStream(destination).use { output ->
                output.write(header)
                repeat(chunkCount) { index ->
                    val expectedChunkSize = chunkSizeFor(plaintextSize, index)
                    val plaintext = ByteArray(expectedChunkSize)
                    val nonce = ByteArray(NONCE_SIZE).also(secureRandom::nextBytes)
                    var ciphertext: ByteArray? = null
                    try {
                        readFully(input, plaintext)
                        ciphertext = encryptChunk(key, header, index, nonce, plaintext)
                        output.write(nonce)
                        output.write(ciphertext)
                    } finally {
                        nonce.fill(0)
                        plaintext.fill(0)
                        ciphertext?.fill(0)
                    }
                }
                if (input.read() != -1) {
                    throw AttachmentEncryptionException("The source attachment changed during encryption.")
                }
                output.fd.sync()
            }
        }
    }

    private fun verifyFile(file: File, key: ByteArray, expectedHash: ByteArray?) {
        val hash = MessageDigest.getInstance("SHA-256")
        EncryptedAttachmentReader(file, key).use { reader ->
            val buffer = ByteArray(BUFFER_SIZE)
            try {
                var offset = 0L
                while (offset < reader.plaintextSize) {
                    val read = reader.read(
                        offset,
                        min(buffer.size.toLong(), reader.plaintextSize - offset).toInt(),
                        buffer
                    )
                    if (read <= 0) {
                        throw AttachmentEncryptionException("The encrypted attachment is incomplete.")
                    }
                    hash.update(buffer, 0, read)
                    offset += read
                }
            } finally {
                buffer.fill(0)
            }
        }
        if (expectedHash != null && !MessageDigest.isEqual(expectedHash, hash.digest())) {
            throw AttachmentEncryptionException("The encrypted attachment does not match its original content.")
        }
    }

    private fun verifyFirstChunk(file: File, key: ByteArray) {
        EncryptedAttachmentReader(file, key).use { reader ->
            if (reader.plaintextSize > 0L) {
                val buffer = ByteArray(1)
                try {
                    reader.read(0L, 1, buffer)
                } finally {
                    buffer.fill(0)
                }
            }
        }
    }

    private fun plaintextHash(file: File): ByteArray =
        if (isEncrypted(file)) {
            val digest = MessageDigest.getInstance("SHA-256")
            openReader(file).use { reader ->
                val buffer = ByteArray(BUFFER_SIZE)
                try {
                    var offset = 0L
                    while (offset < reader.plaintextSize) {
                        val read = reader.read(
                            offset,
                            min(buffer.size.toLong(), reader.plaintextSize - offset).toInt(),
                            buffer
                        )
                        if (read <= 0) {
                            throw AttachmentEncryptionException("Unable to verify an attachment backup.")
                        }
                        digest.update(buffer, 0, read)
                        offset += read
                    }
                } finally {
                    buffer.fill(0)
                }
            }
            digest.digest()
        } else {
            FileInputStream(file).use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(BUFFER_SIZE)
                try {
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                    }
                } finally {
                    buffer.fill(0)
                }
                digest.digest()
            }
        }

    private fun encryptChunk(
        key: ByteArray,
        header: ByteArray,
        index: Int,
        nonce: ByteArray,
        plaintext: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_SIZE * 8, nonce))
        cipher.updateAAD(header)
        cipher.updateAAD(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(index).array())
        return cipher.doFinal(plaintext)
    }

    private fun readFully(input: FileInputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read < 0) throw AttachmentEncryptionException("The source attachment changed during encryption.")
            offset += read
        }
    }

    private fun createHeader(plaintextSize: Long): ByteArray =
        ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC)
            .put(FORMAT_VERSION)
            .putInt(CHUNK_SIZE)
            .putLong(plaintextSize)
            .array()

    private fun chunkCount(plaintextSize: Long): Int =
        maxOf(1L, (plaintextSize + CHUNK_SIZE - 1) / CHUNK_SIZE).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private fun chunkSizeFor(plaintextSize: Long, index: Int): Int {
        if (plaintextSize == 0L) return 0
        val start = index.toLong() * CHUNK_SIZE
        return min(CHUNK_SIZE.toLong(), plaintextSize - start).toInt()
    }

    internal class EncryptedAttachmentReader(
        file: File,
        key: ByteArray
    ) : Closeable {
        private val randomAccessFile = RandomAccessFile(file, "r")
        private val keyCopy = key.copyOf()
        private val header: ByteArray
        val plaintextSize: Long

        init {
            try {
                header = ByteArray(HEADER_SIZE)
                randomAccessFile.readFully(header)
                val headerBuffer = ByteBuffer.wrap(header)
                val magic = ByteArray(MAGIC.size)
                headerBuffer.get(magic)
                val version = headerBuffer.get()
                val chunkSize = headerBuffer.int
                plaintextSize = headerBuffer.long
                if (
                    !magic.contentEquals(MAGIC) ||
                    version != FORMAT_VERSION ||
                    chunkSize != CHUNK_SIZE ||
                    plaintextSize < 0L ||
                    expectedEncryptedSize(plaintextSize) != randomAccessFile.length()
                ) {
                    throw AttachmentEncryptionException("The encrypted attachment header is invalid.")
                }
                if (plaintextSize == 0L) {
                    decryptChunk(0).fill(0)
                }
            } catch (exception: Exception) {
                randomAccessFile.close()
                keyCopy.fill(0)
                throw if (exception is AttachmentEncryptionException) {
                    exception
                } else {
                    AttachmentEncryptionException("Unable to read the encrypted attachment header.", exception)
                }
            }
        }

        @Synchronized
        fun read(offset: Long, requestedSize: Int, destination: ByteArray): Int {
            if (offset < 0L) throw AttachmentEncryptionException("The attachment read offset is invalid.")
            if (offset >= plaintextSize) return -1
            if (requestedSize <= 0) return 0
            val maxReadable = min(requestedSize.toLong(), plaintextSize - offset).toInt()
            if (destination.size < maxReadable) {
                throw AttachmentEncryptionException("The attachment read buffer is too small.")
            }

            var position = offset
            var written = 0
            try {
                while (written < maxReadable) {
                    val chunkIndex = (position / CHUNK_SIZE).toInt()
                    val chunk = decryptChunk(chunkIndex)
                    try {
                        val chunkOffset = (position % CHUNK_SIZE).toInt()
                        val copySize = min(
                            (chunk.size - chunkOffset).toLong(),
                            (maxReadable - written).toLong()
                        ).toInt()
                        chunk.copyInto(destination, written, chunkOffset, chunkOffset + copySize)
                        written += copySize
                        position += copySize
                    } finally {
                        chunk.fill(0)
                    }
                }
            } catch (exception: Exception) {
                destination.fill(0)
                throw exception
            }
            return written
        }

        override fun close() {
            try {
                randomAccessFile.close()
            } finally {
                keyCopy.fill(0)
                header.fill(0)
            }
        }

        private fun decryptChunk(index: Int): ByteArray {
            val plaintextChunkSize = chunkSizeFor(plaintextSize, index)
            val ciphertextSize = plaintextChunkSize + TAG_SIZE
            val recordOffset = HEADER_SIZE.toLong() +
                index.toLong() * (CHUNK_SIZE + NONCE_SIZE + TAG_SIZE)
            randomAccessFile.seek(recordOffset)
            val nonce = ByteArray(NONCE_SIZE)
            randomAccessFile.readFully(nonce)
            val ciphertext = ByteArray(ciphertextSize)
            randomAccessFile.readFully(ciphertext)

            return try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(keyCopy, "AES"),
                    GCMParameterSpec(TAG_SIZE * 8, nonce)
                )
                cipher.updateAAD(header)
                cipher.updateAAD(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(index).array())
                cipher.doFinal(ciphertext)
            } catch (exception: AEADBadTagException) {
                throw AttachmentEncryptionException("The encrypted attachment failed authentication.", exception)
            } catch (exception: Exception) {
                throw AttachmentEncryptionException("Unable to decrypt the attachment content.", exception)
            } finally {
                nonce.fill(0)
                ciphertext.fill(0)
            }
        }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT_VERSION: Byte = 1
        const val CHUNK_SIZE = 64 * 1024
        const val NONCE_SIZE = 12
        const val TAG_SIZE = 16
        const val HEADER_SIZE = 4 + 1 + Int.SIZE_BYTES + Long.SIZE_BYTES
        const val BUFFER_SIZE = 64 * 1024
        val MAGIC = byteArrayOf('I'.code.toByte(), 'R'.code.toByte(), 'M'.code.toByte(), 'A'.code.toByte())
        val secureRandom = SecureRandom()

        fun chunkSizeFor(plaintextSize: Long, index: Int): Int {
            if (plaintextSize == 0L) return 0
            val start = index.toLong() * CHUNK_SIZE
            return min(CHUNK_SIZE.toLong(), plaintextSize - start).toInt()
        }

        fun expectedEncryptedSize(plaintextSize: Long): Long {
            val chunks = maxOf(1L, (plaintextSize + CHUNK_SIZE - 1) / CHUNK_SIZE)
            return HEADER_SIZE + plaintextSize + chunks * (NONCE_SIZE + TAG_SIZE)
        }
    }
}
