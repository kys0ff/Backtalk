package off.kys.backtalk.plugin.registry

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.map
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSource
import java.security.MessageDigest

/**
 * Harvests the `meta` table of every plugin so the menu can be built without keeping a LuaJ runtime
 * alive. Reading a manifest costs one compile per plugin content, never per menu open: results are
 * cached by source fingerprint and only refreshed when a file actually changes.
 */
class PluginManifestIndexer(
    private val sources: PluginSourceReader,
    private val factory: LuaRuntimeFactory
) {

    private val cache = mutableMapOf<String, Cached>()

    suspend fun manifest(source: PluginSource): PluginResult<PluginManifest> =
        withContext(Dispatchers.IO) {
            val text = sources.read(source)
                ?: return@withContext PluginResult.Failure(PluginError.Unreadable(source.pluginId))

            val fingerprint = fingerprint(text)
            cache[source.pluginId]
                ?.takeIf { it.fingerprint == fingerprint }
                ?.let { return@withContext it.result }

            // Compiling a plugin runs its top-level statements, so the budget the runtime enforces
            // during a build is enforced here too; anything the chunk registers is dropped right after.
            val result = factory.create(source).map { it.manifest }
            cache[source.pluginId] = Cached(fingerprint, result)
            result
        }

    fun invalidate() {
        cache.clear()
    }

    private fun fingerprint(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private data class Cached(val fingerprint: String, val result: PluginResult<PluginManifest>)
}
