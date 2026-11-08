package off.kys.backtalk.plugin

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import off.kys.backtalk.di.appModule
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.registry.AndroidPluginSourceReader
import off.kys.backtalk.plugin.registry.PluginImporter
import off.kys.backtalk.plugin.registry.PluginManifestIndexer
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.plugin.registry.PluginSourceReader
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin

/**
 * The plugin bindings are only touched once the chat menu opens, so a missing dependency would look
 * healthy in every other test and crash on first use. This resolves the real graph.
 */
class PluginGraphTest {

    private val preferences = mockk<SharedPreferences>(relaxed = true) {
        // A fresh install has nothing stored, so every key reads back its default. A relaxed mock
        // would hand back an empty string here and the enum items would take their fallback path.
        every { getString(any(), any()) } answers { secondArg() }
    }

    private val context = mockk<Context> {
        every { getSharedPreferences(any(), any()) } returns preferences
    }

    private lateinit var koin: Koin

    @Before
    fun setUp() {
        koin = startKoin {
            androidContext(context)
            modules(appModule)
        }.koin
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun `app module resolves the plugin graph`() {
        assertTrue(koin.get<PluginSourceReader>() is AndroidPluginSourceReader)
        koin.get<ApiLimits>()
        assertSame(koin.get<LuaRuntimeFactory>(), koin.get<LuaRuntimeFactory>())
        assertSame(koin.get<PluginManifestIndexer>(), koin.get<PluginManifestIndexer>())
        assertSame(koin.get<PluginRepository>(), koin.get<PluginRepository>())
        assertSame(koin.get<PluginImporter>(), koin.get<PluginImporter>())
    }
}
