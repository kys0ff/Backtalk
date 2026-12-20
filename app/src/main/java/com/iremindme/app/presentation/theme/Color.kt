package com.iremindme.app.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * iRemindMe Material 3 color tokens for Light, Dark, and AMOLED schemes.
 *
 * Designed for a calm, legible personal-vault aesthetic with accessible contrast
 * and explicit tonal surface container elevation steps.
 */

/*--------------*/
/*-Light Colors-*/
/*--------------*/

val lightPrimary = Color(0xFF28559A)
val lightOnPrimary = Color(0xFFFFFFFF)
val lightPrimaryContainer = Color(0xFFD9E2FF)
val lightOnPrimaryContainer = Color(0xFF001944)

val lightSecondary = Color(0xFF535E78)
val lightOnSecondary = Color(0xFFFFFFFF)
val lightSecondaryContainer = Color(0xFFD7E2FF)
val lightOnSecondaryContainer = Color(0xFF0F1B32)

val lightTertiary = Color(0xFF2E6B58)
val lightOnTertiary = Color(0xFFFFFFFF)
val lightTertiaryContainer = Color(0xFFB3F1DA)
val lightOnTertiaryContainer = Color(0xFF002117)

val lightError = Color(0xFFBA1A1A)
val lightOnError = Color(0xFFFFFFFF)
val lightErrorContainer = Color(0xFFFFDAD6)
val lightOnErrorContainer = Color(0xFF410002)

val lightBackground = Color(0xFFFAF9FD)
val lightOnBackground = Color(0xFF1A1B20)

val lightSurface = Color(0xFFFAF9FD)
val lightOnSurface = Color(0xFF1A1B20)
val lightSurfaceVariant = Color(0xFFE1E2EC)
val lightOnSurfaceVariant = Color(0xFF44464F)
val lightSurfaceDim = Color(0xFFDAD9DF)
val lightSurfaceBright = Color(0xFFFAF9FD)

val lightSurfaceContainerLowest = Color(0xFFFFFFFF)
val lightSurfaceContainerLow = Color(0xFFF4F3F8)
val lightSurfaceContainer = Color(0xFFEEEDF2)
val lightSurfaceContainerHigh = Color(0xFFE8E7EC)
val lightSurfaceContainerHighest = Color(0xFFE2E2E7)

val lightOutline = Color(0xFF757780)
val lightOutlineVariant = Color(0xFFC5C6D0)
val lightScrim = Color(0xFF000000)

val lightInverseOnSurface = Color(0xFFF1F0F5)
val lightInverseSurface = Color(0xFF2F3035)
val lightPrimaryInverse = Color(0xFFAFCAFF)

/*-------------*/
/*-Dark Colors-*/
/*-------------*/

val darkPrimary = Color(0xFFAFCAFF)
val darkOnPrimary = Color(0xFF002D6B)
val darkPrimaryContainer = Color(0xFF063E81)
val darkOnPrimaryContainer = Color(0xFFD9E2FF)

val darkSecondary = Color(0xFFBBC6E4)
val darkOnSecondary = Color(0xFF253048)
val darkSecondaryContainer = Color(0xFF3C4760)
val darkOnSecondaryContainer = Color(0xFFD7E2FF)

val darkTertiary = Color(0xFF97D5BE)
val darkOnTertiary = Color(0xFF00382A)
val darkTertiaryContainer = Color(0xFF10513F)
val darkOnTertiaryContainer = Color(0xFFB3F1DA)

val darkError = Color(0xFFFFB4AB)
val darkOnError = Color(0xFF690005)
val darkErrorContainer = Color(0xFF93000A)
val darkOnErrorContainer = Color(0xFFFFDAD6)

val darkBackground = Color(0xFF121318)
val darkOnBackground = Color(0xFFE3E2E7)

val darkSurface = Color(0xFF121318)
val darkOnSurface = Color(0xFFE3E2E7)
val darkSurfaceVariant = Color(0xFF44464F)
val darkOnSurfaceVariant = Color(0xFFC5C6D0)
val darkSurfaceDim = Color(0xFF121318)
val darkSurfaceBright = Color(0xFF38393E)

val darkSurfaceContainerLowest = Color(0xFF0D0E12)
val darkSurfaceContainerLow = Color(0xFF1A1B20)
val darkSurfaceContainer = Color(0xFF1E1F24)
val darkSurfaceContainerHigh = Color(0xFF292A2F)
val darkSurfaceContainerHighest = Color(0xFF33343A)

val darkOutline = Color(0xFF8E9099)
val darkOutlineVariant = Color(0xFF44464F)
val darkScrim = Color(0xFF000000)

val darkInverseOnSurface = Color(0xFF2F3035)
val darkInverseSurface = Color(0xFFE3E2E7)
val darkPrimaryInverse = Color(0xFF28559A)

