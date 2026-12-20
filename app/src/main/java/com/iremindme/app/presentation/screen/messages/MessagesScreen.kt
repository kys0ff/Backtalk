package com.iremindme.app.presentation.screen.messages

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.iremindme.app.presentation.activity.MainActivity
import com.iremindme.app.presentation.event.InputBarEvent
import com.iremindme.app.presentation.event.MessagesUiEvent
import com.iremindme.app.presentation.screen.messages.components.MessagesScreenContent
import com.iremindme.app.presentation.viewmodel.InputBarViewModel
import com.iremindme.app.presentation.viewmodel.MessagesViewModel
import com.iremindme.app.util.AudioPlayer
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    capturedImageUri: String? = null,
    onCapturedImageConsumed: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onRemindersClick: () -> Unit = {},
    onStatisticsClick: () -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenImagePreview: (String) -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val screenOwner = LocalActivity.current as? MainActivity
    val viewModel = if (screenOwner != null) {
        koinViewModel<MessagesViewModel>(viewModelStoreOwner = screenOwner)
    } else {
        koinViewModel<MessagesViewModel>()
    }
    val inputBarViewModel = rememberInputBarViewModel(viewModel)
    val audioPlayer = koinInject<AudioPlayer>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.onEvent(MessagesUiEvent.RefreshSettings)
            inputBarViewModel.onEvent(InputBarEvent.RefreshSettings)
        }
    }

    LaunchedEffect(capturedImageUri) {
        val uri = capturedImageUri
        if (uri != null) {
            viewModel.onEvent(
                MessagesUiEvent.SendMediaMessages(
                    uris = listOf(uri),
                    type = "image/jpeg",
                    description = null
                )
            )
            viewModel.onEvent(MessagesUiEvent.ToggleMediaPicker(false))
            onCapturedImageConsumed()
        }
    }

    val actions = remember(
        audioPlayer,
        state,
        onSettingsClick,
        onRemindersClick,
        onStatisticsClick,
        onOpenCamera,
        onOpenImagePreview,
        onNavigateToOnboarding
    ) {
        MessagesActions(
            onEvent = viewModel::onEvent,
            onSettingsClick = onSettingsClick,
            onRemindersClick = onRemindersClick,
            onStatisticsClick = onStatisticsClick,
            onOpenCamera = onOpenCamera,
            onOpenImagePreview = onOpenImagePreview,
            onStopAudio = { audioPlayer.stop() },
            onPinSelected = {
                val selectedId = state.selectedMessageIds.firstOrNull()
                if (selectedId != null) {
                    val isPinned =
                        state.messages.find { it.id == selectedId }?.isPinned ?: false
                    viewModel.onEvent(MessagesUiEvent.TogglePinMessage(selectedId, !isPinned))
                    viewModel.onEvent(MessagesUiEvent.ClearSelection)
                }
            },
            onDeleteSelected = { viewModel.onEvent(MessagesUiEvent.DeleteSelected) },
            onCopySelected = { viewModel.onEvent(MessagesUiEvent.CopySelected) },
            onCloseSelection = { viewModel.onEvent(MessagesUiEvent.ClearSelection) },
            onNavigatePinned = { viewModel.onEvent(MessagesUiEvent.NavigatePinned) },
            onNavigateToOnboarding = onNavigateToOnboarding
        )
    }

    CompositionLocalProvider(LocalMessagesActions provides actions) {
        MessagesScreenContent(
            state = state,
            inputBarViewModel = inputBarViewModel,
            modifier = modifier
        )
    }
}

@Composable
private fun rememberInputBarViewModel(viewModel: MessagesViewModel): InputBarViewModel =
    koinViewModel(
        parameters = {
            parametersOf(
                { text: String -> viewModel.onEvent(MessagesUiEvent.SendMessage(text)) },
                { path: String, duration: Long, waveform: List<Float>, caption: String ->
                    viewModel.onEvent(
                        MessagesUiEvent.SendVoiceMessage(
                            path,
                            duration,
                            waveform,
                            caption.takeIf { it.isNotBlank() }
                        )
                    )
                },
                { text: String, time: Long ->
                    viewModel.onEvent(
                        MessagesUiEvent.ScheduleMessage(
                            text,
                            time
                        )
                    )
                },
                { uris: List<String>, caption: String ->
                    viewModel.onEvent(
                        MessagesUiEvent.SendMediaMessages(
                            uris = uris,
                            type = "image/*",
                            description = caption.takeIf { it.isNotBlank() }
                        )
                    )
                },
                { viewModel.onEvent(MessagesUiEvent.ToggleMediaPicker(true)) },
                { viewModel.onEvent(MessagesUiEvent.ReplyTo(null)) },
                { viewModel.onEvent(MessagesUiEvent.EditMessage(null)) }
            )
        }
    )