package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.AccentToken
import off.kys.backtalk.plugin.model.AlignToken
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.FitToken
import off.kys.backtalk.plugin.model.HostAction
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.JustifyToken
import off.kys.backtalk.plugin.model.Marker
import off.kys.backtalk.plugin.model.NodeBox
import off.kys.backtalk.plugin.model.NodeButton
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeChip
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeDate
import off.kys.backtalk.plugin.model.NodeGrid
import off.kys.backtalk.plugin.model.NodeIcon
import off.kys.backtalk.plugin.model.NodeList
import off.kys.backtalk.plugin.model.NodeMarker
import off.kys.backtalk.plugin.model.NodeMedia
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeRule
import off.kys.backtalk.plugin.model.NodeSpace
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PlaceToken
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.RuleOrientation
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.plugin.model.WeightToken
import off.kys.backtalk.plugin.model.referencedIds
import off.kys.backtalk.plugin.model.referencedIcons
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.plugin.testing.MAIN_MODULE
import off.kys.backtalk.plugin.testing.error
import off.kys.backtalk.plugin.testing.pluginManifest
import off.kys.backtalk.plugin.testing.pluginReturning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Treats every Lua return value as untrusted input: node kinds and property names are whitelisted, token
 * words come from closed vocabularies, structural numbers are clamped and every count is capped, so the
 * renderer only ever receives a tree it can draw.
 */
class LuaCoercionTest {

    private fun harness(statements: String, limits: ApiLimits = ApiLimits()) = LuaPluginHarness(
        module = pluginReturning(statements),
        messages = emptyList(),
        limits = limits
    )

    private fun document(statements: String, limits: ApiLimits = ApiLimits()) =
        harness(statements, limits).feed()

    private fun failure(statements: String, limits: ApiLimits = ApiLimits()): PluginError =
        harness(statements, limits).feedResult().error()

    /** A document whose only row is [fields], so each case about one node stays one table. */
    private fun rowDocument(fields: String, limits: ApiLimits = ApiLimits()) =
        harness("""return doc({ { $fields } })""", limits).feed()

    private fun rowFailure(fields: String, limits: ApiLimits = ApiLimits()): PluginError =
        harness("""return doc({ { $fields } })""", limits).feedResult().error()

    private fun row(fields: String, limits: ApiLimits = ApiLimits()): ViewNode =
        rowDocument(fields, limits).rows.single()

    /** A one-row document that rejects [fields] because it is not a node the grammar has. */
    private fun assertRowRejected(fields: String, fragment: String) {
        assertInvalid(fields, fragment) { rowFailure(fields) }
    }

    private fun literal(text: Text?): String? = (text?.ref as? TextRef.Literal)?.value

    private fun staticText(node: ViewNode): TextContent.Static =
        requireNotNull((node as NodeText).value as? TextContent.Static)

