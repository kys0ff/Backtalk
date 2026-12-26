package com.iremindme.app.common.perf

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable

enum class PerformanceTier {
    LOW,
    BALANCED,
    HIGH
}

/**
 * Snapshot of hardware-aware tuning parameters used to keep animations, image caching,
 * and rendering responsive across low-RAM, mid-range, and flagship Android devices.
 */
@Immutable
data class DevicePerformanceProfile(
    val tier: PerformanceTier,
    val isLowRamDevice: Boolean,
    val isPowerSaveMode: Boolean,
    val isReducedMotion: Boolean,
    val totalRamMb: Long,
    val cpuCores: Int,
    val enableExpressiveSprings: Boolean,
    val enableCrossfadeAnimations: Boolean,
    val motionScale: Float,
    val imageMemoryCachePercent: Double,
    val imageDiskCacheBytes: Long,
    val preferRgb565: Boolean,
    val allowHardwareBitmaps: Boolean,
    val maxThumbnailPx: Int
) {
    fun effectiveDurationMillis(baseDurationMillis: Int): Int =
        if (isReducedMotion || motionScale <= 0f) {
            0
        } else {
            (baseDurationMillis * motionScale).toInt().coerceAtLeast(60)
        }

    companion object {
        val Default = DevicePerformanceProfile(
            tier = PerformanceTier.BALANCED,
            isLowRamDevice = false,
            isPowerSaveMode = false,
            isReducedMotion = false,
            totalRamMb = 4096L,
            cpuCores = 4,
            enableExpressiveSprings = true,
            enableCrossfadeAnimations = true,
            motionScale = 1.0f,
            imageMemoryCachePercent = 0.20,
            imageDiskCacheBytes = 128L * 1024L * 1024L,
            preferRgb565 = false,
            allowHardwareBitmaps = true,
            maxThumbnailPx = 512
        )
    }
}

/**
 * Classifies the host device and computes tuned runtime budgets for Coil,
 * thumbnails, and Material 3 Expressive motion.
 */
object AdaptivePerformanceEngine {

    private const val MB = 1024L * 1024L

    @Volatile
    private var cachedProfile: DevicePerformanceProfile? = null

    fun getProfile(context: Context, forceRefresh: Boolean = false): DevicePerformanceProfile {
        if (!forceRefresh) {
            cachedProfile?.let { return it }
        }
        val appContext = context.applicationContext ?: context
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val isLowRam = activityManager?.isLowRamDevice == true
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)
        val totalRamMb = if (memoryInfo.totalMem > 0L) memoryInfo.totalMem / MB else 4096L
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val isPowerSave = powerManager?.isPowerSaveMode == true
        val isReducedMotion = runCatching {
            Settings.Global.getFloat(
                appContext.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)

        val profile = computeProfile(
            isLowRamDevice = isLowRam,
            isPowerSaveMode = isPowerSave,
            isReducedMotion = isReducedMotion,
            totalRamMb = totalRamMb,
            cpuCores = cpuCores,
            sdkInt = Build.VERSION.SDK_INT
        )
        cachedProfile = profile
        return profile
    }

    internal fun computeProfile(
        isLowRamDevice: Boolean,
        isPowerSaveMode: Boolean,
        isReducedMotion: Boolean,
        totalRamMb: Long,
        cpuCores: Int,
        sdkInt: Int
    ): DevicePerformanceProfile {
        val tier = when {
            isLowRamDevice || totalRamMb < 3072L || cpuCores <= 2 || isPowerSaveMode -> PerformanceTier.LOW
            totalRamMb >= 6144L && cpuCores >= 6 && sdkInt >= Build.VERSION_CODES.S -> PerformanceTier.HIGH
            else -> PerformanceTier.BALANCED
        }

        val motionScale = when {
            isReducedMotion -> 0f
            tier == PerformanceTier.LOW -> 0.7f
            else -> 1.0f
        }

        return when (tier) {
            PerformanceTier.LOW -> DevicePerformanceProfile(
                tier = tier,
                isLowRamDevice = isLowRamDevice,
                isPowerSaveMode = isPowerSaveMode,
                isReducedMotion = isReducedMotion,
                totalRamMb = totalRamMb,
                cpuCores = cpuCores,
                enableExpressiveSprings = false,
                enableCrossfadeAnimations = !isReducedMotion,
                motionScale = motionScale,
                imageMemoryCachePercent = 0.12,
                imageDiskCacheBytes = 64L * MB,
                preferRgb565 = true,
                allowHardwareBitmaps = false,
                maxThumbnailPx = 384
            )
            PerformanceTier.BALANCED -> DevicePerformanceProfile(
                tier = tier,
                isLowRamDevice = isLowRamDevice,
                isPowerSaveMode = isPowerSaveMode,
                isReducedMotion = isReducedMotion,
                totalRamMb = totalRamMb,
                cpuCores = cpuCores,
                enableExpressiveSprings = !isReducedMotion,
                enableCrossfadeAnimations = !isReducedMotion,
                motionScale = motionScale,
                imageMemoryCachePercent = 0.20,
                imageDiskCacheBytes = 128L * MB,
                preferRgb565 = false,
                allowHardwareBitmaps = sdkInt >= Build.VERSION_CODES.O,
                maxThumbnailPx = 512
            )
            PerformanceTier.HIGH -> DevicePerformanceProfile(
                tier = tier,
                isLowRamDevice = isLowRamDevice,
                isPowerSaveMode = isPowerSaveMode,
                isReducedMotion = isReducedMotion,
                totalRamMb = totalRamMb,
                cpuCores = cpuCores,
                enableExpressiveSprings = !isReducedMotion,
                enableCrossfadeAnimations = !isReducedMotion,
                motionScale = motionScale,
                imageMemoryCachePercent = 0.28,
                imageDiskCacheBytes = 256L * MB,
                preferRgb565 = false,
                allowHardwareBitmaps = true,
                maxThumbnailPx = 720
            )
        }
    }
}
