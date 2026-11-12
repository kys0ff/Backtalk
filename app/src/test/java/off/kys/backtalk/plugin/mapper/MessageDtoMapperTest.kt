package off.kys.backtalk.plugin.mapper

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.testing.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * A screen skips a rebuild when two snapshots fold to the same number, so the fold is only safe if it moves
 * whenever a plugin could have read something different. Staying put by mistake is the expensive direction:
 * the document would go on showing what the journal used to say.
 */
class MessageDtoMapperTest {

    @Test
    fun `rows that still say the same thing fold to the same number`() {
        // The table read twice hands over separate objects holding identical values, which is what a write
        // to a conversation this document never mentions looks like.
        assertEquals(fingerprint(reading()), fingerprint(reading()))
    }

    @Test
    fun `the counter a snapshot is labelled with is not part of what it says`() {
        val snapshot = MessageDtoMapper.snapshot(reading(), revision = 7, maxRows = ApiLimits().maxRows)

        assertEquals(fingerprint(reading()), snapshot.fingerprint)
    }

    @Test
    fun `a row a plugin could read differently folds to a different number`() {
        val baseline = fingerprint(reading())
        val changes = mapOf(
            "body" to listOf(message(1, 0, text = "rewritten"), message(2, 60_000L)),
            "pin" to listOf(message(1, 0, isPinned = true), message(2, 60_000L)),
            "edit" to listOf(message(1, 0, editedText = "later words"), message(2, 60_000L)),
            "reply" to listOf(message(1, 0), message(2, 60_000L, repliedTo = 1)),
            "voice" to listOf(message(1, 0, voicePath = "/sdcard/a.m4a"), message(2, 60_000L)),
            "media" to listOf(message(1, 0, mediaPath = "/sdcard/a.jpg"), message(2, 60_000L)),
            "a row arriving" to listOf(message(1, 0), message(2, 60_000L), message(3, 120_000L)),
            "a row leaving" to listOf(message(1, 0)),
            "the order rows arrive in" to listOf(message(2, 60_000L), message(1, 0))
        )

        changes.forEach { (what, journal) ->
            assertNotEquals("a change to the $what has to reach the plugin", baseline, fingerprint(journal))
        }
    }

    private fun reading() = listOf(message(1, 0), message(2, 60_000L))

    private fun fingerprint(journal: List<MessageEntity>) =
        MessageDtoMapper.snapshot(journal, revision = 1, maxRows = ApiLimits().maxRows).fingerprint
}
