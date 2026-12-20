package com.iremindme.app.presentation.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * The main Material 3 theme composable for the iRemindMe application.
 *
 * Applies static or dynamic Material You palettes (with optional AMOLED pure-black
 * surface overrides) instantaneously without per-token color animations, and provides
 * [LocalReducedMotion] and [LocalSpacing] to descendant composables.
 */
@Composable
fun IRemindMeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    amoledMode: Boolean = false,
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
        LocalReducedMotion provides reducedMotion,
        LocalSpacing provides Spacing,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content,
        )
    }
}
