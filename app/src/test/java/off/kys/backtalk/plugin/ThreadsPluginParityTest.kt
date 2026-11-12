package off.kys.backtalk.plugin

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.util.MessageThreadGrouping
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.mapper.MessageDtoMapper
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.HostAction
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.JustifyToken
import off.kys.backtalk.plugin.model.NodeButton
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeChip
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeDate
import off.kys.backtalk.plugin.model.NodeIcon
import off.kys.backtalk.plugin.model.NodeMedia
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeRule
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginIcons
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.RuleOrientation
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.testing.bundledPackage
import off.kys.backtalk.plugin.testing.drawOrder
import off.kys.backtalk.plugin.testing.drawnRows
import off.kys.backtalk.plugin.testing.named
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.plugin.model.WeightToken
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.testing.JournalFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The guard that makes "thread grouping now lives in Lua" safe: the shipped `threads` package is executed
 * by a real sandbox against the same journals as
 * [off.kys.backtalk.domain.util.MessageThreadGroupingTest] and must produce the same rows, in the same
 * order, with the same reply counts, quotes and targets, and the same conversation when one is opened.
 *
 * The rows are built out of primitives, so they are read through the keys the package gives its own
 * blocks: `body` is the message a row draws, `media` its attachments, `quote` what it answers and
 * `actions` the verbs it offers.
 */
class ThreadsPluginParityTest {

    private fun plugin(
        messages: List<MessageEntity> = JournalFixtures.single,
        answers: Map<String, OptionValue> = emptyMap()
    ): LuaPluginHarness =
        LuaPluginHarness.fromPackage(
            pluginId = PLUGIN,
            files = bundledPackage(PLUGIN),
            messages = MessageDtoMapper
                .snapshot(messages, revision = 1L, maxRows = ApiLimits().maxRows)
                .messages,
            answers = answers
        )

    @Test
    fun `the plugin groups exactly like the native thread grouping`() {
        JournalFixtures.all.forEach { (name, journal) ->
            val expected = MessageThreadGrouping.group(journal).map { thread ->
                cardShape(
                    id = thread.root.id.value.toString(),
                    replies = thread.replies.size.toLong(),
                    quotedId = thread.repliedTo?.id?.value?.toString(),
                    openId = thread.root.id.value.toString()
                )
            }
            val actual = plugin(messages = journal).feed().drawnRows().map { card ->
                cardShape(
                    id = card.postedId(),
                    replies = card.actionCount(),
                    quotedId = card.quotedId(),
                    openId = card.opened().focusId
                )
            }

            assertEquals("$name feed", expected, actual)
        }
    }

