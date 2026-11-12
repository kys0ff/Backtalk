package off.kys.backtalk.plugin.engine

import android.util.Log
import off.kys.backtalk.BuildConfig
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.ViewDocument

/**
 * What a plugin cost, printed by a debug build only: one line when a package opens and one per document,
 * so a slow plugin is diagnosed from the device instead of by guesswork. [BuildConfig.DEBUG] is a
 * compile-time constant, so a release build carries none of the measuring.
 *
 * `load` and `compile` sit inside `run` rather than beside it: a module a build requires lazily is read and
 * compiled inside the call that asked for it. The ceilings are printed alongside because a document that
 * came back small may have been cut down rather than cheap.
 */
class PluginTimings(private val pluginId: String, private val limits: ApiLimits) {

    private val nanos = LongArray(NAMES.size)

    /** The document the last build produced, so a late flatten of an older one is not counted against it. */
    @Volatile
    private var built: ViewDocument? = null

    @PublishedApi
    internal fun add(phase: Int, elapsed: Long) {
        synchronized(nanos) { nanos[phase] += elapsed }
    }

    /** A build measures itself, never the one before it. */
    fun reset() {
        synchronized(nanos) { nanos.fill(0) }
        built = null
    }

    fun opened() = report("open", rows = null)

    /** A build that produced nothing still cost something, and a watchdog refusal is the costliest kind. */
    fun failed() = report("build", rows = null)

    fun produced(document: ViewDocument) {
        built = document
    }

    /** The renderer's half of a build, which is the only phase that happens on the main thread. */
    fun flattened(document: ViewDocument, rows: Int) {
        if (built === document) report("build", rows)
    }

    private fun report(stage: String, rows: Int?) {
        if (!BuildConfig.DEBUG) return
        val taken = synchronized(nanos) { nanos.copyOf() }
        val phases = NAMES.indices.joinToString(" ") { "${NAMES[it]}=${taken[it] / NANOS_PER_MILLI}ms" }
        val size = rows?.let { " rows=$it" }.orEmpty()
        Log.d(TAG, "$pluginId $stage $phases$size $ceilings")
    }

    private val ceilings: String
        get() = "caps rows=${limits.maxRows} nodes=${limits.maxNodes} depth=${limits.maxDepth} " +
            "children=${limits.maxChildren} text=${limits.maxTextLength} buttons=${limits.maxButtons} " +
            "items=${limits.maxLayoutItems} flex=${limits.maxFlex} columns=${limits.maxColumns} lines=${limits.maxLines}"

    companion object {
        const val LOAD = 0
        const val COMPILE = 1
        const val RUN = 2
        const val COERCE = 3
        const val FLATTEN = 4

        private const val TAG = "PluginTimings"
        private const val NANOS_PER_MILLI = 1_000_000L
        private val NAMES = listOf("load", "compile", "run", "coerce", "flatten")
    }
}

/**
 * The measuring wrappers, written for a recorder that may be absent: a caller with no timings runs its
 * block and nothing else, and a release build runs it without even asking the clock.
 */
inline fun <T> PluginTimings?.loading(block: () -> T): T = timed(PluginTimings.LOAD, block)

inline fun <T> PluginTimings?.compiling(block: () -> T): T = timed(PluginTimings.COMPILE, block)

inline fun <T> PluginTimings?.running(block: () -> T): T = timed(PluginTimings.RUN, block)

inline fun <T> PluginTimings?.coercing(block: () -> T): T = timed(PluginTimings.COERCE, block)

inline fun <T> PluginTimings?.flattening(block: () -> T): T = timed(PluginTimings.FLATTEN, block)

@PublishedApi
internal inline fun <T> PluginTimings?.timed(phase: Int, block: () -> T): T {
    if (this == null || !BuildConfig.DEBUG) return block()
    val started = System.nanoTime()
    try {
        return block()
    } finally {
        add(phase, System.nanoTime() - started)
    }
}