package com.iremindme.app.presentation.theme

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes as MaterialShapes
import androidx.compose.material3.Typography as MaterialTypography
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ThemeTokensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `spacing tokens follow monotonic scale and enforce 48dp minimum touch target`() {
        assertEquals(2.dp, Spacing.xxs)
        assertEquals(4.dp, Spacing.xs)
        assertEquals(8.dp, Spacing.sm)
        assertEquals(12.dp, Spacing.md)
        assertEquals(16.dp, Spacing.lg)
        assertEquals(24.dp, Spacing.xl)
        assertEquals(32.dp, Spacing.xxl)
        assertEquals(48.dp, Spacing.minTouchTarget)

        val ordered = listOf(
            Spacing.xxs,
            Spacing.xs,
            Spacing.sm,
            Spacing.md,
            Spacing.lg,
            Spacing.xl,
            Spacing.xxl,
        )
        ordered.zipWithNext { smaller, larger ->
            assertTrue("Expected $smaller < $larger", smaller < larger)
        }
        assertTrue(Spacing.minTouchTarget >= 48.dp)
    }

    @Test
    fun `motion tokens scale monotonically and collapse to zero when reduced motion is enabled`() {
        assertTrue(MotionTokens.FastDurationMillis > 0)
        assertTrue(MotionTokens.FastDurationMillis < MotionTokens.MediumDurationMillis)
        assertTrue(MotionTokens.MediumDurationMillis < MotionTokens.SlowDurationMillis)

        assertEquals(
            MotionTokens.MediumDurationMillis,
            MotionTokens.durationMillis(MotionTokens.MediumDurationMillis, reducedMotion = false),
        )
        assertEquals(
            0,
            MotionTokens.durationMillis(MotionTokens.MediumDurationMillis, reducedMotion = true),
        )
    }

    @Test
    fun `shapes define formal M3 corner radii`() {
        val density = Density(1f)
        val size = Size(200f, 200f)

        assertEquals(6f, (Shapes.extraSmall as RoundedCornerShape).topStart.toPx(size, density), 0.01f)
        assertEquals(10f, (Shapes.small as RoundedCornerShape).topStart.toPx(size, density), 0.01f)
        assertEquals(16f, (Shapes.medium as RoundedCornerShape).topStart.toPx(size, density), 0.01f)
        assertEquals(22f, (Shapes.large as RoundedCornerShape).topStart.toPx(size, density), 0.01f)
        assertEquals(30f, (Shapes.extraLarge as RoundedCornerShape).topStart.toPx(size, density), 0.01f)
    }

    @Test
    fun `typography defines complete Material 3 scale with valid line heights`() {
        val styles = listOf(
            Typography.displayLarge,
            Typography.displayMedium,
            Typography.displaySmall,
            Typography.headlineLarge,
            Typography.headlineMedium,
            Typography.headlineSmall,
            Typography.titleLarge,
            Typography.titleMedium,
            Typography.titleSmall,
            Typography.bodyLarge,
            Typography.bodyMedium,
            Typography.bodySmall,
            Typography.labelLarge,
            Typography.labelMedium,
            Typography.labelSmall,
        )

        styles.forEach { style ->
            assertTrue("Expected lineHeight >= fontSize for $style", style.lineHeight.value >= style.fontSize.value)
        }
        assertTrue(Typography.displayLarge.fontSize > Typography.headlineLarge.fontSize)
        assertTrue(Typography.headlineLarge.fontSize > Typography.titleLarge.fontSize)
        assertTrue(Typography.bodyLarge.fontSize > Typography.bodyMedium.fontSize)
        assertTrue(Typography.bodyMedium.fontSize > Typography.bodySmall.fontSize)
        assertTrue(Typography.labelLarge.fontSize > Typography.labelMedium.fontSize)
        assertTrue(Typography.labelMedium.fontSize > Typography.labelSmall.fontSize)
    }

    @Test
    fun `light and dark color schemes define full M3 semantic and surface container tokens`() {
        assertNotEquals(Color.Unspecified, LightColorScheme.error)
        assertNotEquals(Color.Unspecified, LightColorScheme.errorContainer)
        assertNotEquals(Color.Unspecified, LightColorScheme.onError)
        assertNotEquals(Color.Unspecified, LightColorScheme.onErrorContainer)
        assertNotEquals(Color.Unspecified, LightColorScheme.outlineVariant)
        assertEquals(lightSurfaceContainerLowest, LightColorScheme.surfaceContainerLowest)
        assertEquals(lightSurfaceContainerLow, LightColorScheme.surfaceContainerLow)
        assertEquals(lightSurfaceContainer, LightColorScheme.surfaceContainer)
        assertEquals(lightSurfaceContainerHigh, LightColorScheme.surfaceContainerHigh)
        assertEquals(lightSurfaceContainerHighest, LightColorScheme.surfaceContainerHighest)

        assertNotEquals(Color.Unspecified, DarkColorScheme.error)
        assertNotEquals(Color.Unspecified, DarkColorScheme.errorContainer)
        assertNotEquals(Color.Unspecified, DarkColorScheme.onError)
        assertNotEquals(Color.Unspecified, DarkColorScheme.onErrorContainer)
        assertNotEquals(Color.Unspecified, DarkColorScheme.outlineVariant)
        assertEquals(darkSurfaceContainerLowest, DarkColorScheme.surfaceContainerLowest)
        assertEquals(darkSurfaceContainerLow, DarkColorScheme.surfaceContainerLow)
        assertEquals(darkSurfaceContainer, DarkColorScheme.surfaceContainer)
        assertEquals(darkSurfaceContainerHigh, DarkColorScheme.surfaceContainerHigh)
        assertEquals(darkSurfaceContainerHighest, DarkColorScheme.surfaceContainerHighest)
    }

    @Test
    fun `amoled surface overrides apply pure black and expected tonal steps`() {
        val amoled = DarkColorScheme.withAmoledSurfaces()

        assertEquals(Color.Black, amoled.background)
        assertEquals(Color.Black, amoled.surface)
        assertEquals(Color.Black, amoled.surfaceContainerLowest)
        assertEquals(Color(0xFF121214), amoled.surfaceContainerLow)
        assertEquals(Color(0xFF161618), amoled.surfaceContainer)
        assertEquals(Color(0xFF1B1B1E), amoled.surfaceContainerHigh)
        assertEquals(Color(0xFF222226), amoled.surfaceContainerHighest)
        assertEquals(DarkColorScheme.primary, amoled.primary)
        assertEquals(DarkColorScheme.error, amoled.error)
    }

    @Test
    fun `IRemindMeTheme provides light tokens and default reduced motion state`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )

        var capturedScheme: ColorScheme? = null
        var capturedTypography: MaterialTypography? = null
        var capturedShapes: MaterialShapes? = null
        var capturedSpacing: Spacing? = null
        var capturedReducedMotion: Boolean? = null
        var capturedDuration: Int? = null

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false, amoledMode = true) {
                capturedScheme = MaterialTheme.colorScheme
                capturedTypography = MaterialTheme.typography
                capturedShapes = MaterialTheme.shapes
                capturedSpacing = LocalSpacing.current
                capturedReducedMotion = LocalReducedMotion.current
                capturedDuration = MotionTokens.effectiveDurationMillis(MotionTokens.MediumDurationMillis)
            }
        }

        assertEquals(LightColorScheme, capturedScheme)
        assertEquals(Typography, capturedTypography)
        assertEquals(Shapes, capturedShapes)
        assertEquals(Spacing, capturedSpacing)
        assertFalse(capturedReducedMotion ?: true)
        assertEquals(MotionTokens.MediumDurationMillis, capturedDuration)
    }

    @Test
    fun `IRemindMeTheme applies AMOLED surfaces in dark mode and detects reduced motion`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )

        var capturedScheme: ColorScheme? = null
        var capturedReducedMotion: Boolean? = null
        var capturedDuration: Int? = null

        composeRule.setContent {
            IRemindMeTheme(darkTheme = true, dynamicColor = false, amoledMode = true) {
                capturedScheme = MaterialTheme.colorScheme
                capturedReducedMotion = LocalReducedMotion.current
                capturedDuration = MotionTokens.effectiveDurationMillis(MotionTokens.SlowDurationMillis)
            }
        }

        val scheme = requireNotNull(capturedScheme)
        assertEquals(Color.Black, scheme.background)
        assertEquals(Color.Black, scheme.surface)
        assertEquals(Color.Black, scheme.surfaceContainerLowest)
        assertEquals(Color(0xFF121214), scheme.surfaceContainerLow)
        assertEquals(Color(0xFF161618), scheme.surfaceContainer)
        assertEquals(Color(0xFF1B1B1E), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFF222226), scheme.surfaceContainerHighest)
        assertTrue(capturedReducedMotion ?: false)
        assertEquals(0, capturedDuration)
    }
}
