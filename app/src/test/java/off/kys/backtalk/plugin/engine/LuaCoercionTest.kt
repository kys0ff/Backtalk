package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.ActionItem
import off.kys.backtalk.plugin.model.AccentToken
import off.kys.backtalk.plugin.model.AlignToken
import off.kys.backtalk.plugin.model.Avatar
import off.kys.backtalk.plugin.model.CardVariant
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.DensityToken
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.Layout
import off.kys.backtalk.plugin.model.Marker
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.referencedIds
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.plugin.testing.error
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Treats every Lua return value as untrusted input: shapes are checked, kinds are whitelisted and
 * numbers are clamped before the renderer ever sees them.
 */
class LuaCoercionTest {

    private fun harness(statements: String, limits: ApiLimits = ApiLimits()) = LuaPluginHarness(
        source = """
            meta = { id = "tester", title = "Tester", apiVersion = 2 }
            function build_feed()
            ${statements.prependIndent("  ")}
            end
            function build_detail(id) return { kind = "doc", body = {} } end
        """.trimIndent(),
        messages = emptyList(),
        limits = limits
    )

    private fun document(statements: String, limits: ApiLimits = ApiLimits()) =
        harness(statements, limits).feed()

    private fun failure(statements: String, limits: ApiLimits = ApiLimits()): PluginError =
        harness(statements, limits).feedResult().error()

    /** A feed whose single card contains [fields], so each rejection case is one line. */
    private fun cardDocument(fields: String) = cardHarness(fields).feed()

    private fun cardFailure(fields: String): PluginError = cardHarness(fields).feedResult().error()

    private fun cardHarness(fields: String) = harness(
        """
        return { kind = "doc", body = { { kind = "list", items = { { $fields } } } } }
        """
    )

    private fun literal(text: Text?): String? = (text?.ref as? TextRef.Literal)?.value

    /** A plugin whose whole declaration is [options] inside `meta.options`, so a case stays one table. */
    private fun optionsHarness(options: String, limits: ApiLimits = ApiLimits()) = LuaPluginHarness(
        source = """
            meta = { id = "tester", title = "T", apiVersion = 2, options = { $options } }
            function build_feed() return { kind = "doc", body = {} } end
        """.trimIndent(),
        messages = emptyList(),
        limits = limits
    )

    private fun declared(options: String): List<PluginOption> {
        val harness = optionsHarness(options)
        harness.createdError?.let { throw AssertionError("the declaration was rejected: $it") }
        return harness.manifest().options
    }

    private fun rejected(options: String, limits: ApiLimits = ApiLimits()): String {
        val error = requireNotNull(optionsHarness(options, limits).createdError) {
            "accepted: $options"
        }
        assertTrue("expected InvalidManifest, got $error", error is PluginError.InvalidManifest)
        return (error as PluginError.InvalidManifest).reason
    }

    @Test
    fun `a complete document keeps every field the renderer needs`() {
        val view = document(
            """
            local card = {
              kind = "card", id = "7", variant = "cell", avatar = "secondary", badge = 12,
              text = { kind = "text", from = "7", maxLines = 400, style = "headline" },
              media = { kind = "media", from = "7" },
              quoted = { kind = "quoted", from = "9", replyCount = 3,
                         onClick = { plugin = "other", focus = "9" } },
              actions = { { act = "copy", from = "7" },
                          { act = "label", label = "@string/threads_replies", icon = "x" } },
              onClick = { focus = "7" },
            }
            return { kind = "doc",
                     title = "@string/threads_title",
                     empty = { i18n = { en = "Nothing here", tr = "Burada yok" } },
                     body = { { kind = "grid", columns = 20, items = { card } } } }
            """
        )

        assertEquals(TextRef.Res("threads_title"), requireNotNull(view.title).ref)
        assertEquals(
            mapOf("en" to "Nothing here", "tr" to "Burada yok"),
            (requireNotNull(view.emptyText).ref as TextRef.Localized).values
        )

        val grid = view.body.single() as Layout.Grid
        assertEquals(6, grid.columns)

        val card = grid.items.single()
        assertEquals("7", card.id)
        assertEquals(CardVariant.CELL, card.variant)
        assertEquals(Avatar.PERSON_SECONDARY, card.avatar)
        assertEquals("12", literal(card.badge))
        assertEquals("7", requireNotNull(card.text).sourceId)
        assertEquals(40, requireNotNull(card.text).maxLines)
        assertEquals(TextTier.HEADLINE, requireNotNull(card.text).tier)
        assertEquals("7", requireNotNull(card.media).sourceId)

        val quoted = requireNotNull(card.quoted)
        assertEquals("9", quoted.sourceId)
        assertEquals(3L, quoted.replyCount)
        assertEquals("other", requireNotNull(quoted.onClick).pluginId)
        assertEquals("tester", requireNotNull(card.onClick).pluginId)
        assertEquals("7", requireNotNull(card.onClick).focusId)

        assertEquals(2, card.actions.size)
        val copy = card.actions[0] as ActionItem.Copy
        assertEquals("7", copy.sourceId)
        assertEquals("round_content_copy_24", copy.icon)
        val label = card.actions[1] as ActionItem.Label
        assertEquals(TextRef.Res("threads_replies"), requireNotNull(label.label).ref)
        assertEquals("x", label.icon)
    }

