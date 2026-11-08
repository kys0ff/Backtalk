package off.kys.backtalk.plugin.registry

import android.content.Context
import off.kys.backtalk.plugin.model.PluginSource
import java.io.File

/**
 * Plugins live in two places: `assets/plugins/<id>.lua` for the ones the app ships and
 * `filesDir/plugins/<id>/plugin.lua` for the ones the user imports. An imported plugin that uses a
 * bundled id replaces that bundled plugin, which is how a shipped view mode gets customized.
 */
class AndroidPluginSourceReader(private val context: Context) : PluginSourceReader {

    override fun sources(): List<PluginSource> {
        val bundled = bundledIds().map { PluginSource.Bundled(it, "$ASSET_DIR/$it.lua") }
        val installed = userDirectory().listFiles { file -> file.isDirectory }
            ?.mapNotNull { directory ->
                directory.resolve(PLUGIN_FILE)
                    .takeIf { it.isFile }
                    ?.let { PluginSource.Installed(directory.name, it) }
            }
            .orEmpty()
            .sortedBy { it.pluginId }

        val installedIds = installed.mapTo(mutableSetOf()) { it.pluginId }
        return bundled.filterNot { it.pluginId in installedIds } + installed
    }

    override fun read(source: PluginSource): String? = when (source) {
        is PluginSource.Bundled -> readAsset(source.assetPath)
        is PluginSource.Installed -> source.file
            .takeIf { it.length() in 1..MAX_SOURCE_BYTES }
            ?.let { runCatching { it.readText() }.getOrNull() }
    }

    override fun userDirectory(): File = File(context.filesDir, USER_DIR).apply { mkdirs() }

    override fun writeUserPlugin(pluginId: String, text: String): Boolean {
        if (!pluginId.matches(ID_PATTERN)) return false
        val directory = File(userDirectory(), pluginId)
        if (!directory.exists() && !directory.mkdirs()) return false
        return runCatching { directory.resolve(PLUGIN_FILE).writeText(text) }.isSuccess
    }

    private fun readAsset(path: String): String? = runCatching {
        context.assets.open(path).use { stream ->
            stream.readBytes()
                .takeIf { it.size in 1..MAX_SOURCE_BYTES.toInt() }
                ?.decodeToString()
        }
    }.getOrNull()

    private fun bundledIds(): List<String> =
        runCatching { context.assets.list(ASSET_DIR).orEmpty().toList() }
            .getOrNull()
            ?.filter { it.endsWith(".lua") }
            ?.map { it.removeSuffix(".lua") }
            ?.sorted()
            .orEmpty()

    companion object {
        private const val ASSET_DIR = "plugins"
        private const val USER_DIR = "plugins"
        private const val PLUGIN_FILE = "plugin.lua"
        private const val MAX_SOURCE_BYTES = PluginSourceReader.MAX_SOURCE_BYTES
        private val ID_PATTERN = "[a-z0-9][a-z0-9_-]{0,39}".toRegex()
    }
}
