package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue

/**
 * What makes one compiled chunk safe to keep for the whole process: the same bytes are parsed once, edited
 * bytes are never run as the chunk that used to sit under the same name, and code shared between two
 * sandboxes carries no state from either of them.
 */
class CompiledChunkCacheTest {

    @Test
    fun `a chunk that has not changed is not parsed again`() {
        val text = """return { build = function() return "row" end }"""

        val first = CompiledChunkCache.load(CHUNK, text, sandbox()).checkclosure()
        val second = CompiledChunkCache.load(CHUNK, text, sandbox()).checkclosure()

        assertSame(first.p, second.p)
    }

    @Test
    fun `an edited chunk runs the file it is now`() {
        val before = CompiledChunkCache.load(CHUNK, """return "the first version"""", sandbox())
        val after = CompiledChunkCache.load(CHUNK, """return "the second version"""", sandbox())

        assertNotSame(before.checkclosure().p, after.checkclosure().p)
        assertEquals("the second version", after.call().checkjstring())
    }

    @Test
    fun `sharing the code does not share a sandbox`() {
        val text = "written = (written or 0) + 1 return written"

        val first = CompiledChunkCache.load(CHUNK, text, sandbox())
        val second = CompiledChunkCache.load(CHUNK, text, sandbox())

        // Both closures were built from one prototype, and neither run can see what the other left behind.
        assertEquals(1, first.call().checkint())
        assertEquals(1, second.call().checkint())
    }

    @Test
    fun `a chunk that never compiled is not kept`() {
        val error = runCatching { CompiledChunkCache.load(CHUNK, "this is not lua", sandbox()) }
            .exceptionOrNull()

        assertTrue("expected a Lua error, got $error", error is LuaError)
        assertEquals(7, CompiledChunkCache.load(CHUNK, "return 7", sandbox()).call().checkint())
    }

    @Test
    fun `a cache that has filled up forgets its oldest chunk`() {
        val first = CompiledChunkCache.load(CHUNK, "return 1", sandbox()).checkclosure().p

        // More named chunks than the cache keeps, so the first one cannot still be in it. What comes back
        // afterwards is the same code compiled again, not a stale prototype under the same name.
        repeat(EVICTIONS) { index ->
            CompiledChunkCache.load("=$PLUGIN/module$index", "return $index", sandbox())
        }

        val again = CompiledChunkCache.load(CHUNK, "return 1", sandbox()).checkclosure()
        assertNotSame(first, again.p)
        assertEquals(1, again.call().checkint())
    }

    private fun sandbox(): Globals = SandboxGlobals.create(
        watchdog = Watchdog(ApiLimits.DEFAULT_INSTRUCTION_BUDGET, ApiLimits.DEFAULT_DEADLINE_MILLIS),
        journal = LuaValue.tableOf(),
        host = LuaValue.tableOf(),
        config = LuaValue.tableOf()
    )

    private companion object {
        /** The name a manifest is compiled under, so the cache is used exactly the way the factory uses it. */
        const val PLUGIN = "tester"
        const val CHUNK = "=$PLUGIN"

        /** More than the cache holds, so an eviction is certain rather than likely. */
        const val EVICTIONS = 64
    }
}