    @Test
    fun `defaults follow the card variant`() {
        val thread = document(
            """
            return { kind = "doc", body = { { kind = "thread", items = {
                     { kind = "card", id = "1" }, { kind = "card", id = "2" } } } } }
            """
        ).body.single() as Layout.Thread

        assertEquals(CardVariant.DETAIL_HEAD, thread.items[0].variant)
        assertEquals(CardVariant.DETAIL_REPLY, thread.items[1].variant)
        assertEquals(Avatar.PERSON_PRIMARY, thread.items[0].avatar)
        assertEquals(Avatar.PERSON_SECONDARY, thread.items[1].avatar)
        assertEquals(false, thread.items[0].connector)
        assertEquals(true, thread.items[1].connector)
        assertEquals(true, thread.items[0].divider)
        assertEquals(false, thread.items[1].divider)
        assertNull(thread.items[0].title)
    }

    @Test
    fun `a layout heads itself and can pin that heading`() {
        val body = document(
            """
            return { kind = "doc", body = {
                     { kind = "list", title = "Feed", sticky = true, items = { { kind = "card", id = "1" } } },
                     { kind = "thread", title = "Post", items = { { kind = "card", id = "1" } } },
                     { kind = "grid", title = "Cells", items = { { kind = "card", id = "1" } } },
                     { kind = "timeline", groups = {
                       { title = "March", sticky = true, items = { { kind = "card", id = "1" } } },
                       { items = {} } } } } }
            """
        ).body

        val feed = body[0] as Layout.Feed
        assertEquals("Feed", literal(feed.title))
        assertTrue(feed.sticky)
        assertEquals("Post", literal((body[1] as Layout.Thread).title))
        assertEquals(false, (body[1] as Layout.Thread).sticky)
        assertEquals("Cells", literal((body[2] as Layout.Grid).title))
        assertEquals(false, (body[2] as Layout.Grid).sticky)

        val timeline = body[3] as Layout.Timeline
        assertNull(timeline.title)
        assertEquals(false, timeline.sticky)
        assertTrue(timeline.groups[0].sticky)
        assertNull(timeline.groups[1].title)
        assertEquals(false, timeline.groups[1].sticky)
    }

    @Test
    fun `timestamps become native date arguments`() {
        val card = document(
            """
            return { kind = "doc", body = { { kind = "list", items = { {
                     kind = "card", id = "1", title = { text = "@string/threads_on", args = {
                       { ts = "5", date = "time" }, 42, "plain" } } } } } } }
            """
        ).feedCard()

        val args = requireNotNull(card.title).args
        assertEquals(TextArg.Timestamp("5", DateStyle.TIME), args[0])
        assertEquals(TextArg.Number(42L), args[1])
        assertEquals(TextArg.Literal("plain"), args[2])
    }

    @Test
    fun `a timestamp that names no date style is a plain date`() {
        val card = document(
            """
            return { kind = "doc", body = { { kind = "list", items = { {
                     kind = "card", id = "1", subtitle = { text = "@string/threads_on", args = { { ts = "5" } } } } } } } }
            """
        ).feedCard()

        assertEquals(TextArg.Timestamp("5", DateStyle.DATE), requireNotNull(card.subtitle).args.single())
    }

    @Test
    fun `timeline groups are read as titled feeds`() {
        val timeline = document(
            """
            return { kind = "doc", body = { { kind = "timeline", groups = {
                     { title = "March", items = { { kind = "card", id = "1" } } },
                     { items = {} } } } } }
            """
        ).body.single() as Layout.Timeline

        assertEquals("March", literal(timeline.groups[0].title))
        assertEquals(1, timeline.groups[0].items.size)
        assertNull(timeline.groups[1].title)
        assertEquals(emptyList<Any>(), timeline.groups[1].items)
    }

