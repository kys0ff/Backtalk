package off.kys.backtalk.plugin.model

/**
 * The read-only view of one journal message that a plugin may see. Plain values on purpose: nothing
 * from Room, Android or the file system ever crosses into the Lua runtime.
 *
 * @property id opaque message token; plugins must treat it as a string and never do arithmetic on it
 * @property seq position in the journal snapshot, so scripts can sort stably
 */
data class PluginMessage(
    val id: String,
    val seq: Int,
    val timestamp: Long,
    val text: String,
    val repliedToId: String? = null,
    val editedText: String? = null,
    val editedAt: Long? = null,
    val voicePath: String? = null,
    val voiceDuration: Long? = null,
    val waveformData: List<Float>? = null,
    val mediaPath: String? = null,
    val mediaPaths: List<String>? = null,
    val mediaType: String? = null,
    val isReminder: Boolean = false,
    val isPinned: Boolean = false,
    val originalCreationTimestamp: Long? = null,
    val scheduledTimestamp: Long? = null
) {
    val displayText: String get() = editedText?.takeIf { it.isNotEmpty() } ?: text
    val mediaPathsOrNull: List<String>?
        get() = buildList {
            mediaPath?.let(::add)
            mediaPaths?.let(::addAll)
        }.distinct().ifEmpty { null }

    /** The media facts, decided here rather than by a script probing path fields for nil. */
    val hasVoice: Boolean get() = voicePath != null
    val hasMedia: Boolean get() = mediaPathsOrNull != null
    val mediaCount: Int get() = mediaPathsOrNull?.size ?: 0
}
