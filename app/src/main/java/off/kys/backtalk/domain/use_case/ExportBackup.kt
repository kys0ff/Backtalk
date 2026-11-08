package off.kys.backtalk.domain.use_case

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.domain.model.BackupData
import off.kys.backtalk.domain.repository.BackupRepository
import off.kys.backtalk.domain.repository.MessagesRepository
import off.kys.backtalk.util.CryptoUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Use case to export messages and preferences to a backup file.
 */
class ExportBackup(
    private val messagesRepository: MessagesRepository,
    private val preferences: BacktalkPreferences,
    private val backupRepository: BackupRepository
) {
    /**
     * Executes the export.
     *
     * @param uri The destination Uri.
     * @param password Optional password for encryption.
     */
    suspend operator fun invoke(uri: Uri, password: String?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val messages = messagesRepository.getAllMessages().first()
            val prefsMap = preferences.getExportablePreferences()

            val backupData = BackupData(messages = messages, preferences = prefsMap)
            val json = Json.encodeToString(backupData)

            val bays = ByteArrayOutputStream()
            ZipOutputStream(bays).use { zos ->
                zos.putNextEntry(ZipEntry("backup.json"))
                zos.write(json.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                val allMediaPaths = messages.flatMap { message ->
                    listOfNotNull(message.voicePath, message.mediaPath) + (message.mediaPaths ?: emptyList())
                }.filter { it.isNotBlank() }.distinct()

                // Zip entry names are the file names import looks the bytes up by, so two
                // different files sharing a base name must not both be attempted.
                val writtenEntries = mutableSetOf<String>()
                allMediaPaths.forEach { path ->
                    val file = File(path)
                    if (file.exists() && writtenEntries.add(file.name)) {
                        zos.putNextEntry(ZipEntry("media/${file.name}"))
                        file.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }

            val zipBytes = bays.toByteArray()

            val finalContent = if (!password.isNullOrBlank()) {
                CryptoUtils.encrypt(zipBytes, password.toCharArray())
            } else {
                zipBytes
            }

            backupRepository.writeBackup(uri, finalContent).getOrThrow()
        }
    }
}
