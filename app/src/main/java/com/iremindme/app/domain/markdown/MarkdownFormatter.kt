package com.iremindme.app.domain.markdown

import androidx.compose.ui.text.TextRange
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ChecklistEntry

data class MarkdownTransformResult(
    val text: String,
    val selection: TextRange
)

object MarkdownFormatter {

    private val HEADING_PREFIX_REGEX = Regex("""^(#{1,6})\s+""")
    private val CHECKLIST_LINE_REGEX = Regex("""^(\s*[-*+]\s+)\[(\s|[xX])]\s*(.*)$""")
    private val BULLET_REGEX = Regex("""^(\s*)[-*+]\s+(.*)$""")
    private val NUMBERED_REGEX = Regex("""^(\s*)\d+\.\s+(.*)$""")
    private val INLINE_ATTACHMENT_ID_REGEX = Regex("""!?\[[^]]*]\(attachment://([^)\s]+)\)""")
    private val INLINE_ATTACHMENT_TEXT_REGEX = Regex("""!?\[([^]]*)]\(attachment://[^)\s]+\)""")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^]]+)]\(([^)]+)\)""")
    private val CODE_FENCE_REGEX = Regex("""```[a-zA-Z0-9_-]*""")
    private val UNDERLINE_OPEN_REGEX = Regex("""<u>""", RegexOption.IGNORE_CASE)
    private val UNDERLINE_CLOSE_REGEX = Regex("""</u>""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun toggleHeading(
        text: String,
        selection: TextRange,
        level: Int
    ): MarkdownTransformResult {
        val clampedLevel = level.coerceIn(1, 3)
        val prefix = "#".repeat(clampedLevel) + " "
        return transformSelectedLines(text, selection) { lines ->
            val allHaveTargetHeading = lines.all { it.startsWith(prefix) }
            lines.map { line ->
                if (allHaveTargetHeading) {
                    line.removePrefix(prefix)
                } else {
                    val stripped = line.replaceFirst(HEADING_PREFIX_REGEX, "")
                    prefix + stripped
                }
            }
        }
    }

    fun toggleBold(text: String, selection: TextRange): MarkdownTransformResult =
        toggleInlineWrap(text, selection, "**", "**")

    fun toggleItalic(text: String, selection: TextRange): MarkdownTransformResult =
        toggleInlineWrap(text, selection, "*", "*", avoidDoubleMarker = true)

    fun toggleUnderline(text: String, selection: TextRange): MarkdownTransformResult =
        toggleInlineWrap(text, selection, "<u>", "</u>")

    fun toggleStrikethrough(text: String, selection: TextRange): MarkdownTransformResult =
        toggleInlineWrap(text, selection, "~~", "~~")

    fun toggleInlineCode(text: String, selection: TextRange): MarkdownTransformResult =
        toggleInlineWrap(text, selection, "`", "`")

    fun toggleBulletList(text: String, selection: TextRange): MarkdownTransformResult {
        return transformSelectedLines(text, selection) { lines ->
            val nonEmpty = lines.filter { it.isNotBlank() }.ifEmpty { lines }
            val allBullets = nonEmpty.all { line ->
                BULLET_REGEX.matches(line) && !CHECKLIST_LINE_REGEX.matches(line)
            }
            lines.map { line ->
                if (allBullets) {
                    BULLET_REGEX.matchEntire(line)?.let { m ->
                        m.groupValues[1] + m.groupValues[2]
                    } ?: line
                } else {
                    val content = stripListPrefixes(line)
                    "- $content"
                }
            }
        }
    }

    fun toggleNumberedList(text: String, selection: TextRange): MarkdownTransformResult {
        return transformSelectedLines(text, selection) { lines ->
            val nonEmpty = lines.filter { it.isNotBlank() }.ifEmpty { lines }
            val allNumbered = nonEmpty.all { NUMBERED_REGEX.matches(it) }
            if (allNumbered) {
                lines.map { line ->
                    NUMBERED_REGEX.matchEntire(line)?.let { m ->
                        m.groupValues[1] + m.groupValues[2]
                    } ?: line
                }
            } else {
                var counter = 1
                lines.map { line ->
                    val content = stripListPrefixes(line)
                    "${counter++}. $content"
                }
            }
        }
    }

    fun toggleChecklist(text: String, selection: TextRange): MarkdownTransformResult {
        return transformSelectedLines(text, selection) { lines ->
            val nonEmpty = lines.filter { it.isNotBlank() }.ifEmpty { lines }
            val allChecklists = nonEmpty.all { CHECKLIST_LINE_REGEX.matches(it) }
            lines.map { line ->
                if (allChecklists) {
                    CHECKLIST_LINE_REGEX.matchEntire(line)?.groupValues?.get(3) ?: line
                } else {
                    val content = stripListPrefixes(line)
                    "- [ ] $content"
                }
            }
        }
    }

    fun insertLink(
        text: String,
        selection: TextRange,
        url: String,
        label: String? = null
    ): MarkdownTransformResult {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            return MarkdownTransformResult(text, selection)
        }
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)
        val selectedText = text.substring(start, end)
        val cleanLabel = label?.trim()?.takeIf { it.isNotEmpty() }
            ?: selectedText.takeIf { it.isNotBlank() }
            ?: cleanUrl
        val markdown = "[$cleanLabel]($cleanUrl)"
        val updated = text.replaceRange(start, end, markdown)
        val cursor = start + markdown.length
        return MarkdownTransformResult(updated, TextRange(cursor))
    }

    fun insertCodeBlock(
        text: String,
        selection: TextRange,
        language: String = ""
    ): MarkdownTransformResult {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        val needsLeadingNewline = start > 0 && text[start - 1] != '\n'
        val needsTrailingNewline = end < text.length && text[end] != '\n'
        val leading = if (needsLeadingNewline) "\n" else ""
        val trailing = if (needsTrailingNewline) "\n" else ""
        val openFence = "```${language.trim()}\n"
        val closeFence = "\n```"
        val insertion = "$leading$openFence$selected$closeFence$trailing"
        val updated = text.replaceRange(start, end, insertion)
        val innerStart = start + leading.length + openFence.length
        val innerEnd = innerStart + selected.length
        return MarkdownTransformResult(updated, TextRange(innerStart, innerEnd))
    }

    fun attachmentToken(attachment: AttachmentModel): String {
        val safeLabel = (attachment.displayName?.takeIf { it.isNotBlank() } ?: "attachment")
            .replace("[", "(")
            .replace("]", ")")
        return if (attachment.kind == AttachmentKind.IMAGE) {
            "![$safeLabel](attachment://${attachment.id})"
        } else {
            "[$safeLabel](attachment://${attachment.id})"
        }
    }

    fun insertAttachmentToken(
        text: String,
        selection: TextRange,
        attachment: AttachmentModel
    ): MarkdownTransformResult {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)
        val token = attachmentToken(attachment)
        val prefix = if (start > 0 && !text[start - 1].isWhitespace()) "\n" else ""
        val suffix = if (end < text.length && !text[end].isWhitespace()) "\n" else ""
        val insertion = "$prefix$token$suffix"
        val updated = text.replaceRange(start, end, insertion)
        val cursor = start + prefix.length + token.length
        return MarkdownTransformResult(updated, TextRange(cursor))
    }

    fun extractInlineAttachmentIds(markdown: String): Set<String> {
        if (markdown.isBlank()) return emptySet()
        return INLINE_ATTACHMENT_ID_REGEX.findAll(markdown)
            .map { it.groupValues[1] }
            .toSet()
    }

    fun stripAttachmentToken(markdown: String, attachmentId: String): String {
        if (markdown.isBlank() || attachmentId.isBlank()) return markdown
        val escapedId = Regex.escape(attachmentId)
        val tokenRegex = Regex("""!?\[[^]]*]\(attachment://$escapedId\)""")
        return markdown
            .replace(tokenRegex, "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trimEnd()
    }

    fun extractChecklistEntries(markdown: String): List<ChecklistEntry> {
        if (markdown.isBlank()) return emptyList()
        val entries = mutableListOf<ChecklistEntry>()
        markdown.split("\n").forEachIndexed { index, line ->
            val match = CHECKLIST_LINE_REGEX.matchEntire(line) ?: return@forEachIndexed
            val isChecked = match.groupValues[2].equals("x", ignoreCase = true)
            entries += ChecklistEntry(
                lineIndex = index,
                text = match.groupValues[3].trim(),
                isChecked = isChecked
            )
        }
        return entries
    }

    fun toggleChecklistLine(markdown: String, lineIndex: Int): String {
        val lines = markdown.split("\n").toMutableList()
        if (lineIndex !in lines.indices) return markdown
        val line = lines[lineIndex]
        val match = CHECKLIST_LINE_REGEX.matchEntire(line) ?: return markdown
        val isChecked = match.groupValues[2].equals("x", ignoreCase = true)
        val nextMarker = if (isChecked) " " else "x"
        val toggled = "${match.groupValues[1]}[$nextMarker] ${match.groupValues[3]}"
        if (toggled == line) return markdown
        lines[lineIndex] = toggled
        return lines.joinToString("\n")
    }

    fun toPlainText(markdown: String): String {
        if (markdown.isBlank()) return ""
        return markdown
            .replace(INLINE_ATTACHMENT_TEXT_REGEX, "$1")
            .replace(MARKDOWN_LINK_REGEX, "$1")
            .replace(CODE_FENCE_REGEX, "")
            .replace(UNDERLINE_OPEN_REGEX, "")
            .replace(UNDERLINE_CLOSE_REGEX, "")
            .replace("**", "")
            .replace("~~", "")
            .split("\n")
            .joinToString("\n") { line ->
                line.replaceFirst(HEADING_PREFIX_REGEX, "")
            }
            .trim()
    }

    fun buildPreviewSummary(markdown: String, maxChars: Int = 220): String {
        val plain = toPlainText(markdown)
            .replace(Regex("""\n+"""), " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        return if (plain.length <= maxChars) plain else plain.take(maxChars).trimEnd() + "…"
    }

    fun countWords(markdown: String): Int {
        val plain = toPlainText(markdown)
        if (plain.isBlank()) return 0
        return plain.split(WHITESPACE_REGEX).count { it.isNotEmpty() }
    }

    private fun toggleInlineWrap(
        text: String,
        selection: TextRange,
        prefix: String,
        suffix: String,
        avoidDoubleMarker: Boolean = false
    ): MarkdownTransformResult {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)

        if (start == end) {
            val hasBefore = start >= prefix.length &&
                text.substring(start - prefix.length, start) == prefix
            val hasAfter = end + suffix.length <= text.length &&
                text.substring(end, end + suffix.length) == suffix
            if (hasBefore && hasAfter && (!avoidDoubleMarker || !isDoubledAt(text, start - prefix.length, end))) {
                val updated = text.removeRange(end, end + suffix.length)
                    .removeRange(start - prefix.length, start)
                val newCursor = start - prefix.length
                return MarkdownTransformResult(updated, TextRange(newCursor))
            }
            val updated = text.replaceRange(start, start, "$prefix$suffix")
            return MarkdownTransformResult(updated, TextRange(start + prefix.length))
        }

        val selected = text.substring(start, end)
        val selectedWrapped = selected.length >= prefix.length + suffix.length &&
            selected.startsWith(prefix) &&
            selected.endsWith(suffix) &&
            (!avoidDoubleMarker || !(selected.startsWith("**") && selected.endsWith("**")))

        if (selectedWrapped) {
            val unwrapped = selected.substring(prefix.length, selected.length - suffix.length)
            val updated = text.replaceRange(start, end, unwrapped)
            return MarkdownTransformResult(updated, TextRange(start, start + unwrapped.length))
        }

        val wrappedOutsideBefore = start >= prefix.length &&
            text.substring(start - prefix.length, start) == prefix
        val wrappedOutsideAfter = end + suffix.length <= text.length &&
            text.substring(end, end + suffix.length) == suffix

        if (wrappedOutsideBefore && wrappedOutsideAfter &&
            (!avoidDoubleMarker || !isDoubledAt(text, start - prefix.length, end))
        ) {
            val updated = text.removeRange(end, end + suffix.length)
                .removeRange(start - prefix.length, start)
            val newStart = start - prefix.length
            val newEnd = end - prefix.length
            return MarkdownTransformResult(updated, TextRange(newStart, newEnd))
        }

        val wrapped = "$prefix$selected$suffix"
        val updated = text.replaceRange(start, end, wrapped)
        return MarkdownTransformResult(
            updated,
            TextRange(start + prefix.length, end + prefix.length)
        )
    }

    private fun isDoubledAt(text: String, prefixStart: Int, suffixStart: Int): Boolean {
        val doubledBefore = prefixStart > 0 && text[prefixStart - 1] == '*'
        val doubledAfter = suffixStart + 1 < text.length && text[suffixStart + 1] == '*'
        return doubledBefore && doubledAfter
    }

    private fun transformSelectedLines(
        text: String,
        selection: TextRange,
        transform: (List<String>) -> List<String>
    ): MarkdownTransformResult {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(start, text.length)

        val lineStart = text.lastIndexOf('\n', (start - 1).coerceAtLeast(0)).let { idx ->
            if (start == 0 || idx == -1) 0 else idx + 1
        }
        val effectiveEnd = if (end > start && end > 0 && text[end - 1] == '\n') end - 1 else end
        val lineEnd = text.indexOf('\n', effectiveEnd).let { idx ->
            if (idx == -1) text.length else idx
        }

        val block = text.substring(lineStart, lineEnd)
        val originalLines = block.split("\n")
        val updatedLines = transform(originalLines)
        val updatedBlock = updatedLines.joinToString("\n")

        val updatedText = text.replaceRange(lineStart, lineEnd, updatedBlock)
        val newSelection = if (start == end) {
            val delta = updatedBlock.length - block.length
            TextRange((start + delta).coerceIn(lineStart, lineStart + updatedBlock.length))
        } else {
            TextRange(lineStart, lineStart + updatedBlock.length)
        }
        return MarkdownTransformResult(updatedText, newSelection)
    }

    private fun stripListPrefixes(line: String): String {
        CHECKLIST_LINE_REGEX.matchEntire(line)?.let { return it.groupValues[3] }
        BULLET_REGEX.matchEntire(line)?.let { return it.groupValues[1] + it.groupValues[2] }
        NUMBERED_REGEX.matchEntire(line)?.let { return it.groupValues[1] + it.groupValues[2] }
        return line
    }
}
