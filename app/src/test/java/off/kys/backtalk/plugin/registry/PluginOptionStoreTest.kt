package off.kys.backtalk.plugin.registry

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginEntries
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The store is the only writer of option values and the only place a build's answers come from, so both
 * halves of its job are pinned here: what the user answered survives, and what arrived any other way — a
 * restored backup, a hand-edited preferences file — can only ever read back as something the plugin itself
 * declared.
 */
class PluginOptionStoreTest {

    /**
     * Only one preference is ever touched and [BacktalkPreferences] keeps its value in memory, so the
     * SharedPreferences fake has nothing to remember: a read hands back the default it was given, and
     * `edit { putString(...) }` lands on the relaxed chain mock that discards it. Every assertion below
     * goes through the preference property, which is what the store actually reads.
     */
    private val sharedPreferences = mockk<SharedPreferences>(relaxed = true) {
        every { getString(any(), any()) } answers { secondArg() }
    }

    private val context = mockk<Context> {
        every { getSharedPreferences(any(), any()) } returns sharedPreferences
    }

    private val preferences = BacktalkPreferences(context)
    private val store = PluginOptionStore(preferences, ApiLimits())

    private val toggle = PluginOption.Toggle(TOGGLE, label("toggle"), default = true)
    private val lines = PluginOption.Number(
        key = LINES,
        label = label("lines"),
        default = 5.0,
        min = 1.0,
        max = 40.0,
        integral = true
    )
    private val style = PluginOption.Choice(
        key = STYLE,
        label = label("style"),
        default = BODY,
        choices = listOf(PluginOption.Choice.Alt(BODY, label("body")), PluginOption.Choice.Alt("lead", label("lead")))
    )
    private val note = PluginOption.TextEntry(NOTE, label("note"), default = "hello")

    private val manifest = manifest(PLUGIN, listOf(toggle, lines, style, note))

    @Test
    fun `an option nobody answered reads its own default`() {
        val settings = store.settings(manifest)

        assertEquals(
            PluginSettings(
                PLUGIN,
                mapOf(
                    TOGGLE to OptionValue.Flag(true),
                    LINES to OptionValue.Number(5.0),
                    STYLE to OptionValue.Text(BODY),
                    NOTE to OptionValue.Text("hello")
                )
            ),
            settings
        )
        assertNull("no answer means nothing stored", preferences.pluginOptionValues)
    }

    @Test
    fun `an answer comes back on the next read`() {
        store.set(PLUGIN, lines, OptionValue.Number(9.0))

        assertEquals(OptionValue.Number(9.0), store.settings(manifest).values[LINES])
        assertTrue(preferences.pluginOptionValues.orEmpty().contains(PLUGIN))
    }

    @Test
    fun `an answer equal to the default is not an override`() {
        store.set(PLUGIN, lines, OptionValue.Number(5.0))

        assertNull(preferences.pluginOptionValues)
        assertEquals(OptionValue.Number(5.0), store.settings(manifest).values[LINES])
    }

    @Test
    fun `reset takes every answer back`() {
        store.set(PLUGIN, lines, OptionValue.Number(9.0))
        store.set(PLUGIN, note, OptionValue.Text("dear diary"))

        store.reset(PLUGIN)

        assertNull(preferences.pluginOptionValues)
        assertEquals(OptionValue.Number(5.0), store.settings(manifest).values[LINES])
        assertEquals(OptionValue.Text("hello"), store.settings(manifest).values[NOTE])
    }

    @Test
    fun `one plugin's answers never reach another`() {
        store.set(PLUGIN, lines, OptionValue.Number(11.0))

        assertEquals(OptionValue.Number(11.0), store.settings(manifest).values[LINES])
        assertEquals(OptionValue.Number(5.0), store.settings(manifest("other", listOf(lines))).values[LINES])
    }

    @Test
    fun `answers of plugins that are gone get dropped`() {
        store.set("gone", lines, OptionValue.Number(7.0))
        store.set(PLUGIN, lines, OptionValue.Number(8.0))

        store.prune(setOf(PLUGIN))

        assertEquals(OptionValue.Number(5.0), store.settings(manifest("gone", listOf(lines))).values[LINES])
        assertEquals(OptionValue.Number(8.0), store.settings(manifest).values[LINES])
    }

    @Test
    fun `a blob that is not the format it claims is no answers at all`() {
        preferences.pluginOptionValues = "{ this is not JSON"

        assertEquals(OptionValue.Number(5.0), store.settings(manifest).values[LINES])
    }

    @Test
    fun `a key the plugin never declared is ignored`() {
        put(LINES, "number", "3")
        put("archive_days", "number", "30")

        val values = store.settings(manifest).values
        assertEquals(4, values.size)
        assertFalse("archive_days" in values)
        assertEquals(OptionValue.Number(3.0), values[LINES])
    }

    @Test
    fun `an option re-declared with another kind is dropped rather than converted`() {
        put(LINES, "boolean", "true")
        put(TOGGLE, "number", "1")
        put(STYLE, "text", "lead")

        val values = store.settings(manifest).values
        assertEquals(OptionValue.Number(5.0), values[LINES])
        assertEquals(OptionValue.Flag(true), values[TOGGLE])
        assertEquals(OptionValue.Text(BODY), values[STYLE])
    }

