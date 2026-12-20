package com.iremindme.app.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.BackupManifestEntity
import com.iremindme.app.data.local.entity.DraftEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ReviewEventEntity
import com.iremindme.app.data.local.entity.SpaceEntity
import com.iremindme.app.data.local.entity.SyncStateEntity
import com.iremindme.app.data.local.entity.TagEntity
import com.iremindme.app.data.local.migrations.MIGRATION_8_9
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class Migration8To9EdgeCasesTest {

    private companion object {
        const val TEST_DB_EDGE = "migration-8-to-9-edge.db"
        const val TEST_DB_EMPTY = "migration-8-to-9-empty.db"
        const val TEST_DB_STRESS = "migration-8-to-9-stress.db"
    }

    private val windowsSafeOpenHelperFactory = SupportSQLiteOpenHelper.Factory { config ->
        val delegate = FrameworkSQLiteOpenHelperFactory().create(config)
        val resolvedPath = config.name?.let { name ->
            config.context.getDatabasePath(name).path
        }
        object : SupportSQLiteOpenHelper by delegate {
            override val databaseName: String?
                get() = resolvedPath ?: delegate.databaseName
        }
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MessagesDatabase::class.java,
        emptyList(),
        windowsSafeOpenHelperFactory
    )

    private var openV9Db: MessagesDatabase? = null

    @After
    fun tearDown() {
        openV9Db?.close()
        openV9Db = null
    }

    @Test
    fun `migrate8To9 handles corrupted mediaPaths, mixed voice plus media, whitespace editedText, null reminder trigger, colliding IDs, and long previews`() {
        val longText = "word ".repeat(50).trim() // 249 chars, 50 words

        helper.createDatabase(TEST_DB_EDGE, 8).apply {
            // 1. Corrupted JSON in mediaPaths with null mediaPath -> safe TEXT fallback, 0 attachments
            insertV8Message(
                id = 1L,
                text = "Corrupt json alone",
                timestamp = 1_000L,
                mediaPath = null,
                mediaPaths = "{bad json"
            )
            // 2. Corrupted JSON in mediaPaths with valid mediaPath -> mediaPath preserved
            insertV8Message(
                id = 2L,
                text = "Corrupt json with fallback",
                timestamp = 1_100L,
                mediaPath = "/files/fallback.jpg",
                mediaPaths = "[123]"
            )
            // 3. Message with BOTH voicePath and mediaPaths -> VOICE itemType, both attachments kept
            insertV8Message(
                id = 3L,
                text = "   ",
                timestamp = 1_200L,
                voicePath = "/files/voice_3.m4a",
                voiceDuration = 2_500L,
                waveformData = "[0.2,0.8]",
                mediaPath = "/files/photo_3.jpg",
                mediaPaths = """["/files/photo_3.jpg","/files/photo_3b.jpg"]""",
                mediaType = "image/jpeg"
            )
            // 4. Whitespace-only editedText -> falls back to original text and extracts its hashtags
            insertV8Message(
                id = 4L,
                text = "Original #Alpha, #ALPHA! (#Beta)",
                timestamp = 1_300L,
                editedText = "   \t\n ",
                editedAt = 1_400L
            )
            // 5. Delivered reminder with null scheduledTimestamp and colliding numeric id=5
            insertV8Message(
                id = 5L,
                text = "Reminder without scheduledTimestamp #alpha",
                timestamp = 1_500L,
                isReminder = 1,
                scheduledTimestamp = null
            )
            // 6. Long text (>200 chars) truncated in previewText but full in note_contents
            insertV8Message(
                id = 6L,
                text = longText,
                timestamp = 1_600L
            )
            // 7. Scheduled message with same numeric id=5 as message id=5
            insertV8ScheduledMessage(
                id = 5L,
                text = "Scheduled colliding numeric id #Beta",
                creationTimestamp = 1_700L,
                scheduledTimestamp = 9_000L,
                repliedToId = 4L
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB_EDGE, 9, true, MIGRATION_8_9)

        db.query("PRAGMA foreign_key_check").use { c ->
            assertFalse("Expected zero foreign key violations", c.moveToNext())
        }

        // Corrupted JSON alone
        db.query("SELECT `itemType`, `previewText` FROM `information_items` WHERE `id` = 'msg_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("TEXT", c.getString(0))
            assertEquals("Corrupt json alone", c.getString(1))
        }
        db.query("SELECT COUNT(*) FROM `attachments` WHERE `itemId` = 'msg_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }

        // Corrupted JSON with valid mediaPath
        db.query("SELECT `itemType` FROM `information_items` WHERE `id` = 'msg_2'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("IMAGE", c.getString(0))
        }
        db.query("SELECT `id`, `localPath` FROM `attachments` WHERE `itemId` = 'msg_2'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("att_msg_2_0", c.getString(0))
            assertEquals("/files/fallback.jpg", c.getString(1))
            assertFalse(c.moveToNext())
        }

        // Combined voicePath + mediaPaths
        db.query("SELECT `itemType`, `previewText` FROM `information_items` WHERE `id` = 'msg_3'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("VOICE", c.getString(0))
            assertEquals("Voice message", c.getString(1))
        }
        db.query("SELECT `id`, `kind`, `localPath` FROM `attachments` WHERE `itemId` = 'msg_3' ORDER BY `id` ASC").use { c ->
            val attachments = mutableListOf<Triple<String, String, String>>()
            while (c.moveToNext()) {
                attachments.add(Triple(c.getString(0), c.getString(1), c.getString(2)))
            }
            assertEquals(
                listOf(
                    Triple("att_msg_3_0", "IMAGE", "/files/photo_3.jpg"),
                    Triple("att_msg_3_1", "IMAGE", "/files/photo_3b.jpg"),
                    Triple("att_voice_msg_3", "VOICE", "/files/voice_3.m4a")
                ),
                attachments
            )
        }

        // Whitespace-only editedText falls back to original text
        db.query("SELECT `previewText`, `updatedAt`, `editedAt` FROM `information_items` WHERE `id` = 'msg_4'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Original #Alpha, #ALPHA! (#Beta)", c.getString(0))
            assertEquals(1_400L, c.getLong(1))
            assertEquals(1_400L, c.getLong(2))
        }
        db.query("SELECT `bodyMarkdown`, `wordCount` FROM `note_contents` WHERE `itemId` = 'msg_4'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Original #Alpha, #ALPHA! (#Beta)", c.getString(0))
            assertEquals(4, c.getInt(1))
        }
        db.query("SELECT `tagId` FROM `item_tags` WHERE `itemId` = 'msg_4' ORDER BY `tagId` ASC").use { c ->
            val tagIds = mutableListOf<String>()
            while (c.moveToNext()) {
                tagIds.add(c.getString(0))
            }
            assertEquals(listOf("tag_alpha", "tag_beta"), tagIds)
        }

        // Delivered reminder with null scheduledTimestamp and colliding numeric id=5
        db.query("SELECT `nextTriggerAt`, `lastTriggeredAt`, `isEnabled` FROM `reminder_policies` WHERE `id` = 'pol_msg_5'").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.isNull(0))
            assertEquals(1_500L, c.getLong(1))
            assertEquals(0, c.getInt(2))
        }
        db.query("SELECT `replyToItemId`, `isEnabled` FROM `information_items` i JOIN `reminder_policies` p ON i.`id` = p.`itemId` WHERE i.`id` = 'sched_5'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("msg_4", c.getString(0))
            assertEquals(1, c.getInt(1))
        }

        // Long text truncation in previewText vs full retention in note_contents
        db.query("SELECT `previewText` FROM `information_items` WHERE `id` = 'msg_6'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(longText.take(200), c.getString(0))
            assertEquals(200, c.getString(0).length)
        }
        db.query("SELECT `bodyMarkdown`, `plainText`, `wordCount` FROM `note_contents` WHERE `itemId` = 'msg_6'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(longText, c.getString(0))
            assertEquals(longText, c.getString(1))
            assertEquals(50, c.getInt(2))
        }

        db.close()
    }

    @Test
    fun `migrate8To9 handles empty database and seedDefaultSpaces is idempotent`() {
        helper.createDatabase(TEST_DB_EMPTY, 8).apply { close() }

        val db = helper.runMigrationsAndValidate(TEST_DB_EMPTY, 9, true, MIGRATION_8_9)
        MessagesDatabase.seedDefaultSpaces(db, nowMs = 123_456L)
        MessagesDatabase.seedDefaultSpaces(db, nowMs = 789_012L)

        db.query("SELECT COUNT(*) FROM `spaces`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(6, c.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM `information_items`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        db.query("PRAGMA foreign_key_check").use { c ->
            assertFalse(c.moveToNext())
        }
        db.close()
    }

    @Test
    fun `migrate8To9 resolves 1000 rows with forward and backward replies without FK violations`() {
        val rowCount = 1_000
        helper.createDatabase(TEST_DB_STRESS, 8).apply {
            beginTransaction()
            try {
                for (i in 1..rowCount) {
                    val replyTarget: Long? = when {
                        i == 1 -> null
                        i % 2 == 0 && i < rowCount -> (i + 1).toLong() // forward reply
                        else -> (i - 1).toLong() // backward reply
                    }
                    insertV8Message(
                        id = i.toLong(),
                        text = "Note #$i #batch_${i % 10}",
                        timestamp = 1_000L + i,
                        repliedToId = replyTarget
                    )
                }
                setTransactionSuccessful()
            } finally {
                endTransaction()
            }
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB_STRESS, 9, true, MIGRATION_8_9)

        db.query("PRAGMA foreign_key_check").use { c ->
            assertFalse("Expected zero foreign key violations after 1000-row migration", c.moveToNext())
        }
        db.query("SELECT COUNT(*) FROM `information_items`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(rowCount, c.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM `note_contents`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(rowCount, c.getInt(0))
        }
        // Verify root, forward reply (id=2 -> msg_3), and backward reply (id=1000 -> msg_999)
        db.query("SELECT `replyToItemId` FROM `information_items` WHERE `id` = 'msg_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.isNull(0))
        }
        db.query("SELECT `replyToItemId` FROM `information_items` WHERE `id` = 'msg_2'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("msg_3", c.getString(0))
        }
        db.query("SELECT `replyToItemId` FROM `information_items` WHERE `id` = 'msg_1000'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("msg_999", c.getString(0))
        }
        db.close()
    }

    @Test
    fun `v9 Room foreign keys enforce ON DELETE CASCADE and ON DELETE SET NULL`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .allowMainThreadQueries()
            .build()
        openV9Db = db

        val itemDao = db.informationItemDao()
        val noteDao = db.noteContentDao()
        val attachmentDao = db.attachmentDao()
        val tagDao = db.tagDao()
        val itemTagDao = db.itemTagDao()
        val policyDao = db.reminderPolicyDao()
        val eventDao = db.reviewEventDao()
        val draftDao = db.draftDao()
        val spaceDao = db.spaceDao()
        val manifestDao = db.backupManifestDao()
        val syncStateDao = db.syncStateDao()

        val parent = InformationItemEntity(
            id = "item_parent",
            spaceId = "work",
            itemType = "TEXT",
            previewText = "Parent note",
            priority = "NORMAL",
            status = "ACTIVE",
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        val child = InformationItemEntity(
            id = "item_child",
            spaceId = "personal",
            itemType = "TEXT",
            previewText = "Child reply",
            replyToItemId = "item_parent",
            priority = "NORMAL",
            status = "ACTIVE",
            createdAt = 1_100L,
            updatedAt = 1_100L
        )

        itemDao.upsertItemWithDetails(
            item = parent,
            noteContent = NoteContentEntity(
                itemId = "item_parent",
                bodyMarkdown = "Parent note",
                plainText = "Parent note",
                wordCount = 2,
                updatedAt = 1_000L
            ),
            attachments = listOf(
                AttachmentEntity(
                    id = "att_parent",
                    itemId = "item_parent",
                    kind = "IMAGE",
                    localPath = "/files/p.jpg",
                    sortOrder = 0,
                    createdAt = 1_000L
                )
            ),
            reminderPolicy = ReminderPolicyEntity(
                id = "pol_parent",
                itemId = "item_parent",
                scheduleType = "ONE_SHOT",
                nextTriggerAt = 5_000L,
                priority = "NORMAL",
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )
        itemDao.upsertItem(child)
        tagDao.replaceItemTags(
            itemId = "item_parent",
            tags = listOf(TagEntity(id = "tag_cascade", name = "cascade", createdAt = 1_000L)),
            createdAt = 1_000L
        )
        eventDao.insertEvent(
            ReviewEventEntity(
                id = "rev_parent",
                itemId = "item_parent",
                policyId = "pol_parent",
                action = "CONFIRMED",
                occurredAt = 1_200L
            )
        )
        draftDao.upsertDraft(
            DraftEntity(
                id = "draft_parent",
                spaceId = "work",
                targetItemId = "item_parent",
                bodyText = "Edit in progress",
                updatedAt = 1_300L
            )
        )

        // Deleting parent item cascades to dependents and nulls out child.replyToItemId
        itemDao.deleteItemById("item_parent")

        assertNull(itemDao.getItemById("item_parent"))
        assertNull(noteDao.getNoteContent("item_parent"))
        assertTrue(attachmentDao.getAttachmentsForItemSync("item_parent").isEmpty())
        assertTrue(itemTagDao.getItemTagsForItemSync("item_parent").isEmpty())
        assertNull(policyDao.getPolicyById("pol_parent"))
        assertTrue(eventDao.getEventsForItemSync("item_parent").isEmpty())
        assertNull(draftDao.getDraftById("draft_parent"))

        val remainingChild = itemDao.getItemById("item_child")
        assertNotNull(remainingChild)
        assertNull(remainingChild?.replyToItemId)

        // Deleting a Space cascades to its items and drafts
        spaceDao.upsertSpace(
            SpaceEntity(
                id = "custom_space",
                name = "Custom",
                sortOrder = 99,
                isDefault = false,
                isArchived = false,
                createdAt = 2_000L,
                updatedAt = 2_000L
            )
        )
        itemDao.upsertItem(
            InformationItemEntity(
                id = "item_in_custom",
                spaceId = "custom_space",
                itemType = "TEXT",
                previewText = "Custom space item",
                priority = "NORMAL",
                status = "ACTIVE",
                createdAt = 2_000L,
                updatedAt = 2_000L
            )
        )
        draftDao.upsertDraft(
            DraftEntity(
                id = "draft_in_custom",
                spaceId = "custom_space",
                bodyText = "Space draft",
                updatedAt = 2_000L
            )
        )
        spaceDao.deleteSpaceById("custom_space")
        assertNull(itemDao.getItemById("item_in_custom"))
        assertNull(draftDao.getDraftById("draft_in_custom"))

        // Deleting BackupManifest sets sync_state.lastBackupManifestId = NULL
        manifestDao.upsertManifest(
            BackupManifestEntity(
                id = "man_1",
                destinationType = "LOCAL",
                formatVersion = 1,
                encryptionScheme = "NONE",
                checksumSha256 = "abc",
                itemCount = 1,
                attachmentCount = 0,
                totalBytes = 128L,
                status = "COMPLETED",
                createdAt = 3_000L
            )
        )
        syncStateDao.upsertSyncState(
            SyncStateEntity(
                provider = "local",
                lastBackupManifestId = "man_1",
                status = "IDLE",
                updatedAt = 3_000L
            )
        )
        manifestDao.deleteManifestById("man_1")
        val updatedSyncState = syncStateDao.getSyncState("local")
        assertNotNull(updatedSyncState)
        assertNull(updatedSyncState?.lastBackupManifestId)
    }

    private fun SupportSQLiteDatabase.insertV8Message(
        id: Long,
        text: String,
        timestamp: Long,
        editedText: String? = null,
        editedAt: Long? = null,
        voicePath: String? = null,
        voiceDuration: Long? = null,
        waveformData: String? = null,
        isReminder: Int = 0,
        originalCreationTimestamp: Long? = null,
        scheduledTimestamp: Long? = null,
        isPinned: Int = 0,
        mediaPath: String? = null,
        mediaPaths: String? = null,
        mediaType: String? = null,
        repliedToId: Long? = null
    ) {
        execSQL(
            """
            INSERT INTO `messages` (
                `id`, `text`, `timestamp`, `editedText`, `editedAt`,
                `voicePath`, `voiceDuration`, `waveformData`,
                `isReminder`, `originalCreationTimestamp`, `scheduledTimestamp`,
                `isPinned`, `mediaPath`, `mediaPaths`, `mediaType`, `value`
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            arrayOf<Any?>(
                id,
                text,
                timestamp,
                editedText,
                editedAt,
                voicePath,
                voiceDuration,
                waveformData,
                isReminder,
                originalCreationTimestamp,
                scheduledTimestamp,
                isPinned,
                mediaPath,
                mediaPaths,
                mediaType,
                repliedToId
            )
        )
    }

    private fun SupportSQLiteDatabase.insertV8ScheduledMessage(
        id: Long,
        text: String,
        creationTimestamp: Long,
        scheduledTimestamp: Long,
        mediaPath: String? = null,
        mediaPaths: String? = null,
        mediaType: String? = null,
        repliedToId: Long? = null
    ) {
        execSQL(
            """
            INSERT INTO `scheduled_messages` (
                `id`, `text`, `creationTimestamp`, `scheduledTimestamp`,
                `mediaPath`, `mediaPaths`, `mediaType`, `value`
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            arrayOf<Any?>(
                id,
                text,
                creationTimestamp,
                scheduledTimestamp,
                mediaPath,
                mediaPaths,
                mediaType,
                repliedToId
            )
        )
    }
}
