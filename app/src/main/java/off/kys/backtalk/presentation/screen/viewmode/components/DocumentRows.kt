package off.kys.backtalk.presentation.screen.viewmode.components

import off.kys.backtalk.plugin.model.NodeGrid
import off.kys.backtalk.plugin.model.NodeList
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.StreamNode
import off.kys.backtalk.plugin.model.Text as DocumentText
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.plugin.model.referencedIds

/**
 * A document is one scrolling column, so the rows it draws are its root nodes with every stream's children
 * hoisted in beside them. Keeping that a plain function — along with the keys and the scroll index built
 * from it — means the rules can be read and tested without a composable on screen.
 */
internal sealed interface RenderRow {

    val key: String

    /** What kind of slot this is, so a scrolling list can recycle like rows rather than any row. */
    val contentType: String

    /** The heading of a stream. A pinned one hides what scrolls under it, which is the host's job. */
    data class Header(
        val title: DocumentText,
        val sticky: Boolean,
        override val key: String
    ) : RenderRow {
        override val contentType: String = "header"
    }

    /**
     * One row of the list. [decoration] is the stream it came from's gap, pad, surface and shape, drawn
     * around the node by the host so a plugin states that opinion once instead of on every child.
     */
    data class Item(
        val node: ViewNode,
        val decoration: NodeStyle,
        override val key: String
    ) : RenderRow {
        override val contentType: String = "item:${node.javaClass.simpleName}"
    }

    /** One line of a `grid`: as many cells as fit in its columns, weighted by each cell's own span. */
    data class Cells(
        val cells: List<ViewNode>,
        val columns: Int,
        val decoration: NodeStyle,
        override val key: String
    ) : RenderRow {
        override val contentType: String = "cells"
    }
}

/** A stream with no heading is still one row per child; a plain root node is a row by itself. */
internal fun ViewDocument.renderRows(): List<RenderRow> =
    distinctKeys(rows.flatMapIndexed { index, row -> row.asRows(index) })

private fun ViewNode.asRows(index: Int): List<RenderRow> = when (this) {
    is StreamNode -> streamRows(index)
    else -> listOf(RenderRow.Item(this, PLAIN, rowKey(this, "r$index")))
}

private val PLAIN = NodeStyle()

private fun StreamNode.streamRows(index: Int): List<RenderRow> {
    val rows = mutableListOf<RenderRow>()
    title?.let { rows += RenderRow.Header(it, sticky, rowKey(this, "h$index")) }
    when (this) {
        is NodeList -> children.forEachIndexed { child, node ->
            rows += RenderRow.Item(node, style, rowKey(node, "l$index-$child"))
        }

        is NodeGrid -> cells(children, columns).forEachIndexed { chunk, row ->
            rows += RenderRow.Cells(row, columns, style, "g$index-$chunk")
        }
    }
    return rows
}

/**
 * How many columns each child takes, filled left to right. A child that needs more room than is left
 * starts a new row rather than being squeezed, which is the only rule that keeps `span` predictable.
 */
private fun cells(children: List<ViewNode>, columns: Int): List<List<ViewNode>> {
    val rows = mutableListOf<List<ViewNode>>()
    var row = mutableListOf<ViewNode>()
    var used = 0
    children.forEach { child ->
        val span = child.style.span.coerceIn(1, columns)
        if (used > 0 && used + span > columns) {
            // The child that does not fit starts the next row; squeezing it would make `span` a lie.
            rows += row.toList()
            row = mutableListOf()
            used = 0
        }
        row += child
        used += span
        if (used >= columns) {
            rows += row.toList()
            row = mutableListOf()
            used = 0
        }
    }
    if (row.isNotEmpty()) rows += row.toList()
    return rows
}

/**
 * The row each message first appears in. A document may repeat a message, and jumping to a copy the
 * reader already scrolled past is the one thing a scroll target should not do.
 */
internal fun List<RenderRow>.buildRowIndex(): Map<String, Int> {
    val firstRowOf = mutableMapOf<String, Int>()
    forEachIndexed { index, row ->
        val ids = when (row) {
            is RenderRow.Header -> row.title.referencedIds()
            is RenderRow.Item -> row.node.referencedIds()
            is RenderRow.Cells -> row.cells.flatMap { it.referencedIds() }
        }
        ids.forEach { firstRowOf.putIfAbsent(it, index) }
    }
    return firstRowOf
}

/** A node that named itself gets that name as its lazy key; the rest are found by where they sit. */
private fun rowKey(node: ViewNode, fallback: String): String = node.key?.let { "k:$it" } ?: fallback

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
            is RenderRow.Item -> row.copy(key = key)
            is RenderRow.Cells -> row.copy(key = key)
        }
    }
}
