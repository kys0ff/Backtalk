package off.kys.backtalk.plugin.engine

import org.luaj.vm2.Globals
import org.luaj.vm2.LuaValue
import org.luaj.vm2.compiler.LuaC
import org.luaj.vm2.lib.BaseLib
import org.luaj.vm2.lib.Bit32Lib
import org.luaj.vm2.lib.MathLib
import org.luaj.vm2.lib.StringLib
import org.luaj.vm2.lib.TableLib
import java.io.OutputStream
import java.io.PrintStream

/**
 * A Lua environment narrowed to what a read-only view plugin needs.
 *
 * Deliberately absent, and this is the security boundary:
 *  - `LuajavaLib` (the only `java.lang.reflect` door in LuaJ) is never installed, so `class`,
 *    `import`, `newInstance` and Java coercion do not exist. `JsePlatform` is never used.
 *  - `IoLib`/`OsLib` are absent, so there is no file, socket, environment or process access.
 *  - `PackageLib` is absent, so there is no search path, no C loader and no stock `require`. The
 *    `require` a package ends up with is [ModuleLoader]'s, installed by the runtime factory after this
 *    sweep, and it can only name a module of one package.
 *  - `CoroutineLib` is absent because each Lua coroutine resume starts a real Java thread.
 *  - `load`/`loadfile`/`dofile`/`_G`/`print` are removed after `BaseLib` installs them.
 *  - `DebugLib` is set as the engine hook only, never as the `debug` global.
 */
object SandboxGlobals {

    private val removedGlobals =
        arrayOf("load", "loadfile", "dofile", "_G", "print", "package", "debug")

    private val silentStream: PrintStream = PrintStream(
        object : OutputStream() {
            override fun write(byte: Int) = Unit
        }
    )

    fun create(
        watchdog: Watchdog,
        journal: LuaValue,
        host: LuaValue,
        config: LuaValue
    ): Globals {
        val globals = Globals()
        LuaC.install(globals)

        globals.STDIN = null
        globals.STDOUT = silentStream
        globals.STDERR = silentStream
        globals.undumper = null

        // LuaJ's library installers all register themselves into `package.loaded`, so a throwaway
        // package table is needed while they load. It is removed again below.
        val packageTable = LuaValue.tableOf()
        packageTable.set("loaded", LuaValue.tableOf())
        globals.set("package", packageTable)

        // Installing the watchdog is the only way to reach `globals.debuglib`, because LuaJ reads
        // its `globals` field when it builds a traceback for a script error. Its `debug` global
        // (getregistry, sethook, getmetatable, ...) is removed right after.
        globals.load(watchdog)
        globals.load(BaseLib())
        globals.load(TableLib())
        globals.load(StringLib())
        globals.load(MathLib())
        globals.load(Bit32Lib())

        removedGlobals.forEach { globals.set(it, LuaValue.NIL) }

        globals.set("journal", journal)
        globals.set("host", host)
        globals.set("config", config)
        return globals
    }
}
