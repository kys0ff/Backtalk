package com.iremindme.app.presentation.screen.spaces

import androidx.activity.compose.BackHandler
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.iremindme.app.R
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.screen.timeline.SpaceTimelineScreen
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import kotlinx.coroutines.launch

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
    onRemindersClick: () -> Unit,
    onStatisticsClick: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenImagePreview: (String) -> Unit,
    onNavigateToOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()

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
                val selectedSpaceId = navigator.currentDestination?.contentKey as? String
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
                        title = "Select a Space",
                        subtitle = "Choose a personal space on the left to view its chronological timeline and quick composer.",
                        iconPainter = painterResource(R.drawable.round_send_24)
                    )
                }
            }
        }
    )
}
