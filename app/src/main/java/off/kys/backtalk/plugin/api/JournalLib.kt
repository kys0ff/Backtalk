package off.kys.backtalk.plugin.api

import off.kys.backtalk.plugin.model.PluginMessage
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.TwoArgFunction
import org.luaj.vm2.lib.ZeroArgFunction

/**
 * The `journal` global: a read-only window onto one [JournalSnapshot]. Only primitives and tables
 * cross this boundary, results are memoized per snapshot so repeated builds stay cheap, and the row
 * ceiling is applied here because the Lua watchdog cannot interrupt one long native call.
 */
class JournalLib(private val limits: ApiLimits) {

    var snapshot: JournalSnapshot? = null
        private set

    private val messageTableCache = HashMap<String, LuaTable>()

    val table: LuaTable = LuaTable().apply {
        set("all", object : ZeroArgFunction() {
            override fun call(): LuaValue = list(all())
        })
        set("since", object : OneArgFunction() {
            override fun call(from: LuaValue): LuaValue =
                list(all().filter { it.timestamp >= from.checklong() })
        })
        set("between", object : TwoArgFunction() {
            override fun call(from: LuaValue, to: LuaValue): LuaValue {
                val start = from.checklong()
                val end = to.checklong()
                return list(all().filter { it.timestamp >= start && it.timestamp < end })
            }
        })
        set("pinned", object : ZeroArgFunction() {
            override fun call(): LuaValue = list(all().filter { it.isPinned })
        })
        set("reminders", object : ZeroArgFunction() {
            override fun call(): LuaValue = list(all().filter { it.isReminder })
        })
        set("byId", object : OneArgFunction() {
            override fun call(id: LuaValue): LuaValue =
                current().byId(id.checkjstring())?.let(::marshal) ?: LuaValue.NIL
        })
        set("subthread", object : OneArgFunction() {
            override fun call(id: LuaValue): LuaValue =
                list(current().descendantsOf(id.checkjstring()))
        })
        set("children", object : OneArgFunction() {
            override fun call(id: LuaValue): LuaValue = list(current().childrenOf(id.checkjstring()))
        })
        set("count", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(current().visible.size)
        })
        set("revision", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(current().revision.toDouble())
        })
    }

    fun bind(snapshot: JournalSnapshot?) {
        this.snapshot = snapshot
        messageTableCache.clear()
        table.set("truncated", LuaValue.valueOf(snapshot?.truncated == true))
    }

    private fun current(): JournalSnapshot =
        snapshot ?: throw LuaError("journal is not bound to a snapshot")

    private fun all(): List<PluginMessage> = current().visible

    private fun list(messages: List<PluginMessage>): LuaTable =
        LuaTable.listOf(messages.map(::marshal).toTypedArray())

    private fun marshal(message: PluginMessage): LuaTable =
        messageTableCache.getOrPut(message.id) { message.toLuaTable() }

    private fun PluginMessage.toLuaTable(): LuaTable {
        val value = LuaTable()
        value.set("id", LuaValue.valueOf(id))
        value.set("seq", LuaValue.valueOf(seq))
        value.set("timestamp", LuaValue.valueOf(timestamp.toDouble()))
        value.set("text", LuaValue.valueOf(text.cut()))
        repliedToId?.let { value.set("repliedToId", LuaValue.valueOf(it)) }
        editedText?.let { value.set("editedText", LuaValue.valueOf(it.cut())) }
        editedAt?.let { value.set("editedAt", LuaValue.valueOf(it.toDouble())) }
        voicePath?.let { value.set("voicePath", LuaValue.valueOf(it.cut())) }
        voiceDuration?.let { value.set("voiceDuration", LuaValue.valueOf(it.toDouble())) }
        mediaPath?.let { value.set("mediaPath", LuaValue.valueOf(it.cut())) }
        mediaType?.let { value.set("mediaType", LuaValue.valueOf(it.cut())) }
        value.set("hasVoice", LuaValue.valueOf(hasVoice))
        value.set("hasMedia", LuaValue.valueOf(hasMedia))
        value.set("mediaCount", LuaValue.valueOf(mediaCount))
        value.set("isReminder", LuaValue.valueOf(isReminder))
        value.set("isPinned", LuaValue.valueOf(isPinned))
        originalCreationTimestamp?.let {
            value.set("originalCreationTimestamp", LuaValue.valueOf(it.toDouble()))
        }
        scheduledTimestamp?.let {
            value.set("scheduledTimestamp", LuaValue.valueOf(it.toDouble()))
        }
        mediaPaths?.cutList()?.let { paths ->
            value.set("mediaPaths", LuaValue.listOf(paths.map { LuaValue.valueOf(it) }.toTypedArray()))
        }
        waveformData?.cutList()?.let { samples ->
            value.set(
                "waveformData",
                LuaValue.listOf(samples.map { LuaValue.valueOf(it.toDouble()) }.toTypedArray())
            )
        }
        return value
    }

    private fun String.cut(): String =
        if (length > limits.maxTextLength) take(limits.maxTextLength) else this

    private fun <T> List<T>.cutList(): List<T>? =
        take(limits.maxListLength).ifEmpty { null }
}
