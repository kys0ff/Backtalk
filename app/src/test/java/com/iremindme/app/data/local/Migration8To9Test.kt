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
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ReviewEventEntity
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
class Migration8To9Test {

    private companion object {
        const val TEST_DB = "migration-8-to-9-test.db"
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
    fun `migrate8To9 validates schema, foreign keys, seeded spaces, and non-destructive backfill`() {
        helper.createDatabase(TEST_DB, 8).apply {
            // 1. Out-of-order reply: id=1 replies to id=999 (inserted later)
            insertV8Message(
                id = 1L,
                text = "Out of order reply",
                timestamp = 1_000L,
                repliedToId = 999L
            )
            // 2. Orphaned reply: id=2 replies to non-existent id=777
            insertV8Message(
                id = 2L,
                text = "Orphaned reply",
                timestamp = 1_100L,
                repliedToId = 777L
            )
            // 3. Normal text message
            insertV8Message(
                id = 10L,
                text = "Normal text note with three words",
                timestamp = 2_000L,
                isPinned = 1
            )
            // 4. Edited text message (editedText should override text)
            insertV8Message(
                id = 11L,
                text = "Original draft text",
                timestamp = 2_100L,
                editedText = "Final edited text #Work #work",
                editedAt = 2_500L
            )
            // 5. Voice note with blank text
            insertV8Message(
                id = 20L,
                text = "   ",
                timestamp = 3_000L,
                voicePath = "/files/voice_20.m4a",
                voiceDuration = 4_500L,
                waveformData = "[0.1,0.5,0.9]"
            )
            // 6. Single + duplicate + multi-image mediaPaths with blank text
            insertV8Message(
                id = 30L,
                text = "",
                timestamp = 4_000L,
                mediaPath = "/files/img_a.jpg",
                mediaPaths = """["/files/img_a.jpg","/files/img_b.jpg",""]""",
                mediaType = "image/jpeg"
            )
            // 7. Hashtags with mixed case across items
            insertV8Message(
                id = 40L,
                text = "Plan #Android_Dev #work #Hashtag #hashtag",
                timestamp = 5_000L
            )
            // 8. Delivered reminder (isReminder = 1 -> isEnabled = 0)
            insertV8Message(
                id = 50L,
                text = "Delivered reminder",
                timestamp = 6_000L,
                isReminder = 1,
                originalCreationTimestamp = 5_500L,
                scheduledTimestamp = 5_900L
            )
            // 9. Target of out-of-order reply inserted last
            insertV8Message(
                id = 999L,
                text = "Parent message",
                timestamp = 900L
            )

            // 10. Scheduled message replying to existing message 10 with media and tag
            insertV8ScheduledMessage(
                id = 100L,
                text = "Scheduled follow-up #Urgent",
                creationTimestamp = 7_000L,
                scheduledTimestamp = 9_000L,
                mediaPath = "/files/sched_100.png",
                mediaPaths = """["/files/sched_100.png","/files/sched_100_b.png"]""",
                mediaType = "image/png",
                repliedToId = 10L
            )
            // 11. Scheduled message replying to deleted message 888
            insertV8ScheduledMessage(
                id = 101L,
                text = "Scheduled orphan reply",
                creationTimestamp = 7_100L,
                scheduledTimestamp = 9_100L,
                repliedToId = 888L
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 9, true, MIGRATION_8_9)

        // PRAGMA foreign_key_check must have zero violations
        db.query("PRAGMA foreign_key_check").use { fkCursor ->
            assertFalse("Expected zero foreign key violations", fkCursor.moveToNext())
        }

        // Legacy tables remain intact
        db.query("SELECT COUNT(*) FROM `messages`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(9, c.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM `scheduled_messages`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2, c.getInt(0))
        }

        // Seeded spaces: 6 rows, inbox is default
        db.query("SELECT `id`, `isDefault` FROM `spaces` ORDER BY `sortOrder` ASC").use { c ->
            val rows = mutableListOf<Pair<String, Int>>()
            while (c.moveToNext()) {
                rows.add(c.getString(0) to c.getInt(1))
            }
            assertEquals(
                listOf(
                    "inbox" to 1,
                    "personal" to 0,
                    "work" to 0,
                    "projects" to 0,
                    "learning" to 0,
                    "hobbies" to 0
                ),
                rows
            )
        }

        // Out-of-order reply & orphaned reply
        db.query("SELECT `replyToItemId` FROM `information_items` WHERE `id` = 'msg_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("msg_999", c.getString(0))
        }
        db.query("SELECT `replyToItemId` FROM `information_items` WHERE `id` = 'msg_2'").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.isNull(0))
        }

        // Normal text item + note_content
        db.query("SELECT `itemType`, `previewText`, `isPinned` FROM `information_items` WHERE `id` = 'msg_10'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("TEXT", c.getString(0))
            assertEquals("Normal text note with three words", c.getString(1))
            assertEquals(1, c.getInt(2))
        }
        db.query("SELECT `bodyMarkdown`, `plainText`, `wordCount` FROM `note_contents` WHERE `itemId` = 'msg_10'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Normal text note with three words", c.getString(0))
            assertEquals("Normal text note with three words", c.getString(1))
            assertEquals(6, c.getInt(2))
        }

