package com.iremindme.app.domain.backup

import kotlinx.serialization.Serializable

sealed interface DriveAuthState {
    data object Unconfigured : DriveAuthState
    data object SignedOut : DriveAuthState
    data class Expired(val accountLabel: String? = null) : DriveAuthState
    data class Authenticated(val accountLabel: String? = null) : DriveAuthState
}

@Serializable
data class DriveBackupManifest(
    val manifestVersion: Int = CURRENT_VERSION,
    val appVersionName: String,
    val createdAt: Long,
    val itemCount: Int,
    val attachmentCount: Int,
    val payloadSha256: String,
    val encryptedSizeBytes: Long
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

data class DriveBackupEntry(
    val remoteId: String,
    val fileName: String,
    val createdAt: Long,
    val sizeBytes: Long,
    val manifest: DriveBackupManifest? = null
)

interface DriveBackupClient {
    suspend fun checkAuthState(): DriveAuthState
    suspend fun uploadEncryptedBackup(
        fileName: String,
        encryptedPayload: ByteArray,
        manifest: DriveBackupManifest
    ): Result<DriveBackupEntry>
    suspend fun listBackups(): Result<List<DriveBackupEntry>>
    suspend fun downloadEncryptedBackup(remoteId: String): Result<ByteArray>
    suspend fun deleteBackup(remoteId: String): Result<Unit>
}

class OfflineUnconfiguredDriveBackupClient : DriveBackupClient {
    override suspend fun checkAuthState(): DriveAuthState = DriveAuthState.Unconfigured

    override suspend fun uploadEncryptedBackup(
        fileName: String,
        encryptedPayload: ByteArray,
        manifest: DriveBackupManifest
    ): Result<DriveBackupEntry> = Result.failure(
        IllegalStateException("Google Drive OAuth is not configured; app continues operating offline.")
    )

    override suspend fun listBackups(): Result<List<DriveBackupEntry>> = Result.success(emptyList())

    override suspend fun downloadEncryptedBackup(remoteId: String): Result<ByteArray> = Result.failure(
        IllegalStateException("Google Drive OAuth is not configured; app continues operating offline.")
    )

    override suspend fun deleteBackup(remoteId: String): Result<Unit> = Result.failure(
        IllegalStateException("Google Drive OAuth is not configured; app continues operating offline.")
    )
}