    @Test
    fun `a feed card is built out of the pieces a post is made of`() {
        val cards = plugin(messages = JournalFixtures.quotedHead).feed().drawnRows()

        assertEquals(listOf("3", "1"), cards.map { it.opened().focusId })
        cards.forEach { card ->
            val post = card.post()
            assertEquals(card.opened(), OpenTarget(PLUGIN, card.postedId()))
            assertEquals(post.sourceId(), card.postedId())
            assertEquals(5, post.maxLines())
            assertEquals(TextTier.BODY, post.tier)
            assertEquals(card.postedId(), (card.named("media") as NodeMedia).sourceId)
            // A feed row frames itself: sixteen from the screen edges, twelve over the post and eight above
            // the hairline that closes it against the next row.
            assertEquals(listOf(SpacingToken.WIDE, SpacingToken.ROOMY, SpacingToken.WIDE, SpacingToken.NORMAL),
                card.boxEdges())
            assertEquals(DividerToken.HAIRLINE, card.box().divider)

            // The only icons a row can wear are its own avatar and, when it answers something, the quote's
            // mini avatar - the pair the app drew at forty-two and twenty points.
            val avatars = card.drawOrder().filterIsInstance<NodeIcon>()
            val avatar = avatars.first()
            assertEquals(IconRef.App(PluginIcons.PERSON), avatar.name)
            assertEquals(SurfaceToken.PRIMARY_CONTAINER, avatar.style.surface)
            assertEquals(
                listOf(SizeToken.NORMAL) +
                    if (card.quotedId() == null) emptyList() else listOf(SizeToken.TINY),
                avatars.map { it.style.size }
            )

            val author = card.author()
            assertEquals(TextTier.BODY, author.tier)
            assertEquals(SizeToken.COMPACT, author.style.size)
            assertEquals(ToneToken.MUTED, author.style.tone)
            assertEquals(TextTier.BODY, card.authorName().tier)
            assertEquals(WeightToken.BOLD, card.authorName().style.weight)
            assertEquals(TextArg.Timestamp(card.postedId(), DateStyle.DATE), author.textArgs().single())

            assertEquals(DEFAULT_VERBS, card.verbs())
            val actions = card.actions()
            assertEquals(JustifyToken.SPACE_BETWEEN, actions.style.justify)
            assertEquals(
                listOf(SpacingToken.ROOMY, SpacingToken.TIGHT),
                listOf(actions.style.padTop, actions.style.padBottom)
            )
            assertEquals(card.postedId(), actions.copiedId())
            assertEquals(card.postedId(), actions.sharedId())
        }

        val quoted = cards.first().quote()
        assertEquals(OpenTarget(PLUGIN, "2"), quoted.opened())
        assertEquals(1L, quoted.countLine())
        // The quote is a box of its own: an opaque surface edged all round and roomy inside it.
        assertEquals(
            listOf(SpacingToken.ROOMY, SpacingToken.ROOMY, SpacingToken.ROOMY, SpacingToken.ROOMY),
            quoted.boxEdges()
        )
        assertEquals(DividerToken.NONE, quoted.box().divider)
        assertEquals(SurfaceToken.OUTLINE, quoted.style.surface)
        assertEquals("2", quoted.quotedPost().sourceId())
        assertEquals(3, quoted.quotedPost().maxLines())
        assertEquals(TextTier.BODY, quoted.quotedPost().tier)
        assertEquals(SizeToken.COMPACT, quoted.quotedPost().style.size)
        // A quote is somebody else's words: who said them, bold and small, and the day beside it on its own.
        val attribution = quoted.quoteWhen()
        assertEquals(TextTier.CAPTION, attribution.tier)
        assertEquals(TextArg.Timestamp("2", DateStyle.DATE), attribution.textArgs().single())
        val mini = quoted.drawOrder().filterIsInstance<NodeIcon>().single()
        assertEquals(IconRef.App(PluginIcons.PERSON), mini.name)
        assertEquals(SizeToken.TINY, mini.style.size)
        assertEquals(TextTier.CAPTION, quoted.authorName().tier)
        assertEquals(WeightToken.BOLD, quoted.authorName().style.weight)
        // Nothing here carries attachments, so the quote reads the message instead of a media line.
        assertEquals(emptyList<ViewNode>(), quoted.drawOrder().filterIsInstance<NodeMedia>())
        assertNull(cards[1].quotedId())
    }

    @Test
    fun `the plugin detail opens the conversation its feed card promised`() {
        JournalFixtures.all.forEach { (name, journal) ->
            val harness = plugin(messages = journal)
            journal.forEach { focus ->
                val focusId = focus.id.value.toString()
                // A feed card stands for its whole group, so its post shows every message the grouping put
                // in that group and not only the ones quoting it; a message that heads no group opens its
                // own subtree, which is what tapping a reply or a quote did.
                val expected: List<MessageEntity> = MessageThreadGrouping.group(journal)
                    .firstOrNull { it.root.id == focus.id }
                    ?.let { thread -> listOf(thread.root) + thread.replies }
                    ?: listOf(focus) + MessageThreadGrouping.descendants(journal, focus.id)
                val ids = expected.map { it.id.value.toString() }
                val rows = harness.detail(focusId).drawnRows()

                assertEquals("$name/$focusId detail ids", ids, rows.map { it.postedId() })
                assertEquals(
                    "$name/$focusId reply counts",
                    expected.mapIndexed { index, message ->
                        if (index == 0) ids.size - 1L
                        else MessageThreadGrouping.descendants(journal, message.id).size.toLong()
                    },
                    rows.map { it.actionCount() }
                )
                // The head is a block of its own and every reply hangs off a rail beside its text; only a
                // reply with another one under it gets that rail drawn down the height of the row.
                assertTrue("$name/$focusId head", rows.first() is NodeCard)
                assertEquals(
                    "$name/$focusId connectors",
                    ids.indices.map { it > 0 && it < ids.size - 1 },
                    rows.map { it.connector() }
                )
            }
        }
    }

    @Test
    fun `a thread grouped only by time opens with every message in it`() {
        val rows = plugin(messages = JournalFixtures.burst).detail("1").drawnRows()

        assertEquals(listOf("1", "2", "3"), rows.map { it.postedId() })
        assertEquals(2L, rows.first().actionCount())
        assertEquals(listOf(false, true, false), rows.map { it.connector() })
        // Nothing in a burst answers anything, so every count under the head is a display, not a door.
        assertTrue(rows.drop(1).all { row -> row.actions().children.first().inert() })
    }

