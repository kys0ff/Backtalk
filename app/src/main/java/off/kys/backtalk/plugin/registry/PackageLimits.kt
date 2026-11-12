package off.kys.backtalk.plugin.registry

/**
 * Ceilings on what a package may contain, enforced before anything is written to disk.
 *
 * A plugin is a file somebody else sent, so every byte of it is read under a cap: the archive, each
 * entry inflated, the total unpacked, and the number of entries are all bounded here rather than in the
 * reader, so the importer and the runtime refuse the same shapes for the same reasons.
 */
object PackageLimits {

    const val MAX_MANIFEST_BYTES = 64L * 1024L

    const val MAX_MODULE_BYTES = 128L * 1024L

    const val MAX_ASSET_BYTES = 128L * 1024L

    const val MAX_ASSETS = 32

    /** Everything a package holds, counted after it has been inflated. */
    const val MAX_PACKAGE_BYTES = 2L * 1024 * 1024L

    /** The archive as it arrived, which is what the picker is allowed to hand over. */
    const val MAX_ZIP_BYTES = 4L * 1024 * 1024L

    const val MAX_ZIP_ENTRIES = 64

    const val MAX_MODULES = 24

    /** A `require` name, which is also the only module path the app can express. */
    val MODULE_NAME = Regex("[a-z][a-z0-9_]{0,31}")

    /** The name a plugin-owned vector ships under, inside its package's `assets/` directory. */
    val ASSET_NAME = Regex("[a-z0-9][a-z0-9_-]{0,39}\\.svg")

    val PLUGIN_ID = Regex("[a-z0-9][a-z0-9_-]{0,39}")

    const val MANIFEST = "manifest.lua"

    /**
     * Whether [name] names a module a package may hold. The manifest is spelled exactly like a module and
     * sits beside them, but it is opened for its own sake and never required, so a package that asked for
     * it would be handed its own metadata as a drawing module.
     */
    fun isModuleName(name: String): Boolean =
        name != MANIFEST.removeSuffix(".lua") && name.matches(MODULE_NAME)

    /** The one subdirectory a package may hold files in. */
    const val ASSET_DIR = "assets"
}
