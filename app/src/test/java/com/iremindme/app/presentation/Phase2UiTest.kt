package com.iremindme.app.presentation

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.repository.DraftRepositoryImpl
import com.iremindme.app.data.repository.InformationItemRepositoryImpl
import com.iremindme.app.data.repository.SpaceRepositoryImpl
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.DraftModel
import com.iremindme.app.domain.model.PendingSharePayload
import com.iremindme.app.domain.model.SharedContentKind
import com.iremindme.app.domain.model.SharedUriItem
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.presentation.components.status_scaffold.GlobalStatusHost
import com.iremindme.app.presentation.screen.editor.NoteEditorScreen
import com.iremindme.app.presentation.screen.share.ShareCaptureBottomSheet
import com.iremindme.app.presentation.screen.spaces.SpacesScreen
import com.iremindme.app.presentation.screen.timeline.SpaceTimelineScreen
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.share.ShareCaptureUiState
import com.iremindme.app.presentation.state.timeline.SpaceTimelineArgs
import com.iremindme.app.presentation.theme.IRemindMeTheme
import com.iremindme.app.presentation.viewmodel.NoteEditorViewModel
import com.iremindme.app.presentation.viewmodel.SpaceTimelineViewModel
import com.iremindme.app.presentation.viewmodel.SpacesViewModel
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.DateFormatter
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w411dp-h891dp")
class Phase2UiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Application
    private lateinit var database: MessagesDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var dateFormatter: DateFormatter
    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var attachmentStorageRepository: AttachmentStorageRepository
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
        stopKoin()
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }

        preferences = AppPreferences(context)
        dateFormatter = DateFormatter(context, preferences)
        database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .addCallback(MessagesDatabase.seedCallback())
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .allowMainThreadQueries()
            .build()

        alarmScheduler = mockk(relaxed = true)
        attachmentStorageRepository = mockk(relaxed = true) {
            every { importState } returns MutableStateFlow(AttachmentImportState.Idle)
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
        stopKoin()
        database.close()
        context.getSharedPreferences("backtalk_settings", Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
        Dispatchers.resetMain()
    }

    @Test
    fun `SpacesScreen renders default spaces, filters via search, creates space, and opens quick capture sheet`() {
        val vm = SpacesViewModel(context, spaceUseCases, captureUseCases, audioPlayer)
        activeViewModels += vm
        var reviewClicked = false

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                GlobalStatusHost {
                    CompositionLocalProvider(LocalDateFormatter provides dateFormatter) {
                        SpacesScreen(
                            viewModel = vm,
                            todayDueCount = 3,
                            todayOverdueCount = 1,
                            onReviewClick = { reviewClicked = true }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Spaces").assertIsDisplayed()
        composeRule.onNodeWithText("Inbox").assertIsDisplayed()
        composeRule.onNodeWithText("Personal").assertIsDisplayed()
        composeRule.onNodeWithText("Work").assertIsDisplayed()
        composeRule.onNodeWithText("3 due · 1 overdue").assertIsDisplayed()
        composeRule.onNodeWithText("Review").performClick()
        assertTrue(reviewClicked)

        // Search filter
        composeRule.onNodeWithContentDescription("Search").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("Work")
        composeRule.onAllNodesWithText("Work").assertCountEquals(2)
        composeRule.onAllNodesWithText("Work").onLast().assertIsDisplayed()
        composeRule.onNodeWithText("Inbox").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Clear").performClick()
        composeRule.onNodeWithText("Inbox").assertIsDisplayed()

        // Create space dialog
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("Create Space").performClick()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.onNodeWithText("Create Space").assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction())[1].performTextInput("Travel")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.mainClock.advanceTimeBy(200L)
        assertTrue(vm.uiState.value.allSpaces.any { it.name == "Travel" })

        // Dismiss status banner timer before opening QuickCaptureSheet modal
        vm.dismissStatus()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.mainClock.autoAdvance = true

        // Open Quick Capture sheet
        composeRule.onNodeWithText("Quick Capture", useUnmergedTree = true).performClick()
        assertTrue(vm.uiState.value.quickCaptureSheet != null)
        composeRule.onNodeWithText("Full Note Editor").assertIsDisplayed()
    }

    @Test
    fun `SpaceTimelineScreen and QuickCaptureComposer render items, date header, draft banner, and send without metadata`() = runBlocking {
        itemRepository.saveNote(
            spaceId = "inbox",
            title = "Architecture Spec",
            bodyMarkdown = "Detailed **Markdown** note with content."
        ).getOrThrow()
        draftRepository.saveDraft(
            DraftModel(
                id = DraftRepositoryImpl.composerDraftId("inbox"),
                spaceId = "inbox",
                bodyText = "Draft message",
                updatedAt = System.currentTimeMillis()
            )
        )

        val vm = SpaceTimelineViewModel(
            args = SpaceTimelineArgs("inbox"),
            application = context,
            spaceUseCases = spaceUseCases,
            captureUseCases = captureUseCases,
            audioPlayer = audioPlayer,
            preferences = preferences
        )
        activeViewModels += vm

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                GlobalStatusHost {
                    CompositionLocalProvider(LocalDateFormatter provides dateFormatter) {
                        SpaceTimelineScreen(
                            spaceId = "inbox",
                            viewModel = vm
                        )
                    }
                }
            }
        }

        // Note preview card & restored draft banner
        composeRule.onNodeWithText("Architecture Spec").assertIsDisplayed()
        composeRule.onNodeWithText("Draft restored").assertIsDisplayed()
        composeRule.onNodeWithText("Draft message").assertIsDisplayed()

        // Send restored/edited text with zero mandatory metadata
        composeRule.onNodeWithContentDescription("Send").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Draft restored").assertDoesNotExist()
        assertEquals(2, itemRepository.observeTimelineItems("inbox").first().size)
    }

    @Test
    fun `NoteEditorScreen supports editing, formatting toolbar, undo redo, and reading mode checklist toggle`() {
        val vm = NoteEditorViewModel(
            args = NoteEditorArgs(spaceId = "personal"),
            captureUseCases = captureUseCases,
            audioPlayer = audioPlayer
        )
        activeViewModels += vm

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                GlobalStatusHost {
                    CompositionLocalProvider(LocalDateFormatter provides dateFormatter) {
                        NoteEditorScreen(
                            args = NoteEditorArgs(spaceId = "personal"),
                            viewModel = vm
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("New Note").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Undo").assertIsNotEnabled()

        val textFields = composeRule.onAllNodes(hasSetTextAction())
        textFields[0].performTextInput("Daily Tasks")
        textFields[1].performTextInput("Review PR")

        // Apply Bold and Checklist formatting from toolbar
        composeRule.onNodeWithContentDescription("Bold").performScrollTo().performClick()
        assertTrue(vm.uiState.value.bodyValue.text.contains("****"))

        composeRule.onNodeWithContentDescription("Undo").assertIsEnabled().performClick()
        assertEquals("Review PR", vm.uiState.value.bodyValue.text)

        composeRule.onNodeWithContentDescription("Checklist").performScrollTo().performClick()
        assertTrue(vm.uiState.value.bodyValue.text.startsWith("- [ ] "))

        composeRule.onNodeWithContentDescription("Undo").assertIsEnabled().performClick()
        assertEquals("Review PR", vm.uiState.value.bodyValue.text)

        composeRule.onNodeWithContentDescription("Redo").assertIsEnabled().performClick()
        assertTrue(vm.uiState.value.bodyValue.text.startsWith("- [ ] "))

        // Switch to Reading Mode and toggle interactive checklist
        composeRule.onNodeWithContentDescription("Reading mode").performClick()
        composeRule.onNodeWithText("Daily Tasks").assertIsDisplayed()
        val checkbox = composeRule.onAllNodes(isToggleable()).onFirst()
        checkbox.assertIsOff()
        checkbox.performClick()
        checkbox.assertIsOn()
        assertTrue(vm.uiState.value.bodyValue.text.startsWith("- [x] "))
    }

    @Test
    fun `ShareCaptureBottomSheet renders space chips, caption, action buttons, progress, and error recovery`() = runBlocking {
        val spaces = spaceRepository.observeSpaces().first().toPersistentList()
        val payload = PendingSharePayload(
            kind = SharedContentKind.PDF,
            title = "Receipt.pdf",
            text = null,
            extractedUrl = null,
            uris = listOf(
                SharedUriItem(
                    uri = Uri.parse("content://example/Receipt.pdf"),
                    mimeType = "application/pdf",
                    displayName = "Receipt.pdf",
                    kind = SharedContentKind.PDF
                )
            ),
            rawMimeType = "application/pdf"
        )
        val stateFlow = MutableStateFlow(
            ShareCaptureUiState(
                pendingShare = payload,
                spaces = spaces,
                selectedSpaceId = "inbox",
                caption = "",
                importState = AttachmentImportState.InProgress(
                    currentIndex = 1,
                    totalCount = 1,
                    currentFileName = "Receipt.pdf",
                    bytesCopied = 512L,
                    totalBytes = 1024L
                ),
                errorMessage = "Permission expired"
            )
        )
        var saveClicked = false
        var editAsNoteClicked = false

        composeRule.setContent {
            val uiState by stateFlow.collectAsStateWithLifecycle()
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                ShareCaptureBottomSheet(
                    uiState = uiState,
                    onSelectSpace = { spaceId -> stateFlow.value = stateFlow.value.copy(selectedSpaceId = spaceId) },
                    onCaptionChange = { caption -> stateFlow.value = stateFlow.value.copy(caption = caption) },
                    onCancelImport = {
                        stateFlow.value = stateFlow.value.copy(importState = AttachmentImportState.Cancelled)
                    },
                    onDismissError = { stateFlow.value = stateFlow.value.copy(errorMessage = null) },
                    onSaveToSpace = { saveClicked = true },
                    onOpenInNoteEditor = { editAsNoteClicked = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Save to Vault").assertIsDisplayed()
        composeRule.onNodeWithText("Work").performClick()
        assertEquals("work", stateFlow.value.selectedSpaceId)

        composeRule.onNode(hasSetTextAction()).performTextInput("Expense report")
        assertEquals("Expense report", stateFlow.value.caption)

        composeRule.onNodeWithText("Importing 1/1: Receipt.pdf").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performScrollTo().performClick()
        assertEquals(AttachmentImportState.Cancelled, stateFlow.value.importState)

        composeRule.onNodeWithText("Permission expired").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Dismiss").performScrollTo().performClick()
        composeRule.onNodeWithText("Permission expired").assertDoesNotExist()

        composeRule.onNode(hasClickAction() and hasText("Edit as Note")).performScrollTo().performClick()
        assertTrue(editAsNoteClicked)
        composeRule.onNode(hasClickAction() and hasText("Save to Space")).performScrollTo().performClick()
        assertTrue(saveClicked)
    }
}
