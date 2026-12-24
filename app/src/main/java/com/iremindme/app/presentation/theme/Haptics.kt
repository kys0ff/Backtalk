package com.iremindme.app.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Centralized haptic feedback helper honoring the user's [enabled] preference.
 * Provides consistent tactile cues for selections, toggles, and long-press actions.
 */
@Immutable
class AppHaptics(
    private val hapticFeedback: HapticFeedback?,
    val enabled: Boolean,
) {
    fun performSelection() {
        if (enabled) hapticFeedback?.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun performToggle() {
        if (enabled) hapticFeedback?.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun performLongPress() {
        if (enabled) hapticFeedback?.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun performConfirm() {
        if (enabled) hapticFeedback?.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

val LocalAppHaptics = staticCompositionLocalOf { AppHaptics(hapticFeedback = null, enabled = false) }

@Composable
fun rememberAppHaptics(enabled: Boolean): AppHaptics {
    val platformHaptic = LocalHapticFeedback.current
    return remember(platformHaptic, enabled) {
        AppHaptics(hapticFeedback = platformHaptic, enabled = enabled)
    }
}
