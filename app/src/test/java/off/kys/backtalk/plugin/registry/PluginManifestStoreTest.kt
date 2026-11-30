package off.kys.backtalk.plugin.registry

import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import off.kys.backtalk.BuildConfig
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.PluginEntries
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * A stored declaration is a shortcut past compiling Lua, so it is only worth keeping if it can never be
 * believed about the wrong package. Every way the blob can be wrong is pinned here: other bytes, another
 * app version, another plugin's id, or no readable JSON at all.
 */
class PluginManifestStoreTest {

    /** What the preference holds, so a write is visible to the next read the way a real one would be. */
    private val writes = mutableListOf<String?>()

    private val preferences = mockk<BacktalkPreferences>()
    private val store = PluginManifestStore(preferences)

    @Before
    fun setUp() {
        every { preferences.pluginManifests } answers { writes.lastOrNull() }
        every { preferences.pluginManifests = captureNullable(writes) } just runs
    }

    @Test
    fun `a declaration comes back as every part of itself`() {
        store.write(PLUGIN, FINGERPRINT, manifest)

        // Options, arguments, both kinds of label and the vector a package ships for itself are what a menu
        // and a settings screen read, so a harvest that lost any of them would show a plugin that is not the
        // one that was installed.
        assertEquals(manifest, store.read(PLUGIN, FINGERPRINT))
    }

    @Test
    fun `a package that changed is not the one that was stored`() {
        store.write(PLUGIN, FINGERPRINT, manifest)

        assertNull(store.read(PLUGIN, "another fingerprint"))
    }

    @Test
    fun `a harvest from another version of the app is not believed`() {
        store.write(PLUGIN, FINGERPRINT, manifest)
        writes += blob().replaceFirst("\"app\":\"${BuildConfig.VERSION_NAME}\"", "\"app\":\"0.0.1\"")

        assertNull(store.read(PLUGIN, FINGERPRINT))
    }

    @Test
    fun `a declaration filed under another plugin is not shown`() {
        store.write(PLUGIN, FINGERPRINT, manifest)
        writes += blob().replaceFirst("\"id\":\"$PLUGIN\"", "\"id\":\"somebody_else\"")

        assertNull(store.read(PLUGIN, FINGERPRINT))
    }

    @Test
    fun `a blob that is not a harvest is ignored and written over`() {
        writes += "this is not json"

        assertNull(store.read(PLUGIN, FINGERPRINT))

        store.write(PLUGIN, FINGERPRINT, manifest)
        assertEquals(manifest, store.read(PLUGIN, FINGERPRINT))
    }

    @Test
    fun `pruning forgets the packages that are gone and keeps the rest`() {
        store.write(PLUGIN, FINGERPRINT, manifest)
        store.write(OTHER, FINGERPRINT, manifest.copy(id = OTHER))

        store.prune(setOf(PLUGIN))

        assertEquals(manifest, store.read(PLUGIN, FINGERPRINT))
        assertNull(store.read(OTHER, FINGERPRINT))
    }

    @Test
    fun `pruning everything leaves no blob behind`() {
        store.write(PLUGIN, FINGERPRINT, manifest)

        store.prune(emptySet())

        assertNull(writes.last())
        assertNull(store.read(PLUGIN, FINGERPRINT))
    }

    private fun blob(): String = requireNotNull(writes.last())

    private companion object {
        const val PLUGIN = "tester"
        const val OTHER = "another"
        const val FINGERPRINT = "0123456789abcdef"

        /** Every shape a declaration can hold, so the round trip is tested against all of them at once. */
        val manifest = PluginManifest(
            id = PLUGIN,
            title = Text(
                TextRef.Localized(mapOf("en" to "Threads", "ar" to "محادثات")),
                listOf(TextArg.Literal("x"), TextArg.Number(3), TextArg.Timestamp("1", DateStyle.FULL))
            ),
            icon = IconRef("thread.svg"),
            order = 7,
            enabledByDefault = false,
            apiVersion = LuaCoercion.API_VERSION,
            description = Text(TextRef.Localized(mapOf("en" to "Groups", "ar" to "مجموعات"))),
            entries = PluginEntries(
                feed = PluginHandler("feed", "build"),
                detail = PluginHandler("detail", "build")
            ),
            options = listOf(
                PluginOption.Toggle("show_media", Text(TextRef.Literal("Media")), default = true),
                PluginOption.Number(
                    key = "lines",
                    label = Text(TextRef.Literal("Lines")),
                    default = 5.0,
                    min = 1.0,
                    max = 40.0,
                    integral = true
                ),
                PluginOption.Choice(
                    key = "style",
                    label = Text(TextRef.Literal("Style")),
                    default = "body",
                    choices = listOf(
                        PluginOption.Choice.Alt("body", Text(TextRef.Literal("Body text")))
                    )
                ),
                PluginOption.TextEntry("note", Text(TextRef.Literal("Note")), default = "hello")
            )
        )
    }
}