    @Test
    fun `a number outside the bounds the plugin set is not an answer`() {
        listOf("4000", "0", "NaN", "1e309", "eleven").forEach { stored ->
            put(LINES, "number", stored)

            assertEquals(stored, OptionValue.Number(5.0), store.settings(manifest).values[LINES])
        }
    }

    @Test
    fun `a fraction cannot be forced onto a whole-number option`() {
        put(LINES, "number", "5.5")

        assertEquals(OptionValue.Number(5.0), store.settings(manifest).values[LINES])
    }

    @Test
    fun `a choice outside the offered values is refused`() {
        put(STYLE, "enum", "caption")

        assertEquals(OptionValue.Text(BODY), store.settings(manifest).values[STYLE])
    }

    @Test
    fun `free text keeps no control characters and no padding`() {
        put(NOTE, "text", "  a\u0000b\u001Fc  ")

        assertEquals(OptionValue.Text("abc"), store.settings(manifest).values[NOTE])
    }

    @Test
    fun `free text longer than the cap falls back instead of being cut short`() {
        put(NOTE, "text", "x".repeat(ApiLimits().maxOptionTextLength + 1))

        assertEquals(OptionValue.Text("hello"), store.settings(manifest).values[NOTE])
    }

    @Test
    fun `an answer stored under another plugin's id is never read here`() {
        put(LINES, "number", "40", pluginId = "other")

        assertEquals(OptionValue.Number(5.0), store.settings(manifest).values[LINES])
    }

    @Test
    fun `the store will not write what the declaration rejects`() {
        store.set(PLUGIN, lines, OptionValue.Number(900.0))
        store.set(PLUGIN, lines, OptionValue.Text("40"))
        store.set(PLUGIN, toggle, OptionValue.Number(1.0))
        store.set(PLUGIN, style, OptionValue.Text("nope"))

        assertNull(preferences.pluginOptionValues)
    }

    @Test
    fun `a change wakes the plugin it belongs to and nothing else`() = runBlocking {
        val other = manifest("other", listOf(lines))
        val seen = mutableListOf<PluginSettings>()
        val othersSeen = mutableListOf<PluginSettings>()
        val mine = launch { store.changes(PLUGIN, manifest).collect { seen += it } }
        val theirs = launch { store.changes("other", other).collect { othersSeen += it } }
        delay(COLLECTOR_STARTUP_MILLIS)

        store.set(PLUGIN, lines, OptionValue.Number(7.0))
        // The same answer again is not something the screen has to be told about twice.
        store.set(PLUGIN, lines, OptionValue.Number(7.0))
        store.set("other", lines, OptionValue.Number(3.0))
        delay(COLLECTOR_STARTUP_MILLIS)

        mine.cancel()
        theirs.cancel()
        assertEquals(listOf(store.settings(manifest)), seen)
        assertEquals(listOf(store.settings(other)), othersSeen)
    }

    private fun manifest(pluginId: String, options: List<PluginOption>) = PluginManifest(
        id = pluginId,
        title = label(pluginId),
        icon = IconRef.App("round_thread_24px"),
        order = 10,
        enabledByDefault = true,
        apiVersion = LuaCoercion.API_VERSION,
        description = null,
        entries = PluginEntries(
            feed = PluginHandler("feed", "build"),
            detail = PluginHandler("detail", "build")
        ),
        options = options
    )

    private fun label(name: String) = Text(TextRef.Literal(name))

    /**
     * Writes one answer straight into the preference, the way a restored backup would rather than the way
     * [PluginOptionStore.set] would, which is the point: nothing below this line is a value the user can
     * produce through the app.
     */
    private val blob = linkedMapOf<String, MutableList<Triple<String, String, String>>>()

    private fun put(
        key: String,
        kind: String,
        value: String,
        pluginId: String = PLUGIN
    ) {
        val answers = blob.getOrPut(pluginId) { mutableListOf() }
        answers.removeAll { it.first == key }
        answers += Triple(key, kind, value)
        preferences.pluginOptionValues = blob
            .filterValues(List<*>::isNotEmpty)
            .entries
            .joinToString(",") { (id, answers) ->
                val stored = answers.joinToString(",") { (answer, ofKind, held) ->
                    """{"key":"${escape(answer)}","kind":"${escape(ofKind)}","value":"${escape(held)}"}"""
                }
                """"${escape(id)}":[$stored]"""
            }
            .takeIf { it.isNotEmpty() }
            ?.let { """{"values":{$it}}""" }
    }

    /** JSON has no room for a raw quote or control character, and the store must see them as text. */
    private fun escape(raw: String): String = buildString {
        raw.forEach { char ->
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char.isISOControl() -> append("\\u%04x".format(char.code))
                else -> append(char)
            }
        }
    }

    private companion object {
        const val PLUGIN = "threads"
        const val TOGGLE = "show_media"
        const val LINES = "feed_lines"
        const val STYLE = "feed_style"
        const val NOTE = "feed_note"
        const val BODY = "body"
        const val COLLECTOR_STARTUP_MILLIS = 60L
    }
}
