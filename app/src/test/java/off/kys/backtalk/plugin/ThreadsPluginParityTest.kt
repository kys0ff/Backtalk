package off.kys.backtalk.plugin

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.util.MessageThreadGrouping
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.mapper.MessageDtoMapper
import off.kys.backtalk.plugin.model.ActionItem
import off.kys.backtalk.plugin.model.Avatar
import off.kys.backtalk.plugin.model.Card
import off.kys.backtalk.plugin.model.CardVariant
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.Layout
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.testing.JournalFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The guard that makes "thread grouping now lives in Lua" safe: the shipped `threads.lua` is executed
 * by a real sandbox against the same journals as [off.kys.backtalk.domain.util.MessageThreadGroupingTest]
 * and must produce the same cards, in the same order, with the same reply counts, quotes and targets,
 * and the same conversation when one of those cards is opened.
 */
class ThreadsPluginParityTest {

    private fun plugin(
        messages: List<MessageEntity> = JournalFixtures.single,
        answers: Map<String, OptionValue> = emptyMap()
    ): LuaPluginHarness =
        LuaPluginHarness(
            pluginId = PLUGIN,
            source = bundledPluginSource(PLUGIN),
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
                    replies = thread.replies.size,
                    quotedId = thread.repliedTo?.id?.value?.toString(),
                    openId = thread.root.id.value.toString()
                )
            }
            val actual = plugin(messages = journal).feed().feedCards().map { card ->
                cardShape(
                    id = card.id,
                    replies = card.firstActionCount()?.toInt() ?: -1,
                    quotedId = card.quoted?.sourceId,
                    openId = card.onClick?.focusId
                )
            }

            assertEquals("$name feed", expected, actual)
        }
    }

    @Test
    fun `feed cards point at the message the renderer draws`() {
        val cards = plugin(messages = JournalFixtures.quotedHead).feed().feedCards()

        assertEquals(listOf("3", "1"), cards.map { it.id })
        cards.forEach { card ->
            assertEquals(TextRef.Res("threads_you"), card.title?.ref)
            assertEquals(TextRef.Res("threads_at_you_timestamp"), card.subtitle?.ref)
            assertEquals(TextArg.Timestamp(card.id, DateStyle.DATE), card.subtitle?.args?.single())
            assertEquals(card.id, requireNotNull(card.text).sourceId)
            assertEquals(5, card.text?.maxLines)
            assertEquals(TextTier.BODY, card.text?.tier)
            assertEquals(card.id, requireNotNull(card.media).sourceId)
            assertEquals(Avatar.PERSON_PRIMARY, card.avatar)
            assertEquals(true, card.divider)
            assertEquals("threads", card.onClick?.pluginId)
            assertEquals(LIST_OF_DEFAULT_ACTIONS, card.actionLabels())
        }

        val quoted = requireNotNull(cards.first().quoted)
        assertEquals("2", quoted.sourceId)
        assertEquals(1L, quoted.replyCount)
        assertEquals("threads", quoted.onClick?.pluginId)
        assertEquals("2", quoted.onClick?.focusId)
        assertNull(cards[1].quoted)
    }

    @Test
    fun `the plugin detail opens the conversation its feed card promised`() {
        JournalFixtures.all.forEach { (name, journal) ->
            val harness = plugin(messages = journal)
            journal.forEach { focus ->
                val focusId = focus.id.value.toString()
                // A card stands for its whole group, so its post shows every message the grouping put in
                // that group and not only the ones quoting it; a message that heads no group opens its
                // own subtree, which is what tapping a reply or a quote did.
                val expected: List<MessageEntity> = MessageThreadGrouping.group(journal)
                    .firstOrNull { it.root.id == focus.id }
                    ?.let { thread -> listOf(thread.root) + thread.replies }
                    ?: listOf(focus) + MessageThreadGrouping.descendants(journal, focus.id)
                val ids = expected.map { it.id.value.toString() }
                val cards = harness.detail(focusId).threadCards()

                assertEquals("$name/$focusId detail ids", ids, cards.map { it.id })
                assertEquals(
                    "$name/$focusId variants",
                    ids.indices.map { if (it == 0) CardVariant.DETAIL_HEAD else CardVariant.DETAIL_REPLY },
                    cards.map { it.variant }
                )
                assertEquals(
                    "$name/$focusId connectors",
                    ids.indices.map { it > 0 && it < ids.size - 1 },
                    cards.map { it.connector }
                )
                assertEquals(
                    "$name/$focusId reply counts",
                    expected.mapIndexed { index, message ->
                        if (index == 0) ids.size - 1L
                        else MessageThreadGrouping.descendants(journal, message.id).size.toLong()
                    },
                    cards.map { it.firstActionCount() }
                )
            }
        }
    }

    @Test
    fun `a thread grouped only by time opens with every message in it`() {
        val cards = plugin(messages = JournalFixtures.burst).detail("1").threadCards()

        assertEquals(listOf("1", "2", "3"), cards.map { it.id })
        assertEquals(2L, cards.first().firstActionCount())
        assertEquals(listOf(false, true, false), cards.map { it.connector })
        assertTrue(cards.drop(1).all { action -> action.actions.first() is ActionItem.Label })
    }

    @Test
    fun `detail wiring matches what the threads screen used to do`() {
        val cards = plugin(messages = JournalFixtures.deepChain).detail("1").threadCards()
        val head = cards.first()

        assertEquals(CardVariant.DETAIL_HEAD, head.variant)
        assertEquals(TextRef.Res("threads_at_you"), head.subtitle?.ref)
        assertEquals(TextArg.Timestamp("1", DateStyle.FULL), head.badge?.args?.single())
        assertEquals(TextTier.HEADLINE, requireNotNull(head.text).tier)
        assertNull(head.text?.maxLines)
        assertEquals("1", requireNotNull(head.media).sourceId)
        assertEquals(false, head.connector)
        assertEquals(true, head.divider)
        assertEquals(LIST_OF_DEFAULT_ACTIONS, head.actionLabels())
        assertEquals(2L, head.firstActionCount())

        cards.drop(1).forEach { reply ->
            assertEquals(TextRef.Res("threads_you"), reply.title?.ref)
            assertEquals(
                TextArg.Timestamp(reply.id, DateStyle.TIME),
                reply.subtitle?.args?.single()
            )
            assertEquals(Avatar.PERSON_SECONDARY, reply.avatar)
            assertEquals(listOf("threads_replies_count"), reply.actionLabels())
        }

        val opening = cards[1].actions.first() as ActionItem.Open
        assertEquals("threads", opening.target.pluginId)
        assertEquals("2", opening.target.focusId)
        assertEquals(1L, (opening.label?.args?.single() as? TextArg.Number)?.value)

        val leaf = cards[2].actions.first() as ActionItem.Label
        assertEquals(0L, leaf.count())
    }

    @Test
    fun `a detail for an unknown message is an empty document rather than a crash`() {
        val document = plugin().detail("missing")

        assertEquals(emptyList<Any>(), document.body)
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
        ).feed().feedCards()

        assertTrue(cards.isNotEmpty())
        cards.forEach { card ->
            assertEquals(2, card.text?.maxLines)
            assertEquals(TextTier.LEAD, card.text?.tier)
            assertNull("show_media answered false", card.media)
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

    private fun cardShape(id: String, replies: Int, quotedId: String?, openId: String?) =
        "$id replies=$replies quoted=${quotedId ?: "-"} open=${openId ?: "-"}"

    /** The count on the first action, which is the reply counter of every card these plugins build. */
    private fun Card.firstActionCount(): Long? = when (val action = actions.firstOrNull()) {
        is ActionItem.Label -> action.count()
        is ActionItem.Open -> action.count()
        else -> null
    }

    private fun ActionItem.count(): Long? =
        label?.args?.filterIsInstance<TextArg.Number>()?.singleOrNull()?.value

    private fun Card.actionLabels(): List<String> =
        actions.mapNotNull { action -> (action.label?.ref as? TextRef.Res)?.key }

    private companion object {
        const val PLUGIN = "threads"
        val LIST_OF_DEFAULT_ACTIONS = listOf("threads_replies_count", "common_copy", "common_share")
    }
}

private fun ViewDocument.feedCards(): List<Card> = (body.single() as Layout.Feed).items

private fun ViewDocument.threadCards(): List<Card> = (body.single() as Layout.Thread).items

/** Reads the plugin exactly as it ships, from the assets the app packages. */
private fun bundledPluginSource(pluginId: String): String {
    val names = listOf("src/main/assets/plugins/$pluginId.lua", "app/src/main/assets/plugins/$pluginId.lua")
    var directory: File? = File(System.getProperty("user.dir"))
    while (directory != null) {
        val found = names.map { File(directory, it) }.firstOrNull(File::isFile)
        if (found != null) return found.readText()
        directory = directory.parentFile?.takeIf { it != directory }
    }
    throw IllegalStateException("bundled plugin '$pluginId.lua' not found from ${System.getProperty("user.dir")}")
}
