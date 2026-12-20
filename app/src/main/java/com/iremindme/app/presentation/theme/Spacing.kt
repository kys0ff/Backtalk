package com.iremindme.app.presentation.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Standardized layout spacing and accessibility touch-target tokens.
 */
@Immutable
object Spacing {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val minTouchTarget: Dp = 48.dp
}

val LocalSpacing = staticCompositionLocalOf { Spacing }

/**
 * Standard motion duration tokens for UI transitions.
 * Callers should collapse durations to 0ms when [LocalReducedMotion] is true.
 */
@Immutable
object MotionTokens {
    const val FastDurationMillis: Int = 150
    const val MediumDurationMillis: Int = 250
    const val SlowDurationMillis: Int = 400

    fun durationMillis(baseDurationMillis: Int, reducedMotion: Boolean): Int =
        if (reducedMotion) 0 else baseDurationMillis

    @Composable
    fun effectiveDurationMillis(baseDurationMillis: Int): Int =
        durationMillis(baseDurationMillis, LocalReducedMotion.current)
}

/**
 * Indicates whether system reduced-motion preferences are active
 * (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`).
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Reads system animator duration scale safely, falling back to `false`
 * in environments where [Settings.Global] is unavailable or unset.
 */
fun Context.isReducedMotionEnabled(): Boolean = runCatching {
    Settings.Global.getFloat(
        contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)

@Composable
fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) {
        return false
    }
    val context = LocalContext.current
    return remember(context) { context.isReducedMotionEnabled() }
}
