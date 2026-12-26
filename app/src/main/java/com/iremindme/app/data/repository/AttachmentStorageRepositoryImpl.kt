package com.iremindme.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.iremindme.app.common.ImageCompressionLevel
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.AttachmentDao
import com.iremindme.app.data.local.dao.DraftDao
import com.iremindme.app.data.local.attachments.AttachmentEncryptionStore
import com.iremindme.app.domain.model.AttachmentImportResult
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.DraftAttachment
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.util.HashUtils
import com.iremindme.app.util.MediaUtils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLConnection
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class AttachmentStorageRepositoryImpl(
    private val context: Context,
    private val attachmentDao: AttachmentDao,
    private val draftDao: DraftDao,
    private val preferences: AppPreferences,
    private val fileStore: AttachmentEncryptionStore
) : AttachmentStorageRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val _importState = MutableStateFlow<AttachmentImportState>(AttachmentImportState.Idle)
    override val importState: StateFlow<AttachmentImportState> = _importState.asStateFlow()

    private val activeJob = AtomicReference<Job?>(null)

    private val attachmentsRoot: File
        get() = File(context.filesDir, "attachments").apply { mkdirs() }

    private val tempDir: File
        get() = File(attachmentsRoot, ".tmp").apply { mkdirs() }

    override suspend fun importUris(
        uris: List<Uri>,
        mimeTypeHint: String?
    ): Result<AttachmentImportResult> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            val emptyResult = AttachmentImportResult(emptyList(), reusedDuplicateCount = 0)
            _importState.value = AttachmentImportState.Completed(emptyResult)
            return@withContext Result.success(emptyResult)
        }

        val currentJob = currentCoroutineContext()[Job]
        activeJob.set(currentJob)

        val imported = mutableListOf<AttachmentModel>()
        val errors = mutableListOf<String>()
        var reusedDuplicateCount = 0
        var failedCount = 0

        try {
            uris.forEachIndexed { index, uri ->
                currentCoroutineContext().ensureActive()

                val metadata = queryUriMetadata(uri)
                val mimeType = resolveMimeType(uri, metadata.displayName, mimeTypeHint)
                val displayName = metadata.displayName
                    ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: fallbackNameForMime(mimeType)

                _importState.value = AttachmentImportState.InProgress(
                    currentIndex = index,
                    totalCount = uris.size,
                    currentFileName = displayName,
                    bytesCopied = 0L,
                    totalBytes = metadata.sizeBytes
                )

                val partFile = File(tempDir, "${UUID.randomUUID()}.part")
                try {
                    val inputStream = try {
                        context.contentResolver.openInputStream(uri)
                    } catch (se: SecurityException) {
                        throw IOException("Permission to read the selected file was revoked.", se)
                    }
                        ?: throw IOException("Unable to open selected file stream.")

                    inputStream.use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(COPY_BUFFER_BYTES)
                            var copied = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val bytesRead = input.read(buffer)
                                if (bytesRead == -1) break
                                output.write(buffer, 0, bytesRead)
                                copied += bytesRead
                                _importState.value = AttachmentImportState.InProgress(
                                    currentIndex = index,
                                    totalCount = uris.size,
                                    currentFileName = displayName,
                                    bytesCopied = copied,
                                    totalBytes = metadata.sizeBytes
                                )
                            }
                            output.flush()
                        }
                    }

                    currentCoroutineContext().ensureActive()
                    processImageIfNeeded(partFile, mimeType)

                    val plaintextSizeBytes = partFile.length()
                    val sha256 = HashUtils.calculateSha256(partFile.inputStream())
                    val existing = attachmentDao.findBySha256(sha256)
                    val existingFile = existing?.localPath?.let(::File)?.takeIf {
                        it.exists() && fileStore.calculatePlaintextSha256(it) == sha256
                    }
                    val kind = classifyAttachmentKind(mimeType, displayName)
                    val now = System.currentTimeMillis()

                    val finalPath: String
                    val finalSizeBytes: Long
                    if (existingFile != null) {
                        if (!partFile.delete()) throw IOException("Unable to remove the temporary attachment.")
                        reusedDuplicateCount++
                        finalPath = existingFile.absolutePath
                        finalSizeBytes = existing.sizeBytes ?: plaintextSizeBytes
                    } else {
                        val destDir = File(attachmentsRoot, subdirForKind(kind)).apply { mkdirs() }
                        val safeName = sanitizeDisplayName(displayName)
                        var destFile = File(destDir, "${sha256.take(16)}_$safeName")
                        if (destFile.exists()) {
                            if (fileStore.calculatePlaintextSha256(destFile) == sha256) {
                                if (!partFile.delete()) {
                                    throw IOException("Unable to remove the temporary attachment.")
                                }
                                reusedDuplicateCount++
                            } else {
                                destFile = File(destDir, "${sha256.take(16)}_${UUID.randomUUID()}_$safeName")
                                fileStore.encryptFile(partFile, destFile)
                            }
                        } else {
                            fileStore.encryptFile(partFile, destFile)
                        }
                        finalPath = destFile.absolutePath
                        finalSizeBytes = plaintextSizeBytes
                    }

                    imported += AttachmentModel(
                        id = UUID.randomUUID().toString(),
                        kind = kind,
                        localPath = finalPath,
                        mimeType = mimeType,
                        displayName = displayName,
                        sizeBytes = finalSizeBytes,
                        sha256 = sha256,
                        sortOrder = index,
                        createdAt = now
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    failedCount++
                    errors += e.message ?: "Failed to import file"
                } finally {
                    if (partFile.exists() && !partFile.delete()) {
                        throw IOException("Unable to remove the temporary attachment.")
                    }
                }
            }

            if (imported.isEmpty() && failedCount > 0) {
                val message = errors.firstOrNull() ?: "Failed to import attachment"
                _importState.value = AttachmentImportState.Error(message)
                return@withContext Result.failure(IOException(message))
            }

            val result = AttachmentImportResult(
                attachments = imported,
                reusedDuplicateCount = reusedDuplicateCount,
                failedCount = failedCount,
                errors = errors
            )
            _importState.value = AttachmentImportState.Completed(result)
            Result.success(result)
        } catch (ce: CancellationException) {
            _importState.value = AttachmentImportState.Cancelled
            throw ce
        } catch (t: Throwable) {
            val message = t.message ?: "Attachment import failed"
            _importState.value = AttachmentImportState.Error(message)
            Result.failure(t)
        } finally {
            activeJob.compareAndSet(currentJob, null)
        }
    }

    override suspend fun importVoiceRecording(
        tempFile: File,
        durationMs: Long,
        amplitudes: List<Float>
    ): Result<AttachmentModel> = withContext(Dispatchers.IO) {
        try {
            if (!tempFile.exists() || tempFile.length() == 0L) {
                return@withContext Result.failure(IOException("Recorded audio file is missing or empty"))
            }
            val sha256 = HashUtils.calculateSha256(tempFile.inputStream())
            val plaintextSizeBytes = tempFile.length()
            val existing = attachmentDao.findBySha256(sha256)
            val existingFile = existing?.localPath?.let(::File)?.takeIf {
                it.exists() && fileStore.calculatePlaintextSha256(it) == sha256
            }
            val now = System.currentTimeMillis()
            val finalFile: File
            val finalSizeBytes: Long
            if (existingFile != null) {
                if (!tempFile.delete()) throw IOException("Unable to remove the temporary voice recording.")
                finalFile = existingFile
                finalSizeBytes = existing.sizeBytes ?: plaintextSizeBytes
            } else {
                val voiceDir = File(attachmentsRoot, "voice").apply { mkdirs() }
                val safeName = sanitizeDisplayName(tempFile.name.ifBlank { "voice_$now.m4a" })
                var dest = File(voiceDir, "${sha256.take(16)}_$safeName")
                finalSizeBytes = plaintextSizeBytes
                if (dest.exists()) {
                    if (fileStore.calculatePlaintextSha256(dest) == sha256) {
                        if (!tempFile.delete()) throw IOException("Unable to remove the temporary voice recording.")
                    } else {
                        dest = File(voiceDir, "${sha256.take(16)}_${UUID.randomUUID()}_$safeName")
                        fileStore.encryptFile(tempFile, dest)
                        if (!tempFile.delete()) throw IOException("Unable to remove the temporary voice recording.")
                    }
                } else {
                    fileStore.encryptFile(tempFile, dest)
                    if (!tempFile.delete()) throw IOException("Unable to remove the temporary voice recording.")
                }
                finalFile = dest
            }
            Result.success(
                AttachmentModel(
                    id = UUID.randomUUID().toString(),
                    kind = AttachmentKind.VOICE,
                    localPath = finalFile.absolutePath,
                    mimeType = "audio/mp4",
                    displayName = finalFile.name,
                    sizeBytes = finalSizeBytes,
                    durationMs = durationMs,
                    waveform = amplitudes,
                    sha256 = sha256,
                    createdAt = now
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            if (tempFile.exists() && !tempFile.delete()) {
                throw IOException("Unable to remove the temporary voice recording.")
            }
        }
    }

    override fun cancelActiveImport() {
        activeJob.getAndSet(null)?.cancel()
        _importState.value = AttachmentImportState.Cancelled
    }

    override fun resetImportState() {
        _importState.value = AttachmentImportState.Idle
    }

    override suspend fun storeBackupAttachment(
        fileName: String,
        kind: String,
        content: InputStream
    ): String = withContext(Dispatchers.IO) {
        val partFile = File(tempDir, "${UUID.randomUUID()}.part")
        try {
            content.use { input ->
                FileOutputStream(partFile).use { output ->
                    input.copyTo(output, COPY_BUFFER_BYTES)
                    output.fd.sync()
                }
            }
            val sha256 = HashUtils.calculateSha256(partFile.inputStream())
            val existing = attachmentDao.findBySha256(sha256)
            val existingFile = existing?.localPath?.let(::File)?.takeIf {
                it.exists() && fileStore.calculatePlaintextSha256(it) == sha256
            }
            if (existingFile != null) return@withContext existingFile.absolutePath

            val destinationDirectory = File(attachmentsRoot, subdirForKind(kind)).apply { mkdirs() }
            val safeName = sanitizeDisplayName(fileName)
            var destination = File(destinationDirectory, "${sha256.take(16)}_$safeName")
            if (destination.exists()) {
                if (fileStore.calculatePlaintextSha256(destination) == sha256) {
                    return@withContext destination.absolutePath
                }
                destination = File(destinationDirectory, "${sha256.take(16)}_${UUID.randomUUID()}_$safeName")
            }
            fileStore.encryptFile(partFile, destination)
            destination.absolutePath
        } finally {
            if (partFile.exists() && !partFile.delete()) {
                throw IOException("Unable to remove a temporary backup attachment.")
            }
        }
    }

    override fun copyDecryptedAttachmentTo(localPath: String, output: OutputStream) {
        val file = File(localPath)
        if (!file.isFile) throw IOException("The attachment file no longer exists.")
        fileStore.copyPlaintextToOutput(file, output)
    }

    override suspend fun deleteManagedFileIfOrphaned(localPath: String) = withContext(Dispatchers.IO) {
        if (localPath.isBlank()) return@withContext
        val attachmentRefs = attachmentDao.getLocalPathUsageCount(localPath)
        if (attachmentRefs > 0) return@withContext

        val referencedInDrafts = draftDao.getAllDraftsSync().any { draft ->
            val raw = draft.attachmentsJson ?: return@any false
            runCatching {
                json.decodeFromString<List<DraftAttachment>>(raw)
                    .any { it.localPath == localPath }
            }.getOrDefault(false)
        }
        if (referencedInDrafts) return@withContext

        val file = File(localPath)
        if (!file.exists()) return@withContext
        val filesRootCanonical = runCatching { context.filesDir.canonicalPath }.getOrNull() ?: return@withContext
        val fileCanonical = runCatching { file.canonicalPath }.getOrNull() ?: return@withContext
        val rootPrefix = filesRootCanonical.trimEnd(File.separatorChar) + File.separatorChar
        if (!fileCanonical.startsWith(rootPrefix)) return@withContext
        file.delete()
    }

    private fun processImageIfNeeded(file: File, mimeType: String?) {
        val normalized = mimeType?.lowercase(Locale.ROOT) ?: return
        if (normalized == "image/gif" || normalized == "image/svg+xml") return
        if (normalized !in SUPPORTED_RASTER_IMAGE_MIMES) return

        if (preferences.removeImageMetadataEnabled) {
            MediaUtils.stripImageMetadata(file)
        }
        val compressionLevel = preferences.imageCompressionLevel
        if (compressionLevel != ImageCompressionLevel.ORIGINAL) {
            MediaUtils.compressImage(file, compressionLevel.quality, normalized)
        }
    }

    private fun queryUriMetadata(uri: Uri): UriMetadata {
        if (uri.scheme == "file") {
            val file = uri.path?.let(::File)
            return UriMetadata(
                displayName = file?.name,
                sizeBytes = file?.takeIf { it.exists() }?.length()
            )
        }
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use UriMetadata(null, null)
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    cursor.getString(nameIndex)
                } else {
                    null
                }
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    cursor.getLong(sizeIndex)
                } else {
                    null
                }
                UriMetadata(name, size)
            } ?: UriMetadata(null, null)
        }.getOrDefault(UriMetadata(null, null))
    }

    private fun resolveMimeType(
        uri: Uri,
        displayName: String?,
        mimeTypeHint: String?
    ): String? {
        val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!fromResolver.isNullOrBlank() && fromResolver != "*/*") {
            return fromResolver
        }
        val ext = displayName?.substringAfterLast('.', "")
            ?.takeIf { it.isNotBlank() && it != displayName }
            ?.lowercase(Locale.ROOT)
            ?: MimeTypeMap.getFileExtensionFromUrl(uri.toString())
                ?.takeIf { it.isNotBlank() }
                ?.lowercase(Locale.ROOT)
        if (!ext.isNullOrBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
            URLConnection.guessContentTypeFromName("file.$ext")?.let { return it }
        }
        return mimeTypeHint?.takeIf { it.isNotBlank() && it != "*/*" }
    }

    private fun classifyAttachmentKind(mimeType: String?, displayName: String?): String {
        val normalized = mimeType?.lowercase(Locale.ROOT).orEmpty()
        val ext = displayName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
        return when {
            normalized.startsWith("image/") || ext in IMAGE_EXTENSIONS -> AttachmentKind.IMAGE
            normalized.startsWith("video/") || ext in VIDEO_EXTENSIONS -> AttachmentKind.VIDEO
            normalized.startsWith("audio/") || ext in AUDIO_EXTENSIONS -> AttachmentKind.AUDIO
            normalized == "application/pdf" || ext == "pdf" -> AttachmentKind.PDF
            normalized in DOCUMENT_MIMES ||
                normalized.startsWith("text/") ||
                ext in DOCUMENT_EXTENSIONS -> AttachmentKind.DOCUMENT
            else -> AttachmentKind.FILE
        }
    }

    private fun subdirForKind(kind: String): String = when (kind) {
        AttachmentKind.IMAGE -> "images"
        AttachmentKind.VIDEO -> "videos"
        AttachmentKind.AUDIO -> "audio"
        AttachmentKind.VOICE -> "voice"
        AttachmentKind.PDF, AttachmentKind.DOCUMENT -> "documents"
        else -> "files"
    }

    private fun fallbackNameForMime(mimeType: String?): String {
        val ext = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        return if (!ext.isNullOrBlank()) {
            "attachment_${System.currentTimeMillis()}.$ext"
        } else {
            "attachment_${System.currentTimeMillis()}"
        }
    }

    private fun sanitizeDisplayName(rawName: String): String {
        val cleaned = rawName.replace(INVALID_FILENAME_CHARS, "_").trim()
        return cleaned.ifBlank { "file" }.take(80)
    }

    private data class UriMetadata(
        val displayName: String?,
        val sizeBytes: Long?
    )

    companion object {
        private const val COPY_BUFFER_BYTES = 16 * 1024
        private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\s]+""")
        private val SUPPORTED_RASTER_IMAGE_MIMES = setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp"
        )
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "svg")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "webm", "avi", "3gp")
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "ogg", "aac", "flac", "opus")
        private val DOCUMENT_EXTENSIONS = setOf(
            "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "md", "csv", "rtf", "json"
        )
        private val DOCUMENT_MIMES = setOf(
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.text",
            "application/rtf",
            "application/json"
        )
    }
}