    @Test
    fun `detail wiring matches what the threads screen used to do`() {
        val rows = plugin(messages = JournalFixtures.deepChain).detail("1").drawnRows()
        val head = rows.first()

        assertEquals("1", head.postedId())
        assertEquals(TextTier.HEADLINE, head.post().tier)
        assertNull(head.post().maxLines())
        assertEquals("1", (head.named("media") as NodeMedia).sourceId)
        // The head keeps sixteen points of room on every side and closes nothing: the next reply is joined
        // to it by its own rail, not by a line under it.
        assertEquals(
            listOf(SpacingToken.WIDE, SpacingToken.WIDE, SpacingToken.WIDE, SpacingToken.WIDE),
            head.boxEdges()
        )
        assertEquals(DividerToken.NONE, head.box().divider)
        assertNull(head.box().action)

        val date = head.drawOrder().filterIsInstance<NodeDate>().single()
        assertEquals("1", date.sourceId)
        assertEquals(DateStyle.FULL, date.dateStyle)

        // The pair the old head card shut its verbs between: full weight, horizontal, and sixteen points of
        // room on the outside of each.
        val rules = head.drawOrder().filterIsInstance<NodeRule>()
        assertEquals(2, rules.size)
        rules.forEach { rule ->
            assertEquals(RuleOrientation.HORIZONTAL, rule.orientation)
            assertTrue("the head's separators end a block", rule.solid)
        }

        assertEquals(JustifyToken.SPACE_AROUND, head.actions().style.justify)
        assertEquals(2L, head.actionCount())
        assertEquals(DEFAULT_VERBS, head.verbs())

        rows.drop(1).forEach { reply ->
            // A reply's bar is glyphs, the way the narrow row drew them: only the count is ever read out.
            assertEquals(REPLY_VERBS, reply.verbs())
            assertEquals(JustifyToken.SPACE_BETWEEN, reply.actions().style.justify)
            assertEquals(TextTier.BODY, reply.post().tier)
            assertEquals(SizeToken.NORMAL, reply.post().style.size)
            assertEquals(
                TextArg.Timestamp(reply.postedId(), DateStyle.TIME),
                reply.author().textArgs().single()
            )
        }

        val opening = rows[1].actions().children.first() as NodeButton
        assertEquals(OpenTarget(PLUGIN, "2"), (opening.action as HostAction.Open).target)
        assertEquals(1L, opening.count())

        val leaf = rows[2].actions().children.first() as NodeButton
        assertTrue(leaf.inert())
        assertEquals(0L, leaf.count())
    }

    @Test
    fun `a detail for an unknown message is an empty document rather than a crash`() {
        val document = plugin().detail("missing")

        assertEquals(emptyList<ViewNode>(), document.rows)
        assertEquals(TextRef.Res("threads_title"), document.title?.ref)
    }

    @Test
    fun `the options the plugin declares move the feed they describe`() {
        // Every other test in this file runs on the declared defaults, which is why they are not repeated
        // here: five lines, body text, media kept. An option only earns its place if answering it changes
        // the document the script builds.
        val cards = plugin(
            messages = JournalFixtures.quotedHead,
            answers = mapOf(
                "feed_lines" to OptionValue.Number(2.0),
                "feed_style" to OptionValue.Text("lead"),
                "show_media" to OptionValue.Flag(false)
            )
        ).feed().drawnRows()

        assertTrue(cards.isNotEmpty())
        cards.forEach { card ->
            assertEquals(2, card.post().maxLines())
            assertEquals(TextTier.LEAD, card.post().tier)
            assertNull("show_media answered false", card.named("media"))
        }
    }

    @Test
    fun `the shipped defaults are what the plugin used to hard-code`() {
        val options = plugin().manifest().options

        assertEquals(
            listOf("feed_lines", "feed_style", "show_media"),
            options.map(PluginOption::key)
        )
        // The three answers that reproduce the document every other test in this file asserts against.
        assertEquals(
            listOf(OptionValue.Number(5.0), OptionValue.Text("body"), OptionValue.Flag(true)),
            options.map(PluginOption::defaultValue)
        )

        val lines = options.first() as PluginOption.Number
        assertEquals(1.0, lines.min, 0.0)
        assertEquals(40.0, lines.max, 0.0)
        assertEquals(true, lines.integral)
    }

    private fun cardShape(id: String, replies: Long, quotedId: String?, openId: String) =
        "$id replies=$replies quoted=${quotedId ?: "-"} open=$openId"

    // ---- reading a document the shipped package built out of primitives ------------------

    private fun ViewNode.post(): NodeText = named("body") as NodeText

    private fun ViewNode.actions(): NodeRow = named("actions") as NodeRow

    private fun ViewNode.quote(): NodeCard = named("quote") as NodeCard

    /** The box this row is drawn in, which is the only thing that owns room and a separator. */
    private fun ViewNode.box(): NodeCard = this as NodeCard

