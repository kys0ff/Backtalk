package off.kys.backtalk.plugin.mapper

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.api.JournalSnapshot
import off.kys.backtalk.plugin.model.PluginMessage

/** Projects the Room row onto the narrow, value-only shape a plugin is allowed to see. */
object MessageDtoMapper {

    fun snapshot(messages: List<MessageEntity>, revision: Long, maxRows: Int): JournalSnapshot =
        JournalSnapshot(
            messages = messages.mapIndexed { index, message -> message.toDto(index) },
            revision = revision,
            maxRows = maxRows
        )

    private fun MessageEntity.toDto(seq: Int) = PluginMessage(
        id = id.value.toString(),
        seq = seq,
        timestamp = timestamp,
        text = text,
        repliedToId = repliedToId?.value?.toString(),
        editedText = editedText,
        editedAt = editedAt,
        voicePath = voicePath,
        voiceDuration = voiceDuration,
        waveformData = waveformData,
        mediaPath = mediaPath,
        mediaPaths = mediaPaths,
        mediaType = mediaType,
        isReminder = isReminder,
        isPinned = isPinned,
        originalCreationTimestamp = originalCreationTimestamp,
        scheduledTimestamp = scheduledTimestamp
    )
}
