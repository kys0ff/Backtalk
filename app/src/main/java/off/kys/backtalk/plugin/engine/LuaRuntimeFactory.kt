package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.HostLib
import off.kys.backtalk.plugin.api.JournalLib
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.registry.PluginSourceReader
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue
import java.io.StringReader

/**
 * Compiles a plugin into a [PluginRuntime]. Nothing here runs at application start: callers reach it
 * only while a view-mode screen is open, or when the menu first asks for plugin manifests.
 */
class LuaRuntimeFactory(
    private val sources: PluginSourceReader,
    private val limits: ApiLimits = ApiLimits(),
    private val instructionBudget: Long = ApiLimits.DEFAULT_INSTRUCTION_BUDGET,
    private val deadlineMillis: Long = ApiLimits.DEFAULT_DEADLINE_MILLIS
) {

    fun create(source: PluginSource): PluginResult<PluginRuntime> {
        val pluginId = source.pluginId
        val text = sources.read(source)
            ?: return PluginResult.Failure(PluginError.Unreadable(pluginId))

        val watchdog = Watchdog(instructionBudget, deadlineMillis)
        val journal = JournalLib(limits)
        val globals = SandboxGlobals.create(watchdog, journal.table, HostLib(limits).table)

        val chunk = try {
            globals.load(StringReader(text), "=$pluginId")
        } catch (error: LuaError) {
            return PluginResult.Failure(
                PluginError.CompileFailed(pluginId, error.message.orEmpty().ifBlank { "syntax error" })
            )
        }
        if (!chunk.isfunction()) {
            return PluginResult.Failure(PluginError.CompileFailed(pluginId, "not a Lua chunk"))
        }

        val error = try {
            watchdog.arm()
            chunk.call(LuaValue.NONE)
            null
        } catch (luaError: LuaError) {
            luaError.toPluginError(pluginId)
        } finally {
            watchdog.disarm()
        }
        if (error != null) return PluginResult.Failure(error)

        return LuaCoercion.manifest(globals.get("meta"), source, limits)
            .map { manifest -> PluginRuntime(manifest, globals, watchdog, journal, limits) }
    }
}