        // Edited text overrides original text
        db.query("SELECT `previewText`, `updatedAt`, `editedAt` FROM `information_items` WHERE `id` = 'msg_11'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Final edited text #Work #work", c.getString(0))
            assertEquals(2_500L, c.getLong(1))
            assertEquals(2_500L, c.getLong(2))
        }
        db.query("SELECT `bodyMarkdown`, `wordCount` FROM `note_contents` WHERE `itemId` = 'msg_11'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Final edited text #Work #work", c.getString(0))
            assertEquals(5, c.getInt(1))
        }

        // Voice note with blank text
        db.query("SELECT `itemType`, `previewText` FROM `information_items` WHERE `id` = 'msg_20'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("VOICE", c.getString(0))
            assertEquals("Voice message", c.getString(1))
        }
        db.query(
            "SELECT `id`, `kind`, `localPath`, `durationMs`, `waveformJson` FROM `attachments` WHERE `itemId` = 'msg_20'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("att_voice_msg_20", c.getString(0))
            assertEquals("VOICE", c.getString(1))
            assertEquals("/files/voice_20.m4a", c.getString(2))
            assertEquals(4_500L, c.getLong(3))
            assertEquals("[0.1,0.5,0.9]", c.getString(4))
            assertFalse(c.moveToNext())
        }

        // Deduplicated multi-image attachments
        db.query("SELECT `itemType`, `previewText` FROM `information_items` WHERE `id` = 'msg_30'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("IMAGE", c.getString(0))
            assertEquals("Image", c.getString(1))
        }
        db.query(
            "SELECT `id`, `kind`, `localPath`, `mimeType`, `sortOrder` FROM `attachments` WHERE `itemId` = 'msg_30' ORDER BY `sortOrder` ASC"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("att_msg_30_0", c.getString(0))
            assertEquals("IMAGE", c.getString(1))
            assertEquals("/files/img_a.jpg", c.getString(2))
            assertEquals("image/jpeg", c.getString(3))
            assertEquals(0, c.getInt(4))

            assertTrue(c.moveToNext())
            assertEquals("att_msg_30_1", c.getString(0))
            assertEquals("/files/img_b.jpg", c.getString(2))
            assertEquals(1, c.getInt(4))

            assertFalse("Duplicate and blank paths must not produce extra attachments", c.moveToNext())
        }

        // Case-insensitive hashtag deduplication
        db.query("SELECT `id`, `name` FROM `tags` ORDER BY `name` ASC").use { c ->
            val tags = mutableListOf<Pair<String, String>>()
            while (c.moveToNext()) {
                tags.add(c.getString(0) to c.getString(1))
            }
            assertEquals(
                listOf(
                    "tag_android_dev" to "android_dev",
                    "tag_hashtag" to "hashtag",
                    "tag_urgent" to "urgent",
                    "tag_work" to "work"
                ),
                tags
            )
        }
        db.query("SELECT `tagId` FROM `item_tags` WHERE `itemId` = 'msg_40' ORDER BY `tagId` ASC").use { c ->
            val itemTags = mutableListOf<String>()
            while (c.moveToNext()) {
                itemTags.add(c.getString(0))
            }
            assertEquals(listOf("tag_android_dev", "tag_hashtag", "tag_work"), itemTags)
        }

        // Delivered reminder policy
        db.query(
            "SELECT `itemId`, `scheduleType`, `nextTriggerAt`, `lastTriggeredAt`, `isEnabled` FROM `reminder_policies` WHERE `id` = 'pol_msg_50'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("msg_50", c.getString(0))
            assertEquals("ONE_SHOT", c.getString(1))
            assertEquals(5_900L, c.getLong(2))
            assertEquals(6_000L, c.getLong(3))
            assertEquals(0, c.getInt(4))
        }

        // Scheduled messages (reply guard + attachments + enabled reminder policy)
        db.query("SELECT `replyToItemId`, `itemType`, `legacyMessageId` FROM `information_items` WHERE `id` = 'sched_100'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("msg_10", c.getString(0))
            assertEquals("IMAGE", c.getString(1))
            assertTrue(c.isNull(2))
        }
        db.query(
            "SELECT `itemId`, `scheduleType`, `nextTriggerAt`, `isEnabled` FROM `reminder_policies` WHERE `id` = 'pol_sched_100'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("sched_100", c.getString(0))
            assertEquals("ONE_SHOT", c.getString(1))
            assertEquals(9_000L, c.getLong(2))
            assertEquals(1, c.getInt(3))
        }
        db.query("SELECT `replyToItemId` FROM `information_items` WHERE `id` = 'sched_101'").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.isNull(0))
        }

        db.close()
    }

    @Test
    fun `fresh v9 database seeds default spaces and executes transactional DAO operations`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .allowMainThreadQueries()
            .build()
        openV9Db = db

        val spaces = db.spaceDao().getAllSpacesSync()
        assertEquals(6, spaces.size)
        assertEquals("inbox", spaces.first().id)
        assertTrue(spaces.first().isDefault)
        assertEquals(listOf("inbox", "personal", "work", "projects", "learning", "hobbies"), spaces.map { it.id })

        val itemDao = db.informationItemDao()
        val noteDao = db.noteContentDao()
        val attachmentDao = db.attachmentDao()
        val policyDao = db.reminderPolicyDao()
        val tagDao = db.tagDao()
        val eventDao = db.reviewEventDao()

        val item = InformationItemEntity(
            id = "item_1",
            spaceId = "work",
            itemType = "TEXT",
            previewText = "Quarterly review notes",
            priority = "HIGH",
            status = "ACTIVE",
            createdAt = 10_000L,
            updatedAt = 10_000L
        )
        val note = NoteContentEntity(
            itemId = "item_1",
            bodyMarkdown = "Quarterly review notes #Finance",
            plainText = "Quarterly review notes #Finance",
            wordCount = 4,
            updatedAt = 10_000L
        )
        val attachment = AttachmentEntity(
            id = "att_1",
            itemId = "item_1",
            kind = "IMAGE",
            localPath = "/files/q1.png",
            mimeType = "image/png",
            sortOrder = 0,
            createdAt = 10_000L
        )
        val initialPolicy = ReminderPolicyEntity(
            id = "pol_1",
            itemId = "item_1",
            scheduleType = "ONE_SHOT",
            nextTriggerAt = 20_000L,
            priority = "HIGH",
            createdAt = 10_000L,
            updatedAt = 10_000L
        )

        itemDao.upsertItemWithDetails(
            item = item,
            noteContent = note,
            attachments = listOf(attachment),
            reminderPolicy = initialPolicy
        )

        assertNotNull(itemDao.getItemById("item_1"))
        assertEquals("Quarterly review notes #Finance", noteDao.getNoteContent("item_1")?.bodyMarkdown)
        assertEquals(1, attachmentDao.getAttachmentsForItemSync("item_1").size)
        assertEquals(20_000L, policyDao.getPolicyByItemId("item_1")?.nextTriggerAt)

        // replaceItemTags normalizes case and replaces previous links atomically
        tagDao.replaceItemTags(
            itemId = "item_1",
            tags = listOf(
                TagEntity(id = "tag_finance", name = "Finance", createdAt = 10_000L),
                TagEntity(id = "tag_q1", name = "Q1", createdAt = 10_000L)
            ),
            createdAt = 10_000L
        )
        assertEquals(listOf("finance", "q1"), tagDao.getTagsForItemSync("item_1").map { it.name })

        tagDao.replaceItemTags(
            itemId = "item_1",
            tags = listOf(TagEntity(id = "tag_finance_dup", name = "finance", createdAt = 11_000L)),
            createdAt = 11_000L
        )
        val updatedTags = tagDao.getTagsForItemSync("item_1")
        assertEquals(listOf("finance"), updatedTags.map { it.name })
        assertEquals("tag_finance", updatedTags.single().id)

        // recordReviewAndUpdatePolicy inserts review event and updates policy atomically
        val updatedPolicy = initialPolicy.copy(
            deferralCount = 1,
            reviewCount = 1,
            nextTriggerAt = 30_000L,
            lastReviewedAt = 12_000L,
            updatedAt = 12_000L
        )
        val reviewEvent = ReviewEventEntity(
            id = "rev_1",
            itemId = "item_1",
            policyId = "pol_1",
            action = "DEFER",
            previousPriority = "HIGH",
            newPriority = "HIGH",
            scheduledForAt = 30_000L,
            occurredAt = 12_000L,
            note = "Deferred to next week"
        )
        policyDao.recordReviewAndUpdatePolicy(reviewEvent, updatedPolicy)

        val persistedPolicy = policyDao.getPolicyById("pol_1")
        assertNotNull(persistedPolicy)
        assertEquals(1, persistedPolicy?.deferralCount)
        assertEquals(30_000L, persistedPolicy?.nextTriggerAt)
        val events = eventDao.getEventsForItemSync("item_1")
        assertEquals(1, events.size)
        assertEquals("DEFER", events.single().action)
        assertNull(itemDao.getItemById("non_existent"))
    }

    @Test
    fun `upsert operations preserve child foreign keys without cascade deletion or nullification`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .allowMainThreadQueries()
            .build()
        openV9Db = db

        val spaceDao = db.spaceDao()
        val itemDao = db.informationItemDao()
        val tagDao = db.tagDao()
        val itemTagDao = db.itemTagDao()
        val policyDao = db.reminderPolicyDao()
        val eventDao = db.reviewEventDao()

        val parentItem = InformationItemEntity(
            id = "parent_item",
            spaceId = "inbox",
            itemType = "TEXT",
            previewText = "Parent note",
            priority = "NORMAL",
            status = "ACTIVE",
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        val childReply = InformationItemEntity(
            id = "child_reply",
            spaceId = "inbox",
            itemType = "TEXT",
            previewText = "Child reply",
            replyToItemId = "parent_item",
            priority = "NORMAL",
            status = "ACTIVE",
            createdAt = 1_500L,
            updatedAt = 1_500L
        )
        val initialPolicy = ReminderPolicyEntity(
            id = "pol_parent",
            itemId = "parent_item",
            scheduleType = "ONE_SHOT",
            nextTriggerAt = 5_000L,
            priority = "NORMAL",
            createdAt = 1_000L,
            updatedAt = 1_000L
        )

        itemDao.upsertItemWithDetails(
            item = parentItem,
            noteContent = NoteContentEntity(
                itemId = "parent_item",
                bodyMarkdown = "Parent note #Keep",
                plainText = "Parent note #Keep",
                wordCount = 3,
                updatedAt = 1_000L
            ),
            reminderPolicy = initialPolicy
        )
        itemDao.upsertItem(childReply)
        tagDao.replaceItemTags(
            itemId = "parent_item",
            tags = listOf(TagEntity(id = "tag_keep", name = "Keep", createdAt = 1_000L)),
            createdAt = 1_000L
        )

        // 1. Calling recordReviewAndUpdatePolicy twice on the same policy preserves review_events.policyId
        val firstReview = ReviewEventEntity(
            id = "rev_first",
            itemId = "parent_item",
            policyId = "pol_parent",
            action = "DEFER",
            scheduledForAt = 6_000L,
            occurredAt = 2_000L
        )
        val policyAfterFirst = initialPolicy.copy(
            deferralCount = 1,
            reviewCount = 1,
            nextTriggerAt = 6_000L,
            lastReviewedAt = 2_000L,
            updatedAt = 2_000L
        )
        policyDao.recordReviewAndUpdatePolicy(firstReview, policyAfterFirst)

        val secondReview = ReviewEventEntity(
            id = "rev_second",
            itemId = "parent_item",
            policyId = "pol_parent",
            action = "KEEP",
            scheduledForAt = 10_000L,
            occurredAt = 3_000L
        )
        val policyAfterSecond = policyAfterFirst.copy(
            reviewCount = 2,
            nextTriggerAt = 10_000L,
            lastReviewedAt = 3_000L,
            updatedAt = 3_000L
        )
        policyDao.recordReviewAndUpdatePolicy(secondReview, policyAfterSecond)

        val eventsAfterSecond = eventDao.getEventsForItemSync("parent_item")
        assertEquals(2, eventsAfterSecond.size)
        assertTrue(eventsAfterSecond.all { it.policyId == "pol_parent" })

        // 2. Updating existing InformationItem via upsertItemWithDetails preserves item_tags, review_events, and child replyToItemId
        itemDao.upsertItemWithDetails(
            item = parentItem.copy(
                previewText = "Parent note updated",
                isPinned = true,
                updatedAt = 4_000L,
                editedAt = 4_000L
            ),
            noteContent = NoteContentEntity(
                itemId = "parent_item",
                bodyMarkdown = "Parent note updated #Keep",
                plainText = "Parent note updated #Keep",
                wordCount = 4,
                updatedAt = 4_000L
            )
        )

        assertEquals(1, itemTagDao.getItemTagsForItemSync("parent_item").size)
        assertEquals(2, eventDao.getEventsForItemSync("parent_item").size)
        assertTrue(eventDao.getEventsForItemSync("parent_item").all { it.policyId == "pol_parent" })
        assertEquals("parent_item", itemDao.getItemById("child_reply")?.replyToItemId)

        // 3. Upserting an existing Space ("inbox") preserves all items in that space
        val inbox = spaceDao.getSpaceById("inbox")
        assertNotNull(inbox)
        spaceDao.upsertSpace(inbox!!.copy(description = "Updated inbox description", updatedAt = 5_000L))

        assertEquals("Updated inbox description", spaceDao.getSpaceById("inbox")?.description)
        assertNotNull(itemDao.getItemById("parent_item"))
        assertNotNull(itemDao.getItemById("child_reply"))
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
