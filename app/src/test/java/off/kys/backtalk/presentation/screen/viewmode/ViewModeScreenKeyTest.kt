package off.kys.backtalk.presentation.screen.viewmode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Voyager gives every screen of the same class one key, and one key means one lifecycle owner, one
 * `ViewModelStore` and one saved-state bundle. These tests freeze the identity a view mode document has to
 * keep so that opening a conversation really opens it, and so the back stack never holds two of the same.
 */
class ViewModeScreenKeyTest {

    private fun plugins() = listOf("threads", "thread", "gallery", "a", "my-plugin")
    // `""` is deliberately missing here: it is the feed again, which `no focus and an empty focus are the
    // same document` covers, and the spread below has to be one key per row.
    private fun focuses() = listOf(null, "1", "12", "123", "9223372036854775806")

    @Test
    fun `a key names both the plugin and the document it shows`() {
        assertEquals("viewmode/threads/#", viewModeKey("threads", null))
        assertEquals("viewmode/threads/123#", viewModeKey("threads", "123"))
        assertEquals("viewmode/gallery/123#", viewModeKey("gallery", "123"))
        assertNotEquals(viewModeKey("threads", null), viewModeKey("threads", "1"))
    }

    @Test
    fun `the screen key is the key of the document it was opened for`() {
        assertEquals(viewModeKey("threads", "7"), ViewModeScreen("threads", "7").key)
        assertEquals(viewModeKey("threads", null), ViewModeScreen("threads").key)
        assertEquals(viewModeKey("threads", ""), ViewModeScreen("threads", "").key)
    }

    @Test
    fun `no focus and an empty focus are the same document`() {
        assertEquals(viewModeKey("threads", null), viewModeKey("threads", ""))
        assertEquals(
            viewModeKey("threads", NO_FOCUS),
            viewModeKey("threads", null)
        )
    }

    @Test
    fun `no key is a prefix of another`() {
        // Navigator.dispose drops saved state by startsWith(screen.key), so a nested key would let popping
        // one document wipe the saved state of another one still on the stack.
        val keys = plugins().flatMap { plugin -> focuses().map { viewModeKey(plugin, it) } }
        assertTrue("the key set has no repeats", keys.size == keys.distinct().size)
        keys.forEach { key ->
            keys.filterNot { it == key }.forEach { other ->
                assertFalse("$key nests inside $other", other.startsWith(key))
            }
        }
    }

    @Test
    fun `the document already on top is not opened again`() {
        val stack = listOf("root", viewModeKey("threads", "1"))
        assertEquals(
            ViewModeNavigation.Stay,
            navigationFor(stack, "threads", "1")
        )
    }

    @Test
    fun `a document deeper in the stack is returned to instead of duplicated`() {
        val stack = listOf(
            viewModeKey("threads", null),
            viewModeKey("threads", "1"),
            viewModeKey("threads", "2")
        )
        assertEquals(
            ViewModeNavigation.JumpTo(viewModeKey("threads", "1")),
            navigationFor(stack, "threads", "1")
        )
    }

    @Test
    fun `an absent document is pushed`() {
        val stack = listOf(viewModeKey("threads", null), viewModeKey("threads", "1"))
        assertEquals(
            ViewModeNavigation.Push("threads", "2"),
            navigationFor(stack, "threads", "2")
        )
    }

    @Test
    fun `a feed opened from a plugin of the same name is pushed, not popped toward`() {
        // popUntil pops while its predicate is false, so asking for a screen that is not on the stack would
        // destroy everything above the root. Only a membership check may lead to a jump.
        val stack = listOf("settings", "statistics")
        val decision = navigationFor(stack, "threads", null)
        assertTrue(decision is ViewModeNavigation.Push)
    }

    @Test
    fun `a focusless open lands on the feed that is already on top`() {
        val stack = listOf(viewModeKey("threads", null))
        assertEquals(ViewModeNavigation.Stay, navigationFor(stack, "threads", ""))
        assertEquals(ViewModeNavigation.Stay, navigationFor(stack, "threads", null))
    }
}
