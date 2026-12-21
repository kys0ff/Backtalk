package com.iremindme.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.common.registry.CaptionWordsRegistry
import com.iremindme.app.data.local.entity.MessageEntity
import com.iremindme.app.domain.model.MessageId
import com.iremindme.app.domain.use_case_bundle.MessagesUseCases
import com.iremindme.app.presentation.event.MessagesUiEvent
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.test.KoinTest
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesViewModelTest : KoinTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var viewModel: MessagesViewModel
    private val useCases: MessagesUseCases = mockk(relaxed = true)
    private val preferences: AppPreferences = mockk(relaxed = true)
    private val alarmScheduler: AlarmScheduler = mockk(relaxed = true)
    private val application: Application = mockk(relaxed = true)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        
        every { application.cacheDir } returns File("/tmp/cache")
        every { application.filesDir } returns File("/tmp/files")
        every { useCases.getAllMessages() } returns flowOf(emptyList())

        stopKoin()
        startKoin {
            modules(module {
                single { alarmScheduler }
                single { mockk<CaptionWordsRegistry>(relaxed = true) }
            })
        }

        viewModel = MessagesViewModel(useCases, preferences, application)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
        stopKoin()
    }

    private fun createMessageEntity(id: MessageId, text: String): MessageEntity {
        return MessageEntity(
            id = id,
            text = text,
            timestamp = System.currentTimeMillis(),
            repliedToId = null,
            editedText = null,
            editedAt = null,
            voicePath = null,
            voiceDuration = null,
            waveformData = null,
            isReminder = false,
            originalCreationTimestamp = null,
            scheduledTimestamp = null,
            isPinned = false,
            mediaPath = null,
            mediaPaths = null,
            mediaType = null
        )
    }

    @Test
    fun `DeleteSelected event should show confirmation dialog`() {
        // Given
        val messageId = MessageId.generate()
        viewModel.onEvent(MessagesUiEvent.ToggleSelection(messageId))

        // When
        viewModel.onEvent(MessagesUiEvent.DeleteSelected)

        // Then
        assertTrue(viewModel.uiState.value.showDeleteConfirmation)
    }

    @Test
    fun `DismissDeleteConfirmation event should hide confirmation dialog`() {
        // Given
        viewModel.onEvent(MessagesUiEvent.DeleteSelected)
        assertTrue(viewModel.uiState.value.showDeleteConfirmation)

        // When
        viewModel.onEvent(MessagesUiEvent.DismissDeleteConfirmation)

        // Then
        assertFalse(viewModel.uiState.value.showDeleteConfirmation)
    }

    @Test
    fun `ConfirmDeleteSelected event should delete messages and hide dialog`() {
        // Given
        val messageId = MessageId.generate()
        val message = createMessageEntity(messageId, "test")
        givenStoredMessages(listOf(message))

        viewModel.onEvent(MessagesUiEvent.ToggleSelection(messageId))
        viewModel.onEvent(MessagesUiEvent.DeleteSelected)
        assertTrue(viewModel.uiState.value.showDeleteConfirmation)

        // When
        val deleteUseCase = useCases.deleteMessageById
        viewModel.onEvent(MessagesUiEvent.ConfirmDeleteSelected)

        // Then
        coVerify { deleteUseCase(messageId) }
        assertFalse(viewModel.uiState.value.showDeleteConfirmation)
        assertTrue(viewModel.uiState.value.selectedMessageIds.isEmpty())
    }

    @Test
    fun `ToggleImageSelection event should update selectedImagePaths`() {
        // Given
        val messageId = MessageId.generate()
        val path = "/path/to/image.jpg"

        // When
        viewModel.onEvent(MessagesUiEvent.ToggleImageSelection(messageId, path))

        // Then
        val selected = viewModel.uiState.value.selectedImagePaths[messageId]
        assertTrue(selected?.contains(path) == true)

        // When toggle again
        viewModel.onEvent(MessagesUiEvent.ToggleImageSelection(messageId, path))

        // Then
        assertFalse(viewModel.uiState.value.selectedImagePaths.containsKey(messageId))
    }

    @Test
    fun `DeleteSelectedImages event should call use case and clear selection`() {
        // Given
        val messageId = MessageId.generate()
        val path1 = "/path/to/image1.jpg"
        val path2 = "/path/to/image2.jpg"
        val message = createMessageEntity(messageId, "test")
        givenStoredMessages(listOf(message))

        viewModel.onEvent(MessagesUiEvent.ToggleImageSelection(messageId, path1))
        viewModel.onEvent(MessagesUiEvent.ToggleImageSelection(messageId, path2))

        // When - Should show confirmation first
        viewModel.onEvent(MessagesUiEvent.DeleteSelectedImages)

        // Then confirm
        val removeUseCase = useCases.removeImagesFromMessage
        viewModel.onEvent(MessagesUiEvent.ConfirmDeleteSelected)

        // Then verify
        coVerify { removeUseCase(messageId, match { it.contains(path1) && it.contains(path2) }) }
    }

    @Test
    fun `ClearImageSelection event should clear all image selections`() {
        // Given
        val m1 = MessageId.generate()
        val m2 = MessageId.generate()
        viewModel.onEvent(MessagesUiEvent.ToggleImageSelection(m1, "/p1"))
        viewModel.onEvent(MessagesUiEvent.ToggleImageSelection(m2, "/p2"))

        // When
        viewModel.onEvent(MessagesUiEvent.ClearImageSelection)

        // Then
        assertTrue(viewModel.uiState.value.selectedImagePaths.isEmpty())
    }

    @Test
    fun `UndoDeleteMessages should restore deleted messages`() {
        // Given
        val messageId = MessageId.generate()
        val message = createMessageEntity(messageId, "test to undo")
        givenStoredMessages(listOf(message))

        val deleteUseCase = useCases.deleteMessageById
        viewModel.onEvent(MessagesUiEvent.ToggleSelection(messageId))
        viewModel.onEvent(MessagesUiEvent.ConfirmDeleteSelected)

        coVerify { deleteUseCase(messageId) }
        assertTrue(viewModel.uiState.value.recentlyDeletedMessages.isNotEmpty())

        // When
        viewModel.onEvent(MessagesUiEvent.UndoDeleteMessages)

        // Then
        coVerify { useCases.insertMessage(message) }
        assertTrue(viewModel.uiState.value.recentlyDeletedMessages.isEmpty())
    }

    /**
     * Makes [messages] the state the view model reads.
     *
     * Why this rebuilds the subject: loadMessages() maps the flow on Dispatchers.Default, which
     * the test dispatcher does not control, so re-stubbing getAllMessages() after construction
     * leaves the assertions racing an already running collector.
     */
    private fun givenStoredMessages(messages: List<MessageEntity>) {
        viewModel.viewModelScope.cancel()
        every { useCases.getAllMessages() } returns flowOf(messages)
        messages.forEach { message ->
            coEvery { useCases.getMessageById(message.id) } returns message
        }
        viewModel = MessagesViewModel(useCases, preferences, application)

        val deadline = System.currentTimeMillis() + 5_000
        while (viewModel.uiState.value.messages.size != messages.size) {
            if (System.currentTimeMillis() > deadline) {
                fail("the view model never loaded ${messages.size} message(s) into its state")
            }
            Thread.sleep(10)
        }
    }
}
