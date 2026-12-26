package com.iremindme.app.domain.repository

import android.net.Uri
import com.iremindme.app.domain.model.AttachmentImportResult
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentModel
import java.io.File
import java.io.OutputStream
import java.io.InputStream
import kotlinx.coroutines.flow.StateFlow

interface AttachmentStorageRepository {
    val importState: StateFlow<AttachmentImportState>

    suspend fun importUris(
        uris: List<Uri>,
        mimeTypeHint: String? = null
    ): Result<AttachmentImportResult>

    suspend fun importVoiceRecording(
        tempFile: File,
        durationMs: Long,
        amplitudes: List<Float>
    ): Result<AttachmentModel>

    suspend fun storeBackupAttachment(
        fileName: String,
        kind: String,
        content: InputStream
    ): String

    fun copyDecryptedAttachmentTo(
        localPath: String,
        output: OutputStream
    )

    fun cancelActiveImport()

    fun resetImportState()

    suspend fun deleteManagedFileIfOrphaned(localPath: String)
}
