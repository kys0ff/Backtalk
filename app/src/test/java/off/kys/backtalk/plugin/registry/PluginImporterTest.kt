package off.kys.backtalk.plugin.registry

import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.testing.zipOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Importing is the one place a package the app has never seen is taken on trust, so the checks that
 * decide whether it is worth keeping are worth pinning down.
 */
class PluginImporterTest {

    private class Reader(
        private val bundled: Set<String> = emptySet(),
        private val writable: Boolean = true
    ) : PluginSourceReader {
        val installed = LinkedHashMap<String, Map<String, ByteArray>>()

        override fun sources(): List<PluginSource> =
            bundled.map { PluginSource.Bundled(it, "plugins/$it") } +
                installed.keys.map { PluginSource.Installed(it, File(userDirectory(), it)) }

        override fun readManifest(source: PluginSource): String? =
            installed[source.pluginId]?.get(PackageLimits.MANIFEST)?.decodeToString()

        override fun readModule(source: PluginSource, module: String): String? =
            installed[source.pluginId]?.get("$module.lua")?.decodeToString()

        override fun moduleNames(source: PluginSource): List<String> =
            installed[source.pluginId]?.keys.orEmpty()
                .filter { it.endsWith(".lua") && it != PackageLimits.MANIFEST }
                .map { it.removeSuffix(".lua") }

        override fun readAsset(source: PluginSource, name: String): ByteArray? =
            installed[source.pluginId]?.get("${PackageLimits.ASSET_DIR}/$name")

        override fun userDirectory(): File = File("/tmp/plugins")

        override fun installPackage(pluginId: String, files: Map<String, ByteArray>): Boolean {
            if (!writable) return false
            installed[pluginId] = files
            return true
        }
    }

    private class Fixture(bundled: Set<String> = emptySet(), writable: Boolean = true) {
        val reader = Reader(bundled, writable)
        val repository: PluginRepository = mockk(relaxed = true)
        val importer = PluginImporter(reader, LuaRuntimeFactory(reader, ApiLimits()), repository)
    }

    @Test
    fun `a working package is filed under the id its manifest declares`() = runTest {
        val fixture = Fixture()
        val archive = zipOf(
            "manifest.lua" to manifest(pluginId = "my_modes"),
            "feed.lua" to DRAWING,
            "detail.lua" to DRAWING,
            "assets/thread.svg" to "<svg/>"
        )

        val outcome = fixture.importer.importPackage("Some Random Name.zip", archive)

        assertEquals(PluginImporter.Outcome.Imported("my_modes", replacesBundled = false), outcome)
        val written = requireNotNull(fixture.reader.installed["my_modes"])
        assertEquals(
            setOf("manifest.lua", "feed.lua", "detail.lua", "assets/thread.svg"),
            written.keys
        )
        assertEquals("<svg/>", written["assets/thread.svg"]?.decodeToString())
    }

    @Test
    fun `importing over a bundled package says so`() = runTest {
        val fixture = Fixture(bundled = setOf("threads"))

        val outcome = fixture.importer.importPackage(
            "threads.zip",
            zipOf(
                "manifest.lua" to manifest(pluginId = "threads", title = "My threads"),
                "feed.lua" to DRAWING,
                "detail.lua" to DRAWING
            )
        )

        assertEquals(PluginImporter.Outcome.Imported("threads", replacesBundled = true), outcome)
    }

    @Test
    fun `a package whose module does not compile is refused and nothing is written`() = runTest {
        val fixture = Fixture()

        val outcome = fixture.importer.importPackage(
            "broken.zip",
            zipOf("manifest.lua" to manifest(pluginId = "broken"), "feed.lua" to "return { build = function()")
        )

        assertTrue(
            "expected a compile error, got $outcome",
            (outcome as PluginImporter.Outcome.Refused).error is PluginError.CompileFailed
        )
        assertTrue(fixture.reader.installed.isEmpty())
    }

    @Test
    fun `a package with no manifest is refused before anything runs`() = runTest {
        val fixture = Fixture()

        val outcome = fixture.importer.importPackage("nameless.zip", zipOf("feed.lua" to DRAWING))

        val error = (outcome as PluginImporter.Outcome.Refused).error
        assertTrue("expected a package error, got $error", error is PluginError.InvalidPackage)
        assertTrue("$error", (error as PluginError.InvalidPackage).reason.contains("manifest.lua"))
        assertTrue(fixture.reader.installed.isEmpty())
    }

    @Test
    fun `a package reaching outside itself is refused`() = runTest {
        val fixture = Fixture()

        val outcome = fixture.importer.importPackage(
            "evil.zip",
            zipOf("manifest.lua" to manifest(pluginId = "evil"), "../escape.lua" to DRAWING)
        )

        assertTrue(
            "expected a package error, got $outcome",
            (outcome as PluginImporter.Outcome.Refused).error is PluginError.InvalidPackage
        )
        assertTrue(fixture.reader.installed.isEmpty())
    }

    @Test
    fun `a package that cannot draw one of its entries is refused`() = runTest {
        val fixture = Fixture()

        val outcome = fixture.importer.importPackage(
            "half.zip",
            zipOf("manifest.lua" to manifest(pluginId = "half"), "feed.lua" to DRAWING)
        )

        assertTrue(
            "expected the missing module to stop the import, got $outcome",
            (outcome as PluginImporter.Outcome.Refused).error.toString().contains("not found")
        )
        assertTrue(fixture.reader.installed.isEmpty())
    }

    @Test
    fun `a package that unpacks past its ceiling is refused`() = runTest {
        val fixture = Fixture()
        // A module is measured as it inflates, so a file that compresses down to nothing is still too
        // big to belong to a package.
        val huge = "a".repeat(PackageLimits.MAX_MODULE_BYTES.toInt() + 1)

        val outcome = fixture.importer.importPackage(
            "bomb.zip",
            zipOf("manifest.lua" to manifest(pluginId = "bomb"), "feed.lua" to huge)
        )

        assertTrue(
            "expected a size refusal, got $outcome",
            (outcome as PluginImporter.Outcome.Refused).error is PluginError.InvalidPackage
        )
        assertTrue(fixture.reader.installed.isEmpty())
    }

    @Test
    fun `a package that cannot be stored is reported`() = runTest {
        val fixture = Fixture(writable = false)

        val outcome = fixture.importer.importPackage(
            "stored.zip",
            zipOf(
                "manifest.lua" to manifest(pluginId = "stored"),
                "feed.lua" to DRAWING,
                "detail.lua" to DRAWING
            )
        )

        assertEquals(PluginImporter.Outcome.Unwritable, outcome)
    }

    @Test
    fun `an installed package clears the cached manifests`() = runTest {
        val fixture = Fixture()

        fixture.importer.importPackage(
            "fresh.zip",
            zipOf(
                "manifest.lua" to manifest(pluginId = "fresh"),
                "feed.lua" to DRAWING,
                "detail.lua" to DRAWING
            )
        )

        verify(exactly = 1) { fixture.repository.refresh() }
    }

    private fun manifest(pluginId: String, title: String = "My modes") = """
        return {
          id = "$pluginId", title = "$title", apiVersion = ${LuaCoercion.API_VERSION},
          entries = { feed = { module = "feed", handler = "build" },
                      detail = { module = "detail", handler = "build" } }
        }
    """.trimIndent()

    private companion object {
        val DRAWING = """
            return { build = function() return { kind = "doc", body = {} } end }
        """.trimIndent()
    }
}
