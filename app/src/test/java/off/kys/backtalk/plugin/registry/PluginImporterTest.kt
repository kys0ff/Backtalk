package off.kys.backtalk.plugin.registry

import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Importing is the one place a script the app has never seen is taken on trust, so the checks that
 * decide whether it is worth keeping are worth pinning down.
 */
class PluginImporterTest {

    private class Reader(
        private val bundled: Set<String> = emptySet(),
        private val writable: Boolean = true
    ) : PluginSourceReader {
        val written = mutableMapOf<String, String>()

        override fun sources(): List<PluginSource> =
            bundled.map { PluginSource.Bundled(it, "plugins/$it.lua") } +
                written.keys.map { PluginSource.Installed(it, File(userDirectory(), it)) }

        override fun read(source: PluginSource): String? = written[source.pluginId]

        override fun userDirectory(): File = File("/tmp/plugins")

        override fun writeUserPlugin(pluginId: String, text: String): Boolean {
            if (!writable) return false
            written[pluginId] = text
            return true
        }
    }

    private class Fixture(bundled: Set<String> = emptySet(), writable: Boolean = true) {
        val reader = Reader(bundled, writable)
        val repository: PluginRepository = mockk(relaxed = true)
        val importer = PluginImporter(reader, LuaRuntimeFactory(reader, ApiLimits()), repository)
    }

    @Test
    fun `a working script is filed under the id it declares, not the file it came from`() = runTest {
        val fixture = Fixture()
        val script = """meta = { id = "my_modes", title = "My modes" }"""

        val outcome = fixture.importer.importScript("Some Random Name.lua", script)

        assertEquals(PluginImporter.Outcome.Imported("my_modes", replacesBundled = false), outcome)
        assertEquals(mapOf("my_modes" to script), fixture.reader.written)
    }

    @Test
    fun `importing over a bundled plugin says so`() = runTest {
        val fixture = Fixture(bundled = setOf("threads"))

        val outcome = fixture.importer.importScript(
            "threads.lua",
            """meta = { id = "threads", title = "My threads" }"""
        )

        assertEquals(PluginImporter.Outcome.Imported("threads", replacesBundled = true), outcome)
    }

    @Test
    fun `a script that does not compile is refused and nothing is written`() = runTest {
        val fixture = Fixture()

        val outcome = fixture.importer.importScript(
            "broken.lua",
            "meta = { id = \"broken\", title = \"Broken\" \n"
        )

        assertTrue(
            "expected a compile error, got $outcome",
            (outcome as PluginImporter.Outcome.Refused).error is PluginError.CompileFailed
        )
        assertTrue(fixture.reader.written.isEmpty())
    }

    @Test
    fun `a script with no usable meta is refused`() = runTest {
        val fixture = Fixture()

        val outcome = fixture.importer.importScript("nameless.lua", "local x = 1")

        assertTrue(
            "expected a manifest error, got $outcome",
            (outcome as PluginImporter.Outcome.Refused).error is PluginError.InvalidManifest
        )
        assertTrue(fixture.reader.written.isEmpty())
    }

    @Test
    fun `a script that cannot be stored is reported`() = runTest {
        val fixture = Fixture(writable = false)

        val outcome = fixture.importer
            .importScript("stored.lua", """meta = { id = "stored", title = "Stored" }""")

        assertEquals(PluginImporter.Outcome.Unwritable, outcome)
    }

    @Test
    fun `a stored plugin clears the cached manifests`() = runTest {
        val fixture = Fixture()

        fixture.importer.importScript("fresh.lua", """meta = { id = "fresh", title = "Fresh" }""")

        verify(exactly = 1) { fixture.repository.refresh() }
    }
}
