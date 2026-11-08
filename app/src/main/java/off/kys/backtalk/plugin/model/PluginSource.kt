package off.kys.backtalk.plugin.model

import java.io.File

/** Where a plugin's Lua source is stored, and whether the app shipped it. */
sealed interface PluginSource {
    val pluginId: String

    data class Bundled(override val pluginId: String, val assetPath: String) : PluginSource

    data class Installed(override val pluginId: String, val file: File) : PluginSource
}
