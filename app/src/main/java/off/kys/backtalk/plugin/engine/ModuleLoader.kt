package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ConfigLib
import off.kys.backtalk.plugin.api.JournalLib
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.registry.PackageLimits
import off.kys.backtalk.plugin.registry.PluginSourceReader
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.OneArgFunction

/**
 * The sandbox's `require`, and the only way more than one Lua file ever runs.
 *
 * LuaJ's own `PackageLib` is never installed: it carries search paths, C loading and a filesystem. This
 * replaces it with one Kotlin function that can only name a module of one package, which is what makes a
 * path traversal unrepresentable rather than something to remember to sanitize. A failure to find a name
 * always says "not found", including for a name that could never be a file, so nothing here reports which
 * paths exist.
 *
 * A module runs the way the manifest does: with the watchdog measuring and the journal and the user's
 * answers unbound. That is not a nicety. A module's top-level statements run once and their result is
 * kept for the life of the runtime, so a module that read the journal while loading would freeze one
 * snapshot's messages into every build that came after it.
 */
class ModuleLoader(
    private val pluginId: String,
    private val source: PluginSource,
    private val sources: PluginSourceReader,
    private val globals: Globals,
    private val watchdog: Watchdog,
    private val journal: JournalLib,
    private val config: ConfigLib,
    private val timings: PluginTimings
) {

    private val loaded = LinkedHashMap<String, LuaValue>()
    private val loading = mutableSetOf<String>()

    /** The global handed to Lua. The engine calls [load] itself, so this is only ever the script's door. */
    val function = object : OneArgFunction() {
        override fun call(name: LuaValue): LuaValue =
            load(if (name.isstring()) name.tojstring() else "")
    }

    /** Reads, compiles and runs one module of [source], and returns the table its chunk returned. */
    fun load(name: String): LuaValue {
        if (!PackageLimits.isModuleName(name)) throw LuaError(notFound(name))
        loaded[name]?.let { return it }
        if (name in loading) {
            throw LuaError("module '$name' of plugin '$pluginId' is loading circularly")
        }
        if (loaded.size >= PackageLimits.MAX_MODULES) throw LuaError(notFound(name))

        val text = timings.loading { sources.readModule(source, name) } ?: throw LuaError(notFound(name))
        val chunk = try {
            timings.compiling { CompiledChunkCache.load("=$pluginId/$name.lua", text, globals) }
        } catch (error: LuaError) {
            throw ModuleCompileError(name, error.message.orEmpty().ifBlank { "syntax error" })
        }
        if (!chunk.isfunction()) throw LuaError("module '$name' is not a Lua chunk")

        loading += name
        val returned = try {
            timings.running { runUnbound(chunk) }
        } finally {
            loading -= name
        }
        loaded[name] = returned
        return returned
    }

    /** A name the app could never have a file for, reported as an absence and not as the reason. */
    private fun notFound(name: String): String = "module '$name' not found"

    /** Runs a module with nothing bound, and puts back whatever a build had bound around it. An outer
     * measurement keeps its own budget: a lazy require costs part of the build it happened inside, not a
     * fresh one.
     */
    private fun runUnbound(chunk: LuaValue): LuaValue {
        val snapshot = journal.snapshot
        val settings = config.settings
        val measuring = watchdog.isArmed

        journal.bind(null)
        config.bind(null)
        if (!measuring) watchdog.arm()
        return try {
            chunk.call(LuaValue.NONE)
        } finally {
            if (!measuring) watchdog.disarm()
            journal.bind(snapshot)
            config.bind(settings)
        }
    }
}

/**
 * A module that never compiled, kept apart from a module that ran and failed: one is a typo in a file,
 * the other is a script that broke while doing something, and the plugin author reads them differently.
 */
class ModuleCompileError(module: String, reason: String) :
    LuaError("$reason (in module '$module')")

