package off.kys.backtalk.plugin.registry

import off.kys.backtalk.plugin.model.PluginSource
import java.io.File

/**
 * A package held in memory, for reading files that have no home yet.
 *
 * The importer uses this on an archive it has unpacked but not written: the candidate has to compile and
 * run before a byte of it is filed away, and until then there is no directory to read it from.
 */
class MemoryPluginSourceReader(private val files: Map<String, ByteArray> = emptyMap()) :
    PluginSourceReader {

    override fun sources(): List<PluginSource> = emptyList()

    override fun readManifest(source: PluginSource): String? =
        files[PackageLimits.MANIFEST]?.text()

    override fun readModule(source: PluginSource, module: String): String? =
        if (!PackageLimits.isModuleName(module)) null else files["$module.lua"]?.text()

    override fun moduleNames(source: PluginSource): List<String> =
        files.keys
            .filter { it.endsWith(".lua") && it != PackageLimits.MANIFEST && !it.contains('/') }
            .map { it.removeSuffix(".lua") }
            .filter(PackageLimits::isModuleName)
            .sorted()

    override fun readAsset(source: PluginSource, name: String): ByteArray? =
        if (!name.matches(PackageLimits.ASSET_NAME)) null else files["${PackageLimits.ASSET_DIR}/$name"]

    override fun userDirectory(): File = File(System.getProperty("java.io.tmpdir"), "backtalk-plugins")

    /** An in-memory package is a candidate, not an installed one, so there is nothing to write. */
    override fun installPackage(pluginId: String, files: Map<String, ByteArray>): Boolean = false

    private fun ByteArray.text(): String? = runCatching { decodeToString() }.getOrNull()
}
