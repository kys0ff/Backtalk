package com.iremindme.app.domain.backup

import com.iremindme.app.util.VaultCrypto
import java.security.MessageDigest

data class EncryptedBackupBundle(
    val encryptedPayload: ByteArray,
    val manifest: DriveBackupManifest
)

object EncryptedBackupManifestBuilder {

    fun createEncryptedBundle(
        plaintextPayload: ByteArray,
        password: CharArray,
        appVersionName: String,
        itemCount: Int,
        attachmentCount: Int,
        createdAt: Long = System.currentTimeMillis(),
        kdfIterations: Int = 210_000
    ): EncryptedBackupBundle {
        val encrypted = VaultCrypto.encrypt(plaintextPayload, password, iterations = kdfIterations)
        val manifest = DriveBackupManifest(
            manifestVersion = DriveBackupManifest.CURRENT_VERSION,
            appVersionName = appVersionName,
            createdAt = createdAt,
            itemCount = itemCount,
            attachmentCount = attachmentCount,
            payloadSha256 = sha256Hex(encrypted),
            encryptedSizeBytes = encrypted.size.toLong()
        )
        return EncryptedBackupBundle(encryptedPayload = encrypted, manifest = manifest)
    }

    fun verifyAndDecryptBundle(
        encryptedPayload: ByteArray,
        manifest: DriveBackupManifest,
        password: CharArray,
        kdfIterations: Int = 210_000
    ): Result<ByteArray> = runCatching {
        require(manifest.manifestVersion == DriveBackupManifest.CURRENT_VERSION) {
            "Unsupported backup manifest version: ${manifest.manifestVersion}"
        }
        require(encryptedPayload.size.toLong() == manifest.encryptedSizeBytes) {
            "Backup size mismatch: expected ${manifest.encryptedSizeBytes}, got ${encryptedPayload.size}"
        }
        val actualHash = sha256Hex(encryptedPayload)
        require(actualHash.equals(manifest.payloadSha256, ignoreCase = true)) {
            "Backup checksum mismatch; file may be corrupted"
        }
        VaultCrypto.decrypt(encryptedPayload, password, iterations = kdfIterations)
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
    }
}
