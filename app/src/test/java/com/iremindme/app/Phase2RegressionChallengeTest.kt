package com.iremindme.app

import android.app.Application
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.Looper
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.common.manager.AlarmReceiver
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.MessageEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ScheduledMessageEntity
import com.iremindme.app.data.repository.AttachmentStorageRepositoryImpl
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.data.repository.InformationItemRepositoryImpl
import com.iremindme.app.data.repository.SpaceRepositoryImpl
import com.iremindme.app.data.share.ShareIntentParser
import com.iremindme.app.domain.markdown.MarkdownFormatter
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ChecklistEntry
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.model.ReminderScheduleType
import com.iremindme.app.domain.repository.InformationItemRepository
import com.iremindme.app.domain.repository.MessagesRepository
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.domain.use_case.WipeAppData
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.timeline.SpaceTimelineArgs
import com.iremindme.app.presentation.viewmodel.NoteEditorViewModel
import com.iremindme.app.presentation.viewmodel.SpaceTimelineViewModel
import com.iremindme.app.presentation.viewmodel.SpacesViewModel
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.HashUtils
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class Phase2RegressionChallengeTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Application
    private lateinit var database: MessagesDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var messagesRepository: MessagesRepository
    private lateinit var attachmentStorageRepository: AttachmentStorageRepositoryImpl
    private lateinit var spaceRepository: SpaceRepositoryImpl
    private lateinit var itemRepository: InformationItemRepositoryImpl
    private lateinit var draftRepository: DraftRepositoryImpl
    private lateinit var spaceUseCases: SpaceUseCases
    private lateinit var captureUseCases: CaptureUseCases
    private lateinit var audioPlayer: AudioPlayer
    private lateinit var tempSourceDir: File

    private val activeViewModels = mutableListOf<androidx.lifecycle.ViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        stopKoin()
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
        File(context.filesDir, "attachments").deleteRecursively()
        tempSourceDir = File(context.cacheDir, "challenge_src_${System.nanoTime()}").apply { mkdirs() }

        preferences = AppPreferences(context)
        database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .allowMainThreadQueries()
            .build()

        alarmScheduler = mockk(relaxed = true)
        messagesRepository = mockk(relaxed = true)
        coEvery { messagesRepository.isPathReferenced(any()) } returns false

        attachmentStorageRepository = AttachmentStorageRepositoryImpl(
            context = context,
            attachmentDao = database.attachmentDao(),
            draftDao = database.draftDao(),
            messagesRepository = messagesRepository,
            preferences = preferences
        )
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
        spaceUseCases = SpaceUseCases(spaceRepository)
        captureUseCases = CaptureUseCases(itemRepository, attachmentStorageRepository, draftRepository)
        audioPlayer = mockk(relaxed = true) {
            every { isPlaying } returns MutableStateFlow(false)
            every { currentPath } returns MutableStateFlow(null)
            every { progress } returns MutableStateFlow(0f)
        }
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { it.viewModelScope.cancel() }
        activeViewModels.clear()
        stopKoin()
        database.close()
        File(context.filesDir, "attachments").deleteRecursively()
        tempSourceDir.deleteRecursively()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
        Dispatchers.resetMain()
    }

    private fun awaitCondition(message: String, timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Thread.sleep(15L)
        }
        assertTrue(message, predicate())
    }

    private fun <T : androidx.lifecycle.ViewModel> track(vm: T): T {
        activeViewModels += vm
        return vm
    }

    @Test
    fun `clearing reminder on existing note deletes policy and cancels alarm`() = runTest(testDispatcher) {
        val triggerAt = System.currentTimeMillis() + 300_000L
        val saved = itemRepository.saveNote(
            itemId = null,
            spaceId = "work",
            title = "Reminder Note",
            bodyMarkdown = "Remember to submit report",
            reminderTriggerAt = triggerAt
        ).getOrThrow()

        assertNotNull(database.reminderPolicyDao().getPolicyByItemId(saved.id))
        verify(exactly = 1) { alarmScheduler.scheduleItemReminder(saved.id, triggerAt) }

        val editorVm = track(
            NoteEditorViewModel(
                args = NoteEditorArgs(spaceId = "work", itemId = saved.id),
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer
            )
        )
        assertEquals(triggerAt, editorVm.uiState.value.reminderTriggerAt)

        editorVm.setReminder(null)
        assertNull(editorVm.uiState.value.reminderTriggerAt)
        assertTrue(editorVm.uiState.value.isDirty)

        var saveCompleted = false
        editorVm.saveNote { saveCompleted = true }
        assertTrue(saveCompleted)

        assertNull(database.reminderPolicyDao().getPolicyByItemId(saved.id))
        assertNull(itemRepository.getItemSync(saved.id)?.reminderPolicy)
        verify(exactly = 1) { alarmScheduler.cancelItemReminder(saved.id) }
    }

    @Test
    fun `timeline delete undo preserves managed attachment file on disk and dismissStatus purges orphan`() = runTest {
        val standardDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(standardDispatcher)

        val sourceFile1 = File(tempSourceDir, "receipt_unique.txt").apply {
            writeText("unique receipt content ${System.nanoTime()}")
        }
        val importResult1 = attachmentStorageRepository.importUris(
            listOf(Uri.fromFile(sourceFile1)),
            mimeTypeHint = "text/plain"
        ).getOrThrow()
        val att1 = importResult1.attachments.single()
        val managedFile1 = File(att1.localPath)
        assertTrue(managedFile1.exists())

        val item1 = itemRepository.captureQuickItem(
            spaceId = "inbox",
            text = "Receipt",
            attachments = listOf(att1)
        ).getOrThrow()

        val timelineVm = track(
            SpaceTimelineViewModel(
                args = SpaceTimelineArgs(spaceId = "inbox"),
                application = context,
                spaceUseCases = spaceUseCases,
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer,
                preferences = preferences
            )
        )
        runCurrent()

        // Delete item -> Undo snackbar active, file must remain on disk
        timelineVm.requestDeleteItems(listOf(item1.id))
        timelineVm.confirmDeleteItems()
        runCurrent()
        assertTrue(timelineVm.uiState.value.timelineItems.isEmpty())
        assertEquals(1, timelineVm.uiState.value.recentlyDeletedItems.size)
        assertTrue("Managed file must stay on disk during Undo window", managedFile1.exists())

        // Undo restores item and keeps file intact
        timelineVm.undoDeleteItems()
        runCurrent()
        assertEquals(listOf(item1.id), timelineVm.uiState.value.timelineItems.map { it.id })
        assertTrue("Managed file must remain after Undo", managedFile1.exists())

        // Delete again and dismiss status -> orphan file purged from disk
        timelineVm.requestDeleteItems(listOf(item1.id))
        timelineVm.confirmDeleteItems()
        runCurrent()
        assertEquals(1, timelineVm.uiState.value.recentlyDeletedItems.size)
        assertTrue(managedFile1.exists())
        timelineVm.dismissStatus()
        runCurrent()
        awaitCondition("Orphaned managed file must be purged after Undo window dismisses") {
            !managedFile1.exists()
        }

        // Deduplicated shared file: deleting one referencing item and dismissing must NOT delete file
        val sharedSrc = File(tempSourceDir, "shared_doc.txt").apply {
            writeText("shared across two items")
        }
        val sharedAtt1 = attachmentStorageRepository.importUris(
            listOf(Uri.fromFile(sharedSrc)),
            mimeTypeHint = "text/plain"
        ).getOrThrow().attachments.single()
        val sharedItem1 = itemRepository.captureQuickItem(
            spaceId = "inbox",
            text = "First ref",
            attachments = listOf(sharedAtt1)
        ).getOrThrow()
        val sharedAtt2 = attachmentStorageRepository.importUris(
            listOf(Uri.fromFile(sharedSrc)),
            mimeTypeHint = "text/plain"
        ).getOrThrow().attachments.single()
        val sharedItem2 = itemRepository.captureQuickItem(
            spaceId = "inbox",
            text = "Second ref",
            attachments = listOf(sharedAtt2)
        ).getOrThrow()
        val sharedFile = File(sharedAtt1.localPath)
        assertEquals(sharedAtt1.localPath, sharedAtt2.localPath)
        assertTrue(sharedFile.exists())
        runCurrent()

        timelineVm.requestDeleteItems(listOf(sharedItem1.id))
        timelineVm.confirmDeleteItems()
        runCurrent()
        timelineVm.dismissStatus()
        runCurrent()
        Thread.sleep(100)
        assertTrue("Shared file must survive while second item references it", sharedFile.exists())

        timelineVm.requestDeleteItems(listOf(sharedItem2.id))
        timelineVm.confirmDeleteItems()
        runCurrent()
        timelineVm.dismissStatus()
        runCurrent()
        awaitCondition("Shared file must be deleted once last referencing item is purged") {
            !sharedFile.exists()
        }
    }

    @Test
    fun `Quick Capture expand to NoteEditor preserves staged attachments and survives recreation with initial args`() = runTest {
        val standardDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(standardDispatcher)

        // 1. SpacesViewModel.prepareExpandToNoteEditor
        val spacesPhotoSrc = File(tempSourceDir, "spaces_photo.txt").apply { writeText("spaces photo bytes") }
        val spacesUri = Uri.fromFile(spacesPhotoSrc)

        val spacesVm = track(SpacesViewModel(context, spaceUseCases, captureUseCases, audioPlayer))
        runCurrent()
        spacesVm.openQuickCaptureSheet("work")
        spacesVm.updateQuickCaptureTitle("Field Notes")
        spacesVm.updateQuickCaptureText("Captured from sheet")
        spacesVm.importQuickCaptureAttachments(listOf(spacesUri), mimeTypeHint = "text/plain")
        awaitCondition("Quick capture sheet attachment should finish importing") {
            runCurrent()
            spacesVm.uiState.value.quickCaptureSheet?.stagedAttachments?.isNotEmpty() == true
        }

        val stagedSheetAtt = spacesVm.uiState.value.quickCaptureSheet!!.stagedAttachments.single()
        val stagedSheetFile = File(stagedSheetAtt.localPath)
        assertTrue(stagedSheetFile.exists())

        var spacesArgs: NoteEditorArgs? = null
        spacesVm.prepareExpandToNoteEditor { spacesArgs = it }
        runCurrent()
        assertNotNull(spacesArgs)
        assertNull(spacesVm.uiState.value.quickCaptureSheet)
        assertTrue("Expanded attachment file must NOT be deleted", stagedSheetFile.exists())
        assertTrue(spacesArgs!!.initialBody!!.contains("attachment://${stagedSheetAtt.id}"))

        val spacesDraft = captureUseCases.getNoteDraft("work", null)
        assertNotNull(spacesDraft)
        assertEquals(listOf(stagedSheetAtt.id), spacesDraft!!.attachments.map { it.id })

        // Open NoteEditorViewModel -> edit + autosave -> recreate with same args -> draft edits & attachments win
        val editorVm1 = track(
            NoteEditorViewModel(
                args = spacesArgs!!,
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer
            )
        )
        runCurrent()
        assertEquals("Field Notes", editorVm1.uiState.value.title)
        assertEquals(1, editorVm1.uiState.value.attachments.size)

        val extraSrc = File(tempSourceDir, "extra_recreate.txt").apply { writeText("extra recreate attachment") }
        editorVm1.onTitleChange("Edited Field Notes")
        val editedBody = "Edited body content"
        editorVm1.onBodyValueChange(
            androidx.compose.ui.text.input.TextFieldValue(
                text = editedBody,
                selection = androidx.compose.ui.text.TextRange(editedBody.length)
            )
        )
        editorVm1.importAttachments(listOf(Uri.fromFile(extraSrc)), insertInline = true, mimeTypeHint = "text/plain")
        awaitCondition("Extra attachment should finish importing before autosave") {
            runCurrent()
            editorVm1.uiState.value.attachments.size == 2
        }
        advanceTimeBy(700L)
        runCurrent()

        // Recreate with the ORIGINAL initialTitle / initialBody route args
        val recreatedEditorVm = track(
            NoteEditorViewModel(
                args = spacesArgs!!,
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer
            )
        )
        runCurrent()
        assertTrue(recreatedEditorVm.uiState.value.restoredFromDraft)
        assertEquals("Edited Field Notes", recreatedEditorVm.uiState.value.title)
        assertTrue(recreatedEditorVm.uiState.value.bodyValue.text.startsWith("Edited body content"))
        assertEquals(2, recreatedEditorVm.uiState.value.attachments.size)

        // Clean up work draft before testing SpaceTimelineViewModel.prepareExpandToNoteEditor
        captureUseCases.deleteDraft(DraftRepositoryImpl.noteDraftId("work", null), cleanupOrphanFiles = false)

        // 2. SpaceTimelineViewModel.prepareExpandToNoteEditor
        val timelineSrc = File(tempSourceDir, "timeline_att.txt").apply { writeText("timeline staged file") }
        val timelineVm = track(
            SpaceTimelineViewModel(
                args = SpaceTimelineArgs(spaceId = "personal"),
                application = context,
                spaceUseCases = spaceUseCases,
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer,
                preferences = preferences
            )
        )
        runCurrent()
        timelineVm.updateComposerTitle("Timeline Title")
        timelineVm.updateComposerText("Composer body")
        timelineVm.importAttachments(listOf(Uri.fromFile(timelineSrc)), mimeTypeHint = "text/plain")
        awaitCondition("Timeline staged attachment should finish importing") {
            runCurrent()
            timelineVm.uiState.value.stagedAttachments.isNotEmpty()
        }
        val timelineStaged = timelineVm.uiState.value.stagedAttachments.single()
        val timelineFile = File(timelineStaged.localPath)
        assertTrue(timelineFile.exists())

        var timelineArgs: NoteEditorArgs? = null
        timelineVm.prepareExpandToNoteEditor { timelineArgs = it }
        runCurrent()
        assertNotNull(timelineArgs)
        assertEquals("personal", timelineArgs!!.spaceId)
        assertEquals("Timeline Title", timelineArgs!!.initialTitle)
        assertEquals("Composer body", timelineArgs!!.initialBody)
        assertTrue("Timeline staged file must stay on disk", timelineFile.exists())
        assertNull(captureUseCases.getComposerDraft("personal"))

        val timelineNoteEditor = track(
            NoteEditorViewModel(
                args = timelineArgs!!,
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer
            )
        )
        runCurrent()
        assertEquals(listOf(timelineStaged.id), timelineNoteEditor.uiState.value.attachments.map { it.id })
        assertEquals("Composer body", timelineNoteEditor.uiState.value.bodyValue.text)
    }

    @Test
    fun `NoteEditorViewModel guards against double-Back duplicate save and ON_STOP while loading`() = runTest {
        val standardDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(standardDispatcher)

        // 1. ON_STOP while loading must NOT delete pre-existing draft
        val preExistingDraft = DraftModel(
            id = DraftRepositoryImpl.noteDraftId("personal", null),
            spaceId = "personal",
            targetItemId = null,
            title = "Saved Earlier",
            bodyText = "Important unsaved paragraph",
            attachments = emptyList(),
            updatedAt = System.currentTimeMillis()
        )
        captureUseCases.saveDraft(preExistingDraft)

        val loadingVm = track(
            NoteEditorViewModel(
                args = NoteEditorArgs(spaceId = "personal"),
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer
            )
        )
        assertTrue("ViewModel should still be loading before coroutines run", loadingVm.uiState.value.isLoading)
        loadingVm.saveDraftNow()
        advanceUntilIdle()

        assertFalse(loadingVm.uiState.value.isLoading)
        assertEquals("Saved Earlier", loadingVm.uiState.value.title)
        assertEquals("Important unsaved paragraph", loadingVm.uiState.value.bodyValue.text)
        assertNotNull(captureUseCases.getNoteDraft("personal", null))

        // 2. Double-Back while saveNote is in-flight only saves and completes once
        val saveStarted = CompletableDeferred<Unit>()
        val allowSaveToFinish = CompletableDeferred<Unit>()
        var saveCallCount = 0

        val suspendingItemRepo = mockk<InformationItemRepository>(relaxed = true) {
            coEvery { getItemSync(any()) } returns null
            coEvery {
                saveNote(
                    itemId = any(),
                    spaceId = any(),
                    title = any(),
                    bodyMarkdown = any(),
                    priority = any(),
                    attachments = any(),
                    reminderTriggerAt = any()
                )
            } coAnswers {
                saveCallCount++
                saveStarted.complete(Unit)
                allowSaveToFinish.await()
                Result.success(
                    InformationItemModel(
                        id = "item_double_back",
                        spaceId = "personal",
                        itemType = ItemType.NOTE,
                        title = "Double Back",
                        previewText = "Body",
                        bodyMarkdown = "Body",
                        plainText = "Body",
                        priority = ItemPriority.NORMAL,
                        status = ItemStatus.ACTIVE,
                        createdAt = 1000L,
                        updatedAt = 1000L
                    )
                )
            }
        }
        val slowCaptureUseCases = CaptureUseCases(
            itemRepository = suspendingItemRepo,
            attachmentStorageRepository = attachmentStorageRepository,
            draftRepository = draftRepository
        )
        val doubleBackVm = track(
            NoteEditorViewModel(
                args = NoteEditorArgs(spaceId = "personal"),
                captureUseCases = slowCaptureUseCases,
                audioPlayer = audioPlayer
            )
        )
        advanceUntilIdle()
        doubleBackVm.onTitleChange("Double Back")
        doubleBackVm.onBodyValueChange(androidx.compose.ui.text.input.TextFieldValue("Body"))

        var backCompletions = 0
        doubleBackVm.onNavigateBack { backCompletions++ }
        advanceUntilIdle()
        saveStarted.await()

        // Second rapid Back tap while saveNote is still suspended
        doubleBackVm.onNavigateBack { backCompletions++ }
        advanceUntilIdle()

        allowSaveToFinish.complete(Unit)
        advanceUntilIdle()

        assertEquals("saveNote must be invoked only once across double-Back", 1, saveCallCount)
        assertEquals("onComplete must be invoked only once across double-Back", 1, backCompletions)
    }

    @Test
    fun `plus-prefixed checklist syntax parses and toggles consistently across repository and MarkdownFormatter`() = runTest(testDispatcher) {
        val markdown = "+ [ ] Task one\n  * [x] Nested two\n- [ ]   Spaced three"

        val formatterEntries = MarkdownFormatter.extractChecklistEntries(markdown)
        assertEquals(
            listOf(
                ChecklistEntry(lineIndex = 0, text = "Task one", isChecked = false),
                ChecklistEntry(lineIndex = 1, text = "Nested two", isChecked = true),
                ChecklistEntry(lineIndex = 2, text = "Spaced three", isChecked = false)
            ),
            formatterEntries
        )

        val formatterToggled = MarkdownFormatter.toggleChecklistLine(markdown, 0)
        assertTrue(formatterToggled.startsWith("+ [x] Task one"))

        val saved = itemRepository.saveNote(
            itemId = null,
            spaceId = "inbox",
            title = "Checklist Consistency",
            bodyMarkdown = markdown
        ).getOrThrow()

        assertEquals(ItemType.CHECKLIST, saved.itemType)
        assertEquals(formatterEntries, saved.checklist)

        itemRepository.toggleChecklistItem(saved.id, 0).getOrThrow()
        val afterRepoToggle = itemRepository.getItemSync(saved.id)!!
        assertEquals(formatterToggled, afterRepoToggle.bodyMarkdown)
        assertTrue(afterRepoToggle.checklist.first().isChecked)

        // toggleChecklist in MarkdownFormatter also recognizes + [x] as a checklist line
        val untoggled = MarkdownFormatter.toggleChecklist(
            "+ [x] Task one",
            androidx.compose.ui.text.TextRange(0)
        )
        assertEquals("Task one", untoggled.text)
    }

    @Test
    fun `WipeAppData cancels v9 item reminders, clears v9 tables, and re-seeds 6 default spaces`() = runTest(testDispatcher) {
        // Legacy records
        val legacyMsgId = MessageId(42L)
        database.messagesDao().insertMessage(
            MessageEntity(id = legacyMsgId, text = "legacy msg", timestamp = 1000L, repliedToId = null)
        )
        val scheduledId = MessageId(99L)
        database.scheduledMessagesDao().insertScheduledMessage(
            ScheduledMessageEntity(
                id = scheduledId,
                text = "legacy scheduled",
                creationTimestamp = 1000L,
                scheduledTimestamp = 999999L
            )
        )

        // v9 records: custom space, item + note + attachment + tag + reminder policy + draft
        val customSpace = spaceRepository.createSpace("Temp Space").getOrThrow()
        val srcFile = File(tempSourceDir, "wipe_att.txt").apply { writeText("to be wiped") }
        val importedAtt = attachmentStorageRepository.importUris(
            listOf(Uri.fromFile(srcFile)),
            mimeTypeHint = "text/plain"
        ).getOrThrow().attachments.single()
        val futureTrigger = System.currentTimeMillis() + 600_000L
        val v9Item = itemRepository.saveNote(
            itemId = null,
            spaceId = customSpace.id,
            title = "Secret Vault Note",
            bodyMarkdown = "Sensitive #vault content",
            attachments = listOf(importedAtt),
            reminderTriggerAt = futureTrigger
        ).getOrThrow()
        draftRepository.saveDraft(
            DraftModel(
                id = DraftRepositoryImpl.composerDraftId("inbox"),
                spaceId = "inbox",
                title = "Draft",
                bodyText = "Unsent draft",
                updatedAt = System.currentTimeMillis()
            )
        )

        preferences.customDateFormat = "yyyy-MM-dd"
        preferences.firstLaunch = false
        val cacheSentinel = File(context.cacheDir, "cache_sentinel.tmp").apply { writeText("cached") }
        assertTrue(File(importedAtt.localPath).exists())
        assertTrue(cacheSentinel.exists())

        val wipe = WipeAppData(
            context = context,
            messagesDao = database.messagesDao(),
            scheduledMessagesDao = database.scheduledMessagesDao(),
            alarmScheduler = alarmScheduler,
            preferences = preferences,
            database = database,
            reminderPolicyDao = database.reminderPolicyDao()
        )
        wipe()

        verify { alarmScheduler.cancel(scheduledId) }
        verify { alarmScheduler.cancelItemReminder(v9Item.id) }

        assertTrue(database.messagesDao().getAllMessagesSync().isEmpty())
        assertTrue(database.scheduledMessagesDao().getAllScheduledMessagesSync().isEmpty())
        assertTrue(database.informationItemDao().getAllItemsSync().isEmpty())
        assertTrue(database.draftDao().getAllDraftsSync().isEmpty())
        assertTrue(database.reminderPolicyDao().getEnabledPoliciesSync().isEmpty())
        assertNull(database.attachmentDao().findBySha256(importedAtt.sha256!!))

        val spacesAfterWipe = database.spaceDao().getAllSpacesSync()
        assertEquals(6, spacesAfterWipe.size)
        assertEquals(
            setOf("inbox", "personal", "work", "projects", "learning", "hobbies"),
            spacesAfterWipe.map { it.id }.toSet()
        )
        assertEquals("MMM d, yyyy", preferences.customDateFormat)
        assertTrue(preferences.firstLaunch)
        assertFalse(File(importedAtt.localPath).exists())
        assertFalse(cacheSentinel.exists())
    }

    @Test
    fun `AlarmReceiver EXTRA_ITEM_ID notifies only for ACTIVE item with enabled policy`() = runBlocking {
        startKoin {
            modules(
                module {
                    single { messagesRepository }
                    single { database.informationItemDao() }
                    single { database.reminderPolicyDao() }
                }
            )
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(notificationManager)

        // 1. ACTIVE item + enabled policy -> notification posted & policy marked triggered
        val activeItemId = "item_alarm_active"
        database.informationItemDao().upsertItemWithDetails(
            item = InformationItemEntity(
                id = activeItemId,
                spaceId = "work",
                itemType = ItemType.NOTE,
                title = "Standup Prep",
                previewText = "Review PRs before 10am",
                priority = ItemPriority.HIGH,
                status = ItemStatus.ACTIVE,
                createdAt = 1000L,
                updatedAt = 1000L
            ),
            noteContent = NoteContentEntity(
                itemId = activeItemId,
                bodyMarkdown = "Review PRs before 10am",
                plainText = "Review PRs before 10am",
                wordCount = 4,
                updatedAt = 1000L
            ),
            reminderPolicy = ReminderPolicyEntity(
                id = "pol_active",
                itemId = activeItemId,
                scheduleType = ReminderScheduleType.ONE_SHOT,
                nextTriggerAt = 5000L,
                priority = ItemPriority.HIGH,
                isEnabled = true,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        context.sendBroadcast(
            Intent(context, AlarmReceiver::class.java).apply {
                putExtra(AlarmScheduler.EXTRA_ITEM_ID, activeItemId)
            }
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val deadline = System.currentTimeMillis() + 3_000L
        while (shadowNm.allNotifications.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }

        assertEquals(1, shadowNm.allNotifications.size)
        val posted = shadowNm.allNotifications.single()
        val extras = posted.extras
        assertEquals("Standup Prep", extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString())
        assertEquals("Review PRs before 10am", extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString())
        val contentIntent = Shadows.shadowOf(posted.contentIntent).savedIntent
        assertEquals("iremindme://reminder/open/$activeItemId", contentIntent.data?.toString())
        assertEquals("work", contentIntent.getStringExtra(AlarmScheduler.EXTRA_NAV_SPACE_ID))
        assertEquals(activeItemId, contentIntent.getStringExtra(AlarmScheduler.EXTRA_NAV_ITEM_ID))
        assertNotNull(database.reminderPolicyDao().getPolicyByItemId(activeItemId)?.lastTriggeredAt)

        notificationManager.cancelAll()

        // 2. Disabled policy -> skipped
        val disabledPolicyItemId = "item_alarm_disabled"
        database.informationItemDao().upsertItemWithDetails(
            item = InformationItemEntity(
                id = disabledPolicyItemId,
                spaceId = "work",
                itemType = ItemType.TEXT,
                title = "Muted Item",
                previewText = "Should not fire",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                createdAt = 1000L,
                updatedAt = 1000L
            ),
            reminderPolicy = ReminderPolicyEntity(
                id = "pol_disabled",
                itemId = disabledPolicyItemId,
                scheduleType = ReminderScheduleType.ONE_SHOT,
                nextTriggerAt = 5000L,
                priority = ItemPriority.NORMAL,
                isEnabled = false,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        context.sendBroadcast(
            Intent(context, AlarmReceiver::class.java).apply {
                putExtra(AlarmScheduler.EXTRA_ITEM_ID, disabledPolicyItemId)
            }
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(150)
        assertTrue(shadowNm.allNotifications.isEmpty())
        assertNull(database.reminderPolicyDao().getPolicyByItemId(disabledPolicyItemId)?.lastTriggeredAt)

        // 3. Non-ACTIVE item (TRASHED) with enabled policy -> skipped
        val trashedItemId = "item_alarm_trashed"
        database.informationItemDao().upsertItemWithDetails(
            item = InformationItemEntity(
                id = trashedItemId,
                spaceId = "work",
                itemType = ItemType.TEXT,
                title = "Trashed Item",
                previewText = "Should not fire",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.TRASHED,
                createdAt = 1000L,
                updatedAt = 1000L,
                trashedAt = 2000L
            ),
            reminderPolicy = ReminderPolicyEntity(
                id = "pol_trashed",
                itemId = trashedItemId,
                scheduleType = ReminderScheduleType.ONE_SHOT,
                nextTriggerAt = 5000L,
                priority = ItemPriority.NORMAL,
                isEnabled = true,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )

        context.sendBroadcast(
            Intent(context, AlarmReceiver::class.java).apply {
                putExtra(AlarmScheduler.EXTRA_ITEM_ID, trashedItemId)
            }
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(150)
        assertTrue(shadowNm.allNotifications.isEmpty())
        assertNull(database.reminderPolicyDao().getPolicyByItemId(trashedItemId)?.lastTriggeredAt)
    }

    @Test
    fun `AttachmentStorageRepositoryImpl concurrent and cancelled imports leave zero part files and respect sibling directory boundary`() = runBlocking {
        // 1. Concurrent imports + cancellation
        val blockingUri = Uri.parse("content://com.iremindme.app.challenge/blocking.bin")
        val firstChunkWritten = CountDownLatch(1)
        val releaseBlock = CountDownLatch(1)
        var blockReads = 0
        Shadows.shadowOf(context.contentResolver).registerInputStream(
            blockingUri,
            object : InputStream() {
                override fun read(): Int = -1
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    blockReads++
                    if (blockReads == 1) {
                        val count = minOf(len, 4096)
                        java.util.Arrays.fill(b, off, off + count, 0x5A.toByte())
                        return count
                    }
                    firstChunkWritten.countDown()
                    releaseBlock.await(5, TimeUnit.SECONDS)
                    return 0
                }
            }
        )

        val parallelPayloads = (1..3).map { idx ->
            val bytes = ByteArray(32 * 1024) { b -> ((idx * 37 + b) % 251).toByte() }
            val file = File(tempSourceDir, "parallel_$idx.txt").apply { writeBytes(bytes) }
            file to bytes
        }

        val slowJob = async(Dispatchers.Default) {
            attachmentStorageRepository.importUris(listOf(blockingUri), "application/octet-stream")
        }
        val fastJobs = parallelPayloads.map { (file, _) ->
            async(Dispatchers.Default) {
                attachmentStorageRepository.importUris(listOf(Uri.fromFile(file)), "text/plain")
            }
        }

        assertTrue(firstChunkWritten.await(5, TimeUnit.SECONDS))
        slowJob.cancel()
        releaseBlock.countDown()

        try {
            slowJob.await()
        } catch (_: CancellationException) {
            // expected
        }

        val fastResults = fastJobs.awaitAll()
        fastResults.forEachIndexed { idx, res ->
            val imported = res.getOrThrow().attachments.single()
            val expectedBytes = parallelPayloads[idx].second
            assertArrayEquals(expectedBytes, File(imported.localPath).readBytes())
            assertEquals(HashUtils.calculateSha256(ByteArrayInputStream(expectedBytes)), imported.sha256)
        }

        val tmpDir = File(context.filesDir, "attachments/.tmp")
        val remainingPartFiles = tmpDir.listFiles().orEmpty().filter { it.name.endsWith(".part") }
        assertTrue("Zero .part files should remain after concurrent/cancelled imports", remainingPartFiles.isEmpty())

        // 2. Sibling directory prefix & traversal protection in deleteManagedFileIfOrphaned
        val siblingDir = File(context.filesDir.parentFile, "${context.filesDir.name}_other").apply { mkdirs() }
        val outsideFile = File(siblingDir, "outside.txt").apply { writeText("must survive") }
        try {
            attachmentStorageRepository.deleteManagedFileIfOrphaned(outsideFile.absolutePath)
            assertTrue("Sibling directory prefix must NOT match filesDir", outsideFile.exists())

            val traversalPath = File(context.filesDir, "../${siblingDir.name}/outside.txt").absolutePath
            attachmentStorageRepository.deleteManagedFileIfOrphaned(traversalPath)
            assertTrue("Path traversal outside filesDir must NOT delete file", outsideFile.exists())

            val insideOrphan = File(context.filesDir, "attachments/files/orphan.txt").apply {
                parentFile?.mkdirs()
                writeText("orphan")
            }
            attachmentStorageRepository.deleteManagedFileIfOrphaned(insideOrphan.absolutePath)
            assertFalse("Unreferenced file inside filesDir must be deleted", insideOrphan.exists())
        } finally {
            siblingDir.deleteRecursively()
        }
    }

    @Test
    fun `ShareIntentParser handles malformed extra types, empty streams, and SecurityException providers`() {
        val parser = ShareIntentParser(context)

        // Malformed EXTRA_STREAM (String instead of Uri)
        val malformedStreamIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, "not-a-uri-parcelable")
        }
        assertNull(parser.parse(malformedStreamIntent))

        // Empty ACTION_SEND_MULTIPLE with blank text
        val emptyMultiple = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_TEXT, "   ")
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf<Uri>())
        }
        assertNull(parser.parse(emptyMultiple))

        // Provider throwing SecurityException on query/getType
        val authority = "com.iremindme.app.revokedshare"
        ShadowContentResolver.registerProviderInternal(
            authority,
            object : ContentProvider() {
                override fun onCreate(): Boolean = true
                override fun query(
                    uri: Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?
                ): Cursor? = throw SecurityException("Grant expired")

                override fun getType(uri: Uri): String? = throw SecurityException("Grant expired")
                override fun insert(uri: Uri, values: ContentValues?): Uri? = null
                override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
                override fun update(
                    uri: Uri,
                    values: ContentValues?,
                    selection: String?,
                    selectionArgs: Array<out String>?
                ): Int = 0

                override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? =
                    throw SecurityException("Grant expired")
            }
        )

        val revokedUri = Uri.parse("content://$authority/docs/contract.pdf")
        val revokedIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, revokedUri)
        }
        val parsed = parser.parse(revokedIntent)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.uris.size)
        assertEquals("contract.pdf", parsed.uris.single().displayName)
    }
}
