package off.kys.backtalk.plugin.registry

import android.content.Context
import off.kys.backtalk.plugin.model.PluginSource
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Plugin packages live in one place: `filesDir/plugins/<id>`, where an import files them and a removal takes
 * them out of. The app ships none, so a view mode is only ever something the user handed over.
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

    /**
     * Held by an install across its whole swap and by a listing across its whole sweep, which is what makes
     * the two safe together: a sweep only ever runs where no swap is between its two renames, so it cannot
     * clear a scratch directory another thread is still writing.
     */
    private val writes = Any()

    override fun assetVersion(pluginId: String): Int = replacements[pluginId] ?: 0

    /**
     * The packages on disk, which is also where an interrupted install is cleaned up: a listing clears the
     * scratch a death left behind and puts back a package that was moved out of the way and never moved
     * home, so a view mode that vanished mid-import returns on its own the next time the menu is read. The
     * name test is what makes a directory this class could never have installed — and so could never
     * uninstall — impossible to see as one.
     */
    override fun sources(): List<PluginSource> = synchronized(writes) {
        val root = userDirectory()
        val directories = root.listFiles(File::isDirectory)?.toList().orEmpty()
        (directories + sweepScratch(root, directories))
            .filter { it.name.matches(PackageLimits.PLUGIN_ID) && File(it, PackageLimits.MANIFEST).isFile }
            .map { PluginSource.Installed(it.name, it) }
            .sortedBy { it.pluginId }
    }

    /**
     * The packages this sweep put back, which the listing that asked for it has already read the directory
     * they were not in.
     *
     * Staging is always the half that was still being written, so dropping it can cost one import and
     * nothing else. A backup is the copy of whatever was on disk before a swap: while the package it
     * belongs to is missing that copy is all the user has left, so it goes back rather than in the bin —
     * and the vectors decoded from the bytes that were filed with it are forgotten along with it.
     */
    private fun sweepScratch(root: File, directories: List<File>): List<File> {
        val restored = mutableListOf<File>()
        directories.forEach { directory ->
            val scratch = SCRATCH.matchEntire(directory.name) ?: return@forEach
            val (prefix, pluginId) = scratch.destructured
            val target = File(root, pluginId)
            when {
                prefix != BACKUP_PREFIX || target.exists() -> directory.deleteRecursively()

                directory.renameTo(target) -> {
                    restored += target
                    replacements.merge(pluginId, 1, Int::plus)
                }
            }
        }
        return restored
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
     * An installed package is described by the names, sizes and modification times of its files, which
     * every rewrite moves and which cost a directory walk rather than a read. A candidate has no files
     * here to walk, so it cannot be described this way at all.
     */
    override fun stamp(source: PluginSource): String? = when (source) {
        is PluginSource.Installed -> runCatching {
            source.directory.walkTopDown().filter(File::isFile).toList()
                .takeIf { it.isNotEmpty() }
                ?.joinToString("|") { "${it.name}:${it.length()}:${it.lastModified()}" }
        }.getOrNull()

        is PluginSource.Candidate -> null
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
        // One stamp for both names, and the id in front of a separator no id can ever hold, so scratch left
        // by a death in here can still be read back as the package it was protecting.
        val stamp = System.nanoTime().toString().trim('-')
        val staging = File(root, "$STAGING_PREFIX$pluginId.$stamp")
        val backup = File(root, "$BACKUP_PREFIX$pluginId.$stamp")
        val replaced = target.exists()

        return synchronized(writes) {
            runCatching {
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
    }

    /**
     * The package directory goes whole. The id is name-checked before it becomes a path, so the only place
     * this can ever reach is one this reader filed a package under — and a name with nothing behind it is
     * already removed, which is what the caller asked for.
     */
    override fun uninstallPackage(pluginId: String): Boolean {
        if (!pluginId.matches(PackageLimits.PLUGIN_ID)) return false
        val target = File(userDirectory(), pluginId)
        return !target.exists() || (target.deleteRecursively() && !target.exists())
    }

    /** The files directly inside a package, which is where modules live and where `assets/` starts. */
    private fun fileNames(source: PluginSource): List<String> = when (source) {
        is PluginSource.Installed ->
            source.directory.listFiles { file -> file.isFile }?.map { it.name }.orEmpty()

        // A candidate was never written, so this reader has no directory to look in for it.
        is PluginSource.Candidate -> emptyList()
    }

    private fun read(source: PluginSource, relative: String): ByteArray? = when (source) {
        is PluginSource.Installed -> contained(source, relative)
            ?.let { runCatching { it.readBytes() }.getOrNull() }

        is PluginSource.Candidate -> null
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
        private const val USER_DIR = "plugins"
        private const val STAGING_PREFIX = ".staging-"
        private const val BACKUP_PREFIX = ".backup-"

        /** The scratch this class names, read back as the package it was protecting. */
        private val SCRATCH =
            Regex("($STAGING_PREFIX|$BACKUP_PREFIX)(${PackageLimits.PLUGIN_ID.pattern})\\.[0-9]+")
    }
}
