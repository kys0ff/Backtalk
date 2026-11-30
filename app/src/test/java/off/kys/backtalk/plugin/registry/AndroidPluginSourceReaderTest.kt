package off.kys.backtalk.plugin.registry

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import off.kys.backtalk.plugin.model.PluginSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Where a package lives and the rules that decide what may be read out of it, which is how an import is
 * picked up and why a package cannot be asked for a file it does not hold.
 */
class AndroidPluginSourceReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun reader(): AndroidPluginSourceReader {
        val context = mockk<Context>()
        every { context.filesDir } returns folder.newFolder("files")
        return AndroidPluginSourceReader(context)
    }

    @Test
    fun `only a directory with a manifest in it is a plugin`() {
        val reader = reader()
        writePackage(reader, "threads", "manifest.lua" to "threads", "feed.lua" to "feed")
        writePackage(reader, "draft", "feed.lua" to "no manifest, so no package")
        writePackage(reader, ".staging-threads.1", "manifest.lua" to "half an import")
        File(reader.userDirectory(), "notes.md").writeText("a stray file")

        assertEquals(listOf("threads"), reader.sources().map { it.pluginId })
    }

    @Test
    fun `a scratch directory is never listed as a package`() {
        val reader = reader()
        writePackage(reader, "threads", "manifest.lua" to "threads")
        writePackage(reader, ".staging-threads.1", "manifest.lua" to "threads", "feed.lua" to "feed")
        writePackage(reader, ".backup-threads.1", "manifest.lua" to "the earlier threads")

        assertEquals(listOf("threads"), reader.sources().map { it.pluginId })
    }

    @Test
    fun `a package left in a backup by a failed swap is put back`() {
        val reader = reader()
        writePackage(reader, ".backup-threads.1", "manifest.lua" to "the one that worked", "feed.lua" to "feed")
        assertEquals(0, reader.assetVersion("threads"))

        assertEquals(listOf("threads"), reader.sources().map { it.pluginId })

        val restored = reader.sources().single { it.pluginId == "threads" }
        assertEquals("the one that worked", reader.readManifest(restored))
        assertFalse(File(reader.userDirectory(), ".backup-threads.1").exists())
        // The copy that came back is a different set of bytes from the ones any vector was drawn from, so
        // the version a decoded glyph is remembered under has to move with it.
        assertEquals(1, reader.assetVersion("threads"))
    }

    @Test
    fun `a backup whose package is in place is the superseded copy and goes`() {
        val reader = reader()
        writePackage(reader, "threads", "manifest.lua" to "what is filed now")
        writePackage(reader, ".backup-threads.1", "manifest.lua" to "what was filed before")

        assertEquals(listOf("threads"), reader.sources().map { it.pluginId })

        val current = reader.sources().single { it.pluginId == "threads" }
        assertEquals("what is filed now", reader.readManifest(current))
        assertFalse(File(reader.userDirectory(), ".backup-threads.1").exists())
    }

    @Test
    fun `a listing clears a staging directory a crashed import left behind`() {
        val reader = reader()
        writePackage(reader, "gallery", "manifest.lua" to "gallery")
        writePackage(reader, ".staging-threads.1", "manifest.lua" to "threads", "feed.lua" to "feed")

        assertEquals(listOf("gallery"), reader.sources().map { it.pluginId })

        assertFalse(File(reader.userDirectory(), ".staging-threads.1").exists())
        assertEquals("gallery", reader.readManifest(reader.sources().single()))
    }

    @Test
    fun `an installed package still survives a sweep`() {
        val reader = reader()
        assertTrue(reader.installPackage("my_modes", mapOf("manifest.lua" to "one".bytes())))
        assertTrue(reader.installPackage("gallery", mapOf("manifest.lua" to "two".bytes())))

        val found = reader.sources()

        assertEquals(listOf("gallery", "my_modes"), found.map { it.pluginId })
        assertEquals(listOf("two", "one"), found.map(reader::readManifest))
    }

    @Test
    fun `the modules of a package are listed flat and sorted`() {
        val reader = reader()
        val mine = install(
            reader,
            "my_modes",
            "manifest.lua" to "manifest",
            "view.lua" to "view",
            "a_grouping.lua" to "grouping",
            "notes.md" to "not a module"
        )

        assertEquals(listOf("a_grouping", "view"), reader.moduleNames(mine))
    }

    @Test
    fun `a package holds a manifest, flat modules and vectors under assets`() {
        val reader = reader()
        val source = install(
            reader,
            "my_modes",
            "manifest.lua" to "manifest",
            "feed.lua" to "feed",
            "assets/thread.svg" to "<svg/>"
        )

        assertEquals("<svg/>", reader.readAsset(source, "thread.svg")?.decodeToString())
        // A name that is not one of the three shapes a package may hold is an absence, whatever else is
        // sitting on the disk beside it.
        assertNull(reader.readModule(source, "manifest"))
        assertNull(reader.readModule(source, "../feed"))
        assertNull(reader.readModule(source, "Feed"))
        assertNull(reader.readAsset(source, "sub/thread.svg"))
        assertNull(reader.readAsset(source, "thread.png"))
        assertNull(reader.readAsset(source, "manifest.lua"))
    }

    @Test
    fun `a vector belongs to the package that shipped it`() {
        val reader = reader()
        writePackage(reader, "threads", "manifest.lua" to "m", "assets/thread.svg" to "<svg>threads art</svg>")
        writePackage(reader, "gallery", "manifest.lua" to "m", "assets/thread.svg" to "<svg>gallery art</svg>")
        val threads = reader.sources().single { it.pluginId == "threads" }
        val gallery = reader.sources().single { it.pluginId == "gallery" }

        // The same file name in two packages is two different glyphs, so a plugin can never read
        // another one's art by guessing its name.
        assertEquals("<svg>threads art</svg>", reader.readAsset(threads, "thread.svg")?.decodeToString())
        assertEquals("<svg>gallery art</svg>", reader.readAsset(gallery, "thread.svg")?.decodeToString())
        assertNull(reader.readAsset(gallery, "manifest.lua"))
    }

    @Test
    fun `installing writes a whole package and replaces the previous one`() {
        val reader = reader()
        install(reader, "my_modes", "manifest.lua" to "one", "feed.lua" to "one")

        assertTrue(
            reader.installPackage(
                "my_modes",
                mapOf("manifest.lua" to "two".bytes(), "view.lua" to "two".bytes())
            )
        )

        val installed = reader.sources().single { it.pluginId == "my_modes" }
        assertEquals("two", reader.readManifest(installed))
        // A file the first package had and the second does not is gone rather than left behind.
        assertNull(reader.readModule(installed, "feed"))
        assertEquals(listOf("view"), reader.moduleNames(installed))
    }

    @Test
    fun `an id or a file name that could not be a package never reaches the disk`() {
        val reader = reader()

        assertFalse(reader.installPackage("Bad Id", mapOf("manifest.lua" to "x".bytes())))
        assertFalse(reader.installPackage("bad", mapOf("../evil.lua" to "x".bytes())))
        assertFalse(reader.installPackage("bad", mapOf("sub/dir.lua" to "x".bytes())))
        assertFalse(reader.installPackage("bad", mapOf("assets/icon.png" to "x".bytes())))
        assertFalse(File(reader.userDirectory(), "Bad Id").exists())
        assertFalse(File(reader.userDirectory(), "bad").exists())
    }

    @Test
    fun `removing a package takes its whole directory and leaves the others alone`() {
        val reader = reader()
        install(
            reader,
            "my_modes",
            "manifest.lua" to "one",
            "feed.lua" to "one",
            "assets/thread.svg" to "<svg/>"
        )
        install(reader, "other_modes", "manifest.lua" to "two")

        assertTrue(reader.uninstallPackage("my_modes"))

        assertEquals(listOf("other_modes"), reader.sources().map { it.pluginId })
        assertFalse(File(reader.userDirectory(), "my_modes").exists())
    }

    @Test
    fun `only a name inside the plugin directory can be removed, and a missing one is already gone`() {
        val reader = reader()
        val outside = File(folder.root, "notes").apply { mkdirs() }
        File(outside, "keep.txt").writeText("kept")

        assertTrue(reader.uninstallPackage("never_imported"))
        assertFalse(reader.uninstallPackage(".."))
        assertFalse(reader.uninstallPackage("my modes"))
        // A name that shapes like an id only ever reaches a directory under the user's packages, so the
        // folder beside it is still there to read.
        assertTrue(reader.uninstallPackage("notes"))
        assertEquals("kept", File(outside, "keep.txt").readText())
    }

    /** Puts the files of a package on the disk by hand, without going through the import path. */
    private fun writePackage(
        reader: AndroidPluginSourceReader,
        pluginId: String,
        vararg files: Pair<String, String>
    ) {
        val directory = File(reader.userDirectory(), pluginId)
        files.forEach { (name, text) ->
            val file = File(directory, name)
            file.parentFile?.mkdirs()
            file.writeText(text)
        }
    }

    /** Writes a package by hand and hands back the source the reader found it under. */
    private fun install(
        reader: AndroidPluginSourceReader,
        pluginId: String,
        vararg files: Pair<String, String>
    ): PluginSource {
        writePackage(reader, pluginId, *files)
        return reader.sources().single { it.pluginId == pluginId }
    }

    private fun String.bytes() = toByteArray()
}
