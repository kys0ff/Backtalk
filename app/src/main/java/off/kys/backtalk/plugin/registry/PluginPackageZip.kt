package off.kys.backtalk.plugin.registry

import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.model.PluginError
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

/**
 * Turns a downloaded archive into the files of one package, or says which rule it broke.
 *
 * Nothing here trusts what an archive says about itself. Entry sizes come from the bytes actually
 * inflated, not from the header a zip bomb can lie in, names are matched against the closed shapes a
 * package may hold rather than cleaned, and a duplicate name is a refusal instead of a file that wins.
 * The caller gets the whole package in memory and decides whether to write it, so a refused archive
 * never reaches the disk.
 */
object PluginPackageZip {

    private const val CHUNK_BYTES = 8 * 1024

    fun unpack(pluginId: String, archive: ByteArray): PluginResult<Map<String, ByteArray>> {
        val files = LinkedHashMap<String, ByteArray>()
        var total = 0L
        var entries = 0

        val input = ZipInputStream(ByteArrayInputStream(archive))
        try {
            var entry = try {
                input.nextEntry
            } catch (error: IOException) {
                return refused(pluginId, "that is not a zip archive")
            }

            while (entry != null) {
                if (++entries > PackageLimits.MAX_ZIP_ENTRIES) {
                    return refused(pluginId, "an archive holds at most ${PackageLimits.MAX_ZIP_ENTRIES} files")
                }
                val name = entry.name
                // A directory is a bookkeeping entry, not a file the package asks for.
                if (!name.endsWith("/")) {
                    val shape = fileName(name) ?: return refused(pluginId, "'$name' is not a package file")
                    if (files.containsKey(shape)) {
                        return refused(pluginId, "'$shape' appears more than once")
                    }
                    val bytes = inflate(input, capFor(shape))
                        ?: return refused(pluginId, "'$shape' is bigger than a package file may be")
                    if (bytes.isEmpty()) return refused(pluginId, "'$shape' is empty")
                    if (shape.startsWith("${PackageLimits.ASSET_DIR}/") && !isVector(bytes)) {
                        return refused(pluginId, "'$shape' must be a plain vector drawing")
                    }
                    total += bytes.size
                    if (total > PackageLimits.MAX_PACKAGE_BYTES) {
                        return refused(pluginId, "the package unpacks to more than its limit")
                    }
                    files[shape] = bytes
                }
                input.closeEntry()
                entry = try {
                    input.nextEntry
                } catch (error: IOException) {
                    // Either the archive is corrupt or it stops short of the entry it promised. Reading
                    // on is not an option, so the whole package is refused.
                    return refused(pluginId, "the archive is corrupt")
                }
            }
        } catch (error: IOException) {
            return refused(pluginId, "the archive is corrupt")
        } finally {
            runCatching { input.close() }
        }

        if (files.isEmpty()) return refused(pluginId, "the archive holds no files")
        if (!files.containsKey(PackageLimits.MANIFEST)) {
            return refused(pluginId, "a package needs a ${PackageLimits.MANIFEST} at its root")
        }
        val assets = files.keys.count { it.startsWith("${PackageLimits.ASSET_DIR}/") }
        if (assets > PackageLimits.MAX_ASSETS) {
            return refused(pluginId, "a package ships at most ${PackageLimits.MAX_ASSETS} files")
        }
        return PluginResult.Success(files)
    }

    /**
     * The one name a package may hold for this entry, in the shape the reader will look for it in, or
     * null when the name is nothing a package is allowed to contain. An entry that reached the package
     * root through `../`, an absolute path or a separator cannot match any of the three shapes.
     */
    private fun fileName(name: String): String? {
        if (name.startsWith("/") || name.contains('\\') || name.contains(':')) return null
        val assetPrefix = "${PackageLimits.ASSET_DIR}/"
        return when {
            name == PackageLimits.MANIFEST -> PackageLimits.MANIFEST
            name.startsWith(assetPrefix) && name.removePrefix(assetPrefix)
                .matches(PackageLimits.ASSET_NAME) -> name

            !name.contains('/') && name.endsWith(".lua") &&
                PackageLimits.isModuleName(name.removeSuffix(".lua")) -> name

            else -> null
        }
    }

    private fun capFor(name: String): Long = when {
        name == PackageLimits.MANIFEST -> PackageLimits.MAX_MANIFEST_BYTES
        name.startsWith("${PackageLimits.ASSET_DIR}/") -> PackageLimits.MAX_ASSET_BYTES
        else -> PackageLimits.MAX_MODULE_BYTES
    }

    /** The bytes of one entry, counted as they inflate, so a lying header cannot buy extra room. */
    private fun inflate(input: ZipInputStream, limit: Long): ByteArray? {
        val collected = ByteArrayOutputStream()
        val chunk = ByteArray(CHUNK_BYTES)
        var read = input.read(chunk)
        while (read >= 0) {
            if (collected.size() + read > limit) return null
            collected.write(chunk, 0, read)
            read = input.read(chunk)
        }
        return collected.toByteArray()
    }

    /**
     * A vector is XML somebody else wrote, and the one part of that language a drawn glyph never needs is a
     * declaration: `<!DOCTYPE` and `<!ENTITY` are how a file asks a reader to open another file, which is
     * exactly what a package holding art has no business doing. Nothing in the app resolves one, and a
     * package that ships the attempt is refused instead of being trusted to be inert.
     */
    private fun isVector(bytes: ByteArray): Boolean =
        !DECLARATION.containsMatchIn(bytes.decodeToString())

    private val DECLARATION = Regex("<!(DOCTYPE|ENTITY)", RegexOption.IGNORE_CASE)

    private fun refused(pluginId: String, reason: String): PluginResult.Failure =
        PluginResult.Failure(PluginError.InvalidPackage(pluginId, reason))
}
