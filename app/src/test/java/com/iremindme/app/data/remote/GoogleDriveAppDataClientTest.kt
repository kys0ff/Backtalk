package com.iremindme.app.data.remote

import com.iremindme.app.domain.backup.DriveAuthState
import com.iremindme.app.domain.backup.DriveBackupManifest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDriveAppDataClientTest {

    @Test
    fun `upload list download and delete interact cleanly with mock transport`() = runBlocking {
        var lastMethod = ""
        var lastUrl = ""
        val mockTransport = object : DriveHttpTransport {
            override suspend fun execute(
                method: String,
                url: String,
                bearerToken: String,
                contentType: String?,
                body: ByteArray?
            ): Pair<Int, ByteArray> {
                lastMethod = method
                lastUrl = url
                return when {
                    method == "POST" -> 200 to """{"id":"drive_1","name":"backup.irmb","size":"128"}""".toByteArray()
                    method == "GET" && url.contains("alt=media") -> 200 to byteArrayOf(1, 2, 3, 4)
                    method == "GET" -> 200 to """{"files":[{"id":"drive_1","name":"backup.irmb","size":"128","appProperties":{"payloadSha256":"abc","itemCount":"3"}}]}""".toByteArray()
                    method == "DELETE" -> 204 to ByteArray(0)
                    else -> 500 to ByteArray(0)
                }
            }
        }

        val client = GoogleDriveAppDataClient(
            tokenProvider = { "valid_oauth_token" },
            transport = mockTransport,
            accountLabelProvider = { "user@example.com" }
        )
        assertEquals(DriveAuthState.Authenticated("user@example.com"), client.checkAuthState())

        val manifest = DriveBackupManifest(
            appVersionName = "0.4.1",
            createdAt = 1_700_000_000_000L,
            itemCount = 3,
            attachmentCount = 1,
            payloadSha256 = "abc",
            encryptedSizeBytes = 4L
        )
        val uploaded = client.uploadEncryptedBackup("backup.irmb", byteArrayOf(1, 2, 3, 4), manifest).getOrThrow()
        assertEquals("drive_1", uploaded.remoteId)
        assertEquals("POST", lastMethod)

        val listed = client.listBackups().getOrThrow()
        assertEquals(1, listed.size)
        assertEquals("abc", listed.single().manifest?.payloadSha256)

        val downloaded = client.downloadEncryptedBackup("drive_1").getOrThrow()
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), downloaded)

        assertTrue(client.deleteBackup("drive_1").isSuccess)
        assertTrue(lastUrl.endsWith("/drive_1"))
    }

    @Test
    fun `missing or expired auth token returns graceful failure without crashing`() = runBlocking {
        val expiredTransport = object : DriveHttpTransport {
            override suspend fun execute(
                method: String,
                url: String,
                bearerToken: String,
                contentType: String?,
                body: ByteArray?
            ): Pair<Int, ByteArray> = 401 to "Unauthorized".toByteArray()
        }

        val signedOutClient = GoogleDriveAppDataClient(tokenProvider = { null })
        assertEquals(DriveAuthState.SignedOut, signedOutClient.checkAuthState())
        assertTrue(signedOutClient.listBackups().isFailure)

        val expiredClient = GoogleDriveAppDataClient(
            tokenProvider = { "expired" },
            transport = expiredTransport
        )
        val res = expiredClient.listBackups()
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("401") == true)
    }
}
