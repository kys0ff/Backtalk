package off.kys.backtalk.presentation.state.viewmode

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.ViewDocument

/**
 * What a view-mode screen shows while its plugin is loaded.
 *
 * [messages] keeps the real rows the document points at, because the renderer, not the plugin, decides
 * what a message's text looks like once captions and edits are taken into account.
 */
data class ViewModeUiState(
    val title: Text? = null,
    val document: ViewDocument? = null,
    val messages: Map<String, MessageEntity> = emptyMap(),
    val isLoading: Boolean = true,
    val error: PluginError? = null
)
