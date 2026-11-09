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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.Card
import off.kys.backtalk.plugin.model.Layout
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.Text as DocumentText
import off.kys.backtalk.plugin.model.ViewDocument

/**
 * Draws a whole view document in a single scrolling list. Layouts are flattened rather than nested, so
 * a plugin can ask for any combination of feeds, threads, grids and timelines without ever creating a
 * scrollable inside a scrollable. A layout heading is a row of its own, pinned only when the plugin
 * asks for it and drawn on an opaque surface so the cards sliding under it stay hidden.
 * A `scroll_to` action is resolved here, because this is the only place that knows which row a
 * message id ended up in.
 */
@Composable
fun DocumentRenderer(
    document: ViewDocument,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier = Modifier,
    emptyMessage: String? = null,
    listState: LazyListState = rememberLazyListState()
) {
    val rows = remember(document) { document.renderRows() }
    val firstRowOf = remember(rows) { rows.buildRowIndex() }
    val scrollScope = rememberCoroutineScope()
    val onScrollTo: (String) -> Unit = { id ->
        firstRowOf[id]?.let { index -> scrollScope.launch { listState.animateScrollToItem(index) } }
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
                    stickyHeader(key = row.key) { StickyHeader(row.title, messages) }
                } else {
                    item(key = row.key) { Header(row.title, messages) }
                }

                is RenderRow.CardRow -> item(key = row.key) {
                    DocumentCard(
                        card = row.card,
                        messages = messages,
                        onOpen = onOpen,
                        onCopy = onCopy,
                        onShare = onShare,
                        onScrollTo = onScrollTo
                    )
                }

                is RenderRow.GridRow -> item(key = row.key) {
                    RowOfCells(row, messages, onOpen, onCopy, onShare, onScrollTo)
                }
            }
        }
    }
}

@Composable
private fun Header(title: DocumentText, messages: Map<String, MessageEntity>) {
    Text(
        text = documentString(title, messages).orEmpty(),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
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

@Composable
private fun RowOfCells(
    row: RenderRow.GridRow,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(row.columns) { index ->
            val card = row.cards.getOrNull(index)
            if (card == null) {
                Box(modifier = Modifier.weight(1f))
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    DocumentCard(
                        card = card,
                        messages = messages,
                        onOpen = onOpen,
                        onCopy = onCopy,
                        onShare = onShare,
                        onScrollTo = onScrollTo
                    )
                }
            }
        }
    }
}

private sealed interface RenderRow {
    val key: String

    data class Header(
        val title: DocumentText,
        override val key: String,
        val sticky: Boolean
    ) : RenderRow
    data class CardRow(val card: Card, override val key: String) : RenderRow
    data class GridRow(val cards: List<Card>, val columns: Int, override val key: String) : RenderRow
}

private fun ViewDocument.renderRows(): List<RenderRow> {
    val rows = mutableListOf<RenderRow>()
    body.forEachIndexed { layoutIndex, layout ->
        layout.title?.let { rows += RenderRow.Header(it, "h$layoutIndex", layout.sticky) }
        when (layout) {
            is Layout.Feed -> layout.items.forEachIndexed { index, card ->
                rows += RenderRow.CardRow(card, cardKey(layoutIndex, index, card))
            }

            is Layout.Thread -> layout.items.forEachIndexed { index, card ->
                rows += RenderRow.CardRow(card, cardKey(layoutIndex, index, card))
            }

            is Layout.Grid -> layout.items.chunked(layout.columns).forEachIndexed { chunk, cards ->
                rows += RenderRow.GridRow(cards, layout.columns, "g$layoutIndex-$chunk")
            }

            is Layout.Timeline -> layout.groups.forEachIndexed { groupIndex, group ->
                group.title?.let { rows += RenderRow.Header(it, "h$layoutIndex-$groupIndex", group.sticky) }
                group.items.forEachIndexed { index, card ->
                    rows += RenderRow.CardRow(card, cardKey(layoutIndex, groupIndex * 1000 + index, card))
                }
            }
        }
    }
    return distinctKeys(rows)
}

private fun cardKey(layoutIndex: Int, index: Int, card: Card) = "c$layoutIndex-$index-${card.id}"

/**
 * The row each message first appears in. A document may repeat a message, and jumping to the copy the
 * reader already scrolled past is the one thing a scroll target should not do.
 */
private fun List<RenderRow>.buildRowIndex(): Map<String, Int> {
    val firstRowOf = mutableMapOf<String, Int>()
    forEachIndexed { index, row ->
        if (row is RenderRow.CardRow) {
            val id = row.card.id
            if (!firstRowOf.containsKey(id)) firstRowOf[id] = index
        }
    }
    return firstRowOf
}

/** LazyColumn refuses duplicate keys, and a plugin is allowed to repeat a message in one document. */
private fun distinctKeys(rows: List<RenderRow>): List<RenderRow> {
    val seen = mutableSetOf<String>()
    return rows.map { row ->
        var key = row.key
        var suffix = 1
        while (!seen.add(key)) {
            key = "${row.key}#$suffix"
            suffix++
        }
        when (row) {
            is RenderRow.Header -> row.copy(key = key)
            is RenderRow.CardRow -> row.copy(key = key)
            is RenderRow.GridRow -> row.copy(key = key)
        }
    }
}
