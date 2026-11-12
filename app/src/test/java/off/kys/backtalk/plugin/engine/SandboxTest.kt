package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.NodeMedia
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginMessage
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.plugin.testing.error
import off.kys.backtalk.plugin.testing.firstLiteral
import off.kys.backtalk.plugin.testing.pluginDocument
import off.kys.backtalk.plugin.testing.pluginManifest
import off.kys.backtalk.plugin.testing.pluginMessage
import off.kys.backtalk.plugin.testing.pluginReturning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * Pins what the sandbox really guarantees: which Lua libraries exist, which doors are closed, and
 * which ceilings stop a script before it can hurt the app.
 */
class SandboxTest {

    private fun harness(
        body: String,
        messages: List<PluginMessage> = emptyList(),
        limits: ApiLimits = ApiLimits(),
        instructionBudget: Long = ApiLimits.DEFAULT_INSTRUCTION_BUDGET,
        deadlineMillis: Long = ApiLimits.DEFAULT_DEADLINE_MILLIS
    ) = LuaPluginHarness(
        module = pluginReturning(body),
        messages = messages,
        limits = limits,
        instructionBudget = instructionBudget,
        deadlineMillis = deadlineMillis
    )

    /** A plugin whose whole document is written by the test, for shape errors. */
    private fun documentHarness(document: String) = LuaPluginHarness(
        module = pluginDocument(document),
        messages = emptyList()
    )

    /** A one-row document displaying [expression], so a probe of the runtime stays a line. */
    private fun probe(expression: String) = """return doc({ { kind = "text", text = $expression } })"""

    @Test
    fun `the installed lua libraries behave`() {
        val document = harness(
            """
            local parts = { string.upper("ab"), table.concat({ "x", "y" }, "-"),
                            tostring(math.floor(3.7)), tostring(2 + 3) }
            table.insert(parts, tostring(pcall(function() error("boom") end)))
            return doc({ { kind = "text", text = table.concat(parts, "|") } })
            """
        ).feed()

        assertEquals("AB|x-y|3|5|false", document.firstLiteral())
    }

    @Test
    fun `table sorting is available to plugins`() {
        val document = harness(
            """
            local rows = { { n = 3 }, { n = 1 }, { n = 2 } }
            table.sort(rows, function(a, b) return a.n < b.n end)
            return doc({ { kind = "text", text = tostring(rows[1].n) } })
            """
        ).feed()

        assertEquals("1", document.firstLiteral())
    }

    @Test
    fun `java file os module and environment doors are closed`() {
        val document = harness(
            """
            local reachable = { class = class, import = import, java = java, luajava = luajava,
                               io = io, os = os, package = package, coroutine = coroutine,
                               debug = debug, load = load, loadfile = loadfile, dofile = dofile,
                               print = print, _G = _G }
            local open = ""
            for name, value in pairs(reachable) do
              if value ~= nil then open = open .. name .. " " end
            end
            return doc({ { kind = "text", text = open } })
            """
        ).feed()

        // Everything the sandbox owns is named, and the only way out of a document is a returned table.
        assertEquals("", document.firstLiteral())
    }

    /**
     * `require` is the one door that opened with packages: it exists, and it is the sandbox's own
     * function rather than Lua's `package`-backed one, which is absent along with everything above.
     */
    @Test
    fun `require is the package's own module door`() {
        val document = harness(
            """
            local found = pcall(require, "no such module")
            return doc({ { kind = "text", text = type(require) .. "/" .. type(package) .. "/" .. tostring(found) } })
            """
        ).feed()

        assertEquals("function/nil/false", document.firstLiteral())
    }

    @Test
    fun `a runaway loop is stopped by the instruction budget`() {
        val failure = harness("while true do end", instructionBudget = 200_000).feedResult().error()

        assertTrue("expected OutOfBudget, got $failure", failure is PluginError.OutOfBudget)
    }

    @Test
    fun `a slow script is stopped by the deadline`() {
        val failure = harness(
            "local total = 0 while true do total = total + 1 end",
            instructionBudget = Long.MAX_VALUE,
            deadlineMillis = 120
        ).feedResult().error()

        assertTrue("expected OutOfBudget, got $failure", failure is PluginError.OutOfBudget)
    }

