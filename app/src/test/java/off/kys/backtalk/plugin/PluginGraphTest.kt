package off.kys.backtalk.plugin

import android.content.Context
import android.content.SharedPreferences
import android.content.res.AssetManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import off.kys.backtalk.di.appModule
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.registry.AndroidPluginSourceReader
import off.kys.backtalk.plugin.registry.PluginImporter
import off.kys.backtalk.plugin.registry.PluginManifestIndexer
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.plugin.registry.PluginSourceReader
import off.kys.backtalk.presentation.viewmodel.PluginOptionsViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import java.io.ByteArrayInputStream
import java.io.File

/**
 * The plugin bindings are only touched once the chat menu opens, so a missing dependency would look
 * healthy in every other test and crash on first use. This resolves the real graph.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PluginGraphTest {

    private val preferences = mockk<SharedPreferences>(relaxed = true) {
        // A fresh install has nothing stored, so every key reads back its default. A relaxed mock
        // would hand back an empty string here and the enum items would take their fallback path.
        every { getString(any(), any()) } answers { secondArg() }
    }

    private val assets = mockk<AssetManager> {
        every { list(any()) } answers {
            when (val path = firstArg<String>()) {
                "plugins" -> arrayOf(PLUGIN, "notes.md")
                "plugins/$PLUGIN" -> PLUGIN_PACKAGE.keys.toTypedArray()
                else -> arrayOf()
            }
        }
        every { open(any()) } answers {
            val file = firstArg<String>().removePrefix("plugins/$PLUGIN/")
            ByteArrayInputStream(PLUGIN_PACKAGE.getValue(file).toByteArray())
        }
    }

    private val context = mockk<Context> {
        every { getSharedPreferences(any(), any()) } returns preferences
        every { assets } returns this@PluginGraphTest.assets
        // Imported plugins are read off the filesystem; pointing at a directory that is not there is how
        // this test says the user has imported nothing.
        every { filesDir } returns File("build/plugin-graph-test-files")
    }

    private lateinit var koin: Koin

    @Before
    fun setUp() {
        // A view model's scope is on the main dispatcher, which only exists in a test once it is set.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        koin = startKoin {
            androidContext(context)
            modules(appModule)
        }.koin
    }

    @After
    fun tearDown() {
        stopKoin()
        Dispatchers.resetMain()
    }

    @Test
    fun `app module resolves the plugin graph`() {
        assertTrue(koin.get<PluginSourceReader>() is AndroidPluginSourceReader)
        koin.get<ApiLimits>()
        assertSame(koin.get<LuaRuntimeFactory>(), koin.get<LuaRuntimeFactory>())
        assertSame(koin.get<PluginManifestIndexer>(), koin.get<PluginManifestIndexer>())
        assertSame(koin.get<PluginRepository>(), koin.get<PluginRepository>())
        assertSame(koin.get<PluginImporter>(), koin.get<PluginImporter>())
        // One store for the whole app: the options screen and every plugin build have to read the same
        // answers, and a second instance would let a change go unnoticed.
        assertSame(koin.get<PluginOptionStore>(), koin.get<PluginOptionStore>())
    }

    @Test
    fun `the options screen resolves with only the plugin it is about`() {
        // A binding that is missing here would not show up until somebody opened that screen, and the row
        // it draws comes from the manifest the same graph indexes, so both halves are checked at once.
        val viewModel = koin.get<PluginOptionsViewModel> { parametersOf(PLUGIN) }

        awaitDeclaration(viewModel)
        assertEquals(
            listOf("feed_lines"),
            viewModel.uiState.value.options.map(PluginOption::key)
        )
    }

    /** The repository reads the manifest off the main thread, so the test waits for the handover. */
    private fun awaitDeclaration(viewModel: PluginOptionsViewModel) {
        val deadline = System.currentTimeMillis() + WAIT_MILLIS
        while (viewModel.uiState.value.isLoading) {
            check(System.currentTimeMillis() < deadline) { "the screen never resolved its plugin" }
            Thread.sleep(5)
        }
    }

    private companion object {
        const val PLUGIN = "threads"
        const val WAIT_MILLIS = 5_000L

        /** The smallest package that still declares something the options screen can draw. */
        val PLUGIN_PACKAGE = mapOf(
            "manifest.lua" to """
                return {
                  id = "threads", title = "Threads", apiVersion = ${LuaCoercion.API_VERSION},
                  entries = { feed = { module = "feed", handler = "build" },
                              detail = { module = "detail", handler = "build" } },
                  options = {
                      { key = "feed_lines", kind = "number", label = "Lines",
                        default = 5, min = 1, max = 40 }
                  }
                }
            """.trimIndent(),
            "feed.lua" to "return { build = function() return { kind = \"doc\", rows = {} } end }",
            "detail.lua" to "return { build = function(id) return { kind = \"doc\", rows = {} } end }"
        )
    }
}
