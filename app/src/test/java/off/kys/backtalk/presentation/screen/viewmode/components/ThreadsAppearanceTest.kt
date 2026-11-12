package off.kys.backtalk.presentation.screen.viewmode.components

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.mapper.MessageDtoMapper
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.plugin.testing.bundledPackage
import off.kys.backtalk.plugin.testing.pluginDocument
import off.kys.backtalk.testing.HOUR
import off.kys.backtalk.testing.JournalFixtures
import off.kys.backtalk.testing.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The measurements the app used to make about a Threads row, read back off the composition the shipped
 * package builds. The parity test proves a document has the right shape; this proves it is laid out at the
 * right sizes, in the right places, on a real screen.
 *
 * Robolectric draws at mdpi, so one dp is one pixel and every number below is one the old Kotlin card layer
 * hard-coded. Blocks are read from the unmerged tree: a card is clickable, and a clickable swallows the
 * semantics of everything inside it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h891dp")
class ThreadsAppearanceTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val environment = DocumentTestEnvironment(context)

    @After
    fun tearDown() {
        environment.close()
    }

    // region showing a document

    private fun show(journal: List<MessageEntity>, document: () -> ViewDocument) {
        val built = document()
        rule.setContent { environment.Document(built, journal) }
        rule.waitForIdle()
    }

    private fun showFeed(journal: List<MessageEntity>) = show(journal) { harness(journal).feed() }

    private fun showDetail(journal: List<MessageEntity>, focusId: String) =
        show(journal) { harness(journal).detail(focusId) }

    private fun harness(journal: List<MessageEntity>) = LuaPluginHarness.fromPackage(
        pluginId = DocumentTestEnvironment.PLUGIN,
        files = bundledPackage(DocumentTestEnvironment.PLUGIN),
        messages = MessageDtoMapper
            .snapshot(journal, revision = 1L, maxRows = ApiLimits().maxRows)
            .messages
    )

    /** A head that opens its own group a day later, quoting the message [quoted] left behind. */
    private fun quoting(quoted: MessageEntity): List<MessageEntity> = listOf(
        message(1, 0),
        quoted.copy(
            repliedToId = MessageId(1),
            voicePath = quoted.voicePath,
            mediaPath = quoted.mediaPath
        ),
        message(3, 2 * HOUR, text = "answers it", repliedTo = 2)
    )

    // endregion

    // region reading the tree back

    private fun blocks(key: String) = rule.onAllNodesWithTag("doc:$key", useUnmergedTree = true)

    private fun boundsOf(key: String, index: Int = 0): DpRect = blocks(key)[index].getBoundsInRoot()

    private fun count(key: String): Int = blocks(key).fetchSemanticsNodes().size

    /** The boxes a container lays out, in the order it draws them — an action bar's three verbs. */
    private fun childrenOf(key: String, index: Int = 0): List<DpRect> =
        blocks(key)[index].fetchSemanticsNode().children.map { it.asBox() }

    private fun textOf(key: String, index: Int = 0): String =
        blocks(key)[index].fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ") { it.text }

    private fun SemanticsNode.asBox(): DpRect {
        val edges = boundsInRoot
        return DpRect(edges.left.dp, edges.top.dp, edges.right.dp, edges.bottom.dp)
    }

    private fun assertDp(expected: Dp, actual: Dp, what: String) {
        val off = (expected - actual)
        assertTrue(
            "$what: expected $expected, measured $actual",
            if (off < 0.dp) -off <= TOLERANCE else off <= TOLERANCE
        )
    }

    /** A gap the renderer shares out between children, which it rounds to the pixel it draws. */
    private fun assertClose(expected: Dp, actual: Dp, what: String) {
        assertTrue("$what: expected about $expected, measured $actual", (expected - actual) <= 2.dp)
    }

    private fun repliesOf(count: Long): String =
        context.getString(R.string.threads_replies_count).format(count)

    // endregion

    @Test
    fun `a feed avatar is the disc the app drew`() {
        showFeed(JournalFixtures.quotedHead)

        blocks("avatar")[0].assertWidthIsEqualTo(42.dp).assertHeightIsEqualTo(42.dp)
    }

    @Test
    fun `a thread head wears the larger disc and its replies the smaller one`() {
        showDetail(JournalFixtures.deepChain, focusId = "1")

        blocks("avatar")[0].assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        blocks("avatar")[1].assertWidthIsEqualTo(36.dp).assertHeightIsEqualTo(36.dp)
        blocks("avatar")[2].assertWidthIsEqualTo(36.dp).assertHeightIsEqualTo(36.dp)
    }

    @Test
    fun `a quote wears the mini avatar`() {
        showFeed(JournalFixtures.quotedHead)

        // The row's own disc is drawn first; the twenty point mini avatar belongs to the quote.
        blocks("avatar")[1].assertWidthIsEqualTo(20.dp).assertHeightIsEqualTo(20.dp)
    }

    @Test
    fun `a feed row runs to the edge of the screen and closes against the next`() {
        showFeed(JournalFixtures.quotedHead)

        val first = boundsOf("card", 0)
        val second = boundsOf("card", 1)

        assertDp(0.dp, first.left, "a feed row starts at the edge of the screen")
        assertDp(411.dp, first.width, "a feed row is as wide as the screen")
        assertDp(first.bottom, second.top, "rows close against each other with no gutter of background")
    }

    @Test
    fun `the line that closes a feed row is hair-weight and part of the tap target`() {
        showFeed(JournalFixtures.quotedHead)

        val card = boundsOf("card", 0)
        val hairline = boundsOf("divider", 0)

        assertTrue(
            "the closing line is hair-weight, never thicker: measured ${hairline.height}",
            hairline.height <= 1.5.dp
        )
        assertDp(411.dp, hairline.width, "the closing line runs the whole width of the row")
        assertDp(card.left, hairline.left, "the closing line is flush with the row")
        assertDp(card.bottom, hairline.bottom, "the closing line is the last thing in the row")

        blocks("divider")[0].performClick()
        rule.waitUntil { environment.opened.isNotEmpty() }
        assertEquals(OpenTarget(DocumentTestEnvironment.PLUGIN, "3"), environment.opened.single())
    }

    @Test
    fun `a feed row keeps the room the app left around a post`() {
        showFeed(JournalFixtures.quotedHead)

        val card = boundsOf("card", 0)
        val post = boundsOf("post", 0)
        val hairline = boundsOf("divider", 0)

        assertDp(16.dp, post.left - card.left, "sixteen points at the start")
        assertDp(16.dp, card.right - post.right, "sixteen points at the end")
        assertDp(12.dp, post.top - card.top, "twelve points above the post")
        assertDp(8.dp, hairline.top - post.bottom, "eight points below it, above the line that closes it")
    }

    @Test
    fun `an author line is a name a rung above its moment and four points apart`() {
        showFeed(JournalFixtures.burst)

        val name = boundsOf("name", 0)
        val whenLine = boundsOf("when", 0)

        assertDp(4.dp, whenLine.left - name.right, "the gutter the old header line kept")
        assertTrue(
            "the name is set above its moment: $name against $whenLine",
            name.height > whenLine.height
        )
        assertClose(name.midY, whenLine.midY, "and the two hang on the same line")
        // Which rung each is drawn on, and the bold the name is printed with, cannot be read off a
        // semantics node; DocumentTokenMappingTest pins the tier, size and weight each word resolves to.
    }

    @Test
    fun `a quote box keeps twelve points inside and attributes what it shows`() {
        showFeed(JournalFixtures.quotedHead)

        val box = boundsOf("quote", 0)
        val header = boundsOf("quote_head", 0)
        val name = boundsOf("name", 1)
        val whenLine = boundsOf("when", 1)

        assertDp(12.dp, header.left - box.left, "twelve points inside the box")
        assertDp(12.dp, box.right - header.right, "twelve points inside the box")
        assertDp(12.dp, header.top - box.top, "twelve points above the header")
        assertDp(4.dp, whenLine.left - name.right, "four points between the name and the day")
        assertDp(name.height, whenLine.height, "a quote attributes its author and its day on one rung")
    }

    @Test
    fun `a quote counts its replies on the line under what it shows`() {
        showFeed(JournalFixtures.quotedHead)

        val count = boundsOf("count", 0)
        val teaser = boundsOf("body", 0)

        assertEquals(repliesOf(1), textOf("count"))
        assertDp(12.dp, count.left - boundsOf("quote", 0).left, "the count keeps the same room inside as the rest")
        assertTrue("the count comes after what the quote shows", count.top > teaser.bottom)
    }

    @Test
    fun `a quoted voice note is read as a voice note`() {
        showFeed(quoting(message(2, 60_000L, text = "", voicePath = "/sdcard/b.m4a")))

        assertEquals(1, count("teaser"))
        assertLabelledOnce(context.getString(R.string.chat_media_voice))
    }

    @Test
    fun `a quoted picture is read as a picture`() {
        showFeed(quoting(message(2, 60_000L, text = "", mediaPath = "/sdcard/a.jpg")))

        assertEquals(1, count("teaser"))
        assertLabelledOnce(context.getString(R.string.chat_media_image))
    }

    @Test
    fun `a quoted message that says something is read as what it says`() {
        showFeed(quoting(message(2, 60_000L, text = "some quoted words")))

        assertEquals(0, count("teaser"))
        assertLabelledOnce("some quoted words")
    }

    private fun assertLabelledOnce(label: String) {
        rule.onAllNodes(hasText(label), useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun `the verbs under a post sit at both ends of the room they are given`() {
        showFeed(JournalFixtures.burst)

        val bar = boundsOf("actions", 0)
        val verbs = childrenOf("actions")

        assertEquals(3, verbs.size)
        verbs.forEach { verb -> assertDp(26.dp, verb.height, "an icon action is a touch target tall") }
        assertDp(bar.left, verbs[0].left, "the first verb sits flush at the start")
        assertDp(bar.right, verbs[2].right, "the last verb sits flush at the end")
        assertDp(verbs[1].left - verbs[0].right, verbs[2].left - verbs[1].right, "and the room between them is shared out")
    }

    @Test
    fun `a thread head spreads its verbs across the block`() {
        showDetail(JournalFixtures.deepChain, focusId = "1")

        val bar = boundsOf("actions", 0)
        val verbs = childrenOf("actions")
        val leading = verbs[0].left - bar.left
        val firstGap = verbs[1].left - verbs[0].right
        val lastGap = verbs[2].left - verbs[1].right
        val trailing = bar.right - verbs[2].right

        assertDp(26.dp, verbs[0].height, "an icon action is a touch target tall")
        assertDp(firstGap, lastGap, "the room between verbs is shared out")
        assertDp(leading, trailing, "the block keeps the same room at both ends")
        assertClose(leading * 2, firstGap, "and each end keeps half of what the middle keeps")
    }

    @Test
    fun `the rail reaches the bottom of the row it hangs its reply in`() {
        showDetail(JournalFixtures.deepChain, focusId = "1")

        assertEquals(1, count("rail"))
        val rail = boundsOf("rail", 0)
        val card = boundsOf("card", 1)
        val avatar = boundsOf("avatar", 1)

        assertDp(2.dp, rail.width, "the rail is two points of rule")
        assertDp(avatar.bottom, rail.top, "it starts under the disc it hangs from")
        assertDp(card.bottom, rail.bottom, "and reaches the bottom of the row, where the next disc begins")
    }

    @Test
    fun `tapping a quote opens the thread it quotes`() {
        showFeed(JournalFixtures.quotedHead)

        // The box sits inside a row that is itself a tap target, and this lands in the middle of it.
        blocks("quote")[0].performClick()
        rule.waitUntil { environment.opened.isNotEmpty() }
        assertEquals(OpenTarget(DocumentTestEnvironment.PLUGIN, "2"), environment.opened.single())
    }

    @Test
    fun `tapping a reply opens the group it hangs in`() {
        showDetail(JournalFixtures.deepChain, focusId = "1")

        blocks("content")[0].performClick()
        rule.waitUntil { environment.opened.isNotEmpty() }
        assertEquals(OpenTarget(DocumentTestEnvironment.PLUGIN, "2"), environment.opened.single())
    }

    @Test
    fun `a card that hugs its content stops short of the screen`() {
        val document = LuaPluginHarness(
            pluginId = DocumentTestEnvironment.PLUGIN,
            module = pluginDocument(
                """
                { kind = "doc", rows = {
                  { kind = "card", key = "card", fit = "hug",
                    children = { { kind = "text", text = "a short line" } } }
                } }
                """
            ),
            messages = emptyList()
        ).feed()
        rule.setContent { environment.Document(document, emptyList()) }

        assertTrue(
            "a hug card is only as wide as its own content: measured ${boundsOf("card").width}",
            boundsOf("card", 0).width < 411.dp
        )
    }

    private companion object {
        /** Half a point of tolerance: rounding at the density Robolectric draws at, nothing more. */
        val TOLERANCE = 0.6.dp
    }
}

/** A box on the screen keeps its edges and not its measures, and a test reads measures. */
private val DpRect.width: Dp get() = right - left
private val DpRect.height: Dp get() = bottom - top
private val DpRect.midY: Dp get() = (top + bottom) / 2f
