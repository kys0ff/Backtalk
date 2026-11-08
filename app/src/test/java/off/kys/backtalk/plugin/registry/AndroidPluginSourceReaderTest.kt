package off.kys.backtalk.plugin.registry

import android.content.Context
import android.content.res.AssetManager
import io.mockk.every
import io.mockk.mockk
import off.kys.backtalk.plugin.model.PluginSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

/**
 * The two homes of a plugin and the rule that decides which one wins, which is how a shipped view mode
 * gets customized without the app ever knowing.
 */
class AndroidPluginSourceReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val bundled = mapOf("threads" to "bundled threads", "gallery" to "bundled gallery")

    private fun reader(): AndroidPluginSourceReader {
        val assets = mockk<AssetManager>()
        every { assets.list("plugins") } returns bundled.keys.map { "$it.lua" }.toTypedArray()
        every { assets.open(any()) } answers {
            val id = firstArg<String>().removePrefix("plugins/").removeSuffix(".lua")
            ByteArrayInputStream(bundled.getValue(id).toByteArray())
        }

        val context = mockk<Context>()
        every { context.assets } returns assets
        every { context.filesDir } returns folder.newFolder("files")
        return AndroidPluginSourceReader(context)
    }

    @Test
    fun `an installed plugin takes the place of the bundled plugin it names`() {
        val reader = reader()
        File(reader.userDirectory(), "threads").apply { mkdirs() }.resolve("plugin.lua")
            .writeText("my own threads")

        val sources = reader.sources()

        assertEquals(listOf("gallery", "threads"), sources.map { it.pluginId })
        assertTrue(sources.single { it.pluginId == "threads" } is PluginSource.Installed)
        assertEquals("my own threads", reader.read(sources.first { it.pluginId == "threads" }))
        assertEquals("bundled gallery", reader.read(sources.first { it.pluginId == "gallery" }))
    }

    @Test
    fun `an installed plugin with a name no bundled plugin uses joins the list`() {
        val reader = reader()

        assertTrue(reader.writeUserPlugin("pinned", "meta = { id = \"pinned\" }"))

        val installed = reader.sources().single { it.pluginId == "pinned" }
        assertEquals(PluginSource.Installed("pinned", File(reader.userDirectory(), "pinned/plugin.lua")), installed)
        assertEquals("meta = { id = \"pinned\" }", reader.read(installed))
    }

    @Test
    fun `an id that could not be a plugin name never reaches the disk`() {
        val reader = reader()

        assertFalse(reader.writeUserPlugin("Bad Id", "meta = { id = \"Bad Id\" }"))
        assertFalse(File(reader.userDirectory(), "Bad Id").exists())
    }
}
