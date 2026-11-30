package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.Constants
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.engine.PluginTimings
import off.kys.backtalk.plugin.mapper.MessageDtoMapper
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.referencedIds
import off.kys.backtalk.plugin.model.referencedIcons
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.presentation.screen.viewmode.components.PluginGlyphWarmer
import off.kys.backtalk.presentation.state.viewmode.ViewModeUiState

/**
 * Runs one view-mode plugin for as long as its screen is on the back stack.
 *
 * The LuaJ runtime is created on the first journal emission and dropped in [onCleared], so opening a
 * view mode is the only moment plugin code executes; while the chat screen is up, none of it exists.
 *
 * A document reaches the screen only once the vectors it names have been read, so the loading state the
 * screen shows covers everything that has to happen before the first frame is worth drawing.
 */
class ViewModeViewModel(
    private val pluginId: String,
    private val focusId: String?,
    private val useCases: MessagesUseCases,
    private val plugins: PluginRepository,
    private val store: PluginOptionStore,
    private val glyphs: PluginGlyphWarmer,
    private val limits: ApiLimits,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _uiState = MutableStateFlow(ViewModeUiState())
    val uiState: StateFlow<ViewModeUiState> = _uiState.asStateFlow()

    private var runtime: PluginRuntime? = null
    private var revision = 0L

    /**
     * Where the renderer reports the one phase of a build it owns. Not part of the UI state: a debug
     * measurement is not something the screen should redraw for.
     */
    val timings: PluginTimings? get() = runtime?.timings

    /** What the document on screen was built from, so a journal emission that changed nothing is dropped. */
    private var lastBuild: Seen? = null

    /** Null until the plugin's declaration has been read, which is what keeps the first build honest. */
    private val answers = MutableStateFlow<PluginSettings?>(null)

    init {
        viewModelScope.launch {
            val entry = plugins.entry(pluginId)
            _uiState.value = _uiState.value.copy(
                title = entry?.manifest?.title,
                error = entry?.error,
                isLoading = entry?.error == null
            )
            val manifest = entry?.manifest ?: return@launch
            answers.value = store.settings(manifest)
            // Answering an option is a new build, not a new sandbox: the values travel with the document
            // the same way the journal snapshot does, so the plugin chunk never runs twice.
            store.changes(pluginId, manifest).collect { fresh -> answers.value = fresh }
        }
        viewModelScope.launch {
            // One trigger, both inputs: a document is built when the journal and the answers are both
            // known, so an open screen never builds against an empty journal.
            combine(useCases.getAllMessages(), answers) { messages, settings -> messages to settings }
                .mapNotNull { (messages, settings) -> settings?.let { messages to it } }
                .collectLatest { (messages, settings) -> rebuild(messages, settings) }
        }
    }

    private suspend fun rebuild(messages: List<MessageEntity>, settings: PluginSettings) {
        val active = runtime ?: openRuntime() ?: return
        // Built off-main like the run itself: the rows are the same ones the snapshot will hand over, so
        // folding them is the cheapest way to learn whether anything a plugin could notice has moved.
        val snapshot = withContext(Dispatchers.Default) {
            MessageDtoMapper.snapshot(messages, revision + 1, limits.maxRows)
        }
        val seen = Seen(
            fingerprint = snapshot.fingerprint,
            settings = settings,
            // Time is rounded to the gap a header is drawn for, because that is the coarsest difference a
            // script can act on. Every timestamp the screen shows is resolved by the renderer rather than
            // by Lua, so a skipped build cannot leave a stale one behind.
            clockBucket = clock() / Constants.TIME_GAP_FOR_HEADER
        )
        // A plugin sees exactly three things: the rows it is handed, the answers the user chose and the
        // clock. While none of them has moved the document it would build is the one already on screen, so
        // a write somewhere else in the journal costs nothing.
        if (seen == lastBuild) {
            _uiState.value = _uiState.value.copy(isLoading = false)
            return
        }
        lastBuild = seen
        revision += 1

        val outcome = withContext(Dispatchers.Default) {
            if (focusId == null) {
                active.buildFeed(snapshot, settings)
            } else {
                active.buildDetail(snapshot, focusId, settings)
            }
        }

        _uiState.value = when (outcome) {
            is PluginResult.Success -> {
                val document = outcome.value
                // The mode is not ready until the art it names is on hand. The screen holds its loading
                // state for exactly as long as this takes, so the first frame of a document is the last one
                // that would otherwise show the host's placeholder in place of a package's own glyph.
                glyphs.warm(pluginId, document.referencedIcons())
                ViewModeUiState(
                    title = document.title ?: _uiState.value.title,
                    document = document,
                    messages = referencedMessages(messages, document),
                    isLoading = false
                )
            }

            is PluginResult.Failure -> ViewModeUiState(
                title = _uiState.value.title,
                isLoading = false,
                error = outcome.error
            )
        }
    }

    private suspend fun openRuntime(): PluginRuntime? =
        when (val outcome = plugins.runtimeFor(pluginId)) {
            is PluginResult.Success -> outcome.value.also { runtime = it }
            is PluginResult.Failure -> {
                runtime = null
                _uiState.value = _uiState.value.copy(isLoading = false, error = outcome.error)
                null
            }
        }

    private fun referencedMessages(
        messages: List<MessageEntity>,
        document: ViewDocument
    ): Map<String, MessageEntity> {
        val referenced = document.referencedIds()
        return messages
            .filter { it.id().toString() in referenced }
            .associateBy { it.id().toString() }
    }

    override fun onCleared() {
        runtime?.release()
        runtime = null
        super.onCleared()
    }

    /** The whole of what a build could depend on. Equal values mean the same document. */
    private data class Seen(val fingerprint: Int, val settings: PluginSettings, val clockBucket: Long)
}
