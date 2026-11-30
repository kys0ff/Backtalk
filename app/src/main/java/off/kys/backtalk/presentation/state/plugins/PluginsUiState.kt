package off.kys.backtalk.presentation.state.plugins

import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.plugin.model.PluginError

/** Why the plugin screen should say something to the user after an import. */
sealed interface ImportNotice {
    /** [replaced] is what tells the user they updated a mode they already had rather than added one. */
    data class Imported(val pluginId: String, val replaced: Boolean) : ImportNotice
    data class Rejected(val error: PluginError) : ImportNotice
    data object TooLarge : ImportNotice
    data object Unreadable : ImportNotice
    data object Unwritable : ImportNotice
}

/** Why the plugin screen should say something to the user after taking a package out again. */
sealed interface UninstallNotice {
    data object Removed : UninstallNotice
    data object Failed : UninstallNotice
}

/**
 * The plugin list as the user arranges it: every source on disk, what it declared, whether it loaded,
 * and whether they want it in the chat menu.
 */
data class PluginsUiState(
    val entries: List<PluginEntry> = emptyList(),
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    /** The picked file being checked and filed while [isBusy], so the wait can name it. */
    val importName: String? = null,
    val notice: ImportNotice? = null,
    val uninstallNotice: UninstallNotice? = null
)
