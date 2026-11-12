package off.kys.backtalk.plugin.engine

import org.luaj.vm2.Globals
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Prototype
import org.luaj.vm2.compiler.LuaC
import java.io.ByteArrayInputStream
import java.security.MessageDigest

/**
 * Lua parsed once per package version instead of once per screen.
 *
 * Parsing is the expensive half of opening a package, and the same bytes used to be parsed by the menu
 * indexer and then again by every view mode opened afterwards. A `Prototype` is finished bytecode and
 * nothing else: no environment, no globals, no state an earlier run could have left in it. The sandbox is
 * bound afterwards, when the closure is built for one [Globals], so two screens of one plugin share the
 * code and keep two separate worlds.
 *
 * A chunk is remembered by its name *and* the exact bytes it was compiled from, which is what makes the
 * cache safe to keep process-wide: editing a module changes its key, so old bytecode cannot come back.
 * Only compiled chunks are kept, top-level statements still run once per runtime under the watchdog, and
 * nothing here is ever written to disk.
 */
object CompiledChunkCache {

    /** A few packages' worth of modules. Beyond that the oldest chunk is simply compiled again. */
    private const val MAX_CHUNKS = 48

    /** Access-ordered, so the chunks a screen is drawing from are the last ones to be dropped. */
    private val prototypes = object : LinkedHashMap<Key, Prototype>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Key, Prototype>): Boolean = size > MAX_CHUNKS
    }

    /**
     * Compiles [text] as the chunk [chunkName], or reuses the bytecode those same bytes produced, and binds
     * the result into one sandbox's globals.
     *
     * @throws LuaError if the bytes are not valid Lua, which is for the caller to turn into its own error.
     */
    fun load(chunkName: String, text: String, globals: Globals): LuaValue {
        val bytes = text.toByteArray()
        val key = Key(chunkName, MessageDigest.getInstance("SHA-256").digest(bytes))
        val prototype = synchronized(prototypes) { prototypes[key] }
            ?: compile(chunkName, bytes).also { found ->
                synchronized(prototypes) { prototypes[key] = found }
            }
        return LuaC.instance.load(prototype, chunkName, globals)
    }

    private fun compile(chunkName: String, bytes: ByteArray): Prototype = try {
        LuaC.instance.compile(ByteArrayInputStream(bytes), chunkName)
    } catch (error: LuaError) {
        throw error
    } catch (error: Exception) {
        throw LuaError("load $chunkName: $error")
    }

    /** One chunk, named by what it is called and by what it says. */
    private class Key(private val name: String, private val digest: ByteArray) {

        private val hash = 31 * name.hashCode() + digest.contentHashCode()

        override fun hashCode(): Int = hash

        override fun equals(other: Any?): Boolean =
            other is Key && other.name == name && other.digest.contentEquals(digest)
    }
}
