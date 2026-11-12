package off.kys.backtalk.plugin.engine

import android.util.Log
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.ViewDocument
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The timings are a debugging aid, so what is pinned here is not how long anything took but which build a
 * number is attributed to: the renderer flattens on the main thread after the engine has already moved on,
 * and a line that blames one document for another's cost is worse than no line at all.
 */
class PluginTimingsTest {

    private val lines = mutableListOf<String>()
    private val timings = PluginTimings(PLUGIN, ApiLimits())

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), capture(lines)) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun `a build is reported once its document has been flattened`() {
        val document = document()
        timings.running { }
        timings.produced(document)
        assertTrue(lines.isEmpty())

        timings.flattening { }
        timings.flattened(document, rows = 2)

        val line = lines.single()
        listOf("load=", "compile=", "run=", "coerce=", "flatten=", "rows=2", "caps rows=4000")
            .forEach { assertTrue(line, line.contains(it)) }
    }

    @Test
    fun `a document the build did not produce is not counted`() {
        timings.produced(document())
        timings.flattened(document(), rows = 9)
        assertTrue(lines.isEmpty())
    }

    @Test
    fun `a refused build is reported without waiting for a document`() {
        timings.running { }
        timings.failed()
        assertTrue(lines.single().contains("run="))
    }

    @Test
    fun `the next build does not carry the previous one's cost`() {
        timings.running { Thread.sleep(SLOW_MILLIS) }
        timings.reset()

        val document = document()
        timings.produced(document)
        timings.flattened(document, rows = 0)
        assertTrue(lines.single(), lines.single().contains("run=0ms"))
    }

    private fun document() = ViewDocument(title = null, emptyText = null, rows = emptyList())

    private companion object {
        const val PLUGIN = "tester"
        const val SLOW_MILLIS = 20L
    }
}