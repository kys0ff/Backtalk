package off.kys.backtalk.plugin

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.mapper.MessageDtoMapper
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.plugin.testing.bundledPackage
import off.kys.backtalk.plugin.testing.buttonCount
import off.kys.backtalk.plugin.testing.drawnRows
import off.kys.backtalk.plugin.testing.hostNodeCharge
import off.kys.backtalk.plugin.testing.nestingDepth
import off.kys.backtalk.testing.HOUR
import off.kys.backtalk.testing.JournalFixtures
import off.kys.backtalk.testing.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The arithmetic both shipped entries do about themselves.
 *
 * `feed.lua` and `detail.lua` do not fail on a long journal — each quotes what one row costs, divides the
 * host's ceilings by that, and trims the oldest rows off the bottom. The trim only protects the reader
 * while the quoted number is the real one: a card that quietly grew turns a big journal into a document
 * the host refuses outright, and a number left too high hides rows nobody asked to lose. So every
 * constant is read out of the shipping source and weighed against the dearest document the package can
 * actually be asked to build.
 *
 * What the host counts is not quite what a plugin writes: alongside every node table it charges every
 * structured text and every argument inside one, so a reply that says "you, at 4:05" and "3 replies" costs
 * its boxes *and* those four values. [hostNodeCharge] is that arithmetic, and the constants are priced in
 * it — the last two tests then prove the pricing by asking for more rows than fit and holding the host to
 * the answer.
 */
class ThreadsDocumentBudgetTest {

    private val files = bundledPackage(PLUGIN)
    private val limits = ApiLimits()

    // Read before the long fixtures are built, so those ask for exactly as many rows as the source claims.
    private val nodesPerCard = constant("feed.lua", "NODES_PER_CARD")
    private val nodesPerHead = constant("detail.lua", "NODES_PER_HEAD")
    private val nodesPerReply = constant("detail.lua", "NODES_PER_REPLY")

    private fun plugin(journal: List<MessageEntity>): LuaPluginHarness = LuaPluginHarness.fromPackage(
        pluginId = PLUGIN,
        files = files,
        messages = MessageDtoMapper.snapshot(journal, revision = 1L, maxRows = limits.maxRows).messages
    )

    @Test
    fun `the dearest feed card costs exactly what the feed trades for one`() {
        val cards = plugin(dearestFeed).feed().drawnRows()
        val dearest = cards.maxOf { it.hostNodeCharge() }

        assertEquals(
            "the nodes a post in every state, with attachments and a counted quote, really builds",
            nodesPerCard, dearest
        )
        assertEquals(
            "the verbs that same card offers",
            constant("feed.lua", "VERBS_PER_CARD"), cards.maxOf { it.buttonCount() }
        )
    }

    @Test
    fun `a head and a reply cost exactly what the detail trades for them`() {
        val rows = plugin(dearestDetail).detail("4").drawnRows()
        val head = rows.first()
        val replies = rows.drop(1)

        assertEquals(nodesPerHead, head.hostNodeCharge())
        assertEquals(constant("detail.lua", "VERBS_PER_HEAD"), head.buttonCount())
        assertEquals(nodesPerReply, replies.maxOf { it.hostNodeCharge() })
        assertEquals(constant("detail.lua", "VERBS_PER_REPLY"), replies.maxOf { it.buttonCount() })
    }

    @Test
    fun `no shipped row nests deeper than the host allows`() {
        val documents = JournalFixtures.all.values.map { journal ->
            val harness = plugin(journal)
            listOf(harness.feed()) + journal.map { harness.detail(it.id.value.toString()) }
        }.flatten() + listOf(plugin(dearestFeed).feed(), plugin(dearestDetail).detail("4"))

        documents.forEach { document ->
            val deepest = document.drawnRows().maxOfOrNull { it.nestingDepth() } ?: 0
            assertTrue("a row nests $deepest deep of ${limits.maxDepth}", deepest < limits.maxDepth)
            assertTrue(
                "a document counts ${document.hostNodeCharge()} of ${limits.maxNodes}",
                document.hostNodeCharge() <= limits.maxNodes
            )
        }
    }

    @Test
    fun `a journal too long for the ceilings is trimmed to what the arithmetic promises`() {
        val document = plugin(longFeed).feed()

        // The feed sells one card for the dearest card's nodes, so that many rows and not one more is the
        // most it can ever draw — and drawing every one of them still has to fit inside the ceilings.
        assertEquals(limits.maxNodes / nodesPerCard, document.drawnRows().size)
        assertTrue(document.hostNodeCharge() <= limits.maxNodes)
        assertTrue(document.buttonTotal() <= limits.maxButtons)
    }

    @Test
    fun `a thread too long for the ceilings keeps its head and as many replies as it can pay for`() {
        val document = plugin(longThread).detail("1")

        assertEquals(1 + (limits.maxNodes - nodesPerHead) / nodesPerReply, document.drawnRows().size)
        assertTrue(document.hostNodeCharge() <= limits.maxNodes)
        assertTrue(document.buttonTotal() <= limits.maxButtons)
    }

    // ---- the journals a dearest row is built from ---------------------------------------

    /** A message in every state the host badges, with an attachment — the widest row either entry draws. */
    private fun dearest(id: Long, timestamp: Long, repliedTo: Long?): MessageEntity =
        message(
            id, timestamp,
            text = "a post wearing everything it can wear",
            repliedTo = repliedTo,
            mediaPath = "/sdcard/dearest.jpg",
            isPinned = true,
            editedText = "edited twice"
        ).copy(isReminder = true, scheduledTimestamp = timestamp + MINUTE)

    /** A group head quoting a message that has a reply of its own, so its quote counts one. */
    private val dearestFeed = listOf(
        message(1, 0),
        message(2, 10 * MINUTE, repliedTo = 1),
        message(3, 20 * MINUTE, repliedTo = 2),
        dearest(4, 2 * HOUR, repliedTo = 2)
    )

    /** The same head with one dearest reply under it and one plain one below that. */
    private val dearestDetail = dearestFeed + listOf(
        dearest(5, 2 * HOUR + 10 * MINUTE, repliedTo = 4),
        message(6, 2 * HOUR + 20 * MINUTE, repliedTo = 5)
    )

    /** Twice as many dearest cards as the node ceiling can pay for, each newest-first row in its own group. */
    private val longFeed: List<MessageEntity> = buildList {
        repeat(2 * limits.maxNodes / nodesPerCard) { index ->
            val base = index * 4L * HOUR
            val seed = index * 10L + 1
            add(message(seed, base))
            add(message(seed + 1, base + 10 * MINUTE, repliedTo = seed))
            add(message(seed + 2, base + 20 * MINUTE, repliedTo = seed + 1))
            add(dearest(seed + 3, base + 2 * HOUR, repliedTo = seed + 1))
        }
    }

    /** Far more replies hanging under one head than the ceilings can pay for. */
    private val longThread: List<MessageEntity> = buildList {
        add(dearest(1, 0, repliedTo = null))
        repeat(3 * limits.maxNodes / nodesPerReply) { index ->
            add(dearest(100L + index, (index + 1) * MINUTE, repliedTo = 1))
        }
    }

    /** The number the shipping source says one row of a shape costs, read off its own `local`. */
    private fun constant(module: String, name: String): Int =
        Regex("local $name = (\\d+)")
            .find(files.getValue(module))
            ?.groupValues?.get(1)?.toInt()
            ?: error("$module declares no $name")

    private fun ViewDocument.buttonTotal(): Int = rows.sumOf { it.buttonCount() }

    private companion object {
        const val PLUGIN = "threads"
        const val MINUTE = 60_000L
    }
}
