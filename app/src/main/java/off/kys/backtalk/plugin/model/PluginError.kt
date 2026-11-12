package off.kys.backtalk.plugin.model

/** Why a plugin could not produce a document, mapped to a message in the view-mode screen. */
sealed class PluginError {
    abstract val pluginId: String

    data class NotFound(override val pluginId: String) : PluginError()

    data class Unreadable(override val pluginId: String) : PluginError()

    data class InvalidManifest(override val pluginId: String, val reason: String) : PluginError()

    /** A package archive that will not be installed, named with the one rule it broke. */
    data class InvalidPackage(override val pluginId: String, val reason: String) : PluginError()

    data class CompileFailed(override val pluginId: String, val reason: String) : PluginError()

    data class ScriptFailed(override val pluginId: String, val reason: String) : PluginError()

    data class OutOfBudget(override val pluginId: String) : PluginError()

    data class InvalidDocument(override val pluginId: String, val reason: String) : PluginError()

    data class TooLarge(override val pluginId: String, val what: String, val limit: Int) : PluginError()
}
