package com.iremindme.app.domain.markdown

import androidx.compose.ui.text.TextRange
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ChecklistEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownFormatterAndUndoTest {

    @Test
    fun `toggleHeading applies, switches, and removes H1 H2 H3 prefixes`() {
        val h1 = MarkdownFormatter.toggleHeading("Hello", TextRange(5), 1)
        assertEquals("# Hello", h1.text)

        val h2 = MarkdownFormatter.toggleHeading(h1.text, h1.selection, 2)
        assertEquals("## Hello", h2.text)

        val h3 = MarkdownFormatter.toggleHeading(h2.text, h2.selection, 3)
        assertEquals("### Hello", h3.text)

        val removed = MarkdownFormatter.toggleHeading(h3.text, h3.selection, 3)
        assertEquals("Hello", removed.text)
    }

    @Test
    fun `inline formatting toggles bold, italic, underline, strikethrough, and inline code`() {
        val bold = MarkdownFormatter.toggleBold("hello world", TextRange(0, 5))
        assertEquals("**hello** world", bold.text)
        assertEquals(TextRange(2, 7), bold.selection)
        val unbold = MarkdownFormatter.toggleBold(bold.text, bold.selection)
        assertEquals("hello world", unbold.text)

        val italic = MarkdownFormatter.toggleItalic("hello world", TextRange(6, 11))
        assertEquals("hello *world*", italic.text)
        val unitalic = MarkdownFormatter.toggleItalic(italic.text, italic.selection)
        assertEquals("hello world", unitalic.text)

        // Italic inside bold does not accidentally strip bold markers
        val italicInsideBold = MarkdownFormatter.toggleItalic("**hello**", TextRange(2, 7))
        assertEquals("***hello***", italicInsideBold.text)

        val underline = MarkdownFormatter.toggleUnderline("note", TextRange(0, 4))
        assertEquals("<u>note</u>", underline.text)
        val ununderline = MarkdownFormatter.toggleUnderline(underline.text, underline.selection)
        assertEquals("note", ununderline.text)

        val strike = MarkdownFormatter.toggleStrikethrough("old", TextRange(0, 3))
        assertEquals("~~old~~", strike.text)
        assertEquals("old", MarkdownFormatter.toggleStrikethrough(strike.text, strike.selection).text)

        val code = MarkdownFormatter.toggleInlineCode("val x", TextRange(0, 5))
        assertEquals("`val x`", code.text)
        assertEquals("val x", MarkdownFormatter.toggleInlineCode(code.text, code.selection).text)
    }

    @Test
    fun `list and checklist transforms handle multi-line blocks and toggles`() {
        val bullet = MarkdownFormatter.toggleBulletList("one\ntwo", TextRange(0, 7))
        assertEquals("- one\n- two", bullet.text)
        val unbullet = MarkdownFormatter.toggleBulletList(bullet.text, bullet.selection)
        assertEquals("one\ntwo", unbullet.text)

        val numbered = MarkdownFormatter.toggleNumberedList("alpha\nbeta", TextRange(0, 10))
        assertEquals("1. alpha\n2. beta", numbered.text)
        val unnumbered = MarkdownFormatter.toggleNumberedList(numbered.text, numbered.selection)
        assertEquals("alpha\nbeta", unnumbered.text)

        val checklist = MarkdownFormatter.toggleChecklist("- alpha\n- beta", TextRange(0, 14))
        assertEquals("- [ ] alpha\n- [ ] beta", checklist.text)
        val unchecklist = MarkdownFormatter.toggleChecklist(checklist.text, checklist.selection)
        assertEquals("alpha\nbeta", unchecklist.text)
    }

    @Test
    fun `insertLink and insertCodeBlock format Markdown cleanly`() {
        val linkFromSelection = MarkdownFormatter.insertLink(
            text = "Visit Docs here",
            selection = TextRange(6, 10),
            url = "https://example.com"
        )
        assertEquals("Visit [Docs](https://example.com) here", linkFromSelection.text)

        val linkExplicitLabel = MarkdownFormatter.insertLink(
            text = "Check ",
            selection = TextRange(6),
            url = "https://example.com",
            label = "Vault"
        )
        assertEquals("Check [Vault](https://example.com)", linkExplicitLabel.text)

        val blankUrl = MarkdownFormatter.insertLink("abc", TextRange(0), "   ")
        assertEquals("abc", blankUrl.text)

        val codeBlock = MarkdownFormatter.insertCodeBlock(
            text = "before val x = 1 after",
            selection = TextRange(7, 16),
            language = "kotlin"
        )
        assertEquals("before \n```kotlin\nval x = 1\n```\n after", codeBlock.text)
        assertEquals("val x = 1", codeBlock.text.substring(codeBlock.selection.start, codeBlock.selection.end))
    }

    @Test
    fun `attachment tokens insert, extract, and strip cleanly`() {
        val imageAtt = AttachmentModel(
            id = "img_1",
            kind = AttachmentKind.IMAGE,
            localPath = "/tmp/photo.jpg",
            displayName = "photo[1].jpg"
        )
        val pdfAtt = AttachmentModel(
            id = "pdf_2",
            kind = AttachmentKind.PDF,
            localPath = "/tmp/spec.pdf",
            displayName = "spec.pdf"
        )

        assertEquals("![photo(1).jpg](attachment://img_1)", MarkdownFormatter.attachmentToken(imageAtt))
        assertEquals("[spec.pdf](attachment://pdf_2)", MarkdownFormatter.attachmentToken(pdfAtt))

        val step1 = MarkdownFormatter.insertAttachmentToken("Intro", TextRange(5), imageAtt)
        assertEquals("Intro\n![photo(1).jpg](attachment://img_1)", step1.text)

        val step2 = MarkdownFormatter.insertAttachmentToken(step1.text, step1.selection, pdfAtt)
        assertEquals(setOf("img_1", "pdf_2"), MarkdownFormatter.extractInlineAttachmentIds(step2.text))

        val stripped = MarkdownFormatter.stripAttachmentToken(step2.text, "img_1")
        assertEquals(setOf("pdf_2"), MarkdownFormatter.extractInlineAttachmentIds(stripped))
        assertFalse(stripped.contains("img_1"))
    }

    @Test
    fun `extractChecklistEntries, toggleChecklistLine, buildPreviewSummary, and countWords work accurately`() {
        val markdown = """
            # Trip Plan
            - [ ] Book <u>flights</u>
            - [x] Pack **bag**
            See [guide](https://example.com) ![pic](attachment://img_1)
        """.trimIndent()

        val entries = MarkdownFormatter.extractChecklistEntries(markdown)
        assertEquals(
            listOf(
                ChecklistEntry(lineIndex = 1, text = "Book <u>flights</u>", isChecked = false),
                ChecklistEntry(lineIndex = 2, text = "Pack **bag**", isChecked = true)
            ),
            entries
        )

        val toggled = MarkdownFormatter.toggleChecklistLine(markdown, 1)
        assertTrue(MarkdownFormatter.extractChecklistEntries(toggled)[0].isChecked)
        val toggledBack = MarkdownFormatter.toggleChecklistLine(toggled, 1)
        assertFalse(MarkdownFormatter.extractChecklistEntries(toggledBack)[0].isChecked)
        assertEquals(markdown, MarkdownFormatter.toggleChecklistLine(markdown, 99))

        val summary = MarkdownFormatter.buildPreviewSummary(markdown, maxChars = 40)
        assertTrue(summary.endsWith("…"))
        assertFalse(summary.contains("attachment://"))
        assertFalse(summary.contains("<u>"))

        assertEquals(14, MarkdownFormatter.countWords(markdown))
        assertEquals(0, MarkdownFormatter.countWords("   "))
    }

    @Test
    fun `MarkdownUndoRedoStack coalesces typing bursts, separates discrete edits, bounds history, and clears redo`() {
        val stack = MarkdownUndoRedoStack(maxHistory = 3, coalesceWindowMs = 1_000L)
        stack.reset(MarkdownSnapshot(title = "", body = "", selection = TextRange(0)))
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)

        // Rapid typing burst within 1000ms coalesces into 1 undo step
        stack.recordTypingEdit("", "a", TextRange(1), nowMs = 1_000L)
        stack.recordTypingEdit("", "ab", TextRange(2), nowMs = 1_200L)
        stack.recordTypingEdit("", "abc", TextRange(3), nowMs = 1_400L)

        // Pause > coalesceWindowMs starts a new burst
        stack.recordTypingEdit("", "abcd", TextRange(4), nowMs = 3_000L)

        // Discrete formatting edit creates a distinct boundary
        stack.recordDiscreteEdit("", "**abcd**", TextRange(0, 8), nowMs = 3_100L)

        assertTrue(stack.canUndo)
        val afterFormatUndo = stack.undo()!!
        assertEquals("abcd", afterFormatUndo.body)
        assertTrue(stack.canRedo)

        val afterBurstUndo = stack.undo()!!
        assertEquals("abc", afterBurstUndo.body)

        val afterInitialUndo = stack.undo()!!
        assertEquals("", afterInitialUndo.body)
        assertFalse(stack.canUndo)
        assertNull(stack.undo())

        // Redo restores step by step
        assertEquals("abc", stack.redo()?.body)
        assertTrue(stack.canRedo)

        // New edit clears redo stack
        stack.recordDiscreteEdit("Title", "abc!", TextRange(4), nowMs = 4_000L)
        assertFalse(stack.canRedo)

        // Bounded maxHistory = 3 evicts oldest entries
        stack.recordDiscreteEdit("Title", "1", TextRange(1), nowMs = 5_000L)
        stack.recordDiscreteEdit("Title", "2", TextRange(1), nowMs = 6_000L)
        stack.recordDiscreteEdit("Title", "3", TextRange(1), nowMs = 7_000L)
        stack.recordDiscreteEdit("Title", "4", TextRange(1), nowMs = 8_000L)

        var undoCount = 0
        while (stack.canUndo) {
            stack.undo()
            undoCount++
        }
        assertEquals(3, undoCount)
    }
}