    /**
     * The room inside a box, edge by edge. A word on one edge replaces the word on all of them there,
     * which is how a feed row hugs the screen at the sides and keeps less below.
     */
    private fun ViewNode.boxEdges(): List<SpacingToken> = box().style.let { style ->
        listOf(
            style.padStart ?: style.pad,
            style.padTop ?: style.pad,
            style.padEnd ?: style.pad,
            style.padBottom ?: style.pad
        )
    }

    /** The body a quote block draws, which is a message of its own without a key of its own. */
    private fun ViewNode.quotedPost(): NodeText =
        drawOrder().filterIsInstance<NodeText>().single { it.value is TextContent.FromMessage }

    /** Which message this row draws, which is what a row stands for however it is composed. */
    private fun ViewNode.postedId(): String = (post().value as TextContent.FromMessage).sourceId

    private fun ViewNode.quotedId(): String? = (named("quote") as? NodeCard)?.opened()?.focusId

    private fun ViewNode.opened(): OpenTarget =
        ((this as NodeCard).action as HostAction.Open).target

    /** Whether this verb goes anywhere, which is how a count reads as a display rather than a door. */
    private fun ViewNode.inert(): Boolean = when (this) {
        is NodeButton -> action == HostAction.Inert
        is NodeCard -> action == null
        else -> false
    }

    private fun ViewNode.label(): Text? = when (this) {
        is NodeButton -> label
        is NodeChip -> label
        else -> null
    }

    /** The count a verb or a badge carries, which is what this package says "replies" everywhere. */
    private fun ViewNode.count(): Long? =
        label()?.args?.filterIsInstance<TextArg.Number>()?.singleOrNull()?.value

    @Test
    fun `the shipped package draws its own menu glyph`() {
        val files = bundledPackage(PLUGIN)

        // A manifest may name a vector its package ships, but only a file that is really there: the renderer
        // falls back to the app's own glyph silently, so the pairing is asserted here instead.
        assertEquals(IconRef.Plugin("thread.svg"), plugin().manifest().icon)
        assertTrue(
            "assets/thread.svg is missing from the package",
            files.getValue("assets/thread.svg").startsWith("<svg")
        )
    }

    private fun ViewNode.actionCount(): Long = actions().children.first().count() ?: -1L

    /** How many replies a quote prints under its lines, which is a piece of type rather than a badge. */
    private fun ViewNode.countLine(): Long =
        drawOrder().filterIsInstance<NodeText>().single { it.tier == TextTier.LABEL }
            .let { (it.value as TextContent.Static).text.args.filterIsInstance<TextArg.Number>().single().value }

    private fun ViewNode.verbs(): List<String> =
        actions().children.mapNotNull { (it.label()?.ref as? TextRef.Res)?.key }

    private fun NodeText.sourceId(): String = (value as TextContent.FromMessage).sourceId

    private fun NodeText.maxLines(): Int? = (value as TextContent.FromMessage).maxLines

    /**
     * The "at you on <date>" line this node leads with — a card's own, ahead of the one its quote carries,
     * and the quoted message's when asked from the quote.
     */
    private fun ViewNode.author(): NodeText = drawOrder().filterIsInstance<NodeText>().first {
        ((it.value as? TextContent.Static)?.text?.ref as? TextRef.Res)?.key == "threads_at_you_timestamp"
    }

    /** The day a quote attributes its message with, which is the date on its own rather than a sentence. */
    private fun ViewNode.quoteWhen(): NodeText =
        drawOrder().filterIsInstance<NodeText>().single {
            (it.value as? TextContent.Static)?.text?.args?.singleOrNull() is TextArg.Timestamp
        }

    /** The "You" this block is attributed to, in the voice its own reading prints it in. */
    private fun ViewNode.authorName(): NodeText = drawOrder().filterIsInstance<NodeText>().first {
        ((it.value as? TextContent.Static)?.text?.ref as? TextRef.Res)?.key == "threads_you"
    }

    private fun NodeText.textArgs(): List<TextArg> = (value as TextContent.Static).text.args

    private fun NodeRow.copiedId(): String? =
        (children[1] as NodeButton).let { (it.action as HostAction.Copy).sourceId }

    private fun NodeRow.sharedId(): String? =
        (children[2] as NodeButton).let { (it.action as HostAction.Share).sourceId }

    /** Whether the rail beside this reply is drawn down its height, which is how a thread reads as one. */
    private fun ViewNode.connector(): Boolean =
        drawOrder().filterIsInstance<NodeRule>().any { it.orientation == RuleOrientation.VERTICAL }

    private companion object {
        const val PLUGIN = "threads"
        val DEFAULT_VERBS = listOf("threads_replies_count", "common_copy", "common_share")
        val REPLY_VERBS = listOf("threads_replies_count")
    }
}