/*---------------*/
/*-AMOLED Colors-*/
/*---------------*/

val amoledBackground = Color.Black
val amoledSurface = Color.Black
val amoledSurfaceDim = Color.Black
val amoledSurfaceBright = Color(0xFF222226)
val amoledSurfaceVariant = Color(0xFF1B1B1E)
val amoledSurfaceContainerLowest = Color.Black
val amoledSurfaceContainerLow = Color(0xFF121214)
val amoledSurfaceContainer = Color(0xFF161618)
val amoledSurfaceContainerHigh = Color(0xFF1B1B1E)
val amoledSurfaceContainerHighest = Color(0xFF222226)

val LightColorScheme: ColorScheme = lightColorScheme(
    primary = lightPrimary,
    onPrimary = lightOnPrimary,
    primaryContainer = lightPrimaryContainer,
    onPrimaryContainer = lightOnPrimaryContainer,
    secondary = lightSecondary,
    onSecondary = lightOnSecondary,
    secondaryContainer = lightSecondaryContainer,
    onSecondaryContainer = lightOnSecondaryContainer,
    tertiary = lightTertiary,
    onTertiary = lightOnTertiary,
    tertiaryContainer = lightTertiaryContainer,
    onTertiaryContainer = lightOnTertiaryContainer,
    error = lightError,
    onError = lightOnError,
    errorContainer = lightErrorContainer,
    onErrorContainer = lightOnErrorContainer,
    background = lightBackground,
    onBackground = lightOnBackground,
    surface = lightSurface,
    onSurface = lightOnSurface,
    surfaceVariant = lightSurfaceVariant,
    onSurfaceVariant = lightOnSurfaceVariant,
    surfaceDim = lightSurfaceDim,
    surfaceBright = lightSurfaceBright,
    surfaceContainerLowest = lightSurfaceContainerLowest,
    surfaceContainerLow = lightSurfaceContainerLow,
    surfaceContainer = lightSurfaceContainer,
    surfaceContainerHigh = lightSurfaceContainerHigh,
    surfaceContainerHighest = lightSurfaceContainerHighest,
    outline = lightOutline,
    outlineVariant = lightOutlineVariant,
    scrim = lightScrim,
    inverseOnSurface = lightInverseOnSurface,
    inverseSurface = lightInverseSurface,
    inversePrimary = lightPrimaryInverse,
)

val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = darkPrimary,
    onPrimary = darkOnPrimary,
    primaryContainer = darkPrimaryContainer,
    onPrimaryContainer = darkOnPrimaryContainer,
    secondary = darkSecondary,
    onSecondary = darkOnSecondary,
    secondaryContainer = darkSecondaryContainer,
    onSecondaryContainer = darkOnSecondaryContainer,
    tertiary = darkTertiary,
    onTertiary = darkOnTertiary,
    tertiaryContainer = darkTertiaryContainer,
    onTertiaryContainer = darkOnTertiaryContainer,
    error = darkError,
    onError = darkOnError,
    errorContainer = darkErrorContainer,
    onErrorContainer = darkOnErrorContainer,
    background = darkBackground,
    onBackground = darkOnBackground,
    surface = darkSurface,
    onSurface = darkOnSurface,
    surfaceVariant = darkSurfaceVariant,
    onSurfaceVariant = darkOnSurfaceVariant,
    surfaceDim = darkSurfaceDim,
    surfaceBright = darkSurfaceBright,
    surfaceContainerLowest = darkSurfaceContainerLowest,
    surfaceContainerLow = darkSurfaceContainerLow,
    surfaceContainer = darkSurfaceContainer,
    surfaceContainerHigh = darkSurfaceContainerHigh,
    surfaceContainerHighest = darkSurfaceContainerHighest,
    outline = darkOutline,
    outlineVariant = darkOutlineVariant,
    scrim = darkScrim,
    inverseOnSurface = darkInverseOnSurface,
    inverseSurface = darkInverseSurface,
    inversePrimary = darkPrimaryInverse,
)

/**
 * Applies explicit true-black AMOLED surface overrides onto a dark [ColorScheme]
 * while preserving accent, error, and dynamic/brand palette roles.
 */
fun ColorScheme.withAmoledSurfaces(): ColorScheme = copy(
    background = amoledBackground,
    surface = amoledSurface,
    surfaceDim = amoledSurfaceDim,
    surfaceBright = amoledSurfaceBright,
    surfaceVariant = amoledSurfaceVariant,
    surfaceContainerLowest = amoledSurfaceContainerLowest,
    surfaceContainerLow = amoledSurfaceContainerLow,
    surfaceContainer = amoledSurfaceContainer,
    surfaceContainerHigh = amoledSurfaceContainerHigh,
    surfaceContainerHighest = amoledSurfaceContainerHighest,
)