    /** A package whose manifest declares [options], so a case stays one table. */
    private fun optionsHarness(options: String, limits: ApiLimits = ApiLimits()) = LuaPluginHarness(
        manifest = pluginManifest("tester", fields = "options = { $options }"),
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
    fun `a complete document arrives as the tree it was written as`() {
        val view = document(
            """
            return { kind = "doc",
                     title = { i18n = { en = "Threads", es = "Hilos" } },
                     empty = { i18n = { en = "Nothing here", tr = "Burada yok" } },
                     rows = {
                       { kind = "list", key = "feed", title = "Feed", sticky = true,
                         gap = "normal", pad = "roomy", surface = "card", shape = "pill",
                         children = {
                           { kind = "button", key = "open", verb = "open", plugin = "other", focus = "9",
                             label = "Open", icon = "asset:thread.svg",
                             surface = "outline", size = "prominent",
                             children = {
                               { kind = "icon", name = "asset:person.svg", pad = "normal",
                                 surface = "primary_container", shape = "PILL", size = "compact" },
                               { kind = "column", flex = 1, gap = "tight", align = "stretch", tone = "muted",
                                 children = {
                                   { kind = "text", tier = "caption",
                                     text = { i18n = { en = "On", tr = "Acık" },
                                              args = { { ts = "5", date = "time" }, 42, "plain" } } },
                                   { kind = "text", from = "7", lines = 400 } } },
                               { kind = "media", from = "7", flex = 2 } } },
                           { kind = "row", justify = "space_around", accent = "tertiary", children = {
                             { kind = "chip", text = 12, icon = "asset:chat.svg" },
                             { kind = "marker", state = "pinned", from = "7" },
                             { kind = "date", from = "7", date = "full" },
                             { kind = "rule", dir = "vertical", inset = true },
                             { kind = "space", flex = 3 },
                             { kind = "box", place = "bottom_end", pad = "tight",
                               children = { { kind = "text", text = "over" } } } } } } },
                       { kind = "grid", columns = 9, children = { { kind = "text", text = "cell", span = 40 } } } } }
            """
        )

        assertEquals(
            mapOf("en" to "Threads", "es" to "Hilos"),
            (requireNotNull(view.title).ref as TextRef.Localized).values
        )
        assertEquals(
            mapOf("en" to "Nothing here", "tr" to "Burada yok"),
            (requireNotNull(view.emptyText).ref as TextRef.Localized).values
        )

        val feed = view.rows[0] as NodeList
        assertEquals("feed", feed.key)
        assertEquals("Feed", literal(feed.title))
        assertTrue(feed.sticky)
        assertEquals(SpacingToken.NORMAL, feed.style.gap)
        assertEquals(SpacingToken.ROOMY, feed.style.pad)
        assertEquals(SurfaceToken.CARD, feed.style.surface)
        assertEquals(ShapeToken.PILL, feed.style.shape)

        val opening = feed.children[0] as NodeButton
        assertEquals("open", opening.key)
        assertEquals(HostAction.Open(OpenTarget("other", "9")), opening.action)
        assertEquals(Text(TextRef.Literal("Open")), opening.label)
        assertEquals(IconRef("thread.svg"), opening.icon)
        assertEquals(SurfaceToken.OUTLINE, opening.style.surface)
        assertEquals(SizeToken.PROMINENT, opening.style.size)

        val avatar = opening.children[0] as NodeIcon
        assertEquals(IconRef("person.svg"), avatar.name)
        assertEquals(SurfaceToken.PRIMARY_CONTAINER, avatar.style.surface)
        assertEquals(ShapeToken.PILL, avatar.style.shape)
        assertEquals(SizeToken.COMPACT, avatar.style.size)

        val column = opening.children[1] as NodeColumn
        assertEquals(1, column.style.flex)
        assertEquals(AlignToken.STRETCH, column.style.align)
        assertEquals(ToneToken.MUTED, column.style.tone)

        val heading = staticText(column.children[0])
        assertEquals(TextTier.CAPTION, (column.children[0] as NodeText).tier)
        assertEquals(
            mapOf("en" to "On", "tr" to "Acık"),
            (heading.text.ref as TextRef.Localized).values
        )
        assertEquals(
            listOf(TextArg.Timestamp("5", DateStyle.TIME), TextArg.Number(42L), TextArg.Literal("plain")),
            heading.text.args
        )
        val body = column.children[1] as NodeText
        assertEquals(TextContent.FromMessage("7", 40), body.value)
        assertEquals(TextTier.BODY, body.tier)

        val media = opening.children[2] as NodeMedia
        assertEquals("7", media.sourceId)
        assertEquals(2, media.style.flex)

        val actions = feed.children[1] as NodeRow
        assertEquals(JustifyToken.SPACE_AROUND, actions.style.justify)
        assertEquals(AccentToken.TERTIARY, actions.style.accent)

        val chip = actions.children[0] as NodeChip
        assertEquals("12", literal(chip.label))
        assertEquals(IconRef("chat.svg"), chip.icon)
        assertEquals(Marker.PINNED, (actions.children[1] as NodeMarker).state)

        val date = actions.children[2] as NodeDate
        assertEquals("7", date.sourceId)
        assertEquals(DateStyle.FULL, date.dateStyle)
        assertEquals(TextTier.CAPTION, date.tier)

        val rule = actions.children[3] as NodeRule
        assertEquals(RuleOrientation.VERTICAL, rule.orientation)
        assertEquals(true, rule.inset)

        val space = actions.children[4] as NodeSpace
        assertEquals(3, space.style.flex)
        // A gap that names no word still means room, so the default step rather than nothing.
        assertEquals(SpacingToken.NORMAL, space.style.gap)

        val box = actions.children[5] as NodeBox
        assertEquals(PlaceToken.BOTTOM_END, box.style.place)
        assertEquals("over", literal(staticText(box.children.first()).text))

        val grid = view.rows[1] as NodeGrid
        assertEquals(6, grid.columns)
        assertEquals(6, grid.children.single().style.span)
    }

    @Test
    fun `a node the script says nothing about takes the plainest style`() {
        val text = row("""kind = "text", text = "x" """) as NodeText

        assertEquals(NodeStyle(), text.style)
        assertEquals(TextTier.BODY, text.tier)
        assertNull(text.key)
        assertEquals(false, text.sticky)

        val plain = row("""kind = "row" """) as NodeRow
        assertEquals(emptyList<ViewNode>(), plain.children)
        assertEquals(NodeStyle(), plain.style)
    }

    @Test
    fun `a timestamp argument becomes the native date the renderer formats`() {
        val args = staticText(
            row(
                """kind = "text", text = { text = "On", args = { { ts = "5" } } }"""
            )
        ).text.args

        assertEquals(listOf(TextArg.Timestamp("5", DateStyle.DATE)), args)
    }

    @Test
    fun `structural numbers are the only numbers a node takes`() {
        val stretched = row("""kind = "text", text = "x", flex = 99""") as NodeText
        assertEquals(ApiLimits().maxFlex, stretched.style.flex)

        val negative = row("""kind = "row", flex = -3""") as NodeRow
        assertEquals(0, negative.style.flex)

        val oneLine = row("""kind = "text", from = "7", lines = 0""") as NodeText
        assertEquals(1, (oneLine.value as TextContent.FromMessage).maxLines)

        val uncapped = row("""kind = "text", from = "7" """) as NodeText
        assertNull((uncapped.value as TextContent.FromMessage).maxLines)

        val grid = row(
            """kind = "grid", columns = 4, children = {
                 { kind = "space", span = 40 }, { kind = "space", span = 2 } }"""
        ) as NodeGrid
        assertEquals(4, grid.columns)
        assertEquals(4, grid.children[0].style.span)
        assertEquals(2, grid.children[1].style.span)

        // A grid says how many columns it has and its children say how many they take; nowhere else.
        rowDocument("""kind = "grid", children = { { kind = "text", text = "x" } }""")

        val cases = listOf(
            """kind = "text", text = "x", columns = 2""" to "unknown property 'columns' on a text",
            """kind = "text", text = "x", span = 2""" to "unknown property 'span' on a text",
            """kind = "grid", columns = "two" """ to "'columns' must be a number",
            """kind = "text", text = "x", lines = "many" """ to "'lines' must be a number",
            """kind = "text", text = "x", flex = "wide" """ to "'flex' must be a number"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `a size or a colour in a token is refused, not ignored`() {
        val cases = listOf(
            """kind = "text", text = "x", pad = 12""" to "'pad' must be a word the renderer knows, got number",
            """kind = "row", gap = "12dp" """ to "'gap' takes a token word",
            """kind = "column", pad = "1.5 sp" """ to "'pad' takes a token word",
            """kind = "box", surface = "#ff8800" """ to "'surface' takes a token word",
            """kind = "icon", name = "round_person_24", accent = "rgb(255, 0, 0)" """
                to "'accent' takes a token word",
            """kind = "chip", text = "x", size = "32px" """ to "'size' takes a token word",
            """kind = "text", text = "x", flex = "wide" """ to "'flex' must be a number",
            """kind = "text", text = "x", tier = "loud" """ to "unknown tier 'loud'",
            """kind = "row", align = "middle" """ to "unknown align 'middle'",
            """kind = "box", place = "middle" """ to "unknown place 'middle'"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `a property its kind does not know stops the build`() {
        val cases = listOf(
            """kind = "media", from = "7", tier = "body" """ to "unknown property 'tier' on a media",
            """kind = "media", from = "7", surface = "card" """ to "unknown property 'surface' on a media",
            """kind = "row", sticky = true""" to "unknown property 'sticky' on a row",
            """kind = "list", children = {}, align = "center" """ to "unknown property 'align' on a list",
            """kind = "text", text = "x", maxLines = 4""" to "unknown property 'maxLines' on a text",
            """kind = "button", verb = "inert", style = "card" """ to "unknown property 'style' on a button",
            """kind = "rule", dir = "vertical", inset = "yes" """ to "'inset' must be true or false",
            """kind = "list", children = {}, sticky = "pinned" """ to "'sticky' must be true or false"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `a stream is a row of the document and never a box inside one`() {
        val cases = listOf(
            """kind = "row", children = { { kind = "list", children = {} } }"""
                to "must be a direct child of the document",
            """kind = "column", children = { { kind = "grid", children = {} } }"""
                to "must be a direct child of the document",
            """kind = "list", children = { { kind = "list", children = {} } }"""
                to "cannot nest in another stream",
            """kind = "grid", children = { { kind = "list", children = {} } }"""
                to "cannot nest in another stream",
            """kind = "button", verb = "inert", children = { { kind = "list", children = {} } }"""
                to "must be a direct child of the document"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `the widget layer is gone and every primitive in it is named`() {
        val failure = rowFailure("""kind = "gallery", id = "7", text = "x" """)

        assertTrue("$failure", failure is PluginError.InvalidDocument)
        val reason = (failure as PluginError.InvalidDocument).reason
        assertTrue(reason, reason.contains("unknown node kind 'gallery'"))
        // The whole vocabulary is named, so a script written against another grammar knows what to write.
        listOf("list", "grid", "row", "column", "box", "card", "button", "text", "icon", "chip", "marker",
            "media", "date", "rule", "space").forEach { kind ->
            assertTrue("'$kind' missing in '$reason'", kind in reason)
        }
    }

    @Test
    fun `a card is a box that frames itself and may lead somewhere`() {
        val opening = row(
            """kind = "card", key = "card", verb = "open", focus = "7", divider = "hairline",
               pad_start = "wide", pad_bottom = "normal", surface = "outline",
               children = { { kind = "text", text = "x" } }"""
        ) as NodeCard
        assertEquals(HostAction.Open(OpenTarget("tester", "7")), opening.action)
        assertEquals(DividerToken.HAIRLINE, opening.divider)
        assertEquals(SpacingToken.WIDE, opening.style.padStart)
        assertEquals(SpacingToken.NORMAL, opening.style.padBottom)
        assertEquals(SurfaceToken.OUTLINE, opening.style.surface)
        assertEquals(TextRef.Literal("x"), staticText(opening.children.single()).text.ref)

        // A card with no verb is only a box: nothing to tap, so nothing to promise the reader.
        val plain = row("""kind = "card", divider = "solid", children = { { kind = "space", gap = "tight" } }""")
            as NodeCard
        assertNull(plain.action)
        assertEquals(DividerToken.SOLID, plain.divider)

        val cases = listOf(
            // A card carries no words of its own; whatever it shows is a child, which is what makes it a
            // primitive and not a widget.
            """kind = "card", children = {}, label = "x" """ to "unknown property 'label' on a card",
            """kind = "card", children = {}, icon = "round_person_24" """ to "unknown property 'icon' on a card",
            """kind = "card", children = {}, verb = "delete", from = "7" """ to "unknown verb 'delete'",
            """kind = "card", children = {}, verb = "copy" """ to "a copy button needs a 'from' message id",
            """kind = "card", children = {}, divider = "dotted" """ to "unknown divider 'dotted'",
            """kind = "card", children = {}, divider = true"""
                to "'divider' must be a word the renderer knows",
            // Padding comes in words, and a card that names an edge still cannot name a dimension.
            """kind = "card", children = {}, pad_start = 16 """
                to "'pad_start' must be a word the renderer knows",
            """kind = "card", children = {}, pad_end = "16dp" """ to "'pad_end' takes a token word"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `the new words are legal on the kinds that draw them`() {
        val sized = row("""kind = "text", text = "x", size = "compact", weight = "medium" """) as NodeText
        assertEquals(SizeToken.COMPACT, sized.style.size)
        assertEquals(WeightToken.MEDIUM, sized.style.weight)

        // A box hugs or fills; a piece of type only ever takes the room its lines need.
        val narrow = row("""kind = "row", children = {}, fit = "hug" """) as NodeRow
        assertEquals(FitToken.HUG, narrow.style.fit)

        val teaser = row("""kind = "media", from = "7", size = "compact", tone = "accent", accent = "primary",
                           pad_start = "tight" """) as NodeMedia
        assertEquals(SizeToken.COMPACT, teaser.style.size)
        assertEquals(ToneToken.ACCENT, teaser.style.tone)
        assertEquals(AccentToken.PRIMARY, teaser.style.accent)
        assertEquals(SpacingToken.TIGHT, teaser.style.padStart)

        val dated = row("""kind = "date", from = "7", date = "full", size = "compact", weight = "bold" """)
            as NodeDate
        assertEquals(SizeToken.COMPACT, dated.style.size)
        assertEquals(WeightToken.BOLD, dated.style.weight)

        val cases = listOf(
            // A structural word belongs to the node that lays out with it, and to no other.
            """kind = "text", text = "x", columns = 2""" to "unknown property 'columns' on a text",
            """kind = "media", from = "7", size = "huge" """ to "unknown size 'huge'",
            """kind = "text", text = "x", weight = "heavy" """ to "unknown weight 'heavy'",
            """kind = "row", children = {}, fit = "wide" """ to "unknown fit 'wide'",
            """kind = "text", text = "x", fit = "hug" """ to "unknown property 'fit' on a text",
            // A gap is room and nothing else, so it borrows no decoration.
            """kind = "space", gap = "roomy", pad = "tight" """ to "unknown property 'pad' on a space",
            """kind = "space", gap = 8""" to "'gap' must be a word the renderer knows"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `a text node shows its own words or a message, never both`() {
        assertEquals(TextRef.Literal("hello"), staticText(row("""kind = "text", text = "hello" """)).text.ref)
        assertEquals(
            mapOf("en" to "hi", "tr" to "selam"),
            ((staticText(row("""kind = "text", text = { i18n = { en = "hi", tr = "selam" } }""")).text.ref)
                as TextRef.Localized).values
        )
        assertEquals(TextRef.Literal("12"), staticText(row("""kind = "text", text = 12""")).text.ref)
        assertEquals(TextContent.FromMessage("7", null), (row("""kind = "text", from = "7" """) as NodeText).value)

        val cases = listOf(
            """kind = "text", text = "x", from = "7" """ to "names both 'text' and 'from'",
            """kind = "text" """ to "needs 'text' or a message in 'from'",
            """kind = "text", text = true""" to "'text' must be text, a number or a table",
            // The app's string table is not a plugin's to name, key-shaped or not.
            """kind = "text", text = "@string/not a key!" """ to "names the app's own strings",
            """kind = "text", text = "@string/threads_title" """ to "names the app's own strings",
            """kind = "text", text = { text = "@string/threads_on", args = { 1 } } """
                to "names the app's own strings",
            """kind = "text", text = { i18n = { en = 7 } }""" to "i18n entries map a language code",
            """kind = "text", text = { text = "x", extra = 1 } """ to "unknown property 'extra' on a text",
            """kind = "text", text = { text = "x", args = { { ts = "5", day = "time" } } } """
                to "unknown property 'day' on a timestamp",
            """kind = "text", text = { text = "x", args = { true } } """ to "argument must be a number"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }

        val tooManyArgs = rowFailure("""kind = "text", text = { text = "x", args = { 1, 2, 3, 4, 5 } }""")
        assertTrue("$tooManyArgs", tooManyArgs is PluginError.TooLarge)
    }

    @Test
    fun `a button has one of the five verbs the host knows and nothing else`() {
        assertEquals(HostAction.Copy("7"), (row("""kind = "button", verb = "copy", from = "7" """) as NodeButton).action)
        assertEquals(
            HostAction.Share("7"),
            (row("""kind = "button", verb = "share", from = "7" """) as NodeButton).action
        )
        assertEquals(
            HostAction.ScrollTo("7"),
            (row("""kind = "button", verb = "scroll_to", target = "7" """) as NodeButton).action
        )
        assertEquals(HostAction.Inert, (row("""kind = "button", verb = "inert" """) as NodeButton).action)

        val toItself = row("""kind = "button", verb = "open" """) as NodeButton
        assertEquals(HostAction.Open(OpenTarget("tester", "")), toItself.action)

        // An id a script writes as a number still names the same message.
        val numeric = row("""kind = "button", verb = "open", plugin = "notes", focus = 7""") as NodeButton
        assertEquals(HostAction.Open(OpenTarget("notes", "7")), numeric.action)

        val cases = listOf(
            """kind = "button" """ to "a button needs a verb",
            """kind = "button", verb = "delete", from = "7" """ to "unknown verb 'delete'",
            """kind = "button", verb = "copy" """ to "a copy button needs a 'from' message id",
            """kind = "button", verb = "share" """ to "a share button needs a 'from' message id",
            """kind = "button", verb = "scroll_to" """ to "a scroll_to button needs a 'target' message id",
            """kind = "button", verb = "focus", from = "7" """ to "unknown verb 'focus'"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `a verb brings no glyph of its own and an icon names only this package's file`() {
        listOf("copy", "share", "open", "scroll_to", "inert").forEach { verb ->
            val button = row("""kind = "button", verb = "$verb", from = "7", target = "7" """) as NodeButton
            // The host owns no art a script can inherit: an action that names nothing is drawn as its word.
            assertNull("$verb button wears a glyph it never named", button.icon)
        }

        val named = row("""kind = "icon", name = "asset:thread.svg" """) as NodeIcon
        assertEquals(IconRef("thread.svg"), named.name)

        val cases = listOf(
            """kind = "icon" """ to "an icon needs a 'name'",
            """kind = "icon", name = "asset:thread" """ to "must name a file this package ships",
            """kind = "icon", name = "asset:../secret.svg" """ to "must name a file this package ships",
            """kind = "icon", name = "asset:sub/dir.svg" """ to "must name a file this package ships",
            """kind = "icon", name = "round_person_24" """ to "must be 'asset:' plus a vector",
            """kind = "icon", name = "not a name!" """ to "must be 'asset:' plus a vector",
            """kind = "icon", name = 7""" to "an icon needs a 'name'",
            """kind = "chip", text = "x", icon = true""" to "'icon' must be an icon name",
            """kind = "button", verb = "open", icon = "asset:BAD.svg" """
                to "must name a file this package ships"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `a node that points at a message names one the host can resolve`() {
        assertEquals("7", (row("""kind = "media", from = "7" """) as NodeMedia).sourceId)
        assertEquals(
            Marker.SCHEDULED,
            (row("""kind = "marker", state = "scheduled", from = "7" """) as NodeMarker).state
        )
        assertEquals(DateStyle.TIME, (row("""kind = "date", from = 7, date = "time" """) as NodeDate).dateStyle)

        val cases = listOf(
            """kind = "media" """ to "a media node needs a 'from' message id",
            """kind = "media", from = true""" to "a media node needs a 'from' message id",
            """kind = "marker", state = "pinned" """ to "a marker needs a 'from' message id",
            """kind = "marker", from = "7" """ to "a marker names a state",
            """kind = "marker", state = "boosted", from = "7" """ to "unknown state 'boosted'",
            """kind = "date" """ to "a date needs a 'from' message id",
            """kind = "date", from = "7", date = "thread" """ to "unknown date 'thread'",
            """kind = "text", from = "7", tier = "loud" """ to "unknown tier 'loud'"
        )
        cases.forEach { (fields, fragment) -> assertRowRejected(fields, fragment) }
    }

    @Test
    fun `a node key is a name the host can use as a row identity`() {
        assertEquals("body", (row("""kind = "text", key = "body", text = "x" """) as NodeText).key)
        assertEquals("quote_1", (row("""kind = "text", key = "quote_1", text = "x" """) as NodeText).key)

        val keys = listOf("Body", "with space", "1leading", "-dash", "x".repeat(33), "a/b")
        keys.forEach { key ->
            assertRowRejected("""kind = "text", key = "$key", text = "x" """, "node key '$key'")
        }
    }

    @Test
    fun `malformed documents are rejected instead of guessed`() {
        val topLevel = listOf(
            "return nil" to "returned no document",
            """return { kind = "page" }""" to "expected kind 'doc'",
            """return { kind = "doc", body = {} }""" to "unknown property 'body' on a document",
            """return { kind = "doc", rows = 5 }""" to "rows must be a table, got number",
            """return { kind = "doc", rows = { "x" } }""" to "node must be a table",
            """return { kind = "doc", rows = { { kind = "list", children = 7 } } }"""
                to "children must be a table, got number",
            """return { kind = "doc", rows = { { kind = "row", children = { 7 } } } }"""
                to "node must be a table, got number",
            """return { kind = "doc", title = true, rows = {} }""" to "'title' must be text"
        )
        topLevel.forEach { (statement, fragment) ->
            assertInvalid(statement, fragment) { failure(statement) }
        }
    }

    @Test
    fun `a document too big for the renderer to draw is refused`() {
        val overlong = row("""kind = "text", text = string.rep("x", 90000)""")
        assertEquals(ApiLimits().maxTextLength, literal(staticText(overlong).text)?.length)

        val tooManyChildren = rowFailure(
            """kind = "row", children = { { kind = "space" }, { kind = "space" }, { kind = "space" } }""",
            limits = ApiLimits().copy(maxChildren = 2)
        )
        assertTrue("$tooManyChildren", tooManyChildren is PluginError.TooLarge)

        val tooManyButtons = rowFailure(
            """kind = "column", children = {
                 { kind = "button", verb = "inert" }, { kind = "button", verb = "inert" } }""",
            limits = ApiLimits().copy(maxButtons = 1)
        )
        assertTrue("$tooManyButtons", tooManyButtons is PluginError.TooLarge)

        // One more nesting level than the ceiling allows, and none lower than it.
        val nested = """kind = "column", children = { { kind = "column", children = {
            { kind = "column", children = { { kind = "text", text = "deep" } } } } } }"""
        assertTrue(
            "$nested",
            rowFailure(nested, limits = ApiLimits().copy(maxDepth = 3)) is PluginError.TooLarge
        )
        assertEquals(1, rowDocument(nested, limits = ApiLimits().copy(maxDepth = 4)).rows.size)

        val crowded = rowFailure(
            """kind = "text", text = { i18n = { en = "a", tr = "b", de = "c" } }""",
            limits = ApiLimits().copy(maxListLength = 2)
        )
        assertTrue("$crowded", crowded is PluginError.TooLarge)
    }

    @Test
    fun `a document names every message its rows draw`() {
        val view = document(
            """
            return { kind = "doc", title = "T", rows = {
              { kind = "list", children = {
                { kind = "text", from = "7" },
                { kind = "row", children = {
                  { kind = "media", from = "8" },
                  { kind = "date", from = "9" },
                  { kind = "marker", state = "edited", from = "7" },
                  { kind = "chip", text = { text = "On", args = { { ts = "5" } } } },
                  { kind = "button", verb = "open", plugin = "other", focus = "11" },
                  { kind = "button", verb = "scroll_to", target = "12" },
                  { kind = "button", verb = "copy", from = "13" } } } } } } }
            """
        )

        // A plugin id is not a message, and neither is the feed an open points back to when it names no focus.
        assertEquals(setOf("5", "7", "8", "9", "11", "12", "13"), view.referencedIds())
    }

    @Test
    fun `a document names every glyph its rows draw`() {
        val view = document(
            """
            return { kind = "doc", title = "T", rows = {
              { kind = "list", children = {
                { kind = "icon", name = "asset:avatar.svg" },
                { kind = "text", from = "7" },
                { kind = "row", children = {
                  { kind = "chip", text = "3", icon = "asset:reply.svg" },
                  { kind = "button", verb = "copy", from = "13", icon = "asset:copy.svg", children = {
                    { kind = "icon", name = "asset:deep.svg" }
                  } }
                } }
              } }
            } }
            """
        )

        // Every name a node asks for, however deep it is nested, and nothing that is not art: a name missed
        // here is a frame of the host's own glyph where the package's should have been.
        assertEquals(setOf("avatar.svg", "copy.svg", "deep.svg", "reply.svg"), view.referencedIcons())
    }

    @Test
    fun `a manifest must describe this plugin`() {
        val cases = listOf(
            """{ id = "tester" }""" to "needs a title",
            """{ title = "T" }""" to "needs an id",
            """{ id = "Threads", title = "T" }""" to "must be lowercase",
            """{ id = "other", title = "T" }""" to "does not match",
            """{ id = "tester", title = "T", apiVersion = ${LuaCoercion.API_VERSION + 1} }"""
                to "apiVersion ${LuaCoercion.API_VERSION + 1}",
            """{ id = "tester", title = "T", apiVersion = 99 }""" to "apiVersion 99",
            """{ id = "tester", title = "T" }"""
                to "must name a feed module and a detail module",
            """{ id = "tester", title = "T", entries = { feed = $ENTRY } }"""
                to "must name a feed module and a detail module",
            """{ id = "tester", title = "T", entries = { feed = $ENTRY, detail = { module = "a/b",
               handler = "build" } } }""" to "must name a feed module and a detail module",
            """{ id = "tester", title = "T", entries = { feed = { module = "main",
               handler = "build-feed" }, detail = $ENTRY } }"""
                to "must name a feed module and a detail module",
            """{ id = "tester", title = "T", entries = { feed = { module = "manifest",
               handler = "build" }, detail = $ENTRY } }"""
                to "must name a feed module and a detail module"
        )

        cases.forEach { (table, expectedFragment) ->
            val error = LuaPluginHarness(
                manifest = "return $table",
                messages = emptyList()
            ).createdError

            assertTrue(
                "$table -> $error",
                error is PluginError.InvalidManifest &&
                    error.reason.contains(expectedFragment)
            )
        }
    }

    @Test
    fun `a manifest that returns nothing declares nothing`() {
        val error = LuaPluginHarness(
            manifest = "local x = 1",
            messages = emptyList()
        ).createdError

        assertTrue(
            "expected the manifest to be named as the problem, got $error",
            error is PluginError.InvalidManifest && error.reason.contains("no manifest table")
        )
    }

    /** An entry naming a module the package does not hold: the manifest loaded, the package cannot draw. */
    @Test
    fun `an entry module that is not in the package is refused`() {
        val error = requireNotNull(
            LuaPluginHarness(
                manifest = pluginManifest(
                    "tester",
                    fields = """entries = { feed = { module = "absent", handler = "build" },
                              detail = { module = "$MAIN_MODULE", handler = "build_detail" } }"""
                ),
                messages = emptyList()
            ).createdError
        )

        assertTrue("expected the module to be named, got $error", "$error".contains("not found"))
    }

    @Test
    fun `meta options arrive as the four kinds the app can draw`() {
        val options = declared(
            """
            { key = "feed_lines", kind = "number",  label = { i18n = { en = "Lines", tr = "Satır" } },
              default = 5, min = 1, max = 40, integral = true },
            { key = "show_media", kind = "boolean", label = "Media", default = false },
            { key = "feed_style", kind = "enum",    label = "Style", default = "lead",
              choices = { { value = "lead" }, { value = "body", label = "Body text" } } },
            { key = "note",       kind = "text",    label = "Note", default = "hello" },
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
        assertEquals(Text(TextRef.Localized(mapOf("en" to "Lines", "tr" to "Satır"))), lines.label)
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
        assertEquals(Text(TextRef.Literal("Body text")), style.choices[1].label)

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
            manifest = """
                return { id = "tester", title = "T",
                         entries = { feed = $ENTRY, detail = $ENTRY } }
            """.trimIndent(),
            messages = emptyList()
        ).manifest()

        assertEquals("tester", manifest.id)
        assertEquals(Text(TextRef.Literal("T")), manifest.title)
        assertEquals(100, manifest.order)
        assertEquals(true, manifest.enabledByDefault)
        assertEquals(LuaCoercion.API_VERSION, manifest.apiVersion)
        // A package that ships no vector declares none; the app's own placeholder is the renderer's choice.
        assertNull(manifest.icon)
        assertEquals(emptyList<PluginOption>(), manifest.options)
        assertEquals(PluginHandler(MAIN_MODULE, "build_feed"), manifest.entries.feed)
        assertEquals(PluginHandler(MAIN_MODULE, "build_feed"), manifest.entries.detail)
    }

    @Test
    fun `a manifest names a vector this package ships or declares none`() {
        fun declared(icon: String): IconRef? {
            val harness = LuaPluginHarness(
                manifest = """
                    return { id = "tester", title = "T", icon = $icon,
                             entries = { feed = $ENTRY, detail = $ENTRY } }
                """.trimIndent(),
                messages = emptyList()
            )
            harness.createdError?.let { throw AssertionError("the manifest was rejected: $it") }
            return harness.manifest().icon
        }

        assertEquals(IconRef("thread.svg"), declared("\"asset:thread.svg\""))

        fun rejected(icon: String): String {
            val harness = LuaPluginHarness(
                manifest = """
                    return { id = "tester", title = "T", icon = $icon,
                             entries = { feed = $ENTRY, detail = $ENTRY } }
                """.trimIndent(),
                messages = emptyList()
            )
            val error = requireNotNull(harness.createdError) { "accepted: $icon" }
            assertTrue("expected InvalidManifest, got $error", error is PluginError.InvalidManifest)
            return (error as PluginError.InvalidManifest).reason
        }

        // The prefix is the whole difference between the package's own files and everything else, so a name
        // that spells neither — or spells one badly — is refused rather than drawn as a guess.
        assertTrue(rejected("7").contains("must be an icon name"))
        assertTrue(rejected("\"asset:thread.png\"").contains("assets/<name>.svg"))
        assertTrue(rejected("\"asset:\"").contains("assets/<name>.svg"))
        assertTrue(rejected("\"round_share_24\"").contains("must be 'asset:'"))
        assertTrue(rejected("\"other/thread.svg\"").contains("must be 'asset:'"))
    }

    private fun assertInvalid(what: String, fragment: String, failure: () -> PluginError) {
        val error = failure()
        assertTrue(
            "$what -> $error",
            error is PluginError.InvalidDocument || error is PluginError.InvalidManifest
        )
        val reason = when (error) {
            is PluginError.InvalidDocument -> error.reason
            else -> error.toString()
        }
        assertTrue("'$fragment' missing in '$reason'", reason.contains(fragment))
    }

    private companion object {
        /** A validly shaped entry, pointing at the module the generated packages all hold. */
        const val ENTRY = """{ module = "main", handler = "build_feed" }"""
    }
}
