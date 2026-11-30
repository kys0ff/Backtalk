package off.kys.backtalk.plugin.registry

import off.kys.backtalk.plugin.model.PluginSource
import java.io.File

/**
 * Reads plugin packages. Kept behind an interface so the engine and its tests never depend on Android:
 * unit tests use [MemoryPluginSourceReader], the app uses the private files directory an import writes to.
 *
 * A module name and an asset name are the only path inputs, and both are validated here against
 * [PackageLimits], so reaching outside a package is not something a caller has to remember to guard.
 */
interface PluginSourceReader {

    /** Every package the user has imported. */
    fun sources(): List<PluginSource>

    /** The text of `manifest.lua`, or null when the package does not have a readable one. */
    fun readManifest(source: PluginSource): String?

    /** The text of `<module>.lua` at the package root, or null when it is not there. */
    fun readModule(source: PluginSource, module: String): String?

    /** Every module a package holds, for a fingerprint that has to notice a change to any of them. */
    fun moduleNames(source: PluginSource): List<String>

    /**
     * A cheap description of a package that moves whenever its files do, so a cached declaration can be
     * believed without reading or hashing a byte of Lua. Null when the source cannot be described that
     * way, which only costs the caller the read it was trying to avoid.
     */
    fun stamp(source: PluginSource): String? = null

    /** The bytes of `assets/<name>`, or null when the package does not ship that file. */
    fun readAsset(source: PluginSource, name: String): ByteArray?

    /**
     * Which version of a package's files is on disk, as a token cheap enough to ask for while drawing. It
     * moves when a package is replaced, which is what lets a decoded vector be remembered without
     * outliving the file it was decoded from.
     */
    fun assetVersion(pluginId: String): Int = 0

    /** Directory imported packages live under, as `<dir>/<id>/manifest.lua`. */
    fun userDirectory(): File

    /**
     * Stores an unpacked package under [pluginId], replacing whatever was there. False when it cannot be
     * written; a false never leaves a half-written package behind.
     */
    fun installPackage(pluginId: String, files: Map<String, ByteArray>): Boolean

    /**
     * Takes a package off the disk for good. False when it would not delete; a name with nothing behind it
     * is already removed, so that reports success. What the user imported to make the package is theirs and
     * stays where it is, so a removal is always undoable by importing that file again.
     */
    fun uninstallPackage(pluginId: String): Boolean = false
}