    @Test
    fun `malformed documents are rejected instead of guessed`() {
        val topLevel = listOf(
            "return nil" to "returned no document",
            """return { kind = "page" }""" to "expected kind 'doc'",
            """return { kind = "doc", body = 5 }""" to "body must be a table",
            """return { kind = "doc", body = { { kind = "list", items = 7 } } }"""
                to "items must be a table",
            """return { kind = "doc", body = { { items = {} } } }""" to "a layout needs a kind"
        )
        topLevel.forEach { (statement, fragment) ->
            assertInvalid(statement, fragment) { failure(statement) }
        }
    }

    @Test
    fun `malformed cards are rejected instead of guessed`() {
        val cards = listOf(
            "title = \"x\"" to "'id' is required",
            "kind = \"card\", id = \"1\", avatar = \"batman\"" to "unknown avatar",
            "kind = \"card\", id = \"1\", variant = \"tall\"" to "unknown card variant",
            "kind = \"card\", id = \"1\", appearance = { surface = \"bubble\" }" to "unknown surface",
            "kind = \"card\", id = \"1\", appearance = { align = \"middle\" }" to "unknown align",
            "kind = \"card\", id = \"1\", text = { kind = \"text\", from = \"1\", style = \"loud\" }"
                to "unknown text style",
            "kind = \"card\", id = \"1\", subtitle = { text = \"x\", args = { { ts = \"1\", date = \"thread\" } } }"
                to "unknown date style",
            "kind = \"card\", id = \"1\", quoted = { kind = \"text\", from = \"1\" }"
                to "expected kind 'quoted'",
            "kind = \"card\", id = \"1\", actions = { { act = \"delete\", from = \"1\" } }"
                to "unknown action",
            "kind = \"card\", id = \"1\", actions = { \"copy\" }" to "action must be a table",
            "kind = \"card\", id = \"1\", title = \"@string/not a key!\"" to "bad string key",
            "kind = \"card\", id = \"1\", title = true" to "must be text",
            "kind = \"card\", id = \"1\", onClick = { focus = \"9\" }" to null
        )
        cards.forEach { (fields, fragment) ->
            if (fragment == null) {
                // A card may open another plugin, so this shape has to survive.
                assertEquals("9", cardDocument(fields).feedCard().onClick?.focusId)
            } else {
                assertInvalid(fields, fragment) { cardFailure(fields) }
            }
        }
    }

    private fun assertInvalid(what: String, fragment: String, failure: () -> PluginError) {
        val error = failure()
        assertTrue("$what -> $error", error is PluginError.InvalidDocument)
        val reason = (error as PluginError.InvalidDocument).reason
        assertTrue("'$fragment' missing in '$reason'", reason.contains(fragment))
    }

    @Test
    fun `appearance tokens arrive as words the renderer owns`() {
        val card = cardDocument(
            """
            kind = "card", id = "1",
            appearance = { surface = "card", accent = "tertiary", tone = "muted", size = "prominent",
                           density = "roomy", shape = "pill", align = "center", divider = "inset" },
            text = { kind = "text", from = "1", style = "lead" }
            """.trimIndent()
        ).feedCard()

        val appearance = requireNotNull(card.appearance)
        assertEquals(SurfaceToken.CARD, appearance.surface)
        assertEquals(AccentToken.TERTIARY, appearance.accent)
        assertEquals(ToneToken.MUTED, appearance.tone)
        assertEquals(SizeToken.PROMINENT, appearance.size)
        assertEquals(DensityToken.ROOMY, appearance.density)
        assertEquals(ShapeToken.PILL, appearance.shape)
        assertEquals(AlignToken.CENTER, appearance.align)
        assertEquals(DividerToken.INSET, appearance.divider)
        assertEquals(TextTier.LEAD, requireNotNull(card.text).tier)

        val plain = cardDocument("""kind = "card", id = "1", text = { kind = "text", from = "1" }""").feedCard()
        assertNull(plain.appearance)
        assertEquals(TextTier.BODY, requireNotNull(plain.text).tier)

        val caption = cardDocument(
            """kind = "card", id = "1", text = { kind = "text", from = "1", style = "caption" }"""
        ).feedCard()
        assertEquals(TextTier.CAPTION, requireNotNull(caption.text).tier)
    }

