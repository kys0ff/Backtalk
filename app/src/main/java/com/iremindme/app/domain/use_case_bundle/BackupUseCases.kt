package com.iremindme.app.domain.use_case_bundle

import android.net.Uri
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.domain.use_case.ExportBackup
import com.iremindme.app.domain.use_case.ImportBackup

/**
 * Bundle for backup-related use cases.
 */
data class BackupUseCases(
    private val backupRepository: BackupRepository,
    val exportBackup: ExportBackup,
    val importBackup: ImportBackup
) {
    suspend fun isEncrypted(uri: Uri): Result<Boolean> = backupRepository.isEncrypted(uri)
}
