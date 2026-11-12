package off.kys.backtalk.plugin.registry

import android.content.Context
import off.kys.backtalk.BuildConfig
import off.kys.backtalk.plugin.model.PluginSource
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Plugin packages live in two places: `assets/plugins/<id>/` for the ones the app ships and
 * `filesDir/plugins/<id>/` for the ones the user imports. An imported package that uses a bundled id
 * replaces that bundled package, which is how a shipped view mode gets customized.
 *
 * Every read is name-checked twice: once by the shape of the name and once by the path it resolves to,
 * so a caller that skipped validation still cannot ask this class for a file outside one package.
 */
class AndroidPluginSourceReader(private val context: Context) : PluginSourceReader {

    /**
     * How many times each package has been replaced in this process. Kept in memory because it is asked
     * for while drawing: a decoded vector is remembered under it, and an import has to move it so the
     * next draw reads the new file instead of the old picture of it.
     */
    private val replacements = ConcurrentHashMap<String, Int>()

    override fun assetVersion(pluginId: String): Int = replacements[pluginId] ?: 0

    override fun sources(): List<PluginSource> {
        val installed = userDirectory().listFiles(File::isDirectory)
            ?.mapNotNull { directory ->
                directory.takeIf { File(it, PackageLimits.MANIFEST).isFile }
                    ?.let { PluginSource.Installed(it.name, it) }
            }
            .orEmpty()
            .sortedBy { it.pluginId }

        val installedIds = installed.mapTo(mutableSetOf()) { it.pluginId }
        return bundledSources().filterNot { it.pluginId in installedIds } + installed
    }

    override fun readManifest(source: PluginSource): String? =
        read(source, PackageLimits.MANIFEST)?.takeIf {
            it.size <= PackageLimits.MAX_MANIFEST_BYTES
        }?.text()

    override fun readModule(source: PluginSource, module: String): String? {
        if (!PackageLimits.isModuleName(module)) return null
        val text = read(source, "$module.lua")
            ?.takeIf { it.size <= PackageLimits.MAX_MODULE_BYTES }
            ?: return null
        return text.text()
    }

    override fun moduleNames(source: PluginSource): List<String> = fileNames(source)
        .filter { it.endsWith(".lua") && it != PackageLimits.MANIFEST }
        .map { it.removeSuffix(".lua") }
        .filter(PackageLimits::isModuleName)
        .sorted()

    /**
     * Bundled bytes can only change when the APK does, so the version names them. An installed package is
     * described by the names, sizes and modification times of its files, which every rewrite moves and
     * which cost a directory walk rather than a read.
     */
    override fun stamp(source: PluginSource): String? = when (source) {
        is PluginSource.Bundled -> "${BuildConfig.VERSION_NAME}:${source.assetDir}"

        is PluginSource.Installed -> runCatching {
            source.directory.walkTopDown().filter(File::isFile).toList()
                .takeIf { it.isNotEmpty() }
                ?.joinToString("|") { "${it.name}:${it.length()}:${it.lastModified()}" }
        }.getOrNull()
    }

    override fun readAsset(source: PluginSource, name: String): ByteArray? {
        if (!name.matches(PackageLimits.ASSET_NAME)) return null
        return read(source, "${PackageLimits.ASSET_DIR}/$name")
            ?.takeIf { it.isNotEmpty() && it.size <= PackageLimits.MAX_ASSET_BYTES }
    }

    override fun userDirectory(): File = File(context.filesDir, USER_DIR).apply { mkdirs() }

