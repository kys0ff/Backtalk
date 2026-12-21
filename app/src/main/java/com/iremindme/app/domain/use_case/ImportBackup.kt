package com.iremindme.app.domain.use_case

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import com.iremindme.app.R
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.MessagesDao
import com.iremindme.app.domain.model.BackupData
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.util.CryptoUtils
import com.iremindme.app.util.VaultCrypto
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

private const val TAG = "ImportBackup"

/**
 * Use case to import messages and preferences from a backup file.
 */
class ImportBackup(
    private val context: Context,
    private val messagesDao: MessagesDao,
    private val preferences: AppPreferences,
    private val backupRepository: BackupRepository
) {
    private val backupJson = Json { ignoreUnknownKeys = true }

    /**
     * Represents the result of an import operation.
     */
    sealed class ImportResult {
        data object Success : ImportResult()
        data object SuccessWithWarning : ImportResult()
    }

    /**
     * Executes the import.
     *
     * @param uri The source Uri.
     * @param password Optional password for decryption.
     * @param clearExisting Whether to delete existing data before importing.
     */
    suspend operator fun invoke(
        uri: Uri,
        password: String?,
        clearExisting: Boolean
    ): Result<ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = backupRepository.readBackupBytes(uri).getOrThrow()
            var isOldFormat = false

            val (json, mediaMap) = if (isZip(bytes) || !isJson(bytes.decodeToString())) {
                // Potential ZIP format or Encrypted binary
                if (isZip(bytes)) {
                    // Unencrypted ZIP
                    extractZip(bytes)
                } else {
                    // Could be encrypted ZIP (.bkt) or encrypted legacy JSON (.json)
                    if (password.isNullOrBlank()) {
                        throw IllegalArgumentException(context.getString(R.string.backup_error_password_required))
                    }

                    // Prefer versioned AES-256-GCM (IRMB), fall back to legacy AES-CBC for older backups.
                    val decryptedBytes = if (VaultCrypto.isVersionedEncrypted(bytes)) {
                        VaultCrypto.decrypt(bytes, password.toCharArray())
                    } else {
                        try {
                            CryptoUtils.decrypt(bytes, password.toCharArray())
                        } catch (e: Exception) {
                            // Expected when the archive is a legacy encrypted JSON backup
                            Log.v(TAG, "Not a binary encrypted backup, trying the legacy format", e)
                            null
                        }
                    }

                    if (decryptedBytes != null && isZip(decryptedBytes)) {
                        // It was an encrypted ZIP (.bkt)
                        extractZip(decryptedBytes)
                    } else {
                        // It might be a legacy encrypted JSON (Base64 encoded)
                        val content = bytes.decodeToString().trim()
                        val decryptedJson = CryptoUtils.decrypt(content, password.toCharArray())
                        isOldFormat = true
                        decryptedJson to emptyMap()
                    }
                }
            } else {
                // Plain JSON format (Old)
                isOldFormat = true
                bytes.decodeToString() to emptyMap()
            }

            // Backups written by newer app versions carry extra entity fields; refusing to decode
            // them would make a user's own archive unrestoreable.
            val backupData = backupJson.decodeFromString<BackupData>(json)

            // Restore Preferences
            preferences.importPreferences(backupData.preferences)

            // Restore Media and Messages
            val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
            val voiceDir = File(context.filesDir, "voice").apply { mkdirs() }
            val restoredMessages = backupData.messages.map { message ->
                var updatedMessage = message

                message.voicePath?.let { oldPath ->
                    val fileName = File(oldPath).name
                    val mediaBytes = mediaMap[fileName]
                    if (mediaBytes != null) {
                        val newFile = File(voiceDir, fileName)
                        newFile.writeBytes(mediaBytes)
                        updatedMessage = updatedMessage.copy(voicePath = newFile.absolutePath)
                    }
                }

                message.mediaPath?.let { oldPath ->
                    val fileName = File(oldPath).name
                    val mediaBytes = mediaMap[fileName]
                    if (mediaBytes != null) {
                        val newFile = File(mediaDir, fileName)
                        newFile.writeBytes(mediaBytes)
                        updatedMessage = updatedMessage.copy(mediaPath = newFile.absolutePath)
                    }
                }

                message.mediaPaths?.let { oldPaths ->
                    val newPaths = oldPaths.map { oldPath ->
                        val fileName = File(oldPath).name
                        val mediaBytes = mediaMap[fileName]
                        if (mediaBytes != null) {
                            val newFile = File(mediaDir, fileName)
                            newFile.writeBytes(mediaBytes)
                            newFile.absolutePath
                        } else {
                            oldPath
                        }
                    }
                    updatedMessage = updatedMessage.copy(mediaPaths = newPaths)
                }

                updatedMessage
            }

            // A replace that dies half way through would leave the ledger with only part of the
            // backup, so both the delete and the insert have to share one transaction.
            if (clearExisting) {
                messagesDao.replaceAllMessages(restoredMessages)
            } else {
                messagesDao.insertMessages(restoredMessages)
            }

            if (isOldFormat) ImportResult.SuccessWithWarning else ImportResult.Success
        }
    }

    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0].toInt() == 0x50 && bytes[1].toInt() == 0x4B

    private fun isJson(content: String): Boolean =
        content.trim().startsWith("{") && content.trim().endsWith("}")

    private fun extractZip(zipBytes: ByteArray): Pair<String, Map<String, ByteArray>> {
        var json = ""
        val mediaMap = mutableMapOf<String, ByteArray>()

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when {
                    entry.name == "backup.json" -> {
                        json = zis.readBytes().decodeToString()
                    }
                    entry.name.startsWith("media/") -> {
                        val fileName = entry.name.removePrefix("media/")
                        if (fileName.isNotEmpty()) {
                            mediaMap[fileName] = zis.readBytes()
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (json.isEmpty()) throw IllegalArgumentException(context.getString(R.string.backup_error_invalid_missing_json))
        return json to mediaMap
    }
}
