package off.kys.backtalk.plugin.model

import java.io.File

/**
 * Where a plugin package lives.
 *
 * Both halves describe a *directory* of files — `manifest.lua`, the modules and `assets/` are read from it
 * on demand — because a `.zip` is only ever a distribution format, never a place the app executes from.
 * The app ships no packages of its own: everything here arrived as a file somebody handed the app.
 */
sealed interface PluginSource {
    val pluginId: String

    /** A package the user imported, filed away under the app's private files directory. */
    data class Installed(override val pluginId: String, val directory: File) : PluginSource

    /**
     * A package that has been unpacked but not written yet, held in memory while the app checks that it
     * runs. It has no directory until that check passes, so nothing on disk names it.
     */
    data class Candidate(override val pluginId: String) : PluginSource
}
