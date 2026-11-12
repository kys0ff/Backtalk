package off.kys.backtalk.plugin.api

import off.kys.backtalk.plugin.model.PluginMessage

/**
 * One immutable journal snapshot handed to a plugin. Rows beyond [maxRows] are dropped rather than
 * passed on, and [truncated] tells the script it is looking at a partial journal. Only identity is
 * pre-indexed here: what a message relates to is a question the plugin asks of the journal, so the
 * snapshot keeps no opinion about it.
 */
class JournalSnapshot(
    val messages: List<PluginMessage>,
    val revision: Long,
    maxRows: Int
) {
    val truncated: Boolean = messages.size > maxRows

    val visible: List<PluginMessage> = if (truncated) messages.take(maxRows) else messages

    private val idIndex: Map<String, PluginMessage> = visible.associateBy { it.id }

    /**
     * Everything a plugin can see about these rows, folded into one number. A caller that has built a
     * document from one snapshot can reuse it for the next snapshot with the same fingerprint, because no
     * script reading the second one could tell it from the first.
     */
    val fingerprint: Int = visible.fold(visible.size) { total, message ->
        31 * total + message.hashCode()
    }

    fun byId(id: String): PluginMessage? = idIndex[id]
}
