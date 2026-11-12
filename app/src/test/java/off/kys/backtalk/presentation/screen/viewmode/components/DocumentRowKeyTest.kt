package off.kys.backtalk.presentation.screen.viewmode.components

import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.StreamNode
import off.kys.backtalk.plugin.testing.LuaPluginHarness
import off.kys.backtalk.plugin.testing.pluginDocument
import off.kys.backtalk.plugin.testing.pluginMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The flattening a document goes through before it can scroll: streams are hoisted into the one column,
 * grids are cut into lines, and every row keeps a key the list can tell apart. None of it needs a
 * composable, which is the point — the rules that decide what a reader scrolls past are read here.
 *
 * What a stream may *not* nest inside is refused earlier, by coercion, and is pinned in
 * [off.kys.backtalk.plugin.engine.LuaCoercionTest].
 */
class DocumentRowKeyTest {

    private fun rows(document: String): List<RenderRow> = LuaPluginHarness(
        module = pluginDocument(document),
        messages = listOf(pluginMessage("1", 0), pluginMessage("2", 60_000L))
    ).feed().renderRows()

    private fun cells(document: String): List<RenderRow.Cells> =
        rows(document).filterIsInstance<RenderRow.Cells>()

    @Test
    fun `a list is hoisted into one row per child behind its heading`() {
        val drawn = rows(
            """
            { kind = "doc", rows = {
              { kind = "list", title = "Feed", children = {
                  { kind = "text", key = "a", text = "one" },
                  { kind = "text", key = "b", text = "two" },
                  { kind = "text", key = "c", text = "three" } } },
              { kind = "text", key = "tail", text = "after" } } }
            """
        )

        assertEquals(listOf("h0", "k:a", "k:b", "k:c", "k:tail"), drawn.map { it.key })
        assertEquals("header", drawn.first().contentType)
        assertFalse((drawn.first() as RenderRow.Header).sticky)
        // The stream itself is never a row: its children are, which is what keeps one scroll axis.
        assertTrue(drawn.filterIsInstance<RenderRow.Item>().none { it.node is StreamNode })
        assertEquals("item:NodeText", drawn[1].contentType)
    }

    @Test
    fun `a card hoisted out of a list recycles as a card`() {
        val drawn = rows(
            """
            { kind = "doc", rows = { { kind = "list", children = {
              { kind = "card", key = "post", verb = "open", focus = "1", divider = "hairline",
                children = { { kind = "text", from = "1" } } },
              { kind = "text", key = "note", text = "aside" } } } } }
            """
        )

        assertEquals(listOf("k:post", "k:note"), drawn.map { it.key })
        // A list recycles rows of the same contentType together, so a card must not share a slot with
        // the plain text beside it: the host has to know it is framing itself.
        assertEquals(listOf("item:NodeCard", "item:NodeText"), drawn.map { it.contentType })
        val card = drawn.first() as RenderRow.Item
        assertEquals(DividerToken.HAIRLINE, (card.node as NodeCard).divider)
    }

    @Test
    fun `a list with no heading is still one row per child`() {
        val drawn = rows(
            """
            { kind = "doc", rows = { { kind = "list", children = {
              { kind = "text", text = "one" }, { kind = "text", text = "two" } } } } }
            """
        )

        assertEquals(listOf("l0-0", "l0-1"), drawn.map { it.key })
        assertTrue(drawn.none { it is RenderRow.Header })
    }

    @Test
    fun `a sticky heading is the row the list pins`() {
        val drawn = rows(
            """
            { kind = "doc", rows = { { kind = "list", title = "Feed", sticky = true,
              children = { { kind = "text", text = "one" } } } } }
            """
        )

        assertTrue((drawn.first() as RenderRow.Header).sticky)
    }

    @Test
    fun `a grid is cut into lines of its columns`() {
        val drawn = cells(
            """
            { kind = "doc", rows = { { kind = "grid", columns = 2, children = {
              { kind = "text", text = "1" }, { kind = "text", text = "2" },
              { kind = "text", text = "3" }, { kind = "text", text = "4" },
              { kind = "text", text = "5" } } } } }
            """
        )

        assertEquals(listOf(2, 2, 1), drawn.map { it.cells.size })
        assertEquals(listOf("g0-0", "g0-1", "g0-2"), drawn.map { it.key })
        assertTrue(drawn.all { it.contentType == "cells" && it.columns == 2 })
    }

    @Test
    fun `a grid of one column draws one child per row`() {
        val drawn = cells(
            """
            { kind = "doc", rows = { { kind = "grid", columns = 1, children = {
              { kind = "text", text = "1" }, { kind = "text", text = "2" },
              { kind = "text", text = "3" } } } } }
            """
        )

        assertEquals(listOf(1, 1, 1), drawn.map { it.cells.size })
    }

    @Test
    fun `a cell too wide for the room left starts the next line`() {
        val drawn = cells(
            """
            { kind = "doc", rows = { { kind = "grid", columns = 2, children = {
              { kind = "text", text = "wide", span = 2 },
              { kind = "text", text = "a" }, { kind = "text", text = "b" } } } } }
            """
        )

        assertEquals(listOf(1, 2), drawn.map { it.cells.size })
    }

    @Test
    fun `a key a plugin repeats is kept distinct`() {
        val drawn = rows(
            """
            { kind = "doc", rows = { { kind = "list", children = {
              { kind = "text", key = "same", text = "one" },
              { kind = "text", key = "same", text = "two" },
              { kind = "text", key = "same", text = "three" } } } } }
            """
        )

        assertEquals(listOf("k:same", "k:same#1", "k:same#2"), drawn.map { it.key })
    }

    @Test
    fun `a jump lands on the hoisted row that draws the message`() {
        val drawn = rows(
            """
            { kind = "doc", rows = { { kind = "list", title = "Feed", children = {
              { kind = "column", children = { { kind = "text", from = "2" } } },
              { kind = "text", from = "1" } } } } }
            """
        )
        val firstRowOf = drawn.buildRowIndex()

        // The heading is row 0, so the column that only mentions the message inside itself is row 1.
        assertEquals(1, firstRowOf["2"])
        assertEquals(2, firstRowOf["1"])
        assertTrue(drawn[1].let { it is RenderRow.Item && it.node !is NodeText })
    }

    @Test
    fun `a message drawn twice is jumped to where it first appears`() {
        val drawn = rows(
            """
            { kind = "doc", rows = {
              { kind = "text", from = "1" },
              { kind = "list", children = { { kind = "text", from = "1" } } } } }
            """
        )

        assertEquals(0, drawn.buildRowIndex()["1"])
        assertEquals(2, drawn.size)
    }

    @Test
    fun `an empty document has no rows to draw`() {
        assertTrue(rows("""{ kind = "doc", rows = {} }""").isEmpty())
    }
}