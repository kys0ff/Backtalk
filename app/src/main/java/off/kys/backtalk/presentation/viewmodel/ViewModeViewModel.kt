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
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.mapper.MessageDtoMapper
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.referencedIds
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.presentation.state.viewmode.ViewModeUiState

/**
 * Runs one view-mode plugin for as long as its screen is on the back stack.
 *
 * The LuaJ runtime is created on the first journal emission and dropped in [onCleared], so opening a
 * view mode is the only moment plugin code executes; while the chat screen is up, none of it exists.
 */
class ViewModeViewModel(
    private val pluginId: String,
    private val focusId: String?,
    private val useCases: MessagesUseCases,
    private val plugins: PluginRepository,
    private val store: PluginOptionStore,
    private val limits: ApiLimits
) : ViewModel() {

    private val _uiState = MutableStateFlow(ViewModeUiState())
    val uiState: StateFlow<ViewModeUiState> = _uiState.asStateFlow()

    private var runtime: PluginRuntime? = null
    private var revision = 0L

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
        revision += 1

        val snapshot = withContext(Dispatchers.Default) {
            MessageDtoMapper.snapshot(messages, revision, limits.maxRows)
        }
        val outcome = withContext(Dispatchers.Default) {
            if (focusId == null) {
                active.buildFeed(snapshot, settings)
            } else {
                active.buildDetail(snapshot, focusId, settings)
            }
        }

        _uiState.value = when (outcome) {
            is PluginResult.Success -> ViewModeUiState(
                title = outcome.value.title ?: _uiState.value.title,
                document = outcome.value,
                messages = referencedMessages(messages, outcome.value),
                isLoading = false
            )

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
}