    @Test
    fun `markers are names, deduplicated and bounded`() {
        val card = cardDocument(
            """kind = "card", id = "1", markers = { "pinned", "PINNED", "reminder" }"""
        ).feedCard()
        assertEquals(listOf(Marker.PINNED, Marker.REMINDER), card.markers)

        val plain = cardDocument("""kind = "card", id = "1" """).feedCard()
        assertEquals(emptyList<Marker>(), plain.markers)

        val rejections = listOf(
            """kind = "card", id = "1", markers = { "pinned", "boosted" }""" to "unknown marker",
            """kind = "card", id = "1", markers = { true }""" to "a marker must be a name",
            """kind = "card", id = "1", markers = { 7 }""" to "unknown marker '7'",
            """kind = "card", id = "1", markers = "pinned" """ to "markers must be a table"
        )
        rejections.forEach { (fields, fragment) ->
            assertInvalid(fields, fragment) { cardFailure(fields) }
        }

        val tooMany = failure(
            """
            return { kind = "doc", body = { { kind = "list", items = { {
                     kind = "card", id = "1", markers = { "pinned", "reminder", "edited" } } } } } }
            """,
            limits = ApiLimits().copy(maxListLength = 2)
        )
        assertTrue("$tooMany", tooMany is PluginError.TooLarge)
    }

    @Test
    fun `a quote block labels itself and a scroll stays inside the document`() {
        val view = document(
            """
            return { kind = "doc", body = { { kind = "list", items = { {
              kind = "card", id = "7",
              quoted = { kind = "quoted", from = "9", author = "@string/chat_you",
                         caption = { i18n = { en = "[Image]" } } },
              actions = { { act = "scroll_to", target = "9" },
                          { act = "open", plugin = "gallery" } },
            } } } } }
            """
        )
        val card = view.feedCard()

        val quoted = requireNotNull(card.quoted)
        assertEquals(TextRef.Res("chat_you"), requireNotNull(quoted.author).ref)
        assertEquals(
            "[Image]",
            (requireNotNull(quoted.caption).ref as TextRef.Localized).values["en"]
        )
        assertNull(quoted.onClick)

        val scroll = card.actions[0] as ActionItem.ScrollTo
        assertEquals("9", scroll.sourceId)
        assertEquals("round_arrow_downward_24", scroll.icon)

        val opening = card.actions[1] as ActionItem.Open
        assertEquals("gallery", opening.target.pluginId)
        assertEquals("", opening.target.focusId)

        // The feed an open points back to is not a message, so only the quote and the target remain.
        assertEquals(setOf("7", "9"), view.referencedIds())

        val withoutTarget = """kind = "card", id = "1", actions = { { act = "scroll_to" } }"""
        assertInvalid(withoutTarget, "'target' is required") { cardFailure(withoutTarget) }
    }

    @Test
    fun `overlong strings are cut and oversized lists are refused`() {
        val card = document(
            """
            return { kind = "doc", body = { { kind = "list", items = { {
                     kind = "card", id = "1", title = string.rep("x", 90000) } } } } }
            """
        ).feedCard()

        assertEquals(ApiLimits().maxTextLength, literal(card.title)?.length)

        val tooMany = failure(
            """
            local items = {}
            for i = 1, 500 do items[i] = { kind = "card", id = tostring(i) } end
            return { kind = "doc", body = { { kind = "list", items = items } } }
            """,
            limits = ApiLimits().copy(maxLayoutItems = 120)
        )
        assertTrue("$tooMany", tooMany is PluginError.TooLarge)
    }

    @Test
    fun `a manifest must describe this plugin`() {
        val cases = listOf(
            """{ id = "tester" }""" to "meta.title is required",
            """{ title = "T" }""" to "meta.id is required",
            """{ id = "Threads", title = "T" }""" to "must be lowercase",
            """{ id = "other", title = "T" }""" to "does not match",
            """{ id = "tester", title = "T", apiVersion = 1 }""" to "apiVersion 1",
            """{ id = "tester", title = "T", apiVersion = 99 }""" to "apiVersion 99"
        )

        cases.forEach { (meta, expectedFragment) ->
            val error = LuaPluginHarness(
                source = """
                    meta = $meta
                    function build_feed() return { kind = "doc", body = {} } end
                """.trimIndent(),
                messages = emptyList()
            ).createdError

            assertTrue(
                "$meta -> $error",
                error is PluginError.InvalidManifest &&
                    error.reason.contains(expectedFragment)
            )
        }
    }

