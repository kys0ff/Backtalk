package com.iremindme.app.presentation.screen.onboarding

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.iremindme.app.presentation.event.OnboardingUiEvent
import com.iremindme.app.presentation.screen.messages.LocalAudioPlayer
import com.iremindme.app.presentation.screen.onboarding.components.OnboardingScreenContent
import com.iremindme.app.presentation.state.onboarding.OnboardingUiState
import com.iremindme.app.presentation.theme.IRemindMeTheme
import com.iremindme.app.presentation.viewmodel.OnboardingViewModel
import com.iremindme.app.util.AudioPlayer
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState { OnboardingPage.entries.size }

    LaunchedEffect(Unit) {
        viewModel.onEvent(OnboardingUiEvent.UpdatePermissions)
    }

    OnboardingScreenContent(
        modifier = modifier,
        pagerState = pagerState,
        state = state,
        onNext = {
            if (pagerState.currentPage < pagerState.pageCount - 1) {
                scope.launch {
                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                }
            } else {
                viewModel.onEvent(OnboardingUiEvent.CompleteOnboarding)
                onComplete()
            }
        },
        onSkip = {
            viewModel.onEvent(OnboardingUiEvent.CompleteOnboarding)
            onComplete()
        },
        onUpdatePermissions = { viewModel.onEvent(OnboardingUiEvent.UpdatePermissions) }
    )
}

@Preview(
    showBackground = true,
    device = "spec:parent=pixel_5,navigation=buttons",
    showSystemUi = true
)
@Composable
private fun OnboardingScreenPreview() {
    val pagerState = rememberPagerState { OnboardingPage.entries.size }
    val audioPlayer = remember { AudioPlayer() }
    IRemindMeTheme {
        CompositionLocalProvider(LocalAudioPlayer provides audioPlayer) {
            OnboardingScreenContent(
                pagerState = pagerState,
                state = OnboardingUiState(),
                onNext = {},
                onSkip = {},
                onUpdatePermissions = {}
            )
        }
    }
}
