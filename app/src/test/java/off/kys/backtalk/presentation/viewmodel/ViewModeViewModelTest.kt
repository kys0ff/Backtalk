package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.ViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.Constants
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.NodeList
import off.kys.backtalk.plugin.model.NodeIcon
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginEntries
import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.presentation.screen.viewmode.components.PluginGlyphWarmer
import off.kys.backtalk.presentation.state.viewmode.ViewModeUiState
import off.kys.backtalk.testing.message
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * The lifecycle the whole design rests on: a plugin runtime exists only while its screen does, only the
 * journal rows the document points at reach the renderer, and every failure becomes a state the screen
 * can show instead of a crash.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModeViewModelTest {

    private val useCases: MessagesUseCases = mockk()
    private val plugins: PluginRepository = mockk()
    private val store: PluginOptionStore = mockk()
    private val runtime: PluginRuntime = mockk()

    /** Reading a package's glyphs is a wait the tests do not want, so it returns at once by default. */
    private val glyphs: PluginGlyphWarmer = mockk(relaxed = true)

    /** What the store hands out when the user answers an option; the test pushes into this. */
    private val answers = MutableSharedFlow<PluginSettings>(extraBufferCapacity = 4)

    /**
     * What the journal looks like: pushing a list into it is how a test emits a Room change. A shared flow
     * rather than a state one, because Room re-emits the whole table for every write, and a state flow would
     * swallow the replay of an unchanged table before the screen ever saw it.
     */
    private val journal = MutableSharedFlow<List<MessageEntity>>(replay = 1, extraBufferCapacity = 4)

    /** How many times the screen asked for a runtime, which is how a test tells a rebuild from a restart. */
    private var runtimeRequests = 0

    private val manifest = PluginManifest(
        id = PLUGIN,
        title = Text(TextRef.Literal("Threads")),
        icon = IconRef("thread.svg"),
        order = 10,
        enabledByDefault = true,
        apiVersion = LuaCoercion.API_VERSION,
        description = null,
        entries = PluginEntries(
            feed = PluginHandler("feed", "build"),
            detail = PluginHandler("detail", "build")
        )
    )

    private val entry = PluginEntry(
        id = PLUGIN,
        source = PluginSource.Installed(PLUGIN, File("/tmp/plugins/$PLUGIN")),
        manifest = manifest,
        error = null,
        enabled = true
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        journal.tryEmit(rows)
        every { useCases.getAllMessages() } returns journal
        coEvery { plugins.entry(PLUGIN) } returns entry
        coEvery { plugins.runtimeFor(PLUGIN) } answers {
            runtimeRequests += 1
            PluginResult.Success(runtime)
        }
        every { store.settings(manifest) } returns PluginSettings.of(manifest)
        every { store.changes(PLUGIN, manifest) } returns answers
        every { runtime.buildFeed(any(), any()) } returns PluginResult.Success(document("1"))
        every { runtime.buildDetail(any(), any(), any()) } returns PluginResult.Success(document("2"))
        every { runtime.release() } just runs
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the screen shows the document the plugin builds`() {
        val viewModel = feed()

        val state = awaitState(viewModel) { it.document != null }

        assertEquals(document("1"), state.document)
        assertEquals(DocumentTitle, state.title)
        assertFalse(state.isLoading)
        assertNull(state.error)
    }

    @Test
    fun `only the messages the document points at reach the renderer`() {
        val viewModel = feed()

        val state = awaitState(viewModel) { it.document != null }

        assertEquals(setOf("1"), state.messages.keys)
    }

    @Test
    fun `a document is not shown until its own glyphs are read`() {
        // The warm is the last thing standing between the plugin and the screen, so a test that lets it
        // return at once cannot tell it apart from one that never happened before the first frame. The wait
        // is kept off the test dispatcher because this screen's clock is real time, not virtual.
        coEvery { glyphs.warm(any(), any()) } coAnswers { withContext(Dispatchers.Default) { delay(WARM_MILLIS) } }

        val viewModel = feed()

        verify(timeout = 2_000) { runtime.buildFeed(any(), any()) }
        assertNull("the document reached the screen while its art was still being read", viewModel.uiState.value.document)

        val state = awaitState(viewModel) { it.document != null }
        assertFalse(state.isLoading)
        assertNull(state.error)
    }

    @Test
    fun `every glyph the document names is asked for by name`() {
        val viewModel = feed()
        awaitState(viewModel) { it.document != null }

        coVerify(exactly = 1) { glyphs.warm(PLUGIN, setOf("avatar.svg")) }
    }

    @Test
    fun `a focus opens one conversation instead of the feed`() {
        val viewModel = ViewModeViewModel(PLUGIN, "2", useCases, plugins, store, glyphs, ApiLimits())

        awaitState(viewModel) { it.document != null }

        verify(exactly = 0) { runtime.buildFeed(any(), any()) }
        verify(exactly = 1) { runtime.buildDetail(any(), "2", any()) }
    }

    @Test
    fun `a journal that changed nothing is not rebuilt`() {
        val viewModel = feed()
        awaitState(viewModel) { it.document != null }

        // A write anywhere in the journal re-emits every row, including a write to a message this document
        // cannot see. The rows handed over the second time are the ones already on screen, so building again
        // would only spend the sandbox doing nothing.
        journal.tryEmit(rows)
        Thread.sleep(SETTLE_MILLIS)
        verify(exactly = 1) { runtime.buildFeed(any(), any()) }

        journal.tryEmit(rows + message(3, 120_000L))
        verify(timeout = 2_000, exactly = 2) { runtime.buildFeed(any(), any()) }
    }

    @Test
    fun `an unchanged journal rebuilds once the hour a heading names has moved on`() {
        var now = 0L
        val viewModel = feed(clock = { now })
        awaitState(viewModel) { it.document != null }

        // The rows and the answers are the ones already on screen, but a grouping that names a day or an
        // hour reads differently once the clock has crossed the gap a header is drawn for.
        now = Constants.TIME_GAP_FOR_HEADER
        journal.tryEmit(rows)

        verify(timeout = 2_000, exactly = 2) { runtime.buildFeed(any(), any()) }
    }

    @Test
    fun `an answer the user gives rebuilds the document in the same sandbox`() {
        val viewModel = feed()
        awaitState(viewModel) { it.document != null }

        answers.tryEmit(PluginSettings(PLUGIN, mapOf("show_media" to OptionValue.Flag(false))))
        verify(timeout = 2_000, exactly = 2) { runtime.buildFeed(any(), any()) }

        // Re-reading the values is what a change means; a second runtime would re-run the plugin chunk
        // and throw away the sandbox the screen was already using.
        assertEquals(1, runtimeRequests)
    }

    @Test
    fun `the screen follows the options of its own plugin`() {
        feed()

        verify(timeout = 2_000) { store.changes(PLUGIN, manifest) }
    }

    @Test
    fun `a plugin that will not load leaves the screen on its error`() {
        coEvery { plugins.runtimeFor(PLUGIN) } returns
            PluginResult.Failure(PluginError.NotFound(PLUGIN))

        val viewModel = feed()

        val state = awaitState(viewModel) { it.error != null }

        assertTrue(state.error is PluginError.NotFound)
        assertNull(state.document)
        assertFalse(state.isLoading)
    }

    @Test
    fun `a plugin that breaks while rebuilding reports it instead of going blank`() {
        every { runtime.buildFeed(any(), any()) } returns
            PluginResult.Failure(PluginError.OutOfBudget(PLUGIN))

        val viewModel = feed()

        val state = awaitState(viewModel) { it.error != null }

        assertTrue(state.error is PluginError.OutOfBudget)
        assertNull(state.document)
        assertFalse(state.isLoading)
    }

    @Test
    fun `leaving the screen drops the runtime`() {
        val viewModel = feed()
        awaitState(viewModel) { it.document != null }

        viewModel.leaveScreen()

        verify(exactly = 1) { runtime.release() }
    }

    private fun feed(clock: () -> Long = System::currentTimeMillis): ViewModeViewModel =
        ViewModeViewModel(PLUGIN, null, useCases, plugins, store, glyphs, ApiLimits(), clock)

    /**
     * Pops the screen off the back stack. `onCleared` is protected and the framework is the only thing
     * that normally calls it, so the test reaches for it directly.
     */
    private fun ViewModeViewModel.leaveScreen() {
        val onCleared = ViewModel::class.java.getDeclaredMethod("onCleared")
        onCleared.isAccessible = true
        onCleared.invoke(this)
    }

    /** The document is built on a background dispatcher, so the test has to wait for the handover. */
    private fun awaitState(
        viewModel: ViewModeViewModel,
        condition: (ViewModeUiState) -> Boolean
    ): ViewModeUiState {
        val deadline = System.currentTimeMillis() + WAIT_MILLIS
        while (!condition(viewModel.uiState.value)) {
            check(System.currentTimeMillis() < deadline) { "the screen never reached the expected state" }
            Thread.sleep(5)
        }
        return viewModel.uiState.value
    }

    private companion object {
        const val PLUGIN = "threads"
        const val WAIT_MILLIS = 5_000L

        /** Long enough for a build that was skipped to have shown up as one that was not. */
        const val SETTLE_MILLIS = 250L

        /** Long enough for a document to reach the screen while the glyphs are still being read. */
        const val WARM_MILLIS = 400L

        /** The journal the screen opens on. Pushing these same rows again is a write elsewhere in the table. */
        val rows = listOf(message(1, 0), message(2, 60_000L))

        /** Different from the manifest title on purpose: a document may rename its own screen. */
        val DocumentTitle = Text(TextRef.Literal("Feed"))

        fun document(id: String) = ViewDocument(
            title = DocumentTitle,
            emptyText = null,
            rows = listOf(
                NodeList(
                    key = null,
                    style = NodeStyle(),
                    sticky = false,
                    title = null,
                    children = listOf(
                        NodeIcon(
                            key = "avatar",
                            style = NodeStyle(),
                            sticky = false,
                            name = IconRef("avatar.svg")
                        ),
                        NodeText(
                            key = "body",
                            style = NodeStyle(),
                            sticky = false,
                            tier = TextTier.BODY,
                            value = TextContent.FromMessage(id, maxLines = 5)
                        )
                    )
                )
            )
        )
    }
}