    @Test
    fun `meta options arrive as the four kinds the app can draw`() {
        val options = declared(
            """
            { key = "feed_lines", kind = "number",  label = "@string/opt_lines",
              default = 5, min = 1, max = 40, integral = true },
            { key = "show_media", kind = "boolean", label = "@string/opt_media", default = false },
            { key = "feed_style", kind = "enum",    label = "Style", default = "lead",
              choices = { { value = "lead" }, { value = "body", label = "@string/opt_body" } } },
            { key = "note",       kind = "text",    label = "@string/opt_note", default = "hello" },
            """
        )

        assertEquals(listOf("feed_lines", "show_media", "feed_style", "note"), options.map(PluginOption::key))
        assertEquals(
            listOf(
                OptionValue.Number(5.0),
                OptionValue.Flag(false),
                OptionValue.Text("lead"),
                OptionValue.Text("hello")
            ),
            options.map(PluginOption::defaultValue)
        )

        val lines = options[0] as PluginOption.Number
        assertEquals(Text(TextRef.Res("opt_lines")), lines.label)
        assertEquals(5.0, lines.default, 0.0)
        assertEquals(1.0, lines.min, 0.0)
        assertEquals(40.0, lines.max, 0.0)
        assertEquals(true, lines.integral)

        assertEquals(false, (options[1] as PluginOption.Toggle).default)

        val style = options[2] as PluginOption.Choice
        assertEquals(listOf("lead", "body"), style.choices.map(PluginOption.Choice.Alt::value))
        // A choice with no label of its own is named by the value the script reads, so nothing here is
        // text the app invented and the plugin never asked for.
        assertEquals(Text(TextRef.Literal("lead")), style.choices[0].label)
        assertEquals(Text(TextRef.Res("opt_body")), style.choices[1].label)

        assertEquals("hello", (options[3] as PluginOption.TextEntry).default)
    }

    @Test
    fun `one broken option invalidates the whole manifest`() {
        val cases = listOf(
            """{ key = "a", kind = "colour", label = "L", default = 1 }""" to "unknown option kind 'colour'",
            """{ key = "a", label = "L", default = 1 }""" to "needs a kind",
            """{ key = "a", kind = "boolean", default = true }""" to "needs a label",
            """{ key = 7, kind = "boolean", label = "L", default = true }""" to "needs a 'key'",
            """{ key = "Days", kind = "boolean", label = "L", default = true }""" to "needs a 'key'",
            """{ key = "a", kind = "boolean", label = "L", default = 1 }""" to "needs a boolean default",
            """{ key = "a", kind = "boolean", label = "L", default = true },
               { key = "a", kind = "text", label = "L", default = "x" }""" to "duplicate option key 'a'",
            """{ key = "a", kind = "number", label = "L", default = "seven" }""" to "needs a numeric default",
            """{ key = "a", kind = "number", label = "L", default = 50, min = 1, max = 40 }""" to
                "outside 1.0..40.0",
            """{ key = "a", kind = "number", label = "L", default = 5, min = 40, max = 1 }""" to
                "low one first",
            """{ key = "a", kind = "number", label = "L", default = 5, min = -1e9 }""" to "finite bounds",
            """{ key = "a", kind = "enum", label = "L", default = "x", choices = {} }""" to
                "offers nothing to choose",
            """{ key = "a", kind = "enum", label = "L", default = "y",
                 choices = { { value = "x" } } }""" to "which it never offers",
            """{ key = "a", kind = "enum", label = "L", default = "x",
                 choices = { { value = "x" }, { value = "x" } } }""" to "the same value twice",
            """{ key = "a", kind = "enum", label = "L", default = "x",
                 choices = { { label = "x" } } }""" to "needs a value",
            """{ key = "a", kind = "text", label = "L", default = string.rep("x", 65) }""" to
                "defaults to over 64 characters"
        )

        cases.forEach { (option, fragment) ->
            val reason = rejected(option)
            assertTrue("$option -> $reason", reason.contains(fragment))
        }

        // The cap is a cap, not a clamp: a plugin that offers more than the screen can hold does not load.
        val crowded = (1..13).joinToString(separator = ", ") { index ->
            """{ key = "k$index", kind = "boolean", label = "L", default = true }"""
        }
        val reason = rejected(crowded, ApiLimits().copy(maxOptionsPerPlugin = 12))
        assertTrue(reason, reason.contains("options exceeds 12"))
    }

    @Test
    fun `manifest defaults are sensible`() {
        val manifest = LuaPluginHarness(
            source = """
                meta = { id = "tester", title = "T" }
                function build_feed() return { kind = "doc", body = {} } end
            """.trimIndent(),
            messages = emptyList()
        ).manifest()

        assertEquals("tester", manifest.id)
        assertEquals(Text(TextRef.Literal("T")), manifest.title)
        assertEquals(100, manifest.order)
        assertEquals(true, manifest.enabledByDefault)
        assertEquals(LuaCoercion.API_VERSION, manifest.apiVersion)
        assertEquals("round_thread_24px", manifest.icon)
        assertEquals(emptyList<PluginOption>(), manifest.options)
    }
}

private fun ViewDocument.feedCard() = (body.single() as Layout.Feed).items.single()
