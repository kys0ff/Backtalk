package com.iremindme.app.util

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File

/**
 * Renders an iRemindMe Markdown note as clean, self-contained HTML (zero external network assets)
 * and hands it to Android [PrintManager] for PDF export or printing.
 */
object NotePrintExporter {

    private var activePrintWebView: WebView? = null

    fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    fun markdownToStandaloneHtml(title: String, markdown: String): String {
        val lines = markdown.replace("\r\n", "\n").split("\n")
        val body = StringBuilder()
        var inCode = false
        var inList = false

        fun closeList() {
            if (inList) {
                body.append("</ul>\n")
                inList = false
            }
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.startsWith("```")) {
                closeList()
                if (!inCode) {
                    inCode = true
                    body.append("<pre><code>")
                } else {
                    inCode = false
                    body.append("</code></pre>\n")
                }
                i++
                continue
            }

            if (inCode) {
                body.append(escapeHtml(line)).append("\n")
                i++
                continue
            }

            // Markdown table
            if (trimmed.startsWith("|") && trimmed.endsWith("|") && i + 1 < lines.size &&
                lines[i + 1].trim().matches(Regex("""^\|[\s:|-]+\|$"""))
            ) {
                closeList()
                val headerCells = trimmed.trim('|').split('|').map { escapeHtml(it.trim()) }
                body.append("<table><thead><tr>")
                headerCells.forEach { body.append("<th>").append(it).append("</th>") }
                body.append("</tr></thead><tbody>")
                i += 2
                while (i < lines.size && lines[i].trim().startsWith("|") && lines[i].trim().endsWith("|")) {
                    val cells = lines[i].trim().trim('|').split('|').map { escapeHtml(it.trim()) }
                    body.append("<tr>")
                    cells.forEach { body.append("<td>").append(it).append("</td>") }
                    body.append("</tr>")
                    i++
                }
                body.append("</tbody></table>\n")
                continue
            }

            // Callout (> [!NOTE] ...)
            val calloutMatch = Regex("""^>\s*\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\s*(.*)$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
            if (calloutMatch != null) {
                closeList()
                val kind = calloutMatch.groupValues[1].uppercase()
                val rest = escapeHtml(calloutMatch.groupValues[2].trim())
                body.append("<div class=\"callout callout-${kind.lowercase()}\"><strong>$kind</strong>")
                if (rest.isNotEmpty()) body.append("<div>$rest</div>")
                body.append("</div>\n")
                i++
                continue
            }

            // Headings
            val headingMatch = Regex("""^(#{1,6})\s+(.*)$""").matchEntire(trimmed)
            if (headingMatch != null) {
                closeList()
                val level = headingMatch.groupValues[1].length
                body.append("<h$level>").append(formatInline(headingMatch.groupValues[2])).append("</h$level>\n")
                i++
                continue
            }

            // Checklist
            val checkMatch = Regex("""^[-*]\s+\[([ xX])]\s*(.*)$""").matchEntire(trimmed)
            if (checkMatch != null) {
                if (!inList) {
                    body.append("<ul class=\"checklist\">")
                    inList = true
                }
                val checked = checkMatch.groupValues[1].equals("x", ignoreCase = true)
                val marker = if (checked) "☑" else "☐"
                val cls = if (checked) " class=\"done\"" else ""
                body.append("<li$cls>$marker ").append(formatInline(checkMatch.groupValues[2])).append("</li>\n")
                i++
                continue
            }

            // Bullet list
            val bulletMatch = Regex("""^[-*+]\s+(.*)$""").matchEntire(trimmed)
            if (bulletMatch != null) {
                if (!inList) {
                    body.append("<ul>")
                    inList = true
                }
                body.append("<li>").append(formatInline(bulletMatch.groupValues[1])).append("</li>\n")
                i++
                continue
            }

            if (trimmed.isBlank()) {
                closeList()
                i++
                continue
            }

            closeList()
            body.append("<p>").append(formatInline(trimmed)).append("</p>\n")
            i++
        }

        if (inCode) body.append("</code></pre>\n")
        closeList()

        val safeTitle = escapeHtml(title.ifBlank { "iRemindMe Note" })
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <title>$safeTitle</title>
              <style>
                body { font-family: sans-serif; color: #1d1b20; line-height: 1.55; margin: 24px; }
                h1, h2, h3 { color: #21005d; margin-top: 1.1em; }
                pre { background: #f3edf7; padding: 12px; border-radius: 8px; overflow-x: auto; }
                code { font-family: monospace; font-size: 0.92em; }
                table { border-collapse: collapse; width: 100%; margin: 12px 0; }
                th, td { border: 1px solid #cac4d0; padding: 8px 10px; text-align: left; }
                th { background: #eaddff; }
                ul.checklist { list-style: none; padding-left: 0; }
                li.done { text-decoration: line-through; color: #79747e; }
                .callout { padding: 10px 14px; border-left: 4px solid #6750a4; background: #f3edf7; border-radius: 6px; margin: 12px 0; }
                .callout-warning, .callout-caution { border-left-color: #b3261e; background: #f9dedc; }
              </style>
            </head>
            <body>
              <h1>$safeTitle</h1>
              $body
            </body>
            </html>
        """.trimIndent()
    }

    private fun formatInline(text: String): String {
        var result = escapeHtml(text)
        result = result.replace(Regex("""\*\*(.+?)\*\*"""), "<strong>$1</strong>")
        result = result.replace(Regex("""\*(.+?)\*"""), "<em>$1</em>")
        result = result.replace(Regex("""`([^`]+)`"""), "<code>$1</code>")
        return result
    }

    fun printNote(context: Context, title: String, markdown: String) {
        val html = markdownToStandaloneHtml(title, markdown)
        val webView = WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
        }
        activePrintWebView = webView
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    ?: return
                val jobName = title.ifBlank { "iRemindMe Note" }.take(40)
                val adapter = webView.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun writeHtmlToCache(context: Context, title: String, markdown: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = title.ifBlank { "note" }.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        return File(dir, "$safeName.html").apply {
            writeText(markdownToStandaloneHtml(title, markdown))
        }
    }
}
