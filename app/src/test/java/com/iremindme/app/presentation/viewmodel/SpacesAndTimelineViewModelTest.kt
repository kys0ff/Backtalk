package com.iremindme.app.presentation.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.data.repository.InformationItemRepositoryImpl
import com.iremindme.app.data.repository.SpaceRepositoryImpl
import com.iremindme.app.domain.model.AttachmentImportResult
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.PendingSharePayload
import com.iremindme.app.domain.model.SharedContentKind
import com.iremindme.app.domain.model.SharedUriItem
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.model.SpaceReminderFrequency
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.editor.NoteSaveStatus
import com.iremindme.app.presentation.state.timeline.SpaceTimelineArgs
import com.iremindme.app.util.AudioPlayer
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SpacesAndTimelineViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Application
    private lateinit var database: MessagesDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var attachmentStorageRepository: AttachmentStorageRepository
    private lateinit var importStateFlow: MutableStateFlow<AttachmentImportState>
    private lateinit var audioPlayer: AudioPlayer
    private lateinit var spaceRepository: SpaceRepositoryImpl
    private lateinit var itemRepository: InformationItemRepositoryImpl
    private lateinit var draftRepository: DraftRepositoryImpl
    private lateinit var spaceUseCases: SpaceUseCases
    private lateinit var captureUseCases: CaptureUseCases

    private val activeViewModels = mutableListOf<androidx.lifecycle.ViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }

        preferences = AppPreferences(context)
        database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .allowMainThreadQueries()
            .build()

        alarmScheduler = mockk(relaxed = true)
        importStateFlow = MutableStateFlow(AttachmentImportState.Idle)
        attachmentStorageRepository = mockk(relaxed = true) {
            every { importState } returns importStateFlow
        }
        audioPlayer = mockk(relaxed = true) {
            every { isPlaying } returns MutableStateFlow(false)
            every { currentPath } returns MutableStateFlow(null)
            every { progress } returns MutableStateFlow(0f)
            every { playbackSpeed } returns MutableStateFlow(1.0f)
        }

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
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { it.viewModelScope.cancel() }
        activeViewModels.clear()
        database.close()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
        Dispatchers.resetMain()
    }

    private fun <T : androidx.lifecycle.ViewModel> track(vm: T): T {
        activeViewModels += vm
        return vm
    }

    @Test
    fun `SpacesViewModel manages default spaces, search, CRUD, pin, archive, reorder, and quick capture`() = runTest(testDispatcher) {
        val vm = track(SpacesViewModel(context, spaceUseCases, captureUseCases, audioPlayer))

        assertEquals(6, vm.uiState.value.allSpaces.size)
        assertTrue(vm.uiState.value.pinnedSpaces.isEmpty())
        assertTrue(vm.uiState.value.recentSpaces.isEmpty())

        // Create custom space with reminder default
        vm.openCreateSpaceDialog()
        vm.updateEditorName("Reading List")
        vm.updateEditorDescription("Books and essays")
        vm.updateEditorIcon("school")
        vm.updateEditorColor("secondary")
        vm.updateEditorReminderDefault(SpaceReminderDefault(SpaceReminderFrequency.WEEKLY, hourOfDay = 19, minute = 0))
        vm.saveSpaceEditor()

        assertNull(vm.uiState.value.editorDialog)
        val created = vm.uiState.value.allSpaces.first { it.name == "Reading List" }
        assertEquals("school", created.icon)
        assertEquals("secondary", created.colorToken)

        // Pin + rename
        vm.togglePinSpace(created.id)
        assertEquals(listOf(created.id), vm.uiState.value.pinnedSpaces.map { it.id })

        vm.openEditSpaceDialog(created)
        vm.updateEditorName("Reading Vault")
        vm.saveSpaceEditor()
        assertTrue(vm.uiState.value.allSpaces.any { it.id == created.id && it.name == "Reading Vault" })

        // Reorder up
        val beforeOrder = vm.uiState.value.allSpaces.map { it.id }
        val lastIdx = beforeOrder.indexOf(created.id)
        vm.moveSpaceOrder(created.id, moveUp = true)
        val afterOrder = vm.uiState.value.allSpaces.map { it.id }
        assertEquals(lastIdx - 1, afterOrder.indexOf(created.id))

        // Search filter
        vm.onSearchQueryChange("Reading Vault")
        assertEquals(listOf(created.id), vm.uiState.value.allSpaces.map { it.id })
        vm.onSearchQueryChange("")
        assertEquals(7, vm.uiState.value.allSpaces.size)

        // Quick capture populates recentSpaces
        vm.openQuickCaptureSheet(created.id)
        vm.updateQuickCaptureText("Finish chapter 4")
        var capturedId: String? = null
        vm.submitQuickCapture { capturedId = it.id }
        assertNotNull(capturedId)
        assertNull(vm.uiState.value.quickCaptureSheet)
        assertTrue(vm.uiState.value.recentSpaces.any { it.id == created.id })

        // Archive and toggle archived section
        vm.setSpaceArchived(created.id, archived = true)
        assertFalse(vm.uiState.value.allSpaces.any { it.id == created.id })
        assertTrue(vm.uiState.value.archivedSpaces.any { it.id == created.id })
        vm.toggleArchivedSection()
        assertTrue(vm.uiState.value.showArchivedSection)

        // Delete custom space moves captured item to inbox
        val archivedSpace = vm.uiState.value.archivedSpaces.first { it.id == created.id }
        vm.requestDeleteSpace(archivedSpace)
        vm.confirmDeleteSpace()
        assertFalse(vm.uiState.value.archivedSpaces.any { it.id == created.id })
        assertEquals("inbox", captureUseCases.getItemSync(capturedId!!)?.spaceId)
    }

    @Test
    fun `SpaceTimelineViewModel handles chronological timeline, search, multi-select move, delete undo, reminder, and draft restore`() = runTest(testDispatcher) {
        val item1 = itemRepository.captureQuickItem("inbox", "Alpha first note").getOrThrow()
        val item2 = itemRepository.captureQuickItem("inbox", "Beta alpha second").getOrThrow()
        itemRepository.togglePinItem(item1.id, true)

        val vm = track(
            SpaceTimelineViewModel(
                args = SpaceTimelineArgs(spaceId = "inbox"),
                application = context,
                spaceUseCases = spaceUseCases,
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer,
                preferences = preferences
            )
        )

        // Chronological reverse-layout order (newest at index 0), pinned tracked separately
        assertEquals(2, vm.uiState.value.timelineItems.size)
        assertTrue(vm.uiState.value.timelineItems.first().createdAt >= vm.uiState.value.timelineItems.last().createdAt)
        assertEquals(listOf(item1.id), vm.uiState.value.pinnedItems.map { it.id })

        // In-space search + prev/next navigation
        vm.toggleSearch(true)
        vm.updateSearchQuery("alpha")
        assertEquals(2, vm.uiState.value.searchResultIds.size)
        assertEquals(0, vm.uiState.value.currentSearchResultIndex)
        vm.navigateSearch(moveToOlder = true)
        assertEquals(1, vm.uiState.value.currentSearchResultIndex)
        assertEquals(vm.uiState.value.searchResultIds[1], vm.uiState.value.scrollTargetItemId)
        vm.navigateSearch(moveToOlder = false)
        assertEquals(0, vm.uiState.value.currentSearchResultIndex)
        vm.toggleSearch(false)

        // Quick reminder
        val reminderAt = System.currentTimeMillis() + 120_000L
        vm.setItemQuickReminder(item1.id, reminderAt)
        assertEquals(reminderAt, captureUseCases.getItemSync(item1.id)?.reminderPolicy?.nextTriggerAt)

        // Multi-select + move to space
        vm.toggleSelection(item2.id)
        assertTrue(vm.uiState.value.isSelectionMode)
        vm.openMoveToSpaceSheet(vm.uiState.value.selectedItemIds.toList())
        assertTrue(vm.uiState.value.showMoveToSpaceSheet)
        vm.moveItemsToSpace("work")
        assertEquals(listOf(item1.id), vm.uiState.value.timelineItems.map { it.id })
        assertEquals("work", captureUseCases.getItemSync(item2.id)?.spaceId)

        // Delete + Undo
        vm.requestDeleteItems(listOf(item1.id))
        vm.confirmDeleteItems()
        assertTrue(vm.uiState.value.timelineItems.isEmpty())
        assertEquals(1, vm.uiState.value.recentlyDeletedItems.size)
        vm.undoDeleteItems()
        assertEquals(listOf(item1.id), vm.uiState.value.timelineItems.map { it.id })

        // Draft persistence & restoration on recreated ViewModel
        vm.updateComposerText("Unfinished draft note")
        advanceTimeBy(600L)
        assertNotNull(captureUseCases.getComposerDraft("inbox"))

        val recreatedVm = track(
            SpaceTimelineViewModel(
                args = SpaceTimelineArgs(spaceId = "inbox"),
                application = context,
                spaceUseCases = spaceUseCases,
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer,
                preferences = preferences
            )
        )
        assertEquals("Unfinished draft note", recreatedVm.uiState.value.composerText)
        assertTrue(recreatedVm.uiState.value.restoredDraftBanner)

        // Expand to note editor
        var noteArgs: NoteEditorArgs? = null
        recreatedVm.prepareExpandToNoteEditor { noteArgs = it }
        assertNotNull(noteArgs)
        assertEquals("inbox", noteArgs!!.spaceId)
        assertEquals("Unfinished draft note", noteArgs!!.initialBody)
        assertEquals("", recreatedVm.uiState.value.composerText)
    }

    @Test
    fun `NoteEditorViewModel supports autosave, reading-mode checklist toggle on unsaved note, undo redo, attachment removal, back commit, and discard`() = runTest(testDispatcher) {
        val stagedPath = "/data/user/0/com.iremindme.app/files/attachments/images/pic.jpg"
        val stagedAtt = AttachmentModel(
            id = "att_inline",
            kind = AttachmentKind.IMAGE,
            localPath = stagedPath,
            mimeType = "image/jpeg",
            displayName = "pic.jpg",
            sizeBytes = 500L
        )
        val uri = Uri.parse("content://test/pic.jpg")
        coEvery { attachmentStorageRepository.importUris(listOf(uri), null) } returns
            Result.success(AttachmentImportResult(listOf(stagedAtt), reusedDuplicateCount = 0))

        val vm = track(
            NoteEditorViewModel(
                args = NoteEditorArgs(spaceId = "personal"),
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer
            )
        )

        // Typing + autosave
        vm.onTitleChange("Sprint Notes")
        vm.onBodyValueChange(TextFieldValue("- [ ] First task\nSecond line", TextRange(16)))
        advanceTimeBy(700L)
        assertEquals(NoteSaveStatus.Saved, vm.uiState.value.saveStatus)
        assertNotNull(captureUseCases.getNoteDraft("personal", null))

        // Reading-mode checklist toggle on unsaved note (itemId == null)
        vm.toggleReadingMode()
        assertTrue(vm.uiState.value.isReadingMode)
        vm.toggleChecklistInReadingMode(0)
        assertTrue(vm.uiState.value.bodyValue.text.startsWith("- [x] First task"))
        assertTrue(vm.uiState.value.checklistEntries.first().isChecked)
        assertTrue(vm.uiState.value.canUndo)

        // Undo / redo
        vm.toggleReadingMode()
        vm.undo()
        assertTrue(vm.uiState.value.bodyValue.text.startsWith("- [ ] First task"))
        assertTrue(vm.uiState.value.canRedo)
        vm.redo()
        assertTrue(vm.uiState.value.bodyValue.text.startsWith("- [x] First task"))

        // Import inline attachment then remove -> token reconciled and orphan cleanup invoked
        vm.importAttachments(listOf(uri), insertInline = true)
        assertTrue(vm.uiState.value.bodyValue.text.contains("attachment://att_inline"))
        assertEquals(1, vm.uiState.value.attachments.size)

        vm.removeAttachment("att_inline")
        assertFalse(vm.uiState.value.bodyValue.text.contains("attachment://att_inline"))
        assertTrue(vm.uiState.value.attachments.isEmpty())
        coVerify { attachmentStorageRepository.deleteManagedFileIfOrphaned(stagedPath) }

        // Deterministic Back auto-commit persists note and removes draft
        var backCompleted = false
        vm.onNavigateBack { backCompleted = true }
        assertTrue(backCompleted)
        assertNull(captureUseCases.getNoteDraft("personal", null))
        val savedInRoom = captureUseCases.observeTimelineItems("personal").first()
        assertEquals(1, savedInRoom.size)
        assertEquals("Sprint Notes", savedInRoom.single().title)

        // Discard flow on a new draft deletes draft + cleans staged files without saving item
        val discardVm = track(
            NoteEditorViewModel(
                args = NoteEditorArgs(spaceId = "personal"),
                captureUseCases = captureUseCases,
                audioPlayer = audioPlayer
            )
        )
        discardVm.importAttachments(listOf(uri), insertInline = true)
        discardVm.onTitleChange("Throwaway")
        advanceTimeBy(700L)
        discardVm.requestDiscardDraft()
        assertTrue(discardVm.uiState.value.showDiscardConfirmation)
        var discarded = false
        discardVm.discardDraft { discarded = true }
        assertTrue(discarded)
        assertNull(captureUseCases.getNoteDraft("personal", null))
        assertEquals(1, captureUseCases.observeTimelineItems("personal").first().size)
    }

    @Test
    fun `ShareCaptureViewModel handles share save, edit in note editor, SecurityException recovery, and deep links`() = runTest(testDispatcher) {
        val vm = track(ShareCaptureViewModel(spaceUseCases, captureUseCases))

        // Deep link one-shot consumption
        vm.onDeepLinkReceived("work", "item_99")
        assertEquals("work", vm.pendingDeepLink.value?.spaceId)
        assertEquals("item_99", vm.pendingDeepLink.value?.itemId)
        vm.consumeDeepLink()
        assertNull(vm.pendingDeepLink.value)

        // Save text/link share to chosen space
        val linkPayload = PendingSharePayload(
            kind = SharedContentKind.LINK,
            title = "Kotlin Docs",
            text = "https://kotlinlang.org",
            extractedUrl = "https://kotlinlang.org",
            uris = emptyList(),
            rawMimeType = "text/plain"
        )
        vm.onShareIntentReceived(linkPayload)
        assertEquals("inbox", vm.uiState.value.selectedSpaceId)
        vm.selectSpace("learning")
        vm.updateCaption("Study later #kotlin")
        var savedTuple: Pair<String, String>? = null
        vm.saveShareToSpace { spaceId, itemId -> savedTuple = spaceId to itemId }
        assertNotNull(savedTuple)
        assertEquals("learning", savedTuple?.first)
        assertNull(vm.uiState.value.pendingShare)
        val savedItem = captureUseCases.getItemSync(savedTuple!!.second)!!
        assertTrue(savedItem.bodyMarkdown.contains("https://kotlinlang.org"))
        assertTrue(savedItem.bodyMarkdown.contains("Study later #kotlin"))

        // SecurityException recovery banner
        val badUri = Uri.parse("content://revoked/secret.pdf")
        coEvery { attachmentStorageRepository.importUris(listOf(badUri), "application/pdf") } throws
            SecurityException("Grant expired")

        val badPayload = PendingSharePayload(
            kind = SharedContentKind.PDF,
            title = "Secret",
            text = null,
            extractedUrl = null,
            uris = listOf(SharedUriItem(badUri, "application/pdf", "secret.pdf", SharedContentKind.PDF)),
            rawMimeType = "application/pdf"
        )
        vm.onShareIntentReceived(badPayload)
        vm.saveShareToSpace()
        assertFalse(vm.uiState.value.isSaving)
        assertNotNull(vm.uiState.value.errorMessage)
        vm.dismissError()
        assertNull(vm.uiState.value.errorMessage)

        // Open in NoteEditor stages imported attachment and emits NoteEditorArgs
        val goodUri = Uri.parse("content://media/photo.jpg")
        val importedPhoto = AttachmentModel(
            id = "share_img_1",
            kind = AttachmentKind.IMAGE,
            localPath = "/data/user/0/com.iremindme.app/files/attachments/images/photo.jpg",
            mimeType = "image/jpeg",
            displayName = "photo.jpg",
            sizeBytes = 256L
        )
        coEvery { attachmentStorageRepository.importUris(listOf(goodUri), "image/jpeg") } returns
            Result.success(AttachmentImportResult(listOf(importedPhoto), reusedDuplicateCount = 0))

        vm.onShareIntentReceived(
            PendingSharePayload(
                kind = SharedContentKind.IMAGE,
                title = "Whiteboard",
                text = "Sprint plan",
                extractedUrl = null,
                uris = listOf(SharedUriItem(goodUri, "image/jpeg", "photo.jpg", SharedContentKind.IMAGE)),
                rawMimeType = "image/jpeg"
            )
        )
        var editorArgs: NoteEditorArgs? = null
        vm.openInNoteEditor { editorArgs = it }
        assertNotNull(editorArgs)
        assertTrue(editorArgs!!.initialBody!!.contains("attachment://share_img_1"))
        assertNull(vm.uiState.value.pendingShare)
        assertNotNull(captureUseCases.getNoteDraft("inbox", null))
    }
}
