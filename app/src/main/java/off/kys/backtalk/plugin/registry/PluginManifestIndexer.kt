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
 * Harvests the manifest of every package so the menu can be built without keeping a LuaJ runtime alive.
 *
 * Three layers, cheapest first: a declaration already harvested in this process, one stored from an
 * earlier run, and only then a compile. The first is believed on a [PluginSourceReader.stamp], which costs
 * a directory walk; the second on a fingerprint of the bytes themselves, which costs a read and a hash but
 * still no Lua. Opening the menu after a restart therefore compiles nothing at all.
 *
 * The fingerprint covers the manifest *and* every module, because the menu shows what a whole package
 * declares. Digesting `manifest.lua` alone would serve a stale menu the moment a plugin's feed module
 * changed underneath it.
 */
class PluginManifestIndexer(
    private val sources: PluginSourceReader,
    private val factory: LuaRuntimeFactory,
    private val store: PluginManifestStore
) {

    private val cache = mutableMapOf<String, Cached>()

    suspend fun manifest(source: PluginSource): PluginResult<PluginManifest> =
        withContext(Dispatchers.IO) {
            val stamp = sources.stamp(source)
            cache[source.pluginId]
                ?.takeIf { stamp != null && it.stamp == stamp }
                ?.let { return@withContext it.result }

            val fingerprint = fingerprint(source)
                ?: return@withContext PluginResult.Failure(PluginError.Unreadable(source.pluginId))

            val result = store.read(source.pluginId, fingerprint)
                ?.let { PluginResult.Success(it) }
                ?: harvest(source, fingerprint)

            cache[source.pluginId] = Cached(stamp, result)
            result
        }

    fun invalidate() {
        cache.clear()
    }

    /** Forgets the declarations of packages that are no longer there, in this process and on disk. */
    fun prune(existingPluginIds: Set<String>) {
        cache.keys.retainAll(existingPluginIds)
        store.prune(existingPluginIds)
    }

    /**
     * Compiling a package runs its manifest and both entry modules, so the budget the runtime enforces
     * during a build is enforced here too; anything it registers is dropped right after.
     */
    private fun harvest(source: PluginSource, fingerprint: String): PluginResult<PluginManifest> {
        val result = factory.create(source).map { it.manifest }
        (result as? PluginResult.Success)?.let {
            store.write(source.pluginId, fingerprint, it.value)
        }
        return result
    }

    private fun fingerprint(source: PluginSource): String? {
        val manifest = sources.readManifest(source) ?: return null
        val digest = MessageDigest.getInstance("SHA-256").apply { update(manifest.toByteArray()) }
        sources.moduleNames(source).forEach { module ->
            digest.update(module.toByteArray())
            sources.readModule(source, module)?.let { digest.update(it.toByteArray()) }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private data class Cached(val stamp: String?, val result: PluginResult<PluginManifest>)
}
