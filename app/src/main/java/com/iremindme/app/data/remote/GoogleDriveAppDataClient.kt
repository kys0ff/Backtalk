package com.iremindme.app.data.remote

import com.iremindme.app.domain.backup.DriveAuthState
import com.iremindme.app.domain.backup.DriveBackupClient
import com.iremindme.app.domain.backup.DriveBackupEntry
import com.iremindme.app.domain.backup.DriveBackupManifest
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Provides an optional short-lived OAuth access token obtained at runtime by the user's
 * Google Sign-In / AppAuth flow. Never stores or embeds client secrets.
 */
fun interface DriveAccessTokenProvider {
    suspend fun getAccessToken(): String?
}

/**
 * Optional transport abstraction enabling deterministic offline testing alongside live
 * [HttpURLConnection] calls to Google Drive API v3 `appDataFolder`.
 */
interface DriveHttpTransport {
    suspend fun execute(
        method: String,
        url: String,
        bearerToken: String,
        contentType: String? = null,
        body: ByteArray? = null
    ): Pair<Int, ByteArray>
}

class HttpUrlConnectionDriveTransport : DriveHttpTransport {
    override suspend fun execute(
        method: String,
        url: String,
        bearerToken: String,
        contentType: String?,
        body: ByteArray?
    ): Pair<Int, ByteArray> = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $bearerToken")
            if (contentType != null) setRequestProperty("Content-Type", contentType)
            if (body != null) {
                doOutput = true
                setFixedLengthStreamingMode(body.size)
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            code to bytes
        } finally {
            conn.disconnect()
        }
    }
}

@Serializable
private data class DriveFileMetadataRequest(
    val name: String,
    val parents: List<String> = listOf("appDataFolder"),
    val appProperties: Map<String, String> = emptyMap()
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveRemoteFileDto> = emptyList()
)

@Serializable
private data class DriveRemoteFileDto(
    val id: String,
    val name: String = "",
    val size: String? = null,
    val createdTime: String? = null,
    val appProperties: Map<String, String>? = null
)

/**
 * Live Google Drive `appDataFolder` client operating with least-privilege OAuth tokens
 * supplied at runtime, falling back gracefully when offline or unauthenticated.
 */
class GoogleDriveAppDataClient(
    private val tokenProvider: DriveAccessTokenProvider,
    private val transport: DriveHttpTransport = HttpUrlConnectionDriveTransport(),
    private val accountLabelProvider: () -> String? = { null }
) : DriveBackupClient {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun checkAuthState(): DriveAuthState {
        val token = runCatching { tokenProvider.getAccessToken() }.getOrNull()
        return if (token.isNullOrBlank()) {
            DriveAuthState.SignedOut
        } else {
            DriveAuthState.Authenticated(accountLabelProvider())
        }
    }

    override suspend fun uploadEncryptedBackup(
        fileName: String,
        encryptedPayload: ByteArray,
        manifest: DriveBackupManifest
    ): Result<DriveBackupEntry> = runCatching {
        val token = requireToken()
        val boundary = "iremindme_${System.currentTimeMillis()}"
        val metadataJson = json.encodeToString(
            DriveFileMetadataRequest(
                name = fileName,
                parents = listOf("appDataFolder"),
                appProperties = mapOf(
                    "manifestVersion" to manifest.manifestVersion.toString(),
                    "payloadSha256" to manifest.payloadSha256,
                    "itemCount" to manifest.itemCount.toString(),
                    "attachmentCount" to manifest.attachmentCount.toString(),
                    "appVersionName" to manifest.appVersionName
                )
            )
        )

        val bodyStream = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray())
            write(metadataJson.toByteArray(Charsets.UTF_8))
            write("\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
            write(encryptedPayload)
            write("\r\n--$boundary--\r\n".toByteArray())
        }

        val (code, resp) = transport.execute(
            method = "POST",
            url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,size,appProperties",
            bearerToken = token,
            contentType = "multipart/related; boundary=$boundary",
            body = bodyStream.toByteArray()
        )
        ensureSuccess(code, resp)
        val created = json.decodeFromString<DriveRemoteFileDto>(resp.decodeToString())
        DriveBackupEntry(
            remoteId = created.id,
            fileName = created.name.ifBlank { fileName },
            createdAt = manifest.createdAt,
            sizeBytes = created.size?.toLongOrNull() ?: encryptedPayload.size.toLong(),
            manifest = manifest
        )
    }

    override suspend fun listBackups(): Result<List<DriveBackupEntry>> = runCatching {
        val token = requireToken()
        val url = "https://www.googleapis.com/drive/v3/files" +
            "?spaces=appDataFolder&orderBy=createdTime%20desc" +
            "&fields=files(id,name,size,createdTime,appProperties)"
        val (code, resp) = transport.execute("GET", url, token)
        ensureSuccess(code, resp)
        val parsed = json.decodeFromString<DriveFileListResponse>(resp.decodeToString())
        parsed.files.map { dto ->
            val props = dto.appProperties.orEmpty()
            val manifest = props["payloadSha256"]?.let { sha ->
                DriveBackupManifest(
                    manifestVersion = props["manifestVersion"]?.toIntOrNull() ?: 1,
                    appVersionName = props["appVersionName"].orEmpty(),
                    createdAt = 0L,
                    itemCount = props["itemCount"]?.toIntOrNull() ?: 0,
                    attachmentCount = props["attachmentCount"]?.toIntOrNull() ?: 0,
                    payloadSha256 = sha,
                    encryptedSizeBytes = dto.size?.toLongOrNull() ?: 0L
                )
            }
            DriveBackupEntry(
                remoteId = dto.id,
                fileName = dto.name,
                createdAt = 0L,
                sizeBytes = dto.size?.toLongOrNull() ?: 0L,
                manifest = manifest
            )
        }
    }

    override suspend fun downloadEncryptedBackup(remoteId: String): Result<ByteArray> = runCatching {
        val token = requireToken()
        val (code, resp) = transport.execute(
            method = "GET",
            url = "https://www.googleapis.com/drive/v3/files/$remoteId?alt=media",
            bearerToken = token
        )
        ensureSuccess(code, resp)
        resp
    }

    override suspend fun deleteBackup(remoteId: String): Result<Unit> = runCatching {
        val token = requireToken()
        val (code, resp) = transport.execute(
            method = "DELETE",
            url = "https://www.googleapis.com/drive/v3/files/$remoteId",
            bearerToken = token
        )
        ensureSuccess(code, resp)
    }

    private suspend fun requireToken(): String {
        val token = tokenProvider.getAccessToken()
        require(!token.isNullOrBlank()) { "Google Drive authentication required or expired" }
        return token
    }

    private fun ensureSuccess(code: Int, responseBody: ByteArray) {
        if (code == 401 || code == 403) {
            throw IllegalStateException("Google Drive authorization expired ($code)")
        }
        if (code !in 200..299) {
            val detail = responseBody.decodeToString().take(200)
            throw IllegalStateException("Google Drive API error ($code): $detail")
        }
    }
}
