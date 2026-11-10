package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.ViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.model.Avatar
import off.kys.backtalk.plugin.model.Card
import off.kys.backtalk.plugin.model.CardVariant
import off.kys.backtalk.plugin.model.Layout
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginIcons
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextBlock
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.presentation.state.viewmode.ViewModeUiState
import off.kys.backtalk.testing.message
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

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

    /** What the store hands out when the user answers an option; the test pushes into this. */
    private val answers = MutableSharedFlow<PluginSettings>(extraBufferCapacity = 4)

    /** How many times the screen asked for a runtime, which is how a test tells a rebuild from a restart. */
    private var runtimeRequests = 0

    private val manifest = PluginManifest(
        id = PLUGIN,
        title = Text(TextRef.Res("threads_title")),
        icon = PluginIcons.DEFAULT,
        order = 10,
        enabledByDefault = true,
        apiVersion = 2,
        description = null
    )

    private val entry = PluginEntry(
        id = PLUGIN,
        source = PluginSource.Bundled(PLUGIN, "plugins/$PLUGIN.lua"),
        manifest = manifest,
        error = null,
        enabled = true,
        isBundled = true
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { useCases.getAllMessages() } returns flowOf(listOf(message(1, 0), message(2, 60_000L)))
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
    fun `a focus opens one conversation instead of the feed`() {
        val viewModel = ViewModeViewModel(PLUGIN, "2", useCases, plugins, store, ApiLimits())

        awaitState(viewModel) { it.document != null }

        verify(exactly = 0) { runtime.buildFeed(any(), any()) }
        verify(exactly = 1) { runtime.buildDetail(any(), "2", any()) }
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

    private fun feed(): ViewModeViewModel =
        ViewModeViewModel(PLUGIN, null, useCases, plugins, store, ApiLimits())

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

        /** Different from the manifest title on purpose: a document may rename its own screen. */
        val DocumentTitle = Text(TextRef.Literal("Feed"))

        fun document(id: String) = ViewDocument(
            title = DocumentTitle,
            emptyText = null,
            body = listOf(
                Layout.Feed(
                    items = listOf(
                        Card(
                            id = id,
                            variant = CardVariant.FEED,
                            avatar = Avatar.PERSON_PRIMARY,
                            appearance = null,
                            markers = emptyList(),
                            title = null,
                            subtitle = null,
                            connector = false,
                            divider = true,
                            text = TextBlock(sourceId = id, maxLines = 5, tier = TextTier.BODY),
                            media = null,
                            quoted = null,
                            badge = null,
                            actions = emptyList(),
                            onClick = null
                        )
                    ),
                    title = null,
                    sticky = false
                )
            )
        )
    }
}
