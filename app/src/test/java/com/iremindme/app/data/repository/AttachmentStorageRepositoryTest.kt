package com.iremindme.app.data.repository

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.common.ImageCompressionLevel
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.DraftEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.DraftAttachment
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.repository.MessagesRepository
import com.iremindme.app.util.HashUtils
import com.iremindme.app.util.MediaUtils
import io.mockk.coEvery
import io.mockk.mockk
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AttachmentStorageRepositoryTest {

    private lateinit var context: Application
    private lateinit var database: MessagesDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var messagesRepository: MessagesRepository
    private lateinit var repository: AttachmentStorageRepositoryImpl
    private lateinit var tempSourceDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
        preferences = AppPreferences(context)
        database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .allowMainThreadQueries()
            .build()
        messagesRepository = mockk(relaxed = true)
        coEvery { messagesRepository.isPathReferenced(any()) } returns false

        repository = AttachmentStorageRepositoryImpl(
            context = context,
            attachmentDao = database.attachmentDao(),
            draftDao = database.draftDao(),
            messagesRepository = messagesRepository,
            preferences = preferences
        )
        tempSourceDir = File(context.cacheDir, "attachment_test_src_${System.nanoTime()}").apply { mkdirs() }
        File(context.filesDir, "attachments").deleteRecursively()
    }

    @After
    fun tearDown() {
        database.close()
        File(context.filesDir, "attachments").deleteRecursively()
        tempSourceDir.deleteRecursively()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
    }

    @Test
    fun `importUris streams files into managed attachments directory and reports progress`() = runTest {
        val payload = ByteArray(48 * 1024) { index -> (index % 251).toByte() }
        val uri = Uri.parse("content://com.iremindme.app.teststream/report.pdf")
        val observedStates = Collections.synchronizedList(mutableListOf<AttachmentImportState>())
        val backingStream = ByteArrayInputStream(payload)
        val instrumentedStream = object : InputStream() {
            override fun read(): Int = backingStream.read()

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                observedStates += repository.importState.value
                return backingStream.read(b, off, len)
            }
        }
        Shadows.shadowOf(context.contentResolver).registerInputStream(uri, instrumentedStream)

        val result = repository.importUris(listOf(uri), mimeTypeHint = "application/pdf").getOrThrow()

        assertEquals(1, result.attachments.size)
        assertEquals(0, result.reusedDuplicateCount)
        assertEquals(0, result.failedCount)

        val imported = result.attachments.single()
        assertEquals(AttachmentKind.PDF, imported.kind)
        val managedRoot = File(context.filesDir, "attachments/documents").canonicalPath
        val managedFile = File(imported.localPath)
        assertTrue(managedFile.exists())
        assertTrue(managedFile.canonicalPath.startsWith(managedRoot))
        assertArrayEquals(payload, managedFile.readBytes())
        assertEquals(HashUtils.calculateSha256(ByteArrayInputStream(payload)), imported.sha256)

        val progressStates = observedStates.filterIsInstance<AttachmentImportState.InProgress>()
        assertTrue("Expected InProgress updates during streaming", progressStates.isNotEmpty())
        assertTrue(progressStates.any { it.bytesCopied > 0L && it.currentFileName == "report.pdf" })
        assertTrue(repository.importState.value is AttachmentImportState.Completed)

        val tmpFiles = File(context.filesDir, "attachments/.tmp").listFiles().orEmpty()
        assertTrue(tmpFiles.none { it.name.endsWith(".part") })

        repository.resetImportState()
        assertEquals(AttachmentImportState.Idle, repository.importState.value)
    }

    @Test
    fun `cancelActiveImport cleans partial temp files and propagates CancellationException`() = runBlocking {
        val uri = Uri.parse("content://com.iremindme.app.testcancel/large.bin")
        val firstChunkWritten = CountDownLatch(1)
        val allowReadToUnblock = CountDownLatch(1)
        var readCalls = 0
        val cancellableStream = object : InputStream() {
            override fun read(): Int = -1

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                readCalls++
                if (readCalls == 1) {
                    val count = minOf(len, 16 * 1024)
                    java.util.Arrays.fill(b, off, off + count, 0x2A.toByte())
                    return count
                }
                firstChunkWritten.countDown()
                allowReadToUnblock.await(5, TimeUnit.SECONDS)
                return 0
            }
        }
        Shadows.shadowOf(context.contentResolver).registerInputStream(uri, cancellableStream)

        val importDeferred = async(Dispatchers.Default) {
            repository.importUris(listOf(uri), mimeTypeHint = "application/octet-stream")
        }

        assertTrue("Timed out waiting for first chunk write", firstChunkWritten.await(5, TimeUnit.SECONDS))
        val tmpDir = File(context.filesDir, "attachments/.tmp")
        assertTrue(
            "Expected active .part file before cancellation",
            tmpDir.listFiles().orEmpty().any { it.name.endsWith(".part") }
        )

        repository.cancelActiveImport()
        allowReadToUnblock.countDown()

        try {
            importDeferred.await()
            fail("Expected CancellationException to be propagated")
        } catch (_: CancellationException) {
            // expected
        }

        assertEquals(AttachmentImportState.Cancelled, repository.importState.value)
        val remainingParts = tmpDir.listFiles().orEmpty().filter { it.name.endsWith(".part") }
        assertTrue("All .part files must be deleted after cancellation", remainingParts.isEmpty())
    }

    @Test
    fun `importUris handles SecurityException and missing URIs gracefully without crashing`() = runTest {
        val authority = "com.iremindme.app.revokedprovider"
        val revokedProvider = object : ContentProvider() {
            override fun onCreate(): Boolean = true
            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): Cursor? = null

            override fun getType(uri: Uri): String = "application/pdf"
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun update(
                uri: Uri,
                values: ContentValues?,
                selection: String?,
                selectionArgs: Array<out String>?
            ): Int = 0

            override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
                throw SecurityException("URI grant expired")
            }
        }
        ShadowContentResolver.registerProviderInternal(authority, revokedProvider)

        val revokedUri = Uri.parse("content://$authority/secret.pdf")
        val revokedResult = repository.importUris(listOf(revokedUri))
        assertTrue(revokedResult.isFailure)
        assertTrue(
            revokedResult.exceptionOrNull()?.message?.contains("revoked", ignoreCase = true) == true
        )
        assertTrue(repository.importState.value is AttachmentImportState.Error)

        val missingUri = Uri.fromFile(File(tempSourceDir, "does_not_exist.txt"))
        val missingResult = repository.importUris(listOf(missingUri))
        assertTrue(missingResult.isFailure)
        assertTrue(repository.importState.value is AttachmentImportState.Error)

        // Partial success when one URI is valid and another fails
        val validFile = File(tempSourceDir, "valid.txt").apply { writeText("ok") }
        val partialResult = repository.importUris(
            listOf(Uri.fromFile(validFile), missingUri)
        ).getOrThrow()
        assertEquals(1, partialResult.attachments.size)
        assertEquals(1, partialResult.failedCount)
        assertEquals(1, partialResult.errors.size)
    }

    @Test
    fun `importUris deduplicates identical content by SHA-256 and increments reusedDuplicateCount`() = runTest {
        val sharedContent = "Identical attachment bytes for SHA-256 dedup".toByteArray()
        val firstSource = File(tempSourceDir, "first_copy.txt").apply { writeBytes(sharedContent) }
        val secondSource = File(tempSourceDir, "second_copy.txt").apply { writeBytes(sharedContent) }

        val firstImport = repository.importUris(listOf(Uri.fromFile(firstSource))).getOrThrow()
        val firstAtt = firstImport.attachments.single()
        assertEquals(0, firstImport.reusedDuplicateCount)

        // Persist attachment row in Room so findBySha256 detects it
        val now = System.currentTimeMillis()
        database.informationItemDao().upsertItem(
            InformationItemEntity(
                id = "item_dedup",
                spaceId = "inbox",
                itemType = ItemType.DOCUMENT,
                previewText = "first_copy.txt",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                createdAt = now,
                updatedAt = now
            )
        )
        database.attachmentDao().upsertAttachment(
            AttachmentEntity(
                id = firstAtt.id,
                itemId = "item_dedup",
                kind = firstAtt.kind,
                localPath = firstAtt.localPath,
                mimeType = firstAtt.mimeType,
                displayName = firstAtt.displayName,
                sizeBytes = firstAtt.sizeBytes,
                sha256 = firstAtt.sha256,
                sortOrder = 0,
                createdAt = now
            )
        )

        val secondImport = repository.importUris(listOf(Uri.fromFile(secondSource))).getOrThrow()
        assertEquals(1, secondImport.reusedDuplicateCount)
        assertEquals(1, secondImport.attachments.size)
        val reused = secondImport.attachments.single()
        assertEquals(firstAtt.localPath, reused.localPath)
        assertEquals(firstAtt.sha256, reused.sha256)
    }

    @Test
    fun `deleteManagedFileIfOrphaned respects AttachmentDao, DraftDao, and MessagesRepository references`() = runTest {
        val attachmentsDir = File(context.filesDir, "attachments/files").apply { mkdirs() }
        val itemReferencedFile = File(attachmentsDir, "in_item.bin").apply { writeText("item") }
        val draftReferencedFile = File(attachmentsDir, "in_draft.bin").apply { writeText("draft") }
        val legacyReferencedFile = File(attachmentsDir, "in_legacy.bin").apply { writeText("legacy") }
        val orphanFile = File(attachmentsDir, "orphan.bin").apply { writeText("orphan") }
        val outsideFilesDir = File(tempSourceDir, "external.bin").apply { writeText("external") }

        val now = System.currentTimeMillis()
        database.informationItemDao().upsertItem(
            InformationItemEntity(
                id = "item_ref",
                spaceId = "inbox",
                itemType = ItemType.FILE,
                previewText = "in_item.bin",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                createdAt = now,
                updatedAt = now
            )
        )
        database.attachmentDao().upsertAttachment(
            AttachmentEntity(
                id = "att_ref",
                itemId = "item_ref",
                kind = AttachmentKind.FILE,
                localPath = itemReferencedFile.absolutePath,
                createdAt = now
            )
        )
        database.draftDao().upsertDraft(
            DraftEntity(
                id = "draft_ref",
                spaceId = "inbox",
                bodyText = "",
                attachmentsJson = Json.encodeToString(
                    listOf(
                        DraftAttachment(
                            id = "d_att",
                            kind = AttachmentKind.FILE,
                            localPath = draftReferencedFile.absolutePath
                        )
                    )
                ),
                updatedAt = now
            )
        )
        coEvery { messagesRepository.isPathReferenced(legacyReferencedFile.absolutePath) } returns true

        repository.deleteManagedFileIfOrphaned(itemReferencedFile.absolutePath)
        repository.deleteManagedFileIfOrphaned(draftReferencedFile.absolutePath)
        repository.deleteManagedFileIfOrphaned(legacyReferencedFile.absolutePath)
        repository.deleteManagedFileIfOrphaned(orphanFile.absolutePath)
        repository.deleteManagedFileIfOrphaned(outsideFilesDir.absolutePath)

        assertTrue(itemReferencedFile.exists())
        assertTrue(draftReferencedFile.exists())
        assertTrue(legacyReferencedFile.exists())
        assertFalse("Unreferenced managed file must be deleted", orphanFile.exists())
        assertTrue("Files outside filesDir must never be deleted", outsideFilesDir.exists())
    }

    @Test
    fun `MediaUtils compressImage only re-encodes JPEG and leaves PNG, GIF, and SVG untouched`() = runTest {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val jpegFile = File(tempSourceDir, "photo.jpg")
        FileOutputStream(jpegFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }

        val pngFile = File(tempSourceDir, "diagram.png")
        FileOutputStream(pngFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val originalPngBytes = pngFile.readBytes()

        val gifBytes = "GIF89a\u0001\u0000\u0001\u0000\u0000\u0000\u0000;".toByteArray()
        val gifFile = File(tempSourceDir, "anim.gif").apply { writeBytes(gifBytes) }

        val svgBytes = "<svg xmlns=\"http://www.w3.org/2000/svg\"><circle r=\"4\"/></svg>".toByteArray()
        val svgFile = File(tempSourceDir, "vector.svg").apply { writeBytes(svgBytes) }

        MediaUtils.compressImage(pngFile, quality = 40, mimeType = "image/png")
        MediaUtils.compressImage(pngFile, quality = 40, mimeType = null)
        MediaUtils.compressImage(gifFile, quality = 40, mimeType = "image/gif")
        MediaUtils.compressImage(svgFile, quality = 40, mimeType = "image/svg+xml")

        assertArrayEquals(originalPngBytes, pngFile.readBytes())
        assertArrayEquals(gifBytes, gifFile.readBytes())
        assertArrayEquals(svgBytes, svgFile.readBytes())

        MediaUtils.compressImage(jpegFile, quality = 40, mimeType = "image/jpeg")
        val jpegBytes = jpegFile.readBytes()
        assertTrue(jpegBytes.size >= 2)
        assertEquals(0xFF.toByte(), jpegBytes[0])
        assertEquals(0xD8.toByte(), jpegBytes[1])
        assertNotNull(BitmapFactory.decodeFile(jpegFile.absolutePath))

        // Importing PNG with compression enabled must still preserve exact original PNG bytes
        preferences.imageCompressionLevel = ImageCompressionLevel.LOW
        val importedPng = repository.importUris(
            listOf(Uri.fromFile(pngFile)),
            mimeTypeHint = "image/png"
        ).getOrThrow().attachments.single()
        assertArrayEquals(originalPngBytes, File(importedPng.localPath).readBytes())
    }
}