    /**
     * Writes into a staging directory and swaps it in, so an import either replaces the previous package
     * whole or leaves it exactly where it was, and a package the app is reading never sees half a file.
     */
    override fun installPackage(pluginId: String, files: Map<String, ByteArray>): Boolean {
        if (!pluginId.matches(PackageLimits.PLUGIN_ID) || !files.keys.all(::isInstallable)) {
            return false
        }
        val root = userDirectory()
        val target = File(root, pluginId)
        val staging = File(root, "$STAGING_PREFIX$pluginId-${System.nanoTime()}")
        val backup = File(root, "$BACKUP_PREFIX$pluginId-${System.nanoTime()}")
        val replaced = target.exists()

        return runCatching {
            if (!staging.mkdirs()) return@runCatching false
            files.forEach { (relative, bytes) ->
                val file = File(staging, relative)
                val parent = file.parentFile
                if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
                    return@runCatching false
                }
                file.writeBytes(bytes)
            }
            if (replaced && !target.renameTo(backup)) return@runCatching false
            if (!staging.renameTo(target)) {
                if (replaced) backup.renameTo(target)
                return@runCatching false
            }
            if (replaced) backup.deleteRecursively()
            true
        }.getOrDefault(false).also { written ->
            // Only a run that stopped short of the swap can leave staging behind.
            staging.deleteRecursively()
            if (written) replacements.merge(pluginId, 1, Int::plus)
        }
    }

    private fun bundledSources(): List<PluginSource.Bundled> =
        runCatching { context.assets.list(ASSET_DIR).orEmpty().toList() }
            .getOrDefault(emptyList())
            .filter { it.matches(PackageLimits.PLUGIN_ID) }
            .map { PluginSource.Bundled(it, "$ASSET_DIR/$it") }
            .filter { hasManifest(it) }
            .sortedBy { it.pluginId }

    private fun hasManifest(source: PluginSource.Bundled): Boolean =
        runCatching { context.assets.list(source.assetDir).orEmpty().toList() }
            .getOrDefault(emptyList())
            .contains(PackageLimits.MANIFEST)

    /** The files directly inside a package, which is where modules live and where `assets/` starts. */
    private fun fileNames(source: PluginSource): List<String> = when (source) {
        is PluginSource.Bundled ->
            runCatching { context.assets.list(source.assetDir).orEmpty().toList() }
                .getOrDefault(emptyList())

        is PluginSource.Installed ->
            source.directory.listFiles { file -> file.isFile }?.map { it.name }.orEmpty()
    }

    private fun read(source: PluginSource, relative: String): ByteArray? = when (source) {
        is PluginSource.Bundled -> runCatching {
            context.assets.open("${source.assetDir}/$relative").use { it.readBytes() }
        }.getOrNull()

        is PluginSource.Installed -> contained(source, relative)
            ?.let { runCatching { it.readBytes() }.getOrNull() }
    }

    private fun contained(source: PluginSource.Installed, relative: String): File? {
        if (!isInstallable(relative)) return null
        val root = runCatching { source.directory.canonicalFile }.getOrNull() ?: return null
        val file = runCatching { File(source.directory, relative).canonicalFile }.getOrNull()
            ?: return null
        val parent = file.parentFile ?: return null
        // Modules sit at the package root, and `assets/` is the only directory below it.
        if (parent != root && parent != File(root, PackageLimits.ASSET_DIR)) return null
        return file.takeIf(File::isFile)
    }

    /** A package holds a manifest, flat modules, and vector files under one `assets/` directory. */
    private fun isInstallable(relative: String): Boolean = when {
        relative == PackageLimits.MANIFEST -> true
        relative.startsWith("${PackageLimits.ASSET_DIR}/") ->
            relative.removePrefix("${PackageLimits.ASSET_DIR}/").matches(PackageLimits.ASSET_NAME)

        else -> !relative.contains("/") && relative.endsWith(".lua") &&
            PackageLimits.isModuleName(relative.removeSuffix(".lua"))
    }

    private fun ByteArray.text(): String? = runCatching { decodeToString() }.getOrNull()

    companion object {
        private const val ASSET_DIR = "plugins"
        private const val USER_DIR = "plugins"
        private const val STAGING_PREFIX = ".staging-"
        private const val BACKUP_PREFIX = ".backup-"
    }
}
