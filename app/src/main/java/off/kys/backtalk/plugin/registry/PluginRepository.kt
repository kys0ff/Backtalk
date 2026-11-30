package off.kys.backtalk.plugin.registry

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSource

/**
 * The plugin list the UI works against: every source the app can see, its harvested manifest, and the
 * user's enable/order choices on top of what each plugin declares.
 *
 * Nothing here runs at startup. Menu entries call [entries] the first time the chat menu opens, and a
 * [PluginRuntime] is only created by [runtimeFor] once a view mode screen is actually open.
 */
class PluginRepository(
    private val sources: PluginSourceReader,
    private val factory: LuaRuntimeFactory,
    private val indexer: PluginManifestIndexer,
    private val preferences: BacktalkPreferences
) {

    /** Every package the user imported, in the order the menu should show them. */
    suspend fun entries(): List<PluginEntry> = withContext(Dispatchers.IO) {
        val order = decode(preferences.pluginOrder)
        val found = sources.sources()
        // This list is the only thing that says which packages exist, so it is also what forgets the
        // declarations a package left behind when an app update or an uninstall dropped it.
        indexer.prune(found.mapTo(mutableSetOf()) { it.pluginId })
        found
            .map { source -> entryOf(source, order) }
            .sortedWith(compareBy({ it.first }, { it.second.id }))
            .map { it.second }
    }

    suspend fun enabledEntries(): List<PluginEntry> = entries().filter { it.enabled }

    suspend fun entry(pluginId: String): PluginEntry? = withContext(Dispatchers.IO) {
        val source = findSource(pluginId) ?: return@withContext null
        entryOf(source, decode(preferences.pluginOrder)).second
    }

    /** A live sandbox for one plugin, or why it could not be created. */
    suspend fun runtimeFor(pluginId: String): PluginResult<PluginRuntime> = withContext(Dispatchers.IO) {
        val source = findSource(pluginId)
            ?: return@withContext PluginResult.Failure(PluginError.NotFound(pluginId))
        factory.create(source)
    }

    /**
     * A choice is remembered as `<id>:on` or `<id>:off`, so a plugin that ships disabled can be
     * switched on and one that ships enabled can be switched off, and both keep working if the plugin
     * later changes its own default.
     */
    fun setEnabled(pluginId: String, enabled: Boolean) {
        val choices = decode(preferences.pluginEnabledOverrides)
            .filterNot { it.substringBefore(COLON) == pluginId }
            .toMutableList()
        choices += "$pluginId$COLON${if (enabled) "on" else "off"}" 
        preferences.pluginEnabledOverrides = encode(choices)
    }

    /** Swaps a plugin with its neighbour in the list the user is looking at. */
    suspend fun move(pluginId: String, upwards: Boolean) {
        val ids = entries().map { it.id }.toMutableList()
        val index = ids.indexOf(pluginId)
        if (index < 0) return
        val target = if (upwards) index - 1 else index + 1
        if (target !in ids.indices) return
        ids[index] = ids[target].also { ids[target] = ids[index] }
        preferences.pluginOrder = encode(ids)
    }

    /**
     * Takes a package out of the list for good. What the user imported to make it is theirs and stays where
     * it is, so a removal is always undoable by importing that file again — and the next [entries] drops
     * the declaration cached from its bytes along with the answers it asked for.
     */
    suspend fun uninstall(pluginId: String): Boolean = withContext(Dispatchers.IO) {
        sources.uninstallPackage(pluginId)
    }

    /** Drops cached manifests, e.g. right after an import writes a new file. */
    fun refresh() {
        indexer.invalidate()
    }

    private suspend fun entryOf(source: PluginSource, order: List<String>): Pair<Int, PluginEntry> {
        val outcome = indexer.manifest(source)
        val manifest = (outcome as? PluginResult.Success)?.value
        val declared = manifest?.order ?: FALLBACK_ORDER
        val listed = order.indexOf(source.pluginId)
        val entry = PluginEntry(
            id = source.pluginId,
            source = source,
            manifest = manifest,
            error = outcome.errorOrNull,
            enabled = manifest != null && isEnabled(manifest)
        )
        return (if (listed >= 0) listed else order.size + declared) to entry
    }

    private fun isEnabled(manifest: PluginManifest): Boolean {
        val choice = decode(preferences.pluginEnabledOverrides)
            .firstOrNull { it.substringBefore(COLON) == manifest.id }
            ?.substringAfter(COLON)
        return when (choice) {
            "on" -> true
            "off" -> false
            else -> manifest.enabledByDefault
        }
    }

    private fun findSource(pluginId: String): PluginSource? =
        sources.sources().firstOrNull { it.pluginId == pluginId }

    private fun decode(raw: String?): List<String> =
        raw?.split(SEPARATOR)?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()

    private fun encode(values: List<String>): String = values.joinToString(SEPARATOR)

    private companion object {
        const val SEPARATOR = ","
        const val COLON = ":"
        const val FALLBACK_ORDER = 1_000
    }
}
