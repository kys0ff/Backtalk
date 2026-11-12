package off.kys.backtalk.plugin.engine

import org.luaj.vm2.LuaClosure
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaFunction
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.lib.DebugLib
import java.util.concurrent.TimeUnit

/**
 * LuaJ 3.0.1 has no per-runtime memory limit and no way to kill a running thread, so the debug hook
 * it calls before every VM instruction is the only preemption available. The clock is consulted every
 * [CLOCK_CHECK_MASK] instructions to keep the hook cheap.
 *
 * Installed as `globals.debuglib` only, never as the `debug` global, so scripts cannot reach the
 * registry, getlocal/setupvalue or this class.
 */
class Watchdog(
    private val instructionBudget: Long,
    private val deadlineMillis: Long
) : DebugLib() {

    private var executed = 0L
    private var deadlineNanos = Long.MAX_VALUE
    private var armed = false

    /** Whether a build is already being measured, so a nested load does not restart the clock. */
    val isArmed: Boolean
        get() = armed

    fun arm() {
        armed = true
        executed = 0L
        deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(deadlineMillis)
    }

    fun disarm() {
        armed = false
        executed = 0L
        deadlineNanos = Long.MAX_VALUE
    }

    override fun onInstruction(pc: Int, v: Varargs?, top: Int) {
        val count = executed + 1L
        executed = count
        if (count > instructionBudget) throw LuaError(OUT_OF_BUDGET)
        if (count and CLOCK_CHECK_MASK == 0L && System.nanoTime() > deadlineNanos) {
            throw LuaError(OUT_OF_BUDGET)
        }
    }

    // The bookkeeping in DebugLib exists for the debug library's own trace output, which plugins
    // cannot use, so the calls are skipped entirely.
    override fun onCall(f: LuaFunction?) = Unit

    override fun onReturn() = Unit

    override fun onCall(closure: LuaClosure?, args: Varargs?, values: Array<out LuaValue>?) = Unit

    private companion object {
        const val CLOCK_CHECK_MASK = 0x3FFL
    }
}
