package off.kys.backtalk.plugin.registry

import off.kys.backtalk.plugin.model.PluginSource
import java.io.File

/**
 * Reads plugin sources. Kept behind an interface so the engine and its tests never depend on Android:
 * unit tests use an in-memory reader, the app uses assets plus the private files directory.
 */
interface PluginSourceReader {

    /** Every plugin the app ships plus every plugin the user installed. */
    fun sources(): List<PluginSource>

    fun read(source: PluginSource): String?

    /** Directory a user plugin is imported into, as `<dir>/<id>/plugin.lua`. */
    fun userDirectory(): File

    /** Stores an imported plugin under [pluginId]; false when it cannot be written. */
    fun writeUserPlugin(pluginId: String, text: String): Boolean
}
