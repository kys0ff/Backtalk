package com.iremindme.app.domain.use_case

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.attachments.TestAttachmentEncryptionStore
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.MessageEntity
import com.iremindme.app.domain.model.BackupData
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.model.VaultBackupData
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.data.repository.AttachmentStorageRepositoryImpl
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class BackupUseCasesTest {

    private lateinit var context: Context
    private lateinit var database: MessagesDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var backupRepository: BackupRepository
    private lateinit var attachmentStorageRepository: AttachmentStorageRepository
    private lateinit var exportBackup: ExportBackup
    private lateinit var importBackup: ImportBackup

    private val testUri = Mockito.mock(Uri::class.java)

    private val testMessages = listOf(
        MessageEntity(id = MessageId(1), text = "Hello legacy", timestamp = 1000, repliedToId = null)
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .allowMainThreadQueries()
            .build()
        preferences = Mockito.mock(AppPreferences::class.java)
        backupRepository = Mockito.mock(BackupRepository::class.java)
        attachmentStorageRepository = Mockito.mock(AttachmentStorageRepository::class.java)

        exportBackup = ExportBackup(
            spaceDao = database.spaceDao(),
            informationItemDao = database.informationItemDao(),
            tagDao = database.tagDao(),
            itemTagDao = database.itemTagDao(),
            reminderPolicyDao = database.reminderPolicyDao(),
            reviewEventDao = database.reviewEventDao(),
            capturedMessageDao = database.capturedMessageDao(),
            preferences = preferences,
            backupRepository = backupRepository,
            attachmentStorageRepository = attachmentStorageRepository
        )
        importBackup = ImportBackup(
            context = context,
            database = database,
            spaceDao = database.spaceDao(),
            informationItemDao = database.informationItemDao(),
            noteContentDao = database.noteContentDao(),
            attachmentDao = database.attachmentDao(),
            tagDao = database.tagDao(),
            itemTagDao = database.itemTagDao(),
            reminderPolicyDao = database.reminderPolicyDao(),
            reviewEventDao = database.reviewEventDao(),
            capturedMessageDao = database.capturedMessageDao(),
            preferences = preferences,
            backupRepository = backupRepository,
            attachmentStorageRepository = attachmentStorageRepository
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exportBackupSerializesVaultDataCorrectly() = runTest {
        database.informationItemDao().upsertItem(
            InformationItemEntity(
                id = "item-1",
                spaceId = "inbox",
                itemType = ItemType.TEXT,
                previewText = "Hello vault",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )
        Mockito.`when`(preferences.getExportablePreferences())
            .thenReturn(mapOf(AppPreferences.KEY_THEME_MODE to "DARK"))
        Mockito.`when`(backupRepository.writeBackup(eq(testUri), any<ByteArray>()))
            .thenReturn(Result.success(Unit))

        val result = exportBackup(testUri, null)

        Assert.assertTrue(result.isSuccess)
        Mockito.verify(backupRepository).writeBackup(eq(testUri), any<ByteArray>())
    }

    @Test
    fun importLegacyBackupConvertsMessagesIntoVaultItems() = runTest {
        val backupData = BackupData(
            messages = testMessages,
            preferences = mapOf(AppPreferences.KEY_THEME_MODE to "DARK")
        )
        val json = Json.encodeToString(backupData)

        Mockito.`when`(backupRepository.readBackupBytes(testUri))
            .thenReturn(Result.success(json.toByteArray()))

        val result = importBackup(testUri, null, clearExisting = true)

        Assert.assertTrue(result.isSuccess)
        Assert.assertEquals(ImportBackup.ImportResult.SuccessWithWarning, result.getOrThrow())
        val items = database.informationItemDao().getAllItemsSync()
        Assert.assertEquals(1, items.size)
        Assert.assertEquals("legacy_1", items[0].id)
        Assert.assertEquals("Hello legacy", items[0].previewText)
    }

    @Test
    fun importVaultBackupKeepsExistingItemsWhenNotClearing() = runTest {
        database.informationItemDao().upsertItem(
            InformationItemEntity(
                id = "existing-1",
                spaceId = "inbox",
                itemType = ItemType.TEXT,
                previewText = "Existing item",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                createdAt = 500L,
                updatedAt = 500L
            )
        )
        val backupData = VaultBackupData(
            items = listOf(
                InformationItemEntity(
                    id = "imported-1",
                    spaceId = "inbox",
                    itemType = ItemType.TEXT,
                    previewText = "Imported item",
                    priority = ItemPriority.NORMAL,
                    status = ItemStatus.ACTIVE,
                    createdAt = 1000L,
                    updatedAt = 1000L
                )
            ),
            preferences = mapOf(AppPreferences.KEY_THEME_MODE to "DARK")
        )
        val json = Json.encodeToString(backupData)

        Mockito.`when`(backupRepository.readBackupBytes(testUri))
            .thenReturn(Result.success(json.toByteArray()))

        val result = importBackup(testUri, null, clearExisting = false)

        Assert.assertTrue(result.isSuccess)
        val ids = database.informationItemDao().getAllItemsSync().map { it.id }.toSet()
        Assert.assertEquals(setOf("existing-1", "imported-1"), ids)
    }

    @Test
    fun importBackupAcceptsArchivesWrittenByNewerVersions() = runTest {
        val backupData = VaultBackupData(
            items = listOf(
                InformationItemEntity(
                    id = "future-1",
                    spaceId = "inbox",
                    itemType = ItemType.TEXT,
                    previewText = "Future item",
                    priority = ItemPriority.NORMAL,
                    status = ItemStatus.ACTIVE,
                    createdAt = 2000L,
                    updatedAt = 2000L
                )
            ),
            preferences = mapOf(AppPreferences.KEY_THEME_MODE to "DARK")
        )
        val futureFormatJson = Json.encodeToString(backupData)
            .removeSuffix("}")
            .plus(""","futureSection":[1,2,3]}""")

        Mockito.`when`(backupRepository.readBackupBytes(testUri))
            .thenReturn(Result.success(futureFormatJson.toByteArray()))

        val result = importBackup(testUri, null, clearExisting = false)

        Assert.assertTrue(result.isSuccess)
        Assert.assertEquals(1, database.informationItemDao().getAllItemsSync().size)
    }

    @Test
    fun exportBackupWritesAttachmentContentFromTheStorageReader() = runTest {
        val item = InformationItemEntity(
            id = "attachment-export-item",
            spaceId = "inbox",
            itemType = ItemType.TEXT,
            previewText = "Attachment export",
            priority = ItemPriority.NORMAL,
            status = ItemStatus.ACTIVE,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        val placeholder = File(context.cacheDir, "encrypted-export.bin").apply {
            writeBytes("ciphertext".toByteArray())
        }
        val plaintext = "decrypted attachment bytes".toByteArray()
        database.informationItemDao().upsertItem(item)
        database.attachmentDao().upsertAttachment(
            AttachmentEntity(
                id = "attachment-export",
                itemId = item.id,
                kind = "FILE",
                localPath = placeholder.absolutePath,
                displayName = "export.bin",
                createdAt = 1000L
            )
        )
        Mockito.doAnswer { invocation ->
            invocation.getArgument<OutputStream>(1).write(plaintext)
            null
        }.`when`(attachmentStorageRepository)
            .copyDecryptedAttachmentTo(eq(placeholder.absolutePath), any())
        Mockito.`when`(preferences.getExportablePreferences()).thenReturn(emptyMap())
        Mockito.`when`(backupRepository.writeBackup(eq(testUri), any<ByteArray>()))
            .thenReturn(Result.success(Unit))

        try {
            val result = exportBackup(testUri, null)
            val backupCaptor = argumentCaptor<ByteArray>()
            Mockito.verify(backupRepository).writeBackup(eq(testUri), backupCaptor.capture())
            val archivedAttachment = ZipInputStream(ByteArrayInputStream(backupCaptor.firstValue)).use { zip ->
                var found: ByteArray? = null
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == "media/${placeholder.name}") {
                        found = zip.readBytes()
                    }
                    zip.closeEntry()
                }
                found
            }

            Assert.assertTrue(result.isSuccess)
            Assert.assertArrayEquals(plaintext, archivedAttachment)
        } finally {
            placeholder.delete()
        }
    }

    @Test
    fun importBackupStoresArchivedAttachmentThroughTheManagedStorageRepository() = runTest {
        val attachment = AttachmentEntity(
            id = "attachment-import",
            itemId = "attachment-import-item",
            kind = "FILE",
            localPath = "/old/device/backup.bin",
            displayName = "backup.bin",
            createdAt = 1000L
        )
        val backupData = VaultBackupData(
            items = listOf(
                InformationItemEntity(
                    id = attachment.itemId,
                    spaceId = "inbox",
                    itemType = ItemType.TEXT,
                    previewText = "Attachment import",
                    priority = ItemPriority.NORMAL,
                    status = ItemStatus.ACTIVE,
                    createdAt = 1000L,
                    updatedAt = 1000L
                )
            ),
            attachments = listOf(attachment)
        )
        val backupBytes = ByteArrayOutputStream().use { bytes ->
            ZipOutputStream(bytes).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("backup.json"))
                zip.write(Json.encodeToString(backupData).toByteArray())
                zip.closeEntry()
                zip.putNextEntry(java.util.zip.ZipEntry("media/backup.bin"))
                zip.write("restored attachment".toByteArray())
                zip.closeEntry()
            }
            bytes.toByteArray()
        }
        Mockito.`when`(backupRepository.readBackupBytes(testUri))
            .thenReturn(Result.success(backupBytes))
        val managedStorage = AttachmentStorageRepositoryImpl(
            context = context,
            attachmentDao = database.attachmentDao(),
            draftDao = database.draftDao(),
            preferences = preferences,
            fileStore = TestAttachmentEncryptionStore()
        )
        val importer = ImportBackup(
            context = context,
            database = database,
            spaceDao = database.spaceDao(),
            informationItemDao = database.informationItemDao(),
            noteContentDao = database.noteContentDao(),
            attachmentDao = database.attachmentDao(),
            tagDao = database.tagDao(),
            itemTagDao = database.itemTagDao(),
            reminderPolicyDao = database.reminderPolicyDao(),
            reviewEventDao = database.reviewEventDao(),
            capturedMessageDao = database.capturedMessageDao(),
            preferences = preferences,
            backupRepository = backupRepository,
            attachmentStorageRepository = managedStorage
        )

        val result = importer(testUri, null, clearExisting = true)
        val restored = database.attachmentDao().getAttachmentsForItemSync(attachment.itemId).single()
        val restoredFile = File(restored.localPath)

        try {
            Assert.assertTrue(result.isSuccess)
            Assert.assertTrue(restored.localPath.startsWith(File(context.filesDir, "attachments").absolutePath))
            Assert.assertArrayEquals("restored attachment".toByteArray(), restoredFile.readBytes())
        } finally {
            restoredFile.delete()
        }
    }
}
