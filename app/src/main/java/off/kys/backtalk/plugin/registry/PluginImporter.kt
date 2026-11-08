package off.kys.backtalk.plugin.registry

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginSource

/**
 * Files a hand-written plugin away.
 *
 * A file is only accepted once it has actually run in the sandbox and declared a usable `meta`, so a
 * broken script is refused here rather than becoming a menu entry that fails every time it is opened.
 * Callers hand over text that was already size limited while it was read, because a plugin larger than
 * [PluginSourceReader.MAX_SOURCE_BYTES] could never be read back.
 */
class PluginImporter(
    private val sources: PluginSourceReader,
    private val factory: LuaRuntimeFactory,
    private val repository: PluginRepository
) {

    sealed interface Outcome {
        /** @param replacesBundled whether this file now shadows a plugin the app shipped. */
        data class Imported(val pluginId: String, val replacesBundled: Boolean) : Outcome
        data class Refused(val error: PluginError) : Outcome
        data object Unwritable : Outcome
    }

    /** [name] is only used to label a rejected script; the plugin is filed under its own `meta.id`. */
    suspend fun importScript(name: String, text: String): Outcome = withContext(Dispatchers.IO) {
        val outcome = factory.inspect(name, text)
        val manifest = (outcome as? PluginResult.Success)?.value
            ?: return@withContext Outcome.Refused((outcome as PluginResult.Failure).error)

        val replacesBundled = sources.sources()
            .firstOrNull { it.pluginId == manifest.id } is PluginSource.Bundled

        if (!sources.writeUserPlugin(manifest.id, text)) return@withContext Outcome.Unwritable
        repository.refresh()
        Outcome.Imported(manifest.id, replacesBundled)
    }
}
