package off.kys.backtalk.plugin.model

import java.io.File

/**
 * Where a plugin package lives, and whether the app shipped it.
 *
 * Both halves point at a *directory*: `manifest.lua`, the modules and `assets/` are read from it on
 * demand. A `.zip` is only ever a distribution format, never a place the app executes from.
 */
sealed interface PluginSource {
    val pluginId: String

    data class Bundled(override val pluginId: String, val assetDir: String) : PluginSource

    data class Installed(override val pluginId: String, val directory: File) : PluginSource
}
