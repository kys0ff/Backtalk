package off.kys.backtalk.presentation.screen.viewmode.components

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import off.kys.backtalk.common.lock.LocalDateFormatter
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.common.registry.CaptionWordsRegistry
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.plugin.registry.MemoryPluginSourceReader
import off.kys.backtalk.plugin.registry.PluginSourceReader
import off.kys.backtalk.presentation.theme.Typography
import off.kys.backtalk.util.AudioPlayer
import off.kys.backtalk.util.DateFormatter
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/**
 * What a document needs before it can be drawn on a JVM: the handful of singles the renderer injects, the
 * date formatter it reads out of the composition, and a theme whose type ramp is the app's own.
 *
 * Robolectric hosts the composition, so the screen, its density and its width are the test class's own
 * `@Config`; this keeps only the ambient values honest. Nothing here reaches a disk, a network or an image
 * loader — which is why a test draws a compact media line and never a full `media` node.
 */
class DocumentTestEnvironment(context: Context) {

    /** Every target the document tried to open, in the order the reader tapped it. */
    val opened = mutableListOf<OpenTarget>()

    /** The texts the copy and share verbs were handed, which is how a verb is proved without a screen. */
    val copied = mutableListOf<String>()
    val shared = mutableListOf<String>()

    private val formatter = DateFormatter(context, BacktalkPreferences(context))

    init {
        startDependencies(context)
    }

    /** The graph these tests start leaves with them, so a plain unit test never finds it half-built. */
    fun close() {
        stopKoin()
    }

    /** The messages a document reads its text, dates and attachments from, keyed the way the host keys them. */
    private fun messagesOf(messages: List<MessageEntity>): Map<String, MessageEntity> =
        messages.associateBy { it.id.value.toString() }

    /** Draws a whole document the way the view-mode screen does: one scrolling list, one row per hoisted node. */
    @Composable
    fun Document(document: ViewDocument, messages: List<MessageEntity>, pluginId: String = PLUGIN) {
        val byId = remember(messages) { messagesOf(messages) }
        Stage {
            Box(modifier = Modifier.fillMaxWidth().testTag(ROOT_TAG)) {
                DocumentRenderer(
                    document = document,
                    pluginId = pluginId,
                    messages = byId,
                    onOpen = { opened.add(it) },
                    onCopy = { copied.add(it) },
                    onShare = { shared.add(it) }
                )
            }
        }
    }

    /**
     * Draws one node as a row of a list, for a shape a full document cannot show on its own — a box that
     * hugs its content, a spacer, a state marker — where the lazy list would only add a second scroll axis.
     */
    @Composable
    fun Node(node: ViewNode, messages: List<MessageEntity>) {
        val byId = remember(messages) { messagesOf(messages) }
        Stage {
            Box(modifier = Modifier.fillMaxWidth().testTag(ROOT_TAG)) {
                NodeView(
                    node = node,
                    messages = byId,
                    actions = DocumentActions(
                        pluginId = PLUGIN,
                        open = { opened.add(it) },
                        copy = { copied.add(it) },
                        share = { shared.add(it) },
                        scrollTo = { }
                    )
                )
            }
        }
    }

    @Composable
    private fun Stage(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalDateFormatter provides formatter) {
            MaterialTheme(typography = Typography) { content() }
        }
    }

    companion object {
        /** The tag every measurement starts from, so a row's position is read against the screen's edge. */
        const val ROOT_TAG = "document-root"

        const val PLUGIN = "threads"

        /**
         * The few things the renderer injects. These tests do not run the app's application class, so the
         * graph is started here instead of dragging the whole module — and its database — along. It is
         * started fresh every time: the JVM is shared with the plain unit tests, and whichever graph was up
         * when this harness began is not the one it wants.
         */
        private fun startDependencies(context: Context) {
            stopKoin()
            startKoin {
                modules(
                    module {
                        single { CaptionWordsRegistry(context) }
                        single { AudioPlayer() }
                        single { BacktalkPreferences(context) }
                        single<PluginSourceReader> { MemoryPluginSourceReader(emptyMap()) }
                    }
                )
            }
        }
    }
}
