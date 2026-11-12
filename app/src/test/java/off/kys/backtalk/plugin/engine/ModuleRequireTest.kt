package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.plugin.testing.error
import off.kys.backtalk.plugin.testing.firstLiteral
import off.kys.backtalk.plugin.testing.pluginManifest
import off.kys.backtalk.plugin.testing.pluginMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `require` is the one door a package has to its own files, which makes it the door worth testing: it
 * must reach nothing outside the package, run nothing twice, and never let a module load with the
 * journal or the user's answers in its hands.
 */
class ModuleRequireTest {

    private fun harness(
        feed: String,
        modules: Map<String, String> = emptyMap(),
        instructionBudget: Long = ApiLimits.DEFAULT_INSTRUCTION_BUDGET
    ) = LuaPluginHarness(
        manifest = pluginManifest(
            "tester",
            fields = """entries = { feed = { module = "feed", handler = "build" },
                                    detail = { module = "detail", handler = "build" } }"""
        ),
        module = null,
        extraModules = mapOf("feed" to feed, "detail" to DETAIL_MODULE) + modules,
        messages = listOf(pluginMessage("1", 1_000L, seq = 0)),
        instructionBudget = instructionBudget
    )

    /** A module whose `build` draws [expression] as the text of its only row. */
    private fun drawing(expression: String) = """
        return { build = function(id)
          return { kind = "doc", rows = { { kind = "text", text = tostring($expression) } } }
        end }
    """.trimIndent()

    @Test
    fun `a required module runs once and is handed back as the same table`() {
        val shared = """
            local shared = { calls = 0 }
            function shared.tick()
              shared.calls = shared.calls + 1
              return shared.calls
            end
            return shared
        """.trimIndent()
        val feed = """
            local a = require("shared")
            local b = require("shared")
            """ + drawing("type(a) .. '/' .. tostring(a == b) .. '/' .. a.tick() .. a.tick() .. '/' .. tostring(b.calls)")

        assertEquals("table/true/12/2", harness(feed, mapOf("shared" to shared)).feed().firstLiteral())
    }

    @Test
    fun `a name that could never be a module of this package is simply not found`() {
        val names = listOf(
            "../secret", "..", "secret", "a/b", "sub/main", "MANIFEST", "manifest.lua", "Main",
            "0leading", "with space", "with-dash-ok", "x".repeat(33),
            // The manifest is spelled like a module and lives beside them, but it is never required.
            "manifest"
        )

        names.forEach { name ->
            val error = harness("require(\"$name\")\n" + drawing("1")).createdError
            val reason = (error as? PluginError.ScriptFailed)?.reason
                ?: throw AssertionError("$name -> $error")
            assertTrue("$name -> $reason", reason.contains("not found"))
            // Never a path: the answer says the name is absent, not where it was looked for.
            assertTrue("$name -> $reason", !reason.contains("plugins/"))
        }
    }

    @Test
    fun `a module named the way a package may name one is found`() {
        val feed = """local helper = require("my_helper")""" + drawing("helper.mark")
        val harness = harness(feed, mapOf("my_helper" to "return { mark = \"found\" }"))

        assertEquals("found", harness.feed().firstLiteral())
    }

    @Test
    fun `a module that requires itself back is refused`() {
        val modules = mapOf(
            "first" to "require(\"second\")\nreturn {}",
            "second" to "require(\"first\")\nreturn {}"
        )

        val reason = requireNotNull(
            (harness("require(\"first\")\n" + drawing("1"), modules).createdError
                as? PluginError.ScriptFailed)?.reason
        )

        assertTrue(reason, reason.contains("circular"))
    }

    @Test
    fun `a module loads with the journal and the answers out of reach`() {
        val doors = listOf(
            "journal.all()" to "journal is not bound",
            "journal.byId(\"1\")" to "journal is not bound",
            "journal.count()" to "journal is not bound",
            "config.number(\"count\")" to "config is not bound",
            "config.text(\"word\")" to "config is not bound"
        )

        doors.forEach { (call, fragment) ->
            val error = harness("local x = $call\n" + drawing("1")).createdError
            assertTrue("$call -> $error", error is PluginError.ScriptFailed)
            val reason = (error as PluginError.ScriptFailed).reason
            assertTrue("$call -> $reason", reason.contains(fragment))
        }
    }

    /** The same call is allowed from inside `build`, which is the point of the rule above. */
    @Test
    fun `a module the build calls may read the journal`() {
        val feed = """local shared = require("shared")""" + drawing("shared.count(journal.all())")
        val harness = harness(feed, mapOf("shared" to "return { count = function(rows) return #rows end }"))

        assertEquals("1", harness.feed().firstLiteral())
    }

    @Test
    fun `overwriting require only ever fools the script that did it`() {
        // The feed's own chunk replaces the global, so anything it asks for afterwards is invented; the
        // engine resolves the other entry through its own load path and still gets the real file.
        val forged = """
            require = function() return { forged = true } end
            """ + drawing("require(\"detail\").forged")

        assertEquals("true", harness(forged).feed().firstLiteral())
        assertEquals("real", harness(forged).detail("1").firstLiteral())
    }

    @Test
    fun `a module that never stops is stopped by the budget it loaded under`() {
        val failure = harness(
            "require(\"looping\")\n" + drawing("1"),
            modules = mapOf("looping" to "while true do end"),
            instructionBudget = 200_000
        ).createdError

        assertTrue("expected OutOfBudget, got $failure", failure is PluginError.OutOfBudget)
    }

    @Test
    fun `a module required partway through a build costs the build its budget, not a fresh one`() {
        val failure = harness(
            """local looping = require("looping")""" + drawing("looping.run()"),
            modules = mapOf("looping" to "return { run = function() while true do end end }"),
            instructionBudget = 200_000
        ).feedResult().error()

        assertTrue("expected OutOfBudget, got $failure", failure is PluginError.OutOfBudget)
    }

    @Test
    fun `a module that returns nothing is not an entry point`() {
        val error = harness(drawing("1"), modules = mapOf("detail" to "local x = 1")).createdError

        assertTrue("expected InvalidManifest, got $error", error is PluginError.InvalidManifest)
        val reason = (error as PluginError.InvalidManifest).reason
        assertTrue(reason, reason.contains("returned no table"))
    }

    @Test
    fun `a module that does not define the handler named is refused`() {
        val error = harness(drawing("1"), modules = mapOf("detail" to "return { build = 7 }")).createdError

        assertTrue("expected InvalidManifest, got $error", error is PluginError.InvalidManifest)
        val reason = (error as PluginError.InvalidManifest).reason
        assertTrue(reason, reason.contains("does not define 'build'"))
    }

    private companion object {
        val DETAIL_MODULE = """
            return { build = function(id)
              return { kind = "doc", rows = { { kind = "text", text = "real" } } }
            end }
        """.trimIndent()
    }
}
