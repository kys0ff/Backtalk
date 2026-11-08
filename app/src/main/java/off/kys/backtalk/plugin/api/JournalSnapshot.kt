package off.kys.backtalk.plugin.api

import off.kys.backtalk.plugin.model.PluginMessage

/**
 * One immutable journal snapshot handed to a plugin, with the lookups the read-only API exposes
 * pre-indexed so a build never rescans the whole journal. Rows beyond [maxRows] are dropped rather
 * than passed on, and [truncated] tells the script it is looking at a partial journal.
 */
class JournalSnapshot(
    val messages: List<PluginMessage>,
    val revision: Long,
    maxRows: Int
) {
    val truncated: Boolean = messages.size > maxRows

    val visible: List<PluginMessage> = if (truncated) messages.take(maxRows) else messages

    private val idIndex: Map<String, PluginMessage> = visible.associateBy { it.id }

    private val childIndex: Map<String, List<PluginMessage>> = visible
        .filter { it.repliedToId != null }
        .groupBy { requireNotNull(it.repliedToId) }

    fun byId(id: String): PluginMessage? = idIndex[id]

    fun childrenOf(id: String): List<PluginMessage> = childIndex[id].orEmpty()

    /** Every transitive reply below [rootId], oldest first, without revisiting a message. */
    fun descendantsOf(rootId: String): List<PluginMessage> {
        val visited = mutableSetOf(rootId)
        val queue = ArrayDeque(listOf(rootId))
        val found = mutableListOf<PluginMessage>()
        while (queue.isNotEmpty()) {
            for (child in childrenOf(queue.removeFirst())) {
                if (visited.add(child.id)) {
                    found.add(child)
                    queue.addLast(child.id)
                }
            }
        }
        return found.sortedBy { it.timestamp }
    }
}
