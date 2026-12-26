package com.iremindme.app.presentation.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * The main Material 3 Expressive theme composable for iRemindMe.
 *
 * Applies dynamic Material You palettes on Android 12+ or the expressive fallback
 * Light/Dark/AMOLED schemes on older devices, wires [MotionScheme.expressive]
 * (collapsing to [MotionScheme.standard] when reduced motion is enabled), and
 * provides [LocalReducedMotion], [LocalSpacing], and [LocalAppHaptics].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IRemindMeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    amoledMode: Boolean = false,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val colorScheme = if (darkTheme && amoledMode) {
        baseColorScheme.withAmoledSurfaces()
    } else {
        baseColorScheme
    }

    val reducedMotion = rememberReducedMotion()
    val perfProfile = androidx.compose.runtime.remember(context, reducedMotion) {
        com.iremindme.app.common.perf.AdaptivePerformanceEngine.getProfile(context)
            .copy(isReducedMotion = reducedMotion)
    }
    val appHaptics = rememberAppHaptics(enabled = hapticsEnabled)
    val motionScheme = if (reducedMotion || !perfProfile.enableExpressiveSprings) {
        MotionScheme.standard()
    } else {
        MotionScheme.expressive()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        val activity = context as? Activity
        if (activity != null) {
            SideEffect {
                val window = activity.window
                val isLightMode = !darkTheme
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = isLightMode
                insetsController.isAppearanceLightNavigationBars = isLightMode
            }
        }
    }

    CompositionLocalProvider(
        LocalReducedMotion provides (reducedMotion || !perfProfile.enableExpressiveSprings),
        LocalSpacing provides Spacing,
        LocalAppHaptics provides appHaptics,
        LocalPerformanceProfile provides perfProfile,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = motionScheme,
            typography = Typography,
            shapes = Shapes,
            content = content,
        )
    }
}

val LocalPerformanceProfile = androidx.compose.runtime.staticCompositionLocalOf {
    com.iremindme.app.common.perf.DevicePerformanceProfile.Default
}
