package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.JournalLib
import off.kys.backtalk.plugin.api.JournalSnapshot
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.ViewDocument
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue

/**
 * One sandboxed plugin, alive only while its view-mode screen is. A runtime owns a LuaJ `Globals`, so
 * it is created on demand and dropped when the screen leaves the back stack.
 */
class PluginRuntime internal constructor(
    val manifest: PluginManifest,
    private val globals: Globals,
    private val watchdog: Watchdog,
    private val journal: JournalLib,
    private val limits: ApiLimits
) {

    fun buildFeed(snapshot: JournalSnapshot): PluginResult<ViewDocument> =
        build("build_feed", snapshot, LuaValue.NIL)

    fun buildDetail(snapshot: JournalSnapshot, focusId: String): PluginResult<ViewDocument> =
        build("build_detail", snapshot, LuaValue.valueOf(focusId))

    private fun build(
        function: String,
        snapshot: JournalSnapshot,
        argument: LuaValue
    ): PluginResult<ViewDocument> {
        val pluginId = manifest.id
        val callable = globals.get(function)
        if (!callable.isfunction()) {
            return PluginResult.Failure(
                PluginError.InvalidDocument(pluginId, "$function() is not defined by the plugin")
            )
        }

        journal.bind(snapshot)
        watchdog.arm()
        val value = try {
            callable.call(argument)
        } catch (error: LuaError) {
            return PluginResult.Failure(error.toPluginError(pluginId))
        } finally {
            watchdog.disarm()
            journal.bind(null)
        }

        if (!value.istable()) {
            return PluginResult.Failure(
                PluginError.InvalidDocument(pluginId, "$function() returned no document")
            )
        }
        return LuaCoercion.document(value, pluginId, limits)
    }

    /** Dropping the reference is all LuaJ offers; there is no VM to close. */
    fun release() {
        journal.bind(null)
    }
}
