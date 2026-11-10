package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.ConfigLib
import off.kys.backtalk.plugin.api.HostLib
import off.kys.backtalk.plugin.api.JournalLib
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.registry.PluginSourceReader
import org.luaj.vm2.Globals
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
        val text = sources.read(source)
            ?: return PluginResult.Failure(PluginError.Unreadable(source.pluginId))

        return when (val loaded = execute(source.pluginId, text)) {
            is Loaded.Failed -> PluginResult.Failure(loaded.error)
            is Loaded.Ready -> LuaCoercion.manifest(loaded.globals.get("meta"), source.pluginId, limits)
                .map { manifest ->
                    PluginRuntime(
                        manifest,
                        loaded.globals,
                        loaded.watchdog,
                        loaded.journal,
                        loaded.config,
                        limits
                    )
                }
        }
    }

    /**
     * Runs a script that is not filed away yet and keeps only its `meta`. Importing asks here before
     * it writes a file, because until the plugin has a home its own `meta.id` is the only real name it
     * has, so `name` is used purely to label anything that goes wrong.
     */
    fun inspect(name: String, text: String): PluginResult<PluginManifest> =
        when (val loaded = execute(name, text)) {
            is Loaded.Failed -> PluginResult.Failure(loaded.error)
            is Loaded.Ready -> LuaCoercion.manifest(
                meta = loaded.globals.get("meta"),
                pluginId = name,
                limits = limits,
                enforceId = false
            )
        }

    private sealed interface Loaded {
        data class Ready(
            val globals: Globals,
            val watchdog: Watchdog,
            val journal: JournalLib,
            val config: ConfigLib
        ) : Loaded

        data class Failed(val error: PluginError) : Loaded
    }

    private fun execute(pluginId: String, text: String): Loaded {
        val watchdog = Watchdog(instructionBudget, deadlineMillis)
        val journal = JournalLib(limits)
        val config = ConfigLib(limits)
        val globals = SandboxGlobals.create(
            watchdog,
            journal.table,
            HostLib(limits).table,
            config.table
        )

        val chunk = try {
            globals.load(StringReader(text), "=$pluginId")
        } catch (error: LuaError) {
            return Loaded.Failed(
                PluginError.CompileFailed(pluginId, error.message.orEmpty().ifBlank { "syntax error" })
            )
        }
        if (!chunk.isfunction()) {
            return Loaded.Failed(PluginError.CompileFailed(pluginId, "not a Lua chunk"))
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
        return error?.let { Loaded.Failed(it) } ?: Loaded.Ready(globals, watchdog, journal, config)
    }
}
