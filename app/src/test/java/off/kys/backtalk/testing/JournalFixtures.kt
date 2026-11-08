package off.kys.backtalk.testing

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId

val HOUR: Long = 3_600_000L

fun message(
    id: Long,
    timestamp: Long,
    text: String = "message $id",
    repliedTo: Long? = null,
    voicePath: String? = null,
    mediaPath: String? = null,
    mediaPaths: List<String>? = null,
    mediaType: String? = null,
    editedText: String? = null,
    isPinned: Boolean = false
): MessageEntity = MessageEntity(
    id = MessageId(id),
    text = text,
    timestamp = timestamp,
    repliedToId = repliedTo?.let(::MessageId),
    editedText = editedText,
    voicePath = voicePath,
    voiceDuration = if (voicePath != null) 4_000L else null,
    waveformData = if (voicePath != null) listOf(0.1f, 0.5f, 0.2f) else null,
    isPinned = isPinned,
    mediaPath = mediaPath,
    mediaPaths = mediaPaths,
    mediaType = mediaType
)

/**
 * Journals covering the tricky parts of the grouping heuristic, shared by the native grouping test
 * and the Lua plugin parity test.
 */
object JournalFixtures {

    val empty = emptyList<MessageEntity>()

    val single = listOf(message(1, 0))

    /** Consecutive messages inside the one hour window merge into the first group. */
    val burst = listOf(
        message(1, 0),
        message(2, 10 * 60_000L),
        message(3, 20 * 60_000L)
    )

    /** A gap larger than the window opens a new group. */
    val gapSplit = listOf(
        message(1, 0),
        message(2, 2 * HOUR)
    )

    /** A reply to an older group head joins that group even when the newest group is closer in time. */
    val replyJoinsOlderGroup = listOf(
        message(1, 0),
        message(2, 3 * HOUR),
        message(3, 3 * HOUR + 5 * 60_000L, repliedTo = 1)
    )

    /** A reply to a non-head member falls through to the time-gap merge of the last group. */
    val deepChain = listOf(
        message(1, 0),
        message(2, 5 * 60_000L, repliedTo = 1),
        message(3, 10 * 60_000L, repliedTo = 2)
    )

    /** A reply pointing at a message that does not exist behaves like an ordinary message. */
    val orphanReply = listOf(
        message(1, 0),
        message(2, 2 * HOUR, repliedTo = 99)
    )

    /** Equal timestamps keep the incoming order, which is what the stable sort guarantees. */
    val equalTimestamps = listOf(
        message(3, HOUR),
        message(1, HOUR),
        message(2, HOUR)
    )

    /** A group head that replies to a message outside its own group renders as a quoted message. */
    val quotedHead = listOf(
        message(1, 0),
        message(2, 60_000L, repliedTo = 1),
        message(3, 2 * HOUR, repliedTo = 2)
    )

    val mediaAndVoice = listOf(
        message(1, 0, text = "", mediaPath = "/sdcard/a.jpg"),
        message(2, 60_000L, text = "", voicePath = "/sdcard/b.m4a"),
        message(
            3,
            120_000L,
            text = "",
            mediaPaths = listOf("/sdcard/c.jpg", "/sdcard/d.gif"),
            mediaType = "image/gif"
        ),
        message(4, 180_000L, text = "caption hidden by rule", mediaPath = "/sdcard/e.jpg")
    )

    val pinnedAndEdited = listOf(
        message(1, 0, isPinned = true),
        message(2, 60_000L, text = "original", editedText = "edited"),
        message(3, 120_000L, repliedTo = 1)
    )

    val all: Map<String, List<MessageEntity>> = linkedMapOf(
        "empty" to empty,
        "single" to single,
        "burst" to burst,
        "gapSplit" to gapSplit,
        "replyJoinsOlderGroup" to replyJoinsOlderGroup,
        "deepChain" to deepChain,
        "orphanReply" to orphanReply,
        "equalTimestamps" to equalTimestamps,
        "quotedHead" to quotedHead,
        "mediaAndVoice" to mediaAndVoice,
        "pinnedAndEdited" to pinnedAndEdited
    )
}
