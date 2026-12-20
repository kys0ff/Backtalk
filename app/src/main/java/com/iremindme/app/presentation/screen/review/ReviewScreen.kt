package com.iremindme.app.presentation.screen.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.iremindme.app.presentation.screen.reminders.RemindersScreen

/**
 * Primary Review destination hosting scheduled reminders in Phase 1.
 */
@Composable
fun ReviewScreen(modifier: Modifier = Modifier) {
    RemindersScreen(
        showBackButton = false,
        onNavigateBack = {},
        modifier = modifier
    )
}
