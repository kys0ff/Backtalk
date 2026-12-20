package com.iremindme.app.presentation.screen.spaces

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.iremindme.app.presentation.screen.messages.MessagesScreen

/**
 * Primary Spaces destination hosting the capture timeline in Phase 1.
 */
@Composable
fun SpacesScreen(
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
    MessagesScreen(
        capturedImageUri = capturedImageUri,
        onCapturedImageConsumed = onCapturedImageConsumed,
        onSettingsClick = onSettingsClick,
        onRemindersClick = onRemindersClick,
        onStatisticsClick = onStatisticsClick,
        onOpenCamera = onOpenCamera,
        onOpenImagePreview = onOpenImagePreview,
        onNavigateToOnboarding = onNavigateToOnboarding,
        modifier = modifier
    )
}