    @Test
    fun `message ids survive as exact strings`() {
        val huge = "9223372036854775806"
        val document = harness(
            """
            local found = journal.byId("$huge")
            return doc({ { kind = "text", text = tostring(found.id == "$huge") },
                         { kind = "media", from = found.id } })
            """,
            messages = listOf(pluginMessage(huge, 1_000L, seq = 0))
        ).feed()

        assertEquals("true", document.firstLiteral())
        assertEquals(huge, (document.rows[1] as NodeMedia).sourceId)
    }

    @Test
    fun `rows beyond the cap are dropped and reported`() {
        val messages = listOf(
            pluginMessage("1", 1_000L, seq = 0),
            pluginMessage("2", 2_000L, seq = 1),
            pluginMessage("3", 3_000L, seq = 2)
        )
        val document = harness(
            probe("""tostring(journal.count()) .. "/" .. tostring(journal.truncated)"""),
            messages = messages,
            limits = ApiLimits().copy(maxRows = 2)
        ).feed()

        assertEquals("2/true", document.firstLiteral())
    }

    @Test
    fun `the journal filters pinned rows, reminders and a time window`() {
        val messages = listOf(
            pluginMessage("1", 1_000L, seq = 0),
            pluginMessage("2", 2_000L, seq = 1, isPinned = true),
            pluginMessage("3", 3_000L, seq = 2, isReminder = true)
        )
        val document = harness(
            """
            local function ids(rows)
              local out = {}
              for _, m in ipairs(rows) do out[#out + 1] = m.id end
              return table.concat(out, ",")
            end
            return doc({ { kind = "text", text =
                ids(journal.pinned()) .. "|" .. ids(journal.reminders()) .. "|" ..
                ids(journal.between(1000, 3000)) } })
            """,
            messages = messages
        ).feed()

        assertEquals("2|3|1,2", document.firstLiteral())

        // A row the snapshot dropped is not searched, even when it would have matched.
        val capped = harness(
            probe("tostring(#journal.pinned())"),
            messages = messages,
            limits = ApiLimits().copy(maxRows = 1)
        ).feed()

        assertEquals("0", capped.firstLiteral())
    }

    @Test
    fun `the journal indexes itself by the field a plugin names`() {
        val messages = listOf(
            pluginMessage("1", 1_000L, seq = 0),
            pluginMessage("2", 2_000L, seq = 1, repliedToId = "1"),
            pluginMessage("3", 3_000L, seq = 2, repliedToId = "1", isReminder = true),
            pluginMessage("4", 4_000L, seq = 3, repliedToId = "2"),
            pluginMessage("5", 5_000L, seq = 4, mediaType = "image", isPinned = true)
        )
        val document = harness(
            """
            local function ids(rows)
              local out = {}
              for _, m in ipairs(rows or {}) do out[#out + 1] = m.id end
              return table.concat(out, ",")
            end
            local replies = journal.groupedBy("repliedToId")
            return doc({ { kind = "text", text =
                ids(replies["1"]) .. "|" .. ids(replies["2"]) .. "|" ..
                ids(journal.groupedBy("mediaType")["image"]) .. "|" ..
                ids(journal.groupedBy("isReminder")[true]) .. "|" ..
                ids(journal.groupedBy("isPinned")[true]) .. "/" .. ids(journal.groupedBy("isPinned")[false]) ..
                "|" .. tostring(replies == journal.groupedBy("repliedToId")) } })
            """,
            messages = messages
        ).feed()

        assertEquals("2,3|4|5|3|5/1,2,3,4|true", document.firstLiteral())

        // A message nobody replies to has no bucket, and rows the cap dropped are never indexed.
        val outside = harness(
            """
            local replies = journal.groupedBy("repliedToId")
            return doc({ { kind = "text", text =
                tostring(replies["5"]) .. "/" .. tostring(#(replies["1"] or {})) } })
            """,
            messages = messages,
            limits = ApiLimits().copy(maxRows = 2)
        ).feed()

        assertEquals("nil/1", outside.firstLiteral())
    }

    @Test
    fun `grouping refuses a field the API does not offer`() {
        val failure = harness(probe("""journal.groupedBy("text")""")).feedResult().error()

        assertTrue("expected ScriptFailed, got $failure", failure is PluginError.ScriptFailed)
        val reason = (failure as PluginError.ScriptFailed).reason
        assertTrue("the reason should name the groupable fields, got $reason", "repliedToId" in reason)
    }

