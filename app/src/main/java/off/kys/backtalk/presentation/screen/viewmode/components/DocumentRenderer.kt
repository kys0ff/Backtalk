package off.kys.backtalk.presentation.screen.viewmode.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.engine.PluginTimings
import off.kys.backtalk.plugin.engine.flattening
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.Text as DocumentText
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.ViewNode

/**
 * Draws a whole view document in a single scrolling list.
 *
 * [renderRows] has already flattened the tree into rows — one per root node, one per stream child, one per
 * line of a grid — so nothing here can nest a scrollable inside a scrollable. Each row then draws its own
 * node recursively through [NodeView], which means a plugin composes primitives into a card, a bubble or a
 * gallery page without the renderer knowing the difference. A stream's decoration is applied by the host
 * around every row it produced; a heading is a row of its own, pinned only when the plugin asks for it and
 * drawn on an opaque surface so the rows sliding under it stay hidden.
 *
 * A `scroll_to` is resolved here, because this is the only place that knows which row a message id ended up in.
 */
@Composable
fun DocumentRenderer(
    document: ViewDocument,
    pluginId: String,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier = Modifier,
    emptyMessage: String? = null,
    timings: PluginTimings? = null,
    listState: LazyListState = rememberLazyListState()
) {
    val rows = remember(document) {
        val flattened = timings.flattening { document.renderRows() }
        timings?.flattened(document, flattened.size)
        flattened
    }
    val firstRowOf = remember(rows) { rows.buildRowIndex() }
    val scrollScope = rememberCoroutineScope()
    // The screen hands over fresh lambdas every time it recomposes, and an action object built from them
    // would change with them, which is the whole visible list finding out it has to draw itself again.
    // Reading the latest callback only when a button is pressed keeps one object down the whole tree.
    val openTarget = rememberUpdatedState(onOpen)
    val copyText = rememberUpdatedState(onCopy)
    val shareText = rememberUpdatedState(onShare)
    val actions = remember(pluginId, firstRowOf, scrollScope, listState) {
        DocumentActions(
            pluginId = pluginId,
            open = { target -> openTarget.value(target) },
            copy = { text -> copyText.value(text) },
            share = { text -> shareText.value(text) },
            scrollTo = { id ->
                firstRowOf[id]?.let { index ->
                    scrollScope.launch { listState.animateScrollToItem(index) }
                }
            }
        )
    }

    if (rows.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = emptyMessage.orEmpty(),
                style = MaterialTheme.typography.bodyLarge
            )
        }
        return
    }

    LazyColumn(modifier = modifier, state = listState) {
        rows.forEach { row ->
            when (row) {
                is RenderRow.Header -> if (row.sticky) {
                    stickyHeader(key = row.key, contentType = row.contentType) {
                        StickyHeader(row.title, messages)
                    }
                } else {
                    item(key = row.key, contentType = row.contentType) { Header(row.title, messages) }
                }

                is RenderRow.Item -> item(key = row.key, contentType = row.contentType) {
                    FramedRow(row.node, row.decoration) { NodeView(row.node, messages, actions) }
                }

                is RenderRow.Cells -> item(key = row.key, contentType = row.contentType) {
                    CellsRow(row, messages, actions)
                }
            }
        }
    }
}

/**
 * The room a stream's children share. `gap` spaces the rows apart and `pad` sits inside the box, so a
 * plugin that only says `gap = "normal"` still gets separated rows and one that names a surface gets a
 * box per row rather than one box around the whole document.
 *
 * A card is the exception: it frames itself, so the host lays nothing around it. That is what lets a feed
 * row run edge to edge and close against the next one with no seam of background in between.
 */
@Composable
private fun FramedRow(
    node: ViewNode,
    decoration: NodeStyle,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (node is NodeCard) {
        content()
        return
    }
    val drawn = nodeStyle(decoration)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ROW_INSET, vertical = drawn.gap / 2)
            .applyNodeStyle(drawn)
            .padding(drawn.padding)
    ) { content() }
}

/** One line of a `grid`. Each cell takes its `span` of the columns, and leftovers keep their share empty. */
@Composable
private fun CellsRow(
    row: RenderRow.Cells,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    modifier: Modifier = Modifier
) {
    val drawn = nodeStyle(row.decoration)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ROW_INSET, vertical = drawn.gap / 2)
            .applyNodeStyle(drawn)
            .padding(drawn.padding),
        horizontalArrangement = Arrangement.spacedBy(
            if (drawn.gap > CELL_GUTTER) drawn.gap else CELL_GUTTER
        )
    ) {
        var used = 0
        row.cells.forEach { cell ->
            val span = cell.style.span.coerceIn(1, row.columns)
            used += span
            Box(modifier = Modifier.weight(span.toFloat())) {
                NodeView(cell, messages, actions)
            }
        }
        if (used < row.columns) {
            Box(modifier = Modifier.weight((row.columns - used).toFloat()))
        }
    }
}

@Composable
private fun Header(title: DocumentText, messages: Map<String, MessageEntity>) {
    Text(
        text = documentString(title, messages).orEmpty(),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = ROW_INSET, bottom = 4.dp)
    )
}

/** A pinned heading has to hide what scrolls under it, so it carries its own opaque background. */
@Composable
private fun StickyHeader(title: DocumentText, messages: Map<String, MessageEntity>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Header(title, messages)
    }
}

/** What the list keeps between rows, so a document that names no spacing word is still readable. */
private val ROW_INSET = 16.dp

private val CELL_GUTTER = 8.dp
