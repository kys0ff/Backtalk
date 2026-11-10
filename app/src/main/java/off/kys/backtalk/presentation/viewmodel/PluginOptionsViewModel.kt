package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.presentation.state.plugins.PluginOptionsUiState

/**
 * The questions one plugin asks its user, and the answers it gets.
 *
 * The declaration is read from the plugin's `meta` through the repository, so this screen shows exactly
 * what the script asked for and nothing the app invented. Writes go to [PluginOptionStore], which is the
 * only place option values are ever changed — a plugin has no way to answer its own questions.
 */
class PluginOptionsViewModel(
    private val pluginId: String,
    private val plugins: PluginRepository,
    private val store: PluginOptionStore
) : ViewModel() {

    private var declaration: PluginManifest? = null

    private val _uiState = MutableStateFlow(
        PluginOptionsUiState(settings = PluginSettings.empty(pluginId))
    )
    val uiState: StateFlow<PluginOptionsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val entry = plugins.entry(pluginId)
            val manifest = entry?.manifest
            declaration = manifest
            _uiState.update { state ->
                state.copy(
                    title = entry?.title,
                    options = manifest?.options.orEmpty(),
                    settings = manifest?.let(store::settings) ?: state.settings,
                    isLoading = false,
                    error = entry?.error
                )
            }
        }
    }

    fun onValueChange(option: PluginOption, value: OptionValue) {
        store.set(pluginId, option, value)
        publish()
    }

    fun onReset() {
        store.reset(pluginId)
        publish()
    }

    private fun publish() {
        val manifest = declaration ?: return
        _uiState.update { it.copy(settings = store.settings(manifest)) }
    }
}
