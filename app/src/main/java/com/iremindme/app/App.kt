package com.iremindme.app

import android.app.Application
import android.content.Intent
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.iremindme.app.common.perf.AdaptivePerformanceEngine
import com.iremindme.app.data.local.attachments.AttachmentEncryptionCoordinator
import com.iremindme.app.data.local.database.DatabaseEncryptionCoordinator
import com.iremindme.app.di.appModule
import com.iremindme.app.presentation.activity.MainActivity
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import kotlin.system.exitProcess

/**
 * Main application class for iRemindMe.
 *
 * Initializes Koin DI, adaptive device performance profiling, Coil caching budgets,
 * and safe crash recovery forwarding.
 */
class App : Application(), ImageLoaderFactory {
    val databaseEncryptionCoordinator: DatabaseEncryptionCoordinator by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        DatabaseEncryptionCoordinator(this)
    }
    lateinit var attachmentEncryptionCoordinator: AttachmentEncryptionCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        databaseEncryptionCoordinator.start()
        AdaptivePerformanceEngine.getProfile(this, forceRefresh = true)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            handleCrash(thread, throwable)
            defaultHandler?.uncaughtException(thread, throwable) ?: run {
                exitProcess(1)
            }
        }

        val koinApplication = startKoin {
            androidContext(this@App)
            modules(appModule)
        }
        attachmentEncryptionCoordinator = koinApplication.koin.get()
        attachmentEncryptionCoordinator.start()
    }

    private fun handleCrash(thread: Thread, throwable: Throwable) {
        val prefs = getSharedPreferences("iremindme_crash_guard", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastCrash = prefs.getLong("last_crash_relaunch_ms", 0L)
        if (now - lastCrash < 10_000L) return
        prefs.edit().putLong("last_crash_relaunch_ms", now).commit()

        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra("EXTRA_CRASH_NAME", throwable.javaClass.simpleName)
                putExtra("EXTRA_CRASH_MESSAGE", throwable.localizedMessage)
                putExtra("EXTRA_CRASH_STACKTRACE", Log.getStackTraceString(throwable))
                putExtra("EXTRA_CRASH_THREAD", thread.name)
            }
            startActivity(intent)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val profile = AdaptivePerformanceEngine.getProfile(this)
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(profile.imageMemoryCachePercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(profile.imageDiskCacheBytes)
                    .build()
            }
            .allowRgb565(profile.preferRgb565)
            .allowHardware(profile.allowHardwareBitmaps)
            .crossfade(profile.enableCrossfadeAnimations)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
            }
            .build()
    }
}
