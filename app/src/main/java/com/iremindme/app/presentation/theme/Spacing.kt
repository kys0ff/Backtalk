package com.iremindme.app.presentation.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
    val lgPlus: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 40.dp
    val huge: Dp = 48.dp
    val minTouchTarget: Dp = 48.dp
}

val LocalSpacing = staticCompositionLocalOf { Spacing }

/**
 * Centralized Material 3 Expressive motion durations and spring specs.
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

    fun <T> expressiveSpatialSpring(reducedMotion: Boolean = false) =
        if (reducedMotion) spring<T>(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring<T>(stiffness = 500f, dampingRatio = 0.8f)

    fun intOffsetSpatialSpring(reducedMotion: Boolean = false) =
        expressiveSpatialSpring<IntOffset>(reducedMotion)
}

/**
 * Indicates whether system reduced-motion preferences are active
 * (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`).
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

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
