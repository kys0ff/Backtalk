package com.iremindme.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.iremindme.app.domain.model.BackupFile
import com.iremindme.app.R
import com.iremindme.app.domain.repository.BackupRepository

/**
 * Implementation of [BackupRepository] using [Context.getContentResolver].
 */
class BackupRepositoryImpl(private val context: Context) : BackupRepository {

    override suspend fun writeBackup(uri: Uri, content: String): Result<Unit> =
        writeBackup(uri, content.toByteArray())

    override suspend fun writeBackup(uri: Uri, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(bytes)
                } ?: throw IllegalStateException("Could not open output stream")
            }
        }

    override suspend fun readBackup(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                inputStream.bufferedReader().readText()
            } ?: throw IllegalStateException("Could not open input stream")
        }
    }

    override suspend fun readBackupBytes(uri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                inputStream.readBytes()
            } ?: throw IllegalStateException("Could not open input stream")
        }
    }

    override suspend fun isEncrypted(uri: Uri): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val buffer = ByteArray(4)
                val read = inputStream.read(buffer)
                if (read < 1) throw IllegalStateException(context.getString(R.string.backup_error_empty_file))

                val firstChar = buffer[0].toInt().toChar()
                if (firstChar == '{') return@runCatching false // Unencrypted JSON

                if (read >= 2 && buffer[0].toInt() == 0x50 && buffer[1].toInt() == 0x4B) {
                    return@runCatching false // Unencrypted ZIP
                }

                true // Likely encrypted (either JSON or ZIP)
            } ?: throw IllegalStateException("Could not open input stream")
        }
    }

    override suspend fun createBackupFile(directoryUri: Uri, fileName: String): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentFile.fromTreeUri(context, directoryUri)
                ?.createFile("application/octet-stream", fileName)
                ?.uri ?: throw IllegalStateException("Could not create file")
        }
    }

    override suspend fun getBackupFiles(directoryUri: Uri): Result<List<BackupFile>> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentFile.fromTreeUri(context, directoryUri)
                ?.listFiles()
                ?.filter {
                it.isFile && (
                    it.name?.endsWith(".irmb") == true ||
                        it.name?.endsWith(".bkt") == true ||
                        it.name?.endsWith(".json") == true
                    )
            }
                ?.map {
                    BackupFile(
                        uri = it.uri,
                        name = it.name ?: "",
                        lastModified = it.lastModified()
                    )
                } ?: throw IllegalStateException("Could not list files")
        }
    }

    override suspend fun deleteBackup(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val deleted = DocumentsContract.deleteDocument(context.contentResolver, uri)
            if (!deleted) throw IllegalStateException("Could not delete file")
        }
    }
}
