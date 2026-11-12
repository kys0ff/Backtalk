package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.ConfigLib
import off.kys.backtalk.plugin.api.JournalLib
import off.kys.backtalk.plugin.api.JournalSnapshot
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.ViewDocument
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue

/**
 * One sandboxed plugin, alive only while its view-mode screen is. A runtime owns a LuaJ environment, so
 * it is created on demand and dropped when the screen leaves the back stack.
 *
 * The two handlers it calls were resolved when the package opened, which is why nothing here looks a name
 * up in a global table at build time: a plugin's entry points are fixed for the life of the runtime.
 */
class PluginRuntime internal constructor(
    val manifest: PluginManifest,
    private val watchdog: Watchdog,
    private val journal: JournalLib,
    private val config: ConfigLib,
    private val feed: LuaValue,
    private val detail: LuaValue,
    private val limits: ApiLimits,
    val timings: PluginTimings
) {

    fun buildFeed(snapshot: JournalSnapshot, settings: PluginSettings): PluginResult<ViewDocument> =
        build(manifest.entries.feed, feed, snapshot, LuaValue.NIL, settings)

    fun buildDetail(
        snapshot: JournalSnapshot,
        focusId: String,
        settings: PluginSettings
    ): PluginResult<ViewDocument> =
        build(manifest.entries.detail, detail, snapshot, LuaValue.valueOf(focusId), settings)

    /**
     * The journal and the user's answers travel with one build, the same way the snapshot does: bound on
     * the way in, unbound on the way out, so nothing a script read can outlive the call that read it. A
     * module loaded partway through a build is run unbound by [ModuleLoader], which is what keeps a cached
     * module from carrying one snapshot into the next.
     */
    private fun build(
        entry: PluginHandler,
        function: LuaValue,
        snapshot: JournalSnapshot,
        argument: LuaValue,
        settings: PluginSettings
    ): PluginResult<ViewDocument> {
        val pluginId = manifest.id
        timings.reset()
        journal.bind(snapshot)
        config.bind(settings)
        watchdog.arm()
        val value = try {
            timings.running { function.call(argument) }
        } catch (error: LuaError) {
            return failed(error.toPluginError(pluginId))
        } finally {
            watchdog.disarm()
            journal.bind(null)
            config.bind(null)
        }

        if (!value.istable()) {
            return failed(
                PluginError.InvalidDocument(
                    pluginId,
                    "${entry.module}.${entry.handler}() returned no document"
                )
            )
        }
        val document = timings.coercing { LuaCoercion.document(value, pluginId, limits) }
        when (document) {
            is PluginResult.Success -> timings.produced(document.value)
            is PluginResult.Failure -> timings.failed()
        }
        return document
    }

    private fun failed(error: PluginError): PluginResult.Failure {
        timings.failed()
        return PluginResult.Failure(error)
    }

    /** Dropping the reference is all LuaJ offers; there is no VM to close. */
    fun release() {
        journal.bind(null)
        config.bind(null)
    }
}
