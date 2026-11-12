package off.kys.backtalk.plugin.registry

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginSource

/**
 * Files a package somebody else wrote away.
 *
 * An archive is only accepted once it has actually run in the sandbox: unpacked in memory, opened, its
 * manifest coerced and both of its entries resolved to callable functions. A broken package is refused
 * here rather than becoming a menu entry that fails every time it is opened, and because the check
 * happens before a byte is written, a refusal leaves nothing behind.
 * Callers hand over bytes that were already size limited while they were read, because a package bigger
 * than [PackageLimits.MAX_ZIP_BYTES] could never be read back either.
 */
class PluginImporter(
    private val sources: PluginSourceReader,
    private val factory: LuaRuntimeFactory,
    private val repository: PluginRepository
) {

    sealed interface Outcome {
        /** @param replacesBundled whether this package now shadows one the app shipped. */
        data class Imported(val pluginId: String, val replacesBundled: Boolean) : Outcome
        data class Refused(val error: PluginError) : Outcome
        data object Unwritable : Outcome
    }

    /** [name] labels whatever goes wrong; the package is filed under the id its own manifest declares. */
    suspend fun importPackage(name: String, archive: ByteArray): Outcome =
        withContext(Dispatchers.IO) {
            val files = when (val unpacked = PluginPackageZip.unpack(name, archive)) {
                is PluginResult.Failure -> return@withContext Outcome.Refused(unpacked.error)
                is PluginResult.Success -> unpacked.value
            }

            val outcome = factory.inspectPackage(name, files)
            val manifest = (outcome as? PluginResult.Success)?.value
                ?: return@withContext Outcome.Refused((outcome as PluginResult.Failure).error)

            val replacesBundled = sources.sources()
                .firstOrNull { it.pluginId == manifest.id } is PluginSource.Bundled

            if (!sources.installPackage(manifest.id, files)) return@withContext Outcome.Unwritable
            repository.refresh()
            Outcome.Imported(manifest.id, replacesBundled)
        }
}