    @Test
    fun `a message states its own state instead of leaving a script to guess from nil`() {
        val document = harness(
            """
            local picture = journal.byId("1")
            local voice = journal.byId("2")
            return doc({ { kind = "text", text =
                tostring(picture.isPinned) .. "/" .. tostring(picture.isReminder) .. "/" ..
                tostring(picture.hasMedia) .. "/" .. tostring(picture.mediaCount) .. "/" ..
                tostring(voice.hasVoice) .. "/" .. tostring(voice.hasMedia) } })
            """,
            messages = listOf(
                pluginMessage("1", 1_000L, seq = 0, mediaPath = "/tmp/a.png"),
                pluginMessage("2", 2_000L, seq = 1, voicePath = "/tmp/b.m4a")
            )
        ).feed()

        assertEquals("false/false/true/1/true/false", document.firstLiteral())
    }

    @Test
    fun `host names the local day and the ceilings a script has to fit`() {
        val limits = ApiLimits().copy(maxRows = 7, maxButtons = 3, maxLayoutItems = 11)
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            val noon = 1_709_294_400_000L
            val midnight = 1_709_251_200_000L
            val day = harness(
                """
                local bounds = host.dayBounds($noon)
                return doc({ { kind = "text", text =
                    tostring(bounds.from == $midnight) .. "/" ..
                    tostring(bounds.to == ${midnight + 86_400_000L}) } })
                """
            ).feed()

            assertEquals("true/true", day.firstLiteral())

            val ceilings = harness(
                probe(
                    """tostring(
                        host.maxRows() == ${limits.maxRows} and host.maxNodes() == ${limits.maxNodes} and
                        host.maxDepth() == ${limits.maxDepth} and
                        host.maxChildren() == ${limits.maxChildren} and
                        host.maxText() == ${limits.maxTextLength} and
                        host.maxButtons() == ${limits.maxButtons} and
                        host.maxItems() == ${limits.maxLayoutItems} and
                        host.maxFlex() == ${limits.maxFlex} and
                        host.maxColumns() == ${limits.maxColumns} and
                        host.maxLines() == ${limits.maxLines})"""
                ),
                limits = limits
            ).feed()

            assertEquals("true", ceilings.firstLiteral())
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun `a document over the node cap is rejected`() {
        val failure = harness(
            """
            local rows = {}
            for i = 1, 40 do rows[i] = { kind = "text", text = tostring(i) } end
            return doc(rows)
            """,
            limits = ApiLimits().copy(maxNodes = 6)
        ).feedResult().error()

        assertTrue("expected TooLarge, got $failure", failure is PluginError.TooLarge)
    }

    @Test
    fun `a document over the row cap is rejected`() {
        val failure = harness(
            """
            local rows = {}
            for i = 1, 9 do rows[i] = { kind = "text", text = tostring(i) } end
            return doc(rows)
            """,
            limits = ApiLimits().copy(maxLayoutItems = 8)
        ).feedResult().error()

        assertTrue("expected TooLarge, got $failure", failure is PluginError.TooLarge)
    }

    @Test
    fun `an unknown node kind is rejected`() {
        val failure = documentHarness(
            """{ kind = "doc", title = "T", rows = { { kind = "carousel" } } }"""
        ).feedResult().error()

        assertTrue("expected InvalidDocument, got $failure", failure is PluginError.InvalidDocument)
    }

    @Test
    fun `a script that errors is reported instead of crashing`() {
        val failure = harness("""error("nope")""").feedResult().error()

        assertTrue("expected ScriptFailed, got $failure", failure is PluginError.ScriptFailed)
    }

    @Test
    fun `a syntax error is reported without running anything`() {
        val harness = LuaPluginHarness(module = "this is not lua at all", messages = emptyList())

        val failure = harness.createdError
        assertTrue("expected CompileFailed, got $failure", failure is PluginError.CompileFailed)
    }

    @Test
    fun `a plugin whose entry module returns nothing is rejected`() {
        val harness = LuaPluginHarness(
            module = "local function build_feed() return {} end",
            messages = emptyList()
        )

        val failure = harness.createdError
        assertTrue(
            "expected InvalidManifest, got $failure",
            failure is PluginError.InvalidManifest
        )
    }

    @Test
    fun `config reads what the user answered`() {
        val document = configHarness(
            probe(
                """tostring(config.boolean("flag")) .. "/" .. tostring(config.number("count")) .. "/" ..
                    config.text("word") .. "/" .. config.text("tier")"""
            ),
            answers = mapOf(
                "flag" to OptionValue.Flag(true),
                "count" to OptionValue.Number(12.0),
                "word" to OptionValue.Text("dear diary"),
                "tier" to OptionValue.Text("lead")
            )
        ).feed()

        assertEquals("true/12/dear diary/lead", document.firstLiteral())
    }

    @Test
    fun `config answers with the declared default while the user has said nothing`() {
        val document = configHarness(
            probe(
                """tostring(config.boolean("flag")) .. "/" .. tostring(config.number("count")) .. "/" ..
                    config.text("word") .. "/" .. config.text("tier")"""
            )
        ).feed()

        assertEquals("false/5/hi/body", document.firstLiteral())
    }

    @Test
    fun `config offers four read accessors and nothing else`() {
        val document = configHarness(
            """
            local offered = {}
            for name in pairs(config) do offered[#offered + 1] = name end
            table.sort(offered)
            local declared = {}
            for _, name in ipairs(config.keys()) do declared[#declared + 1] = name end
            table.sort(declared)
            return doc({ { kind = "text", text =
                table.concat(offered, ",") .. "#" .. table.concat(declared, ",") } })
            """
        ).feed()

        // No setter, and no fifth door: writing is the app's job, so a script cannot answer its own options.
        assertEquals("boolean,keys,number,text#count,flag,tier,word", document.firstLiteral())
    }

    @Test
    fun `an option the plugin never declared reads nil`() {
        val document = configHarness(
            probe(
                """tostring(config.number("archive_days")) .. "/" .. tostring(config.text("archive_days"))"""
            )
        ).feed()

        assertEquals("nil/nil", document.firstLiteral())
    }

    @Test
    fun `reading an option as the wrong kind stops the script`() {
        val failure = configHarness(probe("""config.text("count")""")).feedResult().error()

        assertTrue("expected ScriptFailed, got $failure", failure is PluginError.ScriptFailed)
        val reason = (failure as PluginError.ScriptFailed).reason
        assertTrue("the reason should name the declared kind, got $reason", "number" in reason)
    }

    @Test
    fun `an answer is only readable while a build is running`() {
        val harness = configHarness(
            "return doc({})",
            chunk = """local early = config.number("count")"""
        )

        val failure = harness.createdError
        assertTrue("expected ScriptFailed, got $failure", failure is PluginError.ScriptFailed)
    }

    @Test
    fun `what a script writes onto config is not what config reads`() {
        val document = configHarness(
            """
            config.word = "forged"
            config.count = 999
            return doc({ { kind = "text", text =
                config.text("word") .. "/" .. tostring(config.number("count")) } })
            """
        ).feed()

        // The answers live with the host and arrive with each build, so fields a script adds to the table
        // are nothing but scribble: they cannot replace an answer, let alone reach the app.
        assertEquals("hi/5", document.firstLiteral())
    }

    /**
     * Two plugins that declare the very same key. Scoping is structural rather than a check inside a
     * lookup — a build is handed the resolved answers of exactly one plugin — so this is the door a script
     * would use to read its neighbour if the design let it.
     */
    @Test
    fun `one plugin never reads another plugin's answers`() {
        assertEquals("alpha/3", scoped("alpha", 3.0).feed().firstLiteral())
        assertEquals("beta/8", scoped("beta", 8.0).feed().firstLiteral())
    }

    private fun scoped(pluginId: String, answer: Double) = LuaPluginHarness(
        pluginId = pluginId,
        manifest = pluginManifest(
            pluginId,
            fields = """options = {
                { key = "count", kind = "number", label = "c", default = 1, min = 1, max = 40 }
            }"""
        ),
        module = pluginDocument(
            """{ kind = "doc", rows = { { kind = "text",
                text = "$pluginId/" .. tostring(config.number("count")) } } }"""
        ),
        messages = emptyList(),
        answers = mapOf("count" to OptionValue.Number(answer))
    )

    /**
     * A plugin that declares one option of every kind. [answers] stands in for what the user clicked,
     * exactly as the store would hand it to a build.
     */
    private fun configHarness(
        body: String,
        answers: Map<String, OptionValue> = emptyMap(),
        chunk: String = ""
    ) = LuaPluginHarness(
        manifest = pluginManifest(
            "tester",
            fields = """options = {
                { key = "flag", kind = "boolean", label = "f", default = false },
                { key = "count", kind = "number", label = "c", default = 5, min = 1, max = 40, integral = true },
                { key = "word", kind = "text", label = "w", default = "hi" },
                { key = "tier", kind = "enum", label = "t", default = "body",
                  choices = { { value = "body" }, { value = "lead" } } }
            }"""
        ),
        module = pluginReturning(body, atLoad = chunk),
        messages = emptyList(),
        answers = answers
    )
}
