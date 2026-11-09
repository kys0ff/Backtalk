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
import off.kys.backtalk.plugin.model.DensityToken
import off.kys.backtalk.plugin.model.Layout
import off.kys.backtalk.plugin.model.Marker
import off.kys.backtalk.plugin.model.PluginIcons
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.testing.HOUR
import off.kys.backtalk.testing.JournalFixtures
import off.kys.backtalk.testing.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar

/**
 * The guard that makes "thread grouping now lives in Lua" safe: the shipped `threads.lua` is executed
 * by a real sandbox against the same journals as [off.kys.backtalk.domain.util.MessageThreadGroupingTest]
 * and must produce the same cards, in the same order, with the same reply counts, quotes and targets.
 */
class ThreadsPluginParityTest {

    private fun plugin(
        id: String = "threads",
        messages: List<MessageEntity> = JournalFixtures.single
    ): LuaPluginHarness = LuaPluginHarness(
        pluginId = id,
        source = bundledPluginSource(id),
        messages = MessageDtoMapper
            .snapshot(messages, revision = 1L, maxRows = ApiLimits().maxRows)
            .messages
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
    fun `the plugin detail opens exactly the native subthread`() {
        JournalFixtures.all.forEach { (name, journal) ->
            val harness = plugin(messages = journal)
            journal.forEach { root ->
                val focusId = root.id.value.toString()
                val expected = listOf(root) + MessageThreadGrouping.descendants(journal, root.id)
                val cards = harness.detail(focusId).threadCards()

                assertEquals(
                    "$name/$focusId detail ids",
                    expected.map { it.id.value.toString() },
                    cards.map { it.id }
                )
                assertEquals(
                    "$name/$focusId variants",
                    expected.indices.map { if (it == 0) CardVariant.DETAIL_HEAD else CardVariant.DETAIL_REPLY },
                    cards.map { it.variant }
                )
                assertEquals(
                    "$name/$focusId connectors",
                    expected.indices.map { it > 0 && it < expected.size - 1 },
                    cards.map { it.connector }
                )
                assertEquals(
                    "$name/$focusId reply counts",
                    expected.map { MessageThreadGrouping.descendants(journal, it.id).size.toLong() },
                    cards.map { it.firstActionCount() }
                )
            }
        }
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
    fun `the example plugins load and build their own layouts`() {
        val gallery = plugin(id = "gallery", messages = JournalFixtures.mediaAndVoice)

        assertEquals(false, gallery.manifest().enabledByDefault)
        assertEquals(20, gallery.manifest().order)
        assertEquals(
            mapOf("en" to "Gallery", "es" to "Galería", "ar" to "المعرض", "zh" to "媒体库"),
            (gallery.manifest().title.ref as TextRef.Localized).values
        )

        val grid = gallery.feed().body.single() as Layout.Grid
        assertEquals(2, grid.columns)
        assertEquals("Newest first", (grid.title?.ref as? TextRef.Localized)?.values?.get("en"))
        assertEquals(true, grid.sticky)
        assertEquals(listOf("4", "3", "2", "1"), grid.items.map { it.id })
        assertEquals(CardVariant.CELL, grid.items.first().variant)
        assertEquals("gallery", grid.items.first().onClick?.pluginId)
        assertEquals(2, grid.items.first().text?.maxLines)
        assertEquals(listOf(Marker.PINNED, Marker.EDITED), grid.items.first().markers)
        assertEquals(SurfaceToken.CARD, grid.items.first().appearance?.surface)
        assertEquals(DensityToken.TIGHT, grid.items.first().appearance?.density)
        val jump = grid.items.first().actions.last() as ActionItem.ScrollTo
        assertEquals("1", jump.sourceId)
        assertEquals(PluginIcons.SCROLL, jump.icon)
        assertEquals("Oldest", (jump.label?.ref as TextRef.Localized).values["en"])
        assertEquals(listOf("common_copy", "common_share"), grid.items.last().actionLabels())

        val cell = gallery.detail("3").threadCards().single()
        assertEquals("3", cell.id)
        assertEquals(CardVariant.DETAIL_HEAD, cell.variant)
        assertEquals(
            listOf(Marker.PINNED, Marker.REMINDER, Marker.SCHEDULED),
            cell.markers
        )

        val days = localNoons(3)
        val timeline = plugin(
            id = "timeline",
            messages = listOf(
                message(1, days[0]),
                message(2, days[1]),
                message(3, days[2]),
                message(4, days[2] + 2 * HOUR)
            )
        )
        assertEquals(30, timeline.manifest().order)

        val layout = timeline.feed().body.single() as Layout.Timeline
        assertEquals(listOf(1, 1, 2), layout.groups.map { it.items.size })
        assertEquals(
            listOf(listOf("1"), listOf("2"), listOf("3", "4")),
            layout.groups.map { group -> group.items.map(Card::id) }
        )
        assertEquals(listOf(true, true, true), layout.groups.map { it.sticky })
        assertEquals(
            listOf("1", "2", "3"),
            layout.groups.map { (it.title?.args?.single() as? TextArg.Timestamp)?.sourceId }
        )
        assertEquals(
            TextArg.Timestamp("1", DateStyle.FULL),
            layout.groups.first().title?.args?.single()
        )
        assertEquals(TextRef.Res("chat_you"), layout.groups.first().items.first().title?.ref)
        assertEquals("timeline", layout.groups.first().items.first().onClick?.pluginId)
        val inThreads = timeline.detail("1").threadCards().first().actions.last() as ActionItem.Open
        assertEquals(listOf("threads", "1"), listOf(inThreads.target.pluginId, inThreads.target.focusId))
        assertTrue(
            (plugin(id = "timeline", messages = JournalFixtures.empty).feed().body.single() as Layout.Timeline)
                .groups.isEmpty()
        )
    }

    @Test
    fun `a detail for an unknown message is an empty document rather than a crash`() {
        val document = plugin().detail("missing")

        assertEquals(emptyList<Any>(), document.body)
        assertEquals(TextRef.Res("threads_title"), document.title?.ref)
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
        val LIST_OF_DEFAULT_ACTIONS = listOf("threads_replies_count", "common_copy", "common_share")
    }
}

/**
 * The midday of [count] consecutive local days. `timeline.lua` breaks its blocks with the device's own
 * calendar, and midday is the one hour of the day no timezone or DST rule can move into a neighbour.
 */
private fun localNoons(count: Int): List<Long> {
    val calendar = Calendar.getInstance().apply {
        set(2026, Calendar.OCTOBER, 5, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return List(count) {
        calendar.timeInMillis.also { calendar.add(Calendar.DAY_OF_MONTH, 1) }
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
