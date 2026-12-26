package com.iremindme.app.presentation.screen.spaces

import androidx.activity.compose.BackHandler
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.iremindme.app.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.screen.timeline.SpaceTimelineScreen
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.viewmodel.ReviewViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/**
 * Adaptive two-pane container for Spaces (`List`) and SpaceTimeline (`Detail`)
 * using Material 3 Adaptive [ListDetailPaneScaffold] on medium/expanded screens
 * while behaving as single-pane navigation on compact phones.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AdaptiveSpacesDestination(
    capturedImageUri: String?,
    onCapturedImageConsumed: () -> Unit,
    onOpenNoteEditor: (NoteEditorArgs) -> Unit,
    onSettingsClick: () -> Unit,
    onReviewClick: () -> Unit,
    onRemindersClick: () -> Unit,
    onStatisticsClick: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenImagePreview: (String) -> Unit,
    onNavigateToOnboarding: () -> Unit,
    onDetailPaneVisibilityChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()
    val reviewViewModel: ReviewViewModel = koinViewModel()
    val reviewUiState by reviewViewModel.uiState.collectAsStateWithLifecycle()
    val isDetailOpen = navigator.canNavigateBack() &&
        navigator.currentDestination?.pane == ListDetailPaneScaffoldRole.Detail

    LaunchedEffect(isDetailOpen) {
        onDetailPaneVisibilityChanged(isDetailOpen)
    }

    BackHandler(enabled = navigator.canNavigateBack()) {
        scope.launch { navigator.navigateBack() }
    }

    ListDetailPaneScaffold(
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        modifier = modifier,
        listPane = {
            AnimatedPane {
                SpacesScreen(
                    capturedImageUri = capturedImageUri,
                    onCapturedImageConsumed = onCapturedImageConsumed,
                    onOpenSpace = { spaceId ->
                        scope.launch {
                            navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, spaceId)
                        }
                    },
                    onOpenNoteEditor = onOpenNoteEditor,
                    onSettingsClick = onSettingsClick,
                    onReviewClick = onReviewClick,
                    todayDueCount = reviewUiState.dueCount.takeUnless { reviewUiState.isLoading },
                    todayOverdueCount = reviewUiState.overdueCount,
                    onRemindersClick = onRemindersClick,
                    onStatisticsClick = onStatisticsClick,
                    onOpenCamera = onOpenCamera,
                    onOpenImagePreview = onOpenImagePreview,
                    onNavigateToOnboarding = onNavigateToOnboarding
                )
            }
        },
        detailPane = {
            AnimatedPane {
                val selectedSpaceId = navigator.currentDestination?.contentKey
                if (selectedSpaceId != null) {
                    SpaceTimelineScreen(
                        spaceId = selectedSpaceId,
                        highlightItemId = null,
                        capturedImageUri = capturedImageUri,
                        onCapturedImageConsumed = onCapturedImageConsumed,
                        onBack = {
                            scope.launch { navigator.navigateBack() }
                        },
                        onOpenNoteEditor = onOpenNoteEditor,
                        onOpenCamera = onOpenCamera,
                        onOpenImagePreview = onOpenImagePreview
                    )
                } else {
                    ExpressiveEmptyState(
                        title = stringResource(R.string.spaces_select_title),
                        subtitle = stringResource(R.string.spaces_select_subtitle),
                        iconPainter = painterResource(R.drawable.round_send_24)
                    )
                }
            }
        }
    )
}
