package com.iremindme.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotePrintExporterTest {

    @Test
    fun `escapes raw html and renders headings checklists tables and callouts`() {
        val html = NotePrintExporter.markdownToStandaloneHtml(
            title = "Test <script>alert(1)</script>",
            markdown = """
                ## Tasks
                - [x] Done task
                - [ ] Open task

                > [!WARNING] Keep recovery phrase safe

                | Name | Role |
                | --- | --- |
                | Alice | Owner |
            """.trimIndent()
        )
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("<h2>Tasks</h2>"))
        assertTrue(html.contains("☑"))
        assertTrue(html.contains("☐"))
        assertTrue(html.contains("callout-warning"))
        assertTrue(html.contains("<th>Name</th>"))
        assertTrue(html.contains("<td>Alice</td>"))
    }
}
