package off.kys.backtalk.plugin.registry

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import off.kys.backtalk.BuildConfig
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.model.PluginManifest

/**
 * The declarations the plugin menu is built from, kept between runs so opening it costs no Lua at all.
 *
 * A harvest is only ever a description of one exact package: it is stored beside the fingerprint of the
 * bytes it was read from, and [read] hands it back only when those bytes are still the ones on disk. An
 * edited module, a replaced package or a different app version therefore cannot serve a stale menu — they
 * simply miss, and the caller harvests again.
 *
 * Nothing here is trusted. The blob lives in preferences a backup can restore or a user can edit, so a
 * declaration that does not decode, does not belong to the id it is filed under, or was harvested by
 * another version of the app is dropped rather than shown.
 */
class PluginManifestStore(
    private val preferences: BacktalkPreferences,
    private val json: Json = Json
) {

    private val writes = Any()

    /** The declaration of [pluginId], if it was harvested from exactly the bytes [fingerprint] describes. */
    fun read(pluginId: String, fingerprint: String): PluginManifest? {
        val stored = blob()?.manifests?.get(pluginId) ?: return null
        return stored.takeIf { it.fingerprint == fingerprint && it.manifest.id == pluginId }?.manifest
    }

    fun write(pluginId: String, fingerprint: String, manifest: PluginManifest) {
        synchronized(writes) {
            val manifests = blob()?.manifests.orEmpty().toMutableMap()
            manifests[pluginId] = Stored(fingerprint, manifest)
            save(manifests)
        }
    }

    /** Drops the declarations of packages that are no longer installed, so the blob cannot grow forever. */
    fun prune(existingPluginIds: Set<String>) {
        synchronized(writes) {
            val manifests = blob()?.manifests ?: return
            if (manifests.keys.all { it in existingPluginIds }) return
            save(manifests.filterKeys { it in existingPluginIds })
        }
    }

    private fun blob(): Blob? = preferences.pluginManifests
        ?.let { raw -> runCatching { json.decodeFromString<Blob>(raw) }.getOrNull() }
        ?.takeIf { it.app == BuildConfig.VERSION_NAME }

    private fun save(manifests: Map<String, Stored>) {
        preferences.pluginManifests = manifests
            .takeIf(Map<*, *>::isNotEmpty)
            ?.let { json.encodeToString(Blob(BuildConfig.VERSION_NAME, it)) }
    }

    @Serializable
    private data class Blob(val app: String, val manifests: Map<String, Stored> = emptyMap())

    @Serializable
    private data class Stored(val fingerprint: String, val manifest: PluginManifest)
}
