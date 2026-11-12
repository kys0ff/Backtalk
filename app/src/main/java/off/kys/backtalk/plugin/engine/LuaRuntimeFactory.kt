package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.ConfigLib
import off.kys.backtalk.plugin.api.HostLib
import off.kys.backtalk.plugin.api.JournalLib
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.registry.MemoryPluginSourceReader
import off.kys.backtalk.plugin.registry.PluginSourceReader
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue

/**
 * Opens a plugin package into a [PluginRuntime]. Nothing here runs at application start: callers reach it
 * only while a view-mode screen is open, or when the menu first asks for package manifests.
 *
 * Opening a package runs three chunks and stops: `manifest.lua`, then the module behind each entry. Every
 * other module a package holds runs only if one of those two asks for it through `require`, which is why
 * a plugin's drawing code stays asleep until a screen actually shows it.
 */
class LuaRuntimeFactory(
    private val sources: PluginSourceReader,
    private val limits: ApiLimits = ApiLimits(),
    private val instructionBudget: Long = ApiLimits.DEFAULT_INSTRUCTION_BUDGET,
    private val deadlineMillis: Long = ApiLimits.DEFAULT_DEADLINE_MILLIS
) {

    fun create(source: PluginSource): PluginResult<PluginRuntime> =
        open(source.pluginId, source, sources, enforceId = true)

    /**
     * Opens a package that has not been filed away yet and keeps only its manifest.
     *
     * Importing asks here before it writes a byte, because until a package has a home the id inside its
     * own manifest is the only real name it has, so [name] is used purely to label anything that goes
     * wrong. Resolving both entries is part of this: a package that cannot draw a feed or a detail is
     * refused here, not installed and discovered the first time somebody opens it.
     */
    fun inspectPackage(name: String, files: Map<String, ByteArray>): PluginResult<PluginManifest> {
        // A candidate has no directory, so it is described as the package it would become. The in-memory
        // reader answers from the unpacked files and never looks at that description.
        val candidate = PluginSource.Bundled(name, "plugins/$name")
        return open(name, candidate, MemoryPluginSourceReader(files), enforceId = false)
            .map(PluginRuntime::manifest)
    }

    private fun open(
        pluginId: String,
        source: PluginSource,
        from: PluginSourceReader,
        enforceId: Boolean
    ): PluginResult<PluginRuntime> {
        val timings = PluginTimings(pluginId, limits)
        val text = timings.loading { from.readManifest(source) }
            ?: return PluginResult.Failure(PluginError.Unreadable(pluginId))

        val watchdog = Watchdog(instructionBudget, deadlineMillis)
        val journal = JournalLib(limits)
        val config = ConfigLib(limits)
        val globals = SandboxGlobals.create(watchdog, journal.table, HostLib(limits).table, config.table)
        val modules = ModuleLoader(pluginId, source, from, globals, watchdog, journal, config, timings)
        // Installed after the sweep that removes Lua's own `package`, `load` and `dofile`, so this is the
        // only `require` a chunk can ever reach.
        globals.set("require", modules.function)

        val declared = when (val loaded = run(pluginId, globals, watchdog, text, "=$pluginId", timings)) {
            is Loaded.Failed -> return PluginResult.Failure(loaded.error)
            is Loaded.Ready -> loaded.value
        }

        val manifest = when (
            val outcome = timings.coercing { LuaCoercion.manifest(declared, pluginId, limits, enforceId) }
        ) {
            is PluginResult.Failure -> return outcome
            is PluginResult.Success -> outcome.value
        }

        val entries = listOf(manifest.entries.feed, manifest.entries.detail).map { entry ->
            when (val handler = resolve(pluginId, modules, entry)) {
                is PluginResult.Failure -> return PluginResult.Failure(handler.error)
                is PluginResult.Success -> handler.value
            }
        }

        timings.opened()
        return PluginResult.Success(
            PluginRuntime(
                manifest = manifest,
                watchdog = watchdog,
                journal = journal,
                config = config,
                feed = entries[0],
                detail = entries[1],
                limits = limits,
                timings = timings
            )
        )
    }

    private sealed interface Loaded {
        data class Ready(val value: LuaValue) : Loaded

        data class Failed(val error: PluginError) : Loaded
    }

    /** Runs one chunk once and hands back what it returned, under the budget the engine always keeps. */
    private fun run(
        pluginId: String,
        globals: Globals,
        watchdog: Watchdog,
        text: String,
        chunkId: String,
        timings: PluginTimings
    ): Loaded {
        val chunk = try {
            timings.compiling { CompiledChunkCache.load(chunkId, text, globals) }
        } catch (error: LuaError) {
            return Loaded.Failed(
                PluginError.CompileFailed(pluginId, error.message.orEmpty().ifBlank { "syntax error" })
            )
        }
        if (!chunk.isfunction()) {
            return Loaded.Failed(PluginError.CompileFailed(pluginId, "not a Lua chunk"))
        }

        val value = try {
            watchdog.arm()
            timings.running { chunk.call(LuaValue.NONE) }
        } catch (error: LuaError) {
            return Loaded.Failed(error.toPluginError(pluginId))
        } finally {
            watchdog.disarm()
        }
        return Loaded.Ready(value)
    }

    /**
     * The function one entry names, reached through the engine's own load path so a package that
     * overwrote the global `require` still gets the module its manifest asked for.
     */
    private fun resolve(
        pluginId: String,
        modules: ModuleLoader,
        entry: PluginHandler
    ): PluginResult<LuaValue> {
        val returned = try {
            modules.load(entry.module)
        } catch (error: ModuleCompileError) {
            return PluginResult.Failure(PluginError.CompileFailed(pluginId, error.message.orEmpty()))
        } catch (error: LuaError) {
            return PluginResult.Failure(error.toPluginError(pluginId))
        }

        if (!returned.istable()) {
            return PluginResult.Failure(
                PluginError.InvalidManifest(pluginId, "module '${entry.module}' returned no table")
            )
        }
        val function = returned.checktable().get(entry.handler)
        if (!function.isfunction()) {
            return PluginResult.Failure(
                PluginError.InvalidManifest(
                    pluginId,
                    "module '${entry.module}' does not define '${entry.handler}'"
                )
            )
        }
        return PluginResult.Success(function)
    }
}
