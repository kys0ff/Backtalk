package com.iremindme.app.common.perf

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePerformanceEngineTest {

    @Test
    fun `low ram or power save selects LOW tier with conservative budgets`() {
        val profile = AdaptivePerformanceEngine.computeProfile(
            isLowRamDevice = true,
            isPowerSaveMode = false,
            isReducedMotion = false,
            totalRamMb = 2048L,
            cpuCores = 4,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(PerformanceTier.LOW, profile.tier)
        assertTrue(profile.preferRgb565)
        assertFalse(profile.enableExpressiveSprings)
        assertEquals(384, profile.maxThumbnailPx)
        assertEquals(0.7f, profile.motionScale)
    }

    @Test
    fun `modern high memory device selects HIGH tier`() {
        val profile = AdaptivePerformanceEngine.computeProfile(
            isLowRamDevice = false,
            isPowerSaveMode = false,
            isReducedMotion = false,
            totalRamMb = 8192L,
            cpuCores = 8,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(PerformanceTier.HIGH, profile.tier)
        assertFalse(profile.preferRgb565)
        assertTrue(profile.enableExpressiveSprings)
        assertTrue(profile.allowHardwareBitmaps)
        assertEquals(720, profile.maxThumbnailPx)
    }

    @Test
    fun `reduced motion collapses duration to zero`() {
        val profile = AdaptivePerformanceEngine.computeProfile(
            isLowRamDevice = false,
            isPowerSaveMode = false,
            isReducedMotion = true,
            totalRamMb = 8192L,
            cpuCores = 8,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(0, profile.effectiveDurationMillis(250))
        assertFalse(profile.enableExpressiveSprings)
    }
}
