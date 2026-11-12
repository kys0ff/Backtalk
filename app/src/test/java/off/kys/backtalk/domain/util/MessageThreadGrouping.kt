package off.kys.backtalk.domain.util

import off.kys.backtalk.common.Constants
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.Thread

/**
 * The grouping heuristic the native Threads screen used to own, kept here as the oracle the threads plugin is
 * checked against. Nothing in the app runs it: the grouping a journal reader shows is whatever its
 * plugin's Lua says, and [off.kys.backtalk.plugin.ThreadsPluginParityTest] proves the shipped package
 * still agrees with this.
 *
 * A message joins the group whose first message it replies to, otherwise the most recent group while it stays
 * inside [Constants.TIME_GAP_FOR_HEADER], otherwise it opens a new group.
 */
object MessageThreadGrouping {

    fun group(messages: List<MessageEntity>): List<Thread> {
        if (messages.isEmpty()) return emptyList()

        val sorted = messages.sortedBy { it.timestamp }
        val messageMap = sorted.associateBy { it.id }
        val groups = mutableListOf<MutableList<MessageEntity>>()

        sorted.forEach { message ->
            var foundGroup = false

            if (message.repliedToId != null) {
                for (group in groups) {
                    if (group.first().id == message.repliedToId) {
                        group.add(message)
                        foundGroup = true
                        break
                    }
                }
            }

            if (!foundGroup) {
                val lastGroup = groups.lastOrNull()
                if (lastGroup != null) {
                    val lastMessage = lastGroup.last()
                    if (message.timestamp - lastMessage.timestamp < Constants.TIME_GAP_FOR_HEADER) {
                        lastGroup.add(message)
                        foundGroup = true
                    }
                }
            }

            if (!foundGroup) {
                groups.add(mutableListOf(message))
            }
        }

        return groups.map { group ->
            val root = group.first()
            val repliedTo = root.repliedToId?.let { messageMap[it] }
            Thread(root = root, replies = group.drop(1), repliedTo = repliedTo)
        }.reversed()
    }

    /** Every transitive reply below [root], oldest first. */
    fun descendants(source: List<MessageEntity>, rootId: MessageId): List<MessageEntity> {
        val descendants = mutableListOf<MessageEntity>()
        val queue = mutableListOf(rootId)
        val visited = mutableSetOf(rootId)

        while (queue.isNotEmpty()) {
            val parentId = queue.removeAt(0)
            val children = source.filter { it.repliedToId == parentId }

            for (child in children) {
                if (child.id !in visited) {
                    descendants.add(child)
                    visited.add(child.id)
                    queue.add(child.id)
                }
            }
        }

        return descendants.sortedBy { it.timestamp }
    }

    fun subthread(source: List<MessageEntity>, root: MessageEntity): Thread =
        Thread(root = root, replies = descendants(source, root.id))
}
