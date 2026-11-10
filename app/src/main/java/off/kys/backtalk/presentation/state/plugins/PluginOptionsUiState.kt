package off.kys.backtalk.presentation.state.plugins

import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.Text

/** What a plugin declares it can be told, and what the user has told it so far. */
data class PluginOptionsUiState(
    val title: Text? = null,
    val options: List<PluginOption> = emptyList(),
    val settings: PluginSettings = PluginSettings.empty(""),
    val isLoading: Boolean = true,
    val error: PluginError? = null
) {
    /** The answer for one option, which is always there because the declaration fills in its default. */
    fun valueOf(option: PluginOption): OptionValue = settings.values[option.key] ?: option.defaultValue()

    fun isDefault(option: PluginOption): Boolean = valueOf(option) == option.defaultValue()

    /** Whether there is anything a reset would take back. */
    val isOverridden: Boolean
        get() = options.any { !isDefault(it) }
}
