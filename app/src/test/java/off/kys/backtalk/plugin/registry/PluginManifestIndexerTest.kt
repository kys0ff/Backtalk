package off.kys.backtalk.plugin.registry

import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.PluginEntries
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginIcons
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * Opening the plugin menu must not compile Lua, and that is a claim about three layers: what this process
 * already harvested, what an earlier run stored, and only then the engine. Each layer is pinned by counting
 * compiles, because a cache that quietly re-harvests is a cache that does nothing.
 */
class PluginManifestIndexerTest {

    private val sources = mockk<PluginSourceReader>()
    private val factory = mockk<LuaRuntimeFactory>()
    private val runtime = mockk<PluginRuntime>()

    private val writes = mutableListOf<String?>()
    private val preferences = mockk<BacktalkPreferences>()
    private val store = PluginManifestStore(preferences)

    private val source = PluginSource.Installed(PLUGIN, File("/tmp/plugins/$PLUGIN"))

    @Before
    fun setUp() {
        every { preferences.pluginManifests } answers { writes.lastOrNull() }
        every { preferences.pluginManifests = captureNullable(writes) } just runs
        every { sources.stamp(source) } returns STAMP
        every { sources.readManifest(source) } returns MANIFEST_LUA
        every { sources.moduleNames(source) } returns listOf(MODULE)
        every { sources.readModule(source, MODULE) } returns MODULE_LUA
        every { runtime.manifest } returns manifest
        every { factory.create(source) } returns PluginResult.Success(runtime)
    }

    @Test
    fun `a package that has not moved is not read again`() = runTest {
        val indexer = indexer()

        indexer.manifest(source)
        indexer.manifest(source)

        verify(exactly = 1) { factory.create(source) }
        verify(exactly = 1) { sources.readManifest(source) }
    }

    @Test
    fun `a file touched without being edited is not compiled again`() = runTest {
        val indexer = indexer()
        indexer.manifest(source)

        // A backup restore or a file manager can move a modification time without changing a byte. The
        // fingerprint is what decides, so the stored declaration still answers.
        every { sources.stamp(source) } returns "$STAMP-touched"
        indexer.manifest(source)

        verify(exactly = 1) { factory.create(source) }
    }

    @Test
    fun `a cold process opens the menu without compiling`() = runTest {
        indexer().manifest(source)

        val restarted = indexer()
        val result = restarted.manifest(source)

        assertEquals(manifest, (result as PluginResult.Success).value)
        verify(exactly = 1) { factory.create(source) }
    }

    @Test
    fun `an edited module is harvested again`() = runTest {
        val indexer = indexer()
        indexer.manifest(source)

        every { sources.readModule(source, MODULE) } returns "$MODULE_LUA -- edited"
        every { sources.stamp(source) } returns "$STAMP-edited"
        indexer.manifest(source)

        verify(exactly = 2) { factory.create(source) }
    }

    @Test
    fun `a package with no manifest is reported instead of compiled`() = runTest {
        every { sources.readManifest(source) } returns null

        val result = indexer().manifest(source)

        assertTrue(result.errorOrNull is PluginError.Unreadable)
        verify(exactly = 0) { factory.create(any()) }
    }

    @Test
    fun `a package that would not compile is not stored as a declaration`() = runTest {
        every { factory.create(source) } returns
            PluginResult.Failure(PluginError.CompileFailed(PLUGIN, "boom"))

        indexer().manifest(source)
        indexer().manifest(source)

        // A failure is not a description of the package, so the next process has to try again rather than
        // show a menu entry that says the plugin is broken forever.
        verify(exactly = 2) { factory.create(source) }
    }

    private fun indexer() = PluginManifestIndexer(sources, factory, store)

    private companion object {
        const val PLUGIN = "tester"
        const val MODULE = "feed"
        const val STAMP = "feed.lua:12:1700000000000"
        const val MANIFEST_LUA = "return {}"
        const val MODULE_LUA = "return { build = function() end }"

        val manifest = PluginManifest(
            id = PLUGIN,
            title = Text(TextRef.Res("threads_title")),
            icon = IconRef.App(PluginIcons.DEFAULT),
            order = 10,
            enabledByDefault = true,
            apiVersion = LuaCoercion.API_VERSION,
            description = null,
            entries = PluginEntries(
                feed = PluginHandler(MODULE, "build"),
                detail = PluginHandler(MODULE, "build")
            )
        )
    }
}
