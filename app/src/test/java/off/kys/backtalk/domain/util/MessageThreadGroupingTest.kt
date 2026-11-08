package off.kys.backtalk.domain.util

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.Thread
import off.kys.backtalk.testing.JournalFixtures
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Freezes the behaviour of the reply-thread grouping heuristic that the Threads view used to own, so
 * the Lua plugin that now implements it can be checked against the same expectations.
 */
class MessageThreadGroupingTest {

    private fun ids(messages: List<MessageEntity>) = messages.map { it.id.value }

    private fun shape(threads: List<Thread>) =
        threads.map { thread ->
            buildString {
                append(thread.root.id.value)
                thread.replies.forEach { append("+").append(it.id.value) }
                thread.repliedTo?.let { append("[").append(it.id.value).append("]") }
            }
        }

    @Test
    fun `groups match the frozen thread shapes`() {
        val expected = mapOf(
            "empty" to emptyList<String>(),
            "single" to listOf("1"),
            "burst" to listOf("1+2+3"),
            "gapSplit" to listOf("2", "1"),
            "replyJoinsOlderGroup" to listOf("2", "1+3"),
            "deepChain" to listOf("1+2+3"),
            "orphanReply" to listOf("2", "1"),
            "equalTimestamps" to listOf("3+1+2"),
            "quotedHead" to listOf("3[2]", "1+2"),
            "mediaAndVoice" to listOf("1+2+3+4"),
            "pinnedAndEdited" to listOf("1+2+3")
        )

        val actual = JournalFixtures.all.mapValues { (_, messages) ->
            shape(MessageThreadGrouping.group(messages))
        }

        assertEquals(expected, actual)
    }

    @Test
    fun `descendants collect every transitive reply oldest first`() {
        val deep = JournalFixtures.deepChain
        assertEquals(listOf(2L, 3L), ids(MessageThreadGrouping.descendants(deep, deep[0].id)))
        assertEquals(listOf(3L), ids(MessageThreadGrouping.descendants(deep, deep[1].id)))
        assertEquals(emptyList<Long>(), ids(MessageThreadGrouping.descendants(deep, deep[2].id)))

        val quoted = JournalFixtures.quotedHead
        assertEquals(listOf(3L), ids(MessageThreadGrouping.descendants(quoted, quoted[1].id)))

        val older = JournalFixtures.replyJoinsOlderGroup
        assertEquals(listOf(3L), ids(MessageThreadGrouping.descendants(older, older[0].id)))
    }

    @Test
    fun `subthread exposes the same size the reply badge showed`() {
        val deep = JournalFixtures.deepChain
        assertEquals(3, MessageThreadGrouping.subthread(deep, deep[0]).size)
    }
}
