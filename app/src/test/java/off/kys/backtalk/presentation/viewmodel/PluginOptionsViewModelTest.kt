package off.kys.backtalk.presentation.viewmodel

import android.content.Context
import android.content.SharedPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginEntries
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.presentation.state.plugins.PluginOptionsUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The screen a user answers a plugin's questions on. Two rules hold it together: the rows are exactly
 * what the manifest declared, in the declared order, and the only thing that can change an answer is this
 * screen writing to [PluginOptionStore] — a plugin has no way to answer its own questions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PluginOptionsViewModelTest {

    private val plugins: PluginRepository = mockk()

    /**
     * A real store over a SharedPreferences fake that remembers nothing, because
     * [BacktalkPreferences] keeps the one value this store uses in memory. Using the store rather than a
     * mock is the point: it proves the screen and the sandbox read the same answers.
     */
    private val preferences = BacktalkPreferences(
        mockk<Context> {
            every { getSharedPreferences(any(), any()) } returns mockk(relaxed = true) {
                every { getString(any(), any()) } answers { secondArg() }
            }
        }
    )
    private val store = PluginOptionStore(preferences, ApiLimits())

    private val toggle = PluginOption.Toggle("show_media", Text(TextRef.Res("opt_media")), default = true)
    private val lines = PluginOption.Number(
        key = "feed_lines",
        label = Text(TextRef.Res("opt_lines")),
        default = 5.0,
        min = 1.0,
        max = 40.0,
        integral = true
    )
    private val style = PluginOption.Choice(
        key = "feed_style",
        label = Text(TextRef.Res("opt_style")),
        default = "body",
        choices = listOf(
            PluginOption.Choice.Alt("body", Text(TextRef.Literal("body"))),
            PluginOption.Choice.Alt("lead", Text(TextRef.Literal("lead")))
        )
    )

    private val declaration = listOf(toggle, lines, style)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { plugins.entry(PLUGIN) } returns entry(PLUGIN, declaration)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the rows are the declaration and every one starts on its own default`() {
        val state = screen().uiState.value

        assertEquals(declaration, state.options)
        assertEquals(Text(TextRef.Res("threads_title")), state.title)
        assertFalse(state.isLoading)
        assertNull(state.error)
        declaration.forEach { option ->
            assertEquals(option.defaultValue(), state.valueOf(option))
            assertTrue(option.key, state.isDefault(option))
        }
        assertFalse(state.isOverridden)
    }

    @Test
    fun `an answer the user gives is stored, not just displayed`() {
        val viewModel = screen()

        viewModel.onValueChange(lines, OptionValue.Number(2.0))

        val state = viewModel.uiState.value
        assertEquals(OptionValue.Number(2.0), state.valueOf(lines))
        assertFalse(state.isDefault(lines))
        assertTrue(state.isOverridden)
        // The next screen, and the next build of the plugin, read the same answer from the store.
        assertEquals(OptionValue.Number(2.0), store.settings(manifest(declaration)).values["feed_lines"])
        assertEquals(OptionValue.Number(2.0), screen().uiState.value.valueOf(lines))
    }

    @Test
    fun `an answer the declaration rejects is not taken`() {
        val viewModel = screen()

        viewModel.onValueChange(lines, OptionValue.Number(900.0))
        viewModel.onValueChange(style, OptionValue.Text("caption"))
        viewModel.onValueChange(toggle, OptionValue.Number(1.0))

        val state = viewModel.uiState.value
        assertEquals(declaration.map(PluginOption::defaultValue), declaration.map(state::valueOf))
        assertFalse(state.isOverridden)
    }

    @Test
    fun `reset takes every answer back`() {
        val viewModel = screen()
        viewModel.onValueChange(lines, OptionValue.Number(9.0))
        viewModel.onValueChange(style, OptionValue.Text("lead"))

        viewModel.onReset()

        val state = viewModel.uiState.value
        assertFalse(state.isOverridden)
        declaration.forEach { option -> assertEquals(option.defaultValue(), state.valueOf(option)) }
    }

    @Test
    fun `a plugin that declares nothing has no rows`() {
        coEvery { plugins.entry(PLUGIN) } returns entry(PLUGIN, emptyList())

        val state = screen().uiState.value

        assertEquals(emptyList<PluginOption>(), state.options)
        assertFalse(state.isOverridden)
        assertFalse(state.isLoading)
    }

    @Test
    fun `a plugin that did not load is shown as broken rather than as having no options`() {
        coEvery { plugins.entry(PLUGIN) } returns PluginEntry(
            id = PLUGIN,
            source = PluginSource.Bundled(PLUGIN, "plugins/$PLUGIN"),
            manifest = null,
            error = PluginError.NotFound(PLUGIN),
            enabled = true,
            isBundled = false
        )

        val state = screen().uiState.value

        assertTrue(state.error is PluginError.NotFound)
        assertEquals(emptyList<PluginOption>(), state.options)
    }

    private fun screen(): PluginOptionsViewModel = PluginOptionsViewModel(PLUGIN, plugins, store)

    private fun manifest(options: List<PluginOption>) = PluginManifest(
        id = PLUGIN,
        title = Text(TextRef.Res("threads_title")),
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

    private fun entry(pluginId: String, options: List<PluginOption>) = PluginEntry(
        id = pluginId,
        source = PluginSource.Bundled(pluginId, "plugins/$pluginId"),
        manifest = manifest(options),
        error = null,
        enabled = true,
        isBundled = true
    )

    private companion object {
        const val PLUGIN = "threads"
    }
}
