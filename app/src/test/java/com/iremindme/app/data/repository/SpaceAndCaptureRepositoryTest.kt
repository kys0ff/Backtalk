package com.iremindme.app.data.repository

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.ReminderScheduleType
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.model.SpaceReminderFrequency
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SpaceAndCaptureRepositoryTest {

    private lateinit var context: Application
    private lateinit var database: MessagesDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var attachmentStorageRepository: AttachmentStorageRepository
    private lateinit var spaceRepository: SpaceRepositoryImpl
    private lateinit var itemRepository: InformationItemRepositoryImpl
    private lateinit var draftRepository: DraftRepositoryImpl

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
        alarmScheduler = mockk(relaxed = true)
        attachmentStorageRepository = mockk(relaxed = true)

        spaceRepository = SpaceRepositoryImpl(
            spaceDao = database.spaceDao(),
            informationItemDao = database.informationItemDao(),
            reminderPolicyDao = database.reminderPolicyDao(),
            draftDao = database.draftDao(),
            preferences = preferences,
            database = database
        )
        itemRepository = InformationItemRepositoryImpl(
            informationItemDao = database.informationItemDao(),
            noteContentDao = database.noteContentDao(),
            attachmentDao = database.attachmentDao(),
            tagDao = database.tagDao(),
            reminderPolicyDao = database.reminderPolicyDao(),
            draftDao = database.draftDao(),
            spaceRepository = spaceRepository,
            attachmentStorageRepository = attachmentStorageRepository,
            alarmScheduler = alarmScheduler,
            database = database
        )
        draftRepository = DraftRepositoryImpl(
            draftDao = database.draftDao(),
            attachmentStorageRepository = attachmentStorageRepository
        )
    }

    @After
    fun tearDown() {
        database.close()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
    }

    @Test
    fun `seeded database exposes 6 default spaces and protects inbox from archive and deletion`() = runTest {
        val spaces = spaceRepository.observeSpaces().first()

        assertEquals(
            listOf("inbox", "personal", "work", "projects", "learning", "hobbies"),
            spaces.map { it.id }
        )
        val inbox = spaces.first()
        assertEquals("Inbox", inbox.name)
        assertTrue(inbox.isDefault)
        assertFalse(inbox.isArchived)

        val archiveInbox = spaceRepository.setArchived("inbox", true)
        assertTrue(archiveInbox.isFailure)
        assertFalse(spaceRepository.getSpaceById("inbox")!!.isArchived)

        val deleteInbox = spaceRepository.deleteCustomSpace("inbox")
        assertTrue(deleteInbox.isFailure)
        assertNotNull(spaceRepository.getSpaceById("inbox"))
    }

    @Test
    fun `custom spaces support create, rename, icon and color edit, reorder, pin, and archive`() = runTest {
        assertTrue(spaceRepository.createSpace(name = "   ").isFailure)

        val created = spaceRepository.createSpace(
            name = "Finance",
            description = "Budgets",
            icon = "wallet",
            colorToken = "secondary"
        ).getOrThrow()

        assertEquals("Finance", created.name)
        assertEquals("Budgets", created.description)
        assertEquals("wallet", created.icon)
        assertEquals("secondary", created.colorToken)
        assertFalse(created.isDefault)

        val updatedResult = spaceRepository.updateSpace(
            id = created.id,
            name = "Finance & Taxes",
            description = "Annual filings",
            icon = "savings",
            colorToken = "tertiary",
            reminderDefault = SpaceReminderDefault(
                frequency = SpaceReminderFrequency.WEEKLY,
                hourOfDay = 10,
                minute = 15
            )
        )
        assertTrue(updatedResult.isSuccess)

        val afterUpdate = spaceRepository.getSpaceById(created.id)!!
        assertEquals("Finance & Taxes", afterUpdate.name)
        assertEquals("Annual filings", afterUpdate.description)
        assertEquals("savings", afterUpdate.icon)
        assertEquals("tertiary", afterUpdate.colorToken)
        assertEquals(SpaceReminderFrequency.WEEKLY, afterUpdate.reminderDefault?.frequency)

        spaceRepository.togglePinSpace(created.id)
        assertTrue(spaceRepository.observeSpaces().first().first { it.id == created.id }.isPinned)

        spaceRepository.togglePinSpace(created.id)
        assertFalse(spaceRepository.observeSpaces().first().first { it.id == created.id }.isPinned)

        spaceRepository.reorderSpaces(listOf(created.id, "inbox", "personal", "work", "projects", "learning", "hobbies"))
        assertEquals(created.id, spaceRepository.observeSpaces().first().first().id)

        assertTrue(spaceRepository.setArchived(created.id, true).isSuccess)
        assertFalse(spaceRepository.observeSpaces(includeArchived = false).first().any { it.id == created.id })
        assertTrue(spaceRepository.observeSpaces(includeArchived = true).first().first { it.id == created.id }.isArchived)

        assertTrue(spaceRepository.setArchived(created.id, false).isSuccess)
        assertTrue(spaceRepository.observeSpaces(includeArchived = false).first().any { it.id == created.id })
    }

    @Test
    fun `deleteCustomSpace non-destructively moves items and drafts to inbox and clears space settings`() = runTest {
        val custom = spaceRepository.createSpace(
            name = "Temp Project",
            reminderDefault = SpaceReminderDefault(SpaceReminderFrequency.DAILY, hourOfDay = 8, minute = 0)
        ).getOrThrow()
        spaceRepository.togglePinSpace(custom.id)

        val captured = itemRepository.captureQuickItem(
            spaceId = custom.id,
            text = "Important spec note"
        ).getOrThrow()

        val composerDraft = DraftModel(
            id = DraftRepositoryImpl.composerDraftId(custom.id),
            spaceId = custom.id,
            bodyText = "Unsent quick thought",
            updatedAt = 1_000L
        )
        val noteDraft = DraftModel(
            id = DraftRepositoryImpl.noteDraftId(custom.id, targetItemId = null),
            spaceId = custom.id,
            title = "Draft title",
            bodyText = "Draft body",
            updatedAt = 2_000L
        )
        draftRepository.saveDraft(composerDraft)
        draftRepository.saveDraft(noteDraft)

        val deleteResult = spaceRepository.deleteCustomSpace(custom.id)
        assertTrue(deleteResult.isSuccess)
        assertNull(spaceRepository.getSpaceById(custom.id))

        val movedItem = itemRepository.getItemSync(captured.id)
        assertNotNull(movedItem)
        assertEquals("inbox", movedItem?.spaceId)

        val inboxDrafts = database.draftDao().getAllDraftsSync().filter { it.spaceId == "inbox" }
        assertEquals(setOf(composerDraft.id, noteDraft.id), inboxDrafts.map { it.id }.toSet())
        assertFalse(preferences.spaceSettingsFlow.value.contains(custom.id))
    }

    @Test
    fun `space reminder defaults apply on capture and AppPreferences spaceSettingsFlow stays reactive`() = runTest {
        val initialFlowValue = preferences.spaceSettingsFlow.value
        assertEquals("{}", initialFlowValue)

        spaceRepository.updateSpace(
            id = "work",
            name = "Work",
            description = "Work notes",
            icon = "work",
            colorToken = "tertiary",
            reminderDefault = SpaceReminderDefault(
                frequency = SpaceReminderFrequency.DAILY,
                hourOfDay = 9,
                minute = 30
            )
        )
        assertTrue(preferences.spaceSettingsFlow.value.contains("\"work\""))

        val autoReminderItem = itemRepository.captureQuickItem(
            spaceId = "work",
            text = "Prepare status update"
        ).getOrThrow()
        assertNotNull(autoReminderItem.reminderPolicy)
        assertEquals(ReminderScheduleType.RECURRING, autoReminderItem.reminderPolicy?.scheduleType)
        assertEquals("DAILY", autoReminderItem.reminderPolicy?.recurrenceRule)
        assertTrue(autoReminderItem.reminderPolicy?.isEnabled == true)
        assertNotNull(autoReminderItem.reminderPolicy?.nextTriggerAt)
        verify {
            alarmScheduler.scheduleItemReminder(
                autoReminderItem.id,
                autoReminderItem.reminderPolicy!!.nextTriggerAt!!
            )
        }

        val workSummary = spaceRepository.observeSpaces().first().first { it.id == "work" }
        assertEquals(1, workSummary.itemCount)
        assertEquals(1, workSummary.pendingReviewCount)
        assertEquals(SpaceReminderFrequency.DAILY, workSummary.reminderDefault?.frequency)

        // Explicit trigger overrides space default with ONE_SHOT
        val explicitTriggerAt = System.currentTimeMillis() + 3_600_000L
        val explicitItem = itemRepository.captureQuickItem(
            spaceId = "work",
            text = "One-off ping",
            reminderTriggerAt = explicitTriggerAt
        ).getOrThrow()
        assertEquals(ReminderScheduleType.ONE_SHOT, explicitItem.reminderPolicy?.scheduleType)
        assertEquals(explicitTriggerAt, explicitItem.reminderPolicy?.nextTriggerAt)

        // Reactive importPreferences & clearAll updates spaceSettingsFlow and observeSpaces()
        preferences.importPreferences(
            mapOf(AppPreferences.KEY_SPACE_SETTINGS_JSON to """{"personal":{"isPinned":true}}""")
        )
        assertTrue(spaceRepository.observeSpaces().first().first { it.id == "personal" }.isPinned)

        preferences.clearAll()
        assertEquals("{}", preferences.spaceSettingsFlow.value)
        assertFalse(spaceRepository.observeSpaces().first().first { it.id == "personal" }.isPinned)
    }

    @Test
    fun `quick capture works with zero metadata and extracts links, checklists, and tags`() = runTest {
        val plain = itemRepository.captureQuickItem(
            spaceId = "inbox",
            text = "Buy oat milk"
        ).getOrThrow()
        assertEquals(ItemType.TEXT, plain.itemType)
        assertNull(plain.title)
        assertEquals(ItemPriority.NORMAL, plain.priority)
        assertEquals("Buy oat milk", plain.previewText)
        assertTrue(plain.tags.isEmpty())
        assertNull(plain.reminderPolicy)

        val link = itemRepository.captureQuickItem(
            spaceId = "inbox",
            text = "https://developer.android.com/jetpack"
        ).getOrThrow()
        assertEquals(ItemType.LINK, link.itemType)

        val tagged = itemRepository.captureQuickItem(
            spaceId = "inbox",
            text = "Review #Android_Dev architecture #Work",
            explicitTags = listOf("Phase2", "#work")
        ).getOrThrow()
        assertEquals(listOf("android_dev", "phase2", "work"), tagged.tags.map { it.name })
    }

    @Test
    fun `toggleChecklistItem persists checkbox state changes in Room`() = runTest {
        val saved = itemRepository.saveNote(
            spaceId = "projects",
            title = "Release checklist",
            bodyMarkdown = "- [ ] Run unit tests\n- [x] Tag commit"
        ).getOrThrow()

        assertEquals(ItemType.CHECKLIST, saved.itemType)
        assertEquals(listOf(false, true), saved.checklist.map { it.isChecked })

        assertTrue(itemRepository.toggleChecklistItem(saved.id, 0).isSuccess)
        val afterCheck = itemRepository.observeItem(saved.id).first()!!
        assertEquals(listOf(true, true), afterCheck.checklist.map { it.isChecked })
        assertTrue(afterCheck.bodyMarkdown.startsWith("- [x] Run unit tests"))

        assertTrue(itemRepository.toggleChecklistItem(saved.id, 0).isSuccess)
        val afterUncheck = itemRepository.getItemSync(saved.id)!!
        assertEquals(listOf(false, true), afterUncheck.checklist.map { it.isChecked })
    }

    @Test
    fun `moveItemsToSpace moves selected items and rejects unknown spaces`() = runTest {
        val itemA = itemRepository.captureQuickItem(spaceId = "inbox", text = "Item A").getOrThrow()
        val itemB = itemRepository.captureQuickItem(spaceId = "inbox", text = "Item B").getOrThrow()

        val badMove = itemRepository.moveItemsToSpace(listOf(itemA.id), "nonexistent")
        assertTrue(badMove.isFailure)

        assertTrue(itemRepository.moveItemsToSpace(listOf(itemA.id, itemB.id), "learning").isSuccess)
        assertTrue(itemRepository.observeTimelineItems("inbox").first().isEmpty())
        val learningItems = itemRepository.observeTimelineItems("learning").first()
        assertEquals(setOf(itemA.id, itemB.id), learningItems.map { it.id }.toSet())
    }

    @Test
    fun `deleteItems cancels alarms, notifies orphan cleanup, and restoreItems restores full snapshot`() = runTest {
        val triggerAt = System.currentTimeMillis() + 60_000L
        val attachment = AttachmentModel(
            id = "att_1",
            kind = AttachmentKind.IMAGE,
            localPath = "/data/user/0/com.iremindme.app/files/attachments/images/sample.jpg",
            mimeType = "image/jpeg",
            displayName = "sample.jpg",
            sizeBytes = 1024L,
            sha256 = "abc123"
        )
        val original = itemRepository.captureQuickItem(
            spaceId = "inbox",
            text = "Important photo #receipt",
            attachments = listOf(attachment),
            reminderTriggerAt = triggerAt
        ).getOrThrow()

        val deletedSnapshots = itemRepository.deleteItems(listOf(original.id)).getOrThrow()
        assertEquals(1, deletedSnapshots.size)
        assertNull(itemRepository.getItemSync(original.id))
        verify { alarmScheduler.cancelItemReminder(original.id) }
        coVerify(exactly = 1) {
            attachmentStorageRepository.deleteManagedFileIfOrphaned(attachment.localPath)
        }

        assertTrue(itemRepository.restoreItems(deletedSnapshots).isSuccess)
        val restored = itemRepository.getItemSync(original.id)
        assertNotNull(restored)
        assertEquals(original.bodyMarkdown, restored?.bodyMarkdown)
        assertEquals(listOf("receipt"), restored?.tags?.map { it.name })
        assertEquals(listOf(attachment.localPath), restored?.attachments?.map { it.localPath })
        assertEquals(triggerAt, restored?.reminderPolicy?.nextTriggerAt)
        verify(atLeast = 2) { alarmScheduler.scheduleItemReminder(original.id, triggerAt) }
    }

    @Test
    fun `DraftRepository persists and isolates composer drafts from new and existing note drafts`() = runTest {
        val existingItem = itemRepository.captureQuickItem(
            spaceId = "work",
            text = "Original item body"
        ).getOrThrow()
        val stagedFile = "/data/user/0/com.iremindme.app/files/attachments/documents/spec.pdf"
        val stagedAttachment = AttachmentModel(
            id = "draft_att_1",
            kind = AttachmentKind.PDF,
            localPath = stagedFile,
            mimeType = "application/pdf",
            displayName = "spec.pdf",
            sizeBytes = 2048L
        )
        val composerDraft = DraftModel(
            id = DraftRepositoryImpl.composerDraftId("work"),
            spaceId = "work",
            targetItemId = null,
            bodyText = "Quick composer draft",
            updatedAt = 100L
        )
        val newNoteDraft = DraftModel(
            id = DraftRepositoryImpl.noteDraftId("work", targetItemId = null),
            spaceId = "work",
            targetItemId = null,
            title = "New Note",
            bodyText = "Long form new note draft",
            attachments = listOf(stagedAttachment),
            updatedAt = 200L
        )
        val existingNoteDraft = DraftModel(
            id = DraftRepositoryImpl.noteDraftId("work", targetItemId = existingItem.id),
            spaceId = "work",
            targetItemId = existingItem.id,
            title = "Edited Note",
            bodyText = "Editing existing item",
            updatedAt = 300L
        )

        draftRepository.saveDraft(composerDraft)
        draftRepository.saveDraft(newNoteDraft)
        draftRepository.saveDraft(existingNoteDraft)

        assertEquals(composerDraft, draftRepository.observeComposerDraft("work").first())
        assertEquals(composerDraft, draftRepository.getComposerDraft("work"))

        assertEquals(newNoteDraft, draftRepository.observeNoteDraft("work", null).first())
        assertEquals(newNoteDraft, draftRepository.getNoteDraft("work", null))

        assertEquals(existingNoteDraft, draftRepository.observeNoteDraft("work", existingItem.id).first())
        assertEquals(existingNoteDraft, draftRepository.getNoteDraft("work", existingItem.id))

        // Deleting composer draft must not affect note drafts or delete staged note files
        draftRepository.deleteComposerDraft("work", cleanupOrphanFiles = false)
        assertNull(draftRepository.getComposerDraft("work"))
        assertEquals(newNoteDraft, draftRepository.getNoteDraft("work", null))
        assertEquals(existingNoteDraft, draftRepository.getNoteDraft("work", existingItem.id))
        coVerify(exactly = 0) { attachmentStorageRepository.deleteManagedFileIfOrphaned(any()) }

        // Discarding note draft with cleanupOrphanFiles = true cleans up staged file
        draftRepository.deleteDraft(newNoteDraft.id, cleanupOrphanFiles = true)
        assertNull(draftRepository.getNoteDraft("work", null))
        coVerify(exactly = 1) { attachmentStorageRepository.deleteManagedFileIfOrphaned(stagedFile) }
    }
}
