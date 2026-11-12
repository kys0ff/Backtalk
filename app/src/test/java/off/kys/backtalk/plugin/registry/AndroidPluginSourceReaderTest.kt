package off.kys.backtalk.plugin.registry

import android.content.Context
import android.content.res.AssetManager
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
import java.io.ByteArrayInputStream
import java.io.File

/**
 * The two homes of a package and the rules that decide what may be read out of them, which is how a
 * shipped view mode gets customized and why a package cannot be asked for a file it does not hold.
 */
class AndroidPluginSourceReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val bundled = mapOf(
        "threads/manifest.lua" to "bundled threads",
        "threads/feed.lua" to "bundled feed",
        "threads/assets/thread.svg" to "<svg>bundled thread</svg>",
        "gallery/manifest.lua" to "bundled gallery",
        "gallery/assets/thread.svg" to "<svg>gallery thread</svg>"
    )

    private fun reader(): AndroidPluginSourceReader {
        val assets = mockk<AssetManager>()
        every { assets.list(any()) } answers { listing(firstArg()) }
        every { assets.open(any()) } answers {
            ByteArrayInputStream(bundled.getValue(firstArg<String>().removePrefix("plugins/")).toByteArray())
        }

        val context = mockk<Context>()
        every { context.assets } returns assets
        every { context.filesDir } returns folder.newFolder("files")
        return AndroidPluginSourceReader(context)
    }

    /** `assets.list` for a path: the plugin directories on top, then the files and folders inside one. */
    private fun listing(path: String): Array<String> {
        val prefix = if (path == "plugins") "" else "${path.removePrefix("plugins/")}/"
        return bundled.keys
            .filter { it.startsWith(prefix) }
            .map { it.removePrefix(prefix).substringBefore('/') }
            .distinct()
            .plus(if (prefix.isEmpty()) "notes.md" else null)
            .filterNotNull()
            .toTypedArray()
    }

    @Test
    fun `only a directory with a manifest in it is a plugin`() {
        val sources = reader().sources()

        assertEquals(listOf("gallery", "threads"), sources.map { it.pluginId })
    }

    @Test
    fun `an installed package takes the place of the bundled package it names`() {
        val reader = reader()
        val threads = install(reader, "threads", "manifest.lua" to "my threads", "feed.lua" to "my feed")
        val gallery = reader.sources().single { it.pluginId == "gallery" }

        assertEquals(listOf("gallery", "threads"), reader.sources().map { it.pluginId })
        assertTrue(threads is PluginSource.Installed)
        assertEquals("my threads", reader.readManifest(threads))
        assertEquals("my feed", reader.readModule(threads, "feed"))
        assertEquals("bundled gallery", reader.readManifest(gallery))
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
        val threads = reader.sources().single { it.pluginId == "threads" }
        val gallery = reader.sources().single { it.pluginId == "gallery" }

        // The same file name in two packages is two different glyphs, so a plugin can never read
        // another one's art by guessing its name.
        assertEquals("<svg>bundled thread</svg>", reader.readAsset(threads, "thread.svg")?.decodeToString())
        assertEquals("<svg>gallery thread</svg>", reader.readAsset(gallery, "thread.svg")?.decodeToString())
        assertNull(reader.readAsset(gallery, "manifest.lua"))

        val customized = install(reader, "gallery", "manifest.lua" to "my gallery", "assets/icon.svg" to "<b/>")

        // An imported package replaces the bundled one whole, its vectors included.
        assertTrue(customized is PluginSource.Installed)
        assertEquals("<b/>", reader.readAsset(customized, "icon.svg")?.decodeToString())
        assertNull(reader.readAsset(customized, "thread.svg"))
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

    /** Writes a package by hand and hands back the source the reader found it under. */
    private fun install(
        reader: AndroidPluginSourceReader,
        pluginId: String,
        vararg files: Pair<String, String>
    ): PluginSource {
        val directory = File(reader.userDirectory(), pluginId)
        files.forEach { (name, text) ->
            val file = File(directory, name)
            file.parentFile?.mkdirs()
            file.writeText(text)
        }
        return reader.sources().single { it.pluginId == pluginId }
    }

    private fun String.bytes() = toByteArray()
}
