package com.iremindme.app.data.local.attachments

import android.content.Context
import android.util.Log
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AttachmentEncryptionState {
    data object Preparing : AttachmentEncryptionState
    data class Migrating(val completedFiles: Int, val totalFiles: Int) : AttachmentEncryptionState
    data object Ready : AttachmentEncryptionState
    data object Failed : AttachmentEncryptionState
}

class AttachmentEncryptionCoordinator(
    context: Context,
    private val fileStore: AttachmentFileStore
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val _state = MutableStateFlow<AttachmentEncryptionState>(AttachmentEncryptionState.Preparing)
    private var migrationJob: Job? = null

    val state: StateFlow<AttachmentEncryptionState> = _state.asStateFlow()

    fun start() {
        synchronized(lock) {
            if (_state.value == AttachmentEncryptionState.Ready || migrationJob?.isActive == true) return
            migrationJob = scope.launch {
                _state.value = AttachmentEncryptionState.Preparing
                try {
                    withContext(Dispatchers.IO) {
                        migrateManagedFiles()
                    }
                    _state.value = AttachmentEncryptionState.Ready
                } catch (exception: Exception) {
                    Log.e(TAG, "Managed attachment encryption failed", exception)
                    _state.value = AttachmentEncryptionState.Failed
                }
            }
        }
    }

    fun retry() {
        synchronized(lock) {
            if (_state.value != AttachmentEncryptionState.Failed) return
            _state.value = AttachmentEncryptionState.Preparing
        }
        start()
    }

    suspend fun awaitReady() {
        start()
        val result = state.first {
            it == AttachmentEncryptionState.Ready || it == AttachmentEncryptionState.Failed
        }
        if (result != AttachmentEncryptionState.Ready) {
            throw AttachmentEncryptionException("Encrypted attachment storage is unavailable.")
        }
    }

    private fun migrateManagedFiles() {
        val roots = managedRoots().filter { it.exists() }
        clearLegacyAccessCopies()
        roots.flatMap { root ->
            root.walkTopDown()
                .filter { it.isFile && it.name.startsWith(".") && it.name.endsWith(TEMP_ENCRYPTION_SUFFIX) }
                .toList()
        }.forEach { temporary ->
            if (!temporary.delete()) {
                throw AttachmentEncryptionException("Unable to remove an interrupted attachment copy.")
            }
        }
        val plaintextParts = roots
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "part" }.toList() }
        plaintextParts.forEach { part ->
            if (!part.delete()) {
                throw AttachmentEncryptionException("Unable to remove an interrupted attachment import.")
            }
        }

        val backupFiles = roots.flatMap { root ->
            root.walkTopDown()
                .filter { it.isFile && it.name.endsWith(PLAINTEXT_BACKUP_SUFFIX) }
                .toList()
        }
        backupFiles.forEach(fileStore::recoverInterruptedMigration)

        val attachments = roots.flatMap { root ->
            val canonicalRoot = root.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
            root.walkTopDown()
                .filter { file ->
                    if (!file.isFile || file.name.startsWith(".")) return@filter false
                    val canonicalPath = file.canonicalPath
                    canonicalPath.startsWith(canonicalRoot) &&
                        !file.name.endsWith(ENCRYPTING_SUFFIX) &&
                        !file.name.endsWith(PLAINTEXT_BACKUP_SUFFIX)
                }
                .toList()
        }.distinctBy { it.canonicalPath }

        if (attachments.isEmpty()) return
        _state.value = AttachmentEncryptionState.Migrating(0, attachments.size)
        attachments.forEachIndexed { index, file ->
            fileStore.migrateInPlace(file)
            _state.value = AttachmentEncryptionState.Migrating(index + 1, attachments.size)
        }
    }

    private fun managedRoots(): List<File> =
        MANAGED_FILE_ROOTS.map { File(appContext.filesDir, it) } +
            File(appContext.cacheDir, THUMBNAIL_CACHE_DIRECTORY)

    private fun clearLegacyAccessCopies() {
        val directory = File(appContext.cacheDir, LEGACY_ACCESS_CACHE_DIRECTORY)
        directory.listFiles().orEmpty().filter(File::isFile).forEach { file ->
            if (!file.delete()) {
                throw AttachmentEncryptionException("Unable to clear a temporary attachment access copy.")
            }
        }
    }

    private companion object {
        const val TAG = "AttachmentEncryption"
        const val PLAINTEXT_BACKUP_SUFFIX = ".iremindme-plaintext.bak"
        const val ENCRYPTING_SUFFIX = ".iremindme-encrypting"
        const val TEMP_ENCRYPTION_SUFFIX = ".encrypting"
        const val LEGACY_ACCESS_CACHE_DIRECTORY = "attachment_compat"
        const val THUMBNAIL_CACHE_DIRECTORY = "thumbnails"
        val MANAGED_FILE_ROOTS = listOf("attachments", "media", "voice")
    }
}
