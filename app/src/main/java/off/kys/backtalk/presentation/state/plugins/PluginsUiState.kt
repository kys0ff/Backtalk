package off.kys.backtalk.presentation.state.plugins

import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.plugin.model.PluginError

/** Why the plugin screen should say something to the user after an import. */
sealed interface ImportNotice {
    data class Imported(val pluginId: String, val replacesBundled: Boolean) : ImportNotice
    data class Rejected(val error: PluginError) : ImportNotice
    data object TooLarge : ImportNotice
    data object Unreadable : ImportNotice
    data object Unwritable : ImportNotice
}

/**
 * The plugin list as the user arranges it: every source on disk, what it declared, whether it loaded,
 * and whether they want it in the chat menu.
 */
data class PluginsUiState(
    val entries: List<PluginEntry> = emptyList(),
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val notice: ImportNotice? = null
)
