package off.kys.backtalk.presentation.screen.viewmode.components

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import off.kys.backtalk.common.lock.LocalDateFormatter
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.HostAction
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeIcon
import off.kys.backtalk.plugin.model.NodeList
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.PluginIcons
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.presentation.theme.Typography
import off.kys.backtalk.util.DateFormatter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The two numbers `ThreadsAppearanceTest` reads through Robolectric, read again on a real device.
 *
 * A JVM harness draws at mdpi with the desktop font loader, so a diameter measured there proves what the
 * renderer asked for rather than what the screen gave, and a row that reaches x = 0 on a synthetic 411 dp
 * display only proves the layout carries no margin of its own. Here the density, the font loader and the
 * panel are the ones a reader uses.
 *
 * The document is written out of the model instead of from Lua because this guards the renderer: what the
 * shipped package builds is proved row by row in the parity and budget suites. Everything the renderer
 * injects is already there, since an instrumented run starts the app's own graph — unlike the JVM harness,
 * this asks nothing of Koin and leaves nothing behind.
 */
@RunWith(AndroidJUnit4::class)
class ThreadsAppearanceInstrumentedTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val formatter = DateFormatter(context, BacktalkPreferences(context))

    @Test
    fun `a feed avatar is the disc the app drew, at the density this screen uses`() {
        setShow(feedDocument())

        blocks("avatar")[0].assertWidthIsEqualTo(42.dp).assertHeightIsEqualTo(42.dp)
        blocks("avatar")[1].assertWidthIsEqualTo(42.dp).assertHeightIsEqualTo(42.dp)
    }

    @Test
    fun `a feed row runs to both edges of the screen and closes against the next`() {
        setShow(feedDocument())

        val first = blockBounds("card", 0)
        val second = blockBounds("card", 1)
        val root = rule.onAllNodesWithTag(ROOT_TAG, useUnmergedTree = true)[0].getBoundsInRoot()
        val hairline = blockBounds("divider", 0)

        assertEquals("a feed row starts at the edge of the screen", 0.dp, first.left)
        assertEquals("and stops at the other edge", root.right, first.right)
        assertEquals("with no gutter of background between two rows", first.bottom, second.top)
        assertEquals("the closing line is flush with the row", first.left, hairline.left)
        assertEquals("the closing line is the last thing in the row", first.bottom, hairline.bottom)
    }

    private fun setShow(document: ViewDocument) {
        rule.setContent { Stage(document) }
        rule.waitForIdle()
    }

    @Composable
    private fun Stage(document: ViewDocument) {
        CompositionLocalProvider(LocalDateFormatter provides formatter) {
            MaterialTheme(typography = Typography) {
                Box(modifier = Modifier.fillMaxWidth().testTag(ROOT_TAG)) {
                    DocumentRenderer(
                        document = document,
                        pluginId = PLUGIN,
                        messages = emptyMap(),
                        onOpen = { },
                        onCopy = { },
                        onShare = { }
                    )
                }
            }
        }
    }

    private fun blocks(key: String) = rule.onAllNodesWithTag("doc:$key", useUnmergedTree = true)

    private fun blockBounds(key: String, index: Int): DpRect = blocks(key)[index].getBoundsInRoot()

    private companion object {
        /** The two rows the shipped feed wraps every group in, with the words left out of the post. */
        fun feedDocument(): ViewDocument = ViewDocument(
            title = null,
            emptyText = null,
            rows = listOf(
                NodeList(
                    key = "feed",
                    style = NodeStyle(),
                    sticky = false,
                    title = null,
                    children = listOf(row("1"), row("2"))
                )
            )
        )

        private fun row(id: String) = NodeCard(
            key = "card",
            style = NodeStyle(
                padStart = SpacingToken.WIDE,
                padEnd = SpacingToken.WIDE,
                padTop = SpacingToken.ROOMY,
                padBottom = SpacingToken.NORMAL
            ),
            sticky = false,
            divider = DividerToken.HAIRLINE,
            action = HostAction.Open(OpenTarget(PLUGIN, id)),
            children = listOf(
                NodeRow(
                    key = "post",
                    style = NodeStyle(gap = SpacingToken.ROOMY),
                    sticky = false,
                    children = listOf(
                        NodeIcon(
                            key = "avatar",
                            style = NodeStyle(
                                surface = SurfaceToken.PRIMARY_CONTAINER,
                                shape = ShapeToken.PILL,
                                size = SizeToken.NORMAL,
                                pad = SpacingToken.NORMAL
                            ),
                            sticky = false,
                            name = IconRef.App(PluginIcons.PERSON)
                        ),
                        NodeColumn(
                            key = null,
                            style = NodeStyle(flex = 1),
                            sticky = false,
                            children = listOf(
                                NodeText(
                                    key = "body",
                                    style = NodeStyle(),
                                    sticky = false,
                                    tier = TextTier.BODY,
                                    value = TextContent.Static(
                                        Text(TextRef.Literal("a post measured on a real screen")),
                                        maxLines = null
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )

        const val PLUGIN = "threads"
        const val ROOT_TAG = "document-root"
    }
}
