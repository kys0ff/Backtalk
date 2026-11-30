package off.kys.backtalk.plugin.model

import kotlinx.serialization.Serializable

/**
 * Menu entry harvested from a package's `manifest.lua` without running any of its drawing code.
 *
 * Serializable because a harvest is worth keeping between process starts: the menu can then be built
 * from a stored declaration instead of compiling Lua to read one.
 */
@Serializable
data class PluginManifest(
    val id: String,
    val title: Text,
    val icon: IconRef?,
    val order: Int,
    val enabledByDefault: Boolean,
    val apiVersion: Int,
    val description: Text?,
    val entries: PluginEntries,
    val options: List<PluginOption> = emptyList()
)

/**
 * The two halves of a view mode, each named as a module and the function inside it. Both are required:
 * a plugin that cannot open a single message would leave the feed's rows with nowhere to go.
 */
@Serializable
data class PluginEntries(val feed: PluginHandler, val detail: PluginHandler)

/** `module.handler`, addressed by name because a package is only ever read, never reflected upon. */
@Serializable
data class PluginHandler(val module: String, val handler: String)
