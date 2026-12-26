package com.iremindme.app.presentation.screen.editor.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.iremindme.app.R
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.presentation.screen.messages.components.SmartText
import com.iremindme.app.presentation.screen.messages.components.VoiceMessageBubbleContent
import com.iremindme.app.util.AttachmentContentUris
import java.util.Locale
import kotlinx.collections.immutable.toPersistentList

private sealed interface MarkdownBlock {
    data class Heading(
        val level: Int,
        val text: String
    ) : MarkdownBlock

    data class Paragraph(
        val text: String
    ) : MarkdownBlock

    data class CodeBlock(
        val language: String,
        val code: String
    ) : MarkdownBlock

    data class BulletItem(
        val indentLevel: Int,
        val text: String
    ) : MarkdownBlock

    data class NumberedItem(
        val indentLevel: Int,
        val prefix: String,
        val text: String
    ) : MarkdownBlock

    data class ChecklistItem(
        val lineIndex: Int,
        val indentLevel: Int,
        val isChecked: Boolean,
        val text: String
    ) : MarkdownBlock

    data class InlineAttachment(
        val attachmentId: String,
        val fallbackLabel: String,
        val isImageSyntax: Boolean
    ) : MarkdownBlock
}

private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.*)$""")
private val CHECKLIST_UNCHECKED_REGEX = Regex("""^(\s*)[-*]\s+\[\s]\s*(.*)$""")
private val CHECKLIST_CHECKED_REGEX = Regex("""^(\s*)[-*]\s+\[[xX]]\s*(.*)$""")
private val BULLET_REGEX = Regex("""^(\s*)[-*+]\s+(.*)$""")
private val NUMBERED_REGEX = Regex("""^(\s*)(\d+\.)\s+(.*)$""")
private val CODE_FENCE_OPEN_REGEX = Regex("""^\s*```([a-zA-Z0-9_+-]*)\s*$""")
private val CODE_FENCE_CLOSE_REGEX = Regex("""^\s*```\s*$""")
private val INLINE_ATTACHMENT_REGEX = Regex("""(!?)\[([^]]*)]\(attachment://([^)\s]+)\)""")
private val UNDERLINE_OPEN_REGEX = Regex("""<u>""", RegexOption.IGNORE_CASE)
private val UNDERLINE_CLOSE_REGEX = Regex("""</u>""", RegexOption.IGNORE_CASE)

@Composable
fun MarkdownReaderView(
    title: String,
    bodyMarkdown: String,
    attachments: List<AttachmentModel>,
    playingAudioPath: String?,
    audioPlaybackProgress: Float,
    onToggleChecklist: (Int) -> Unit,
    onOpenImagePreview: (String) -> Unit,
    onToggleAudio: (String) -> Unit,
    onOpenAttachment: (AttachmentModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val attachmentsById = remember(attachments) {
        attachments.associateBy { it.id }
    }
    val blocks = remember(bodyMarkdown) {
        parseMarkdownBlocks(bodyMarkdown)
    }
    val unreferencedAttachments = remember(blocks, attachments) {
        val referencedIds = blocks.mapNotNull { block ->
            (block as? MarkdownBlock.InlineAttachment)?.attachmentId
        }.toSet()
        attachments.filterNot { it.id in referencedIds }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (title.isNotBlank()) {
            Text(
                text = title.trim(),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
        }

        if (blocks.isEmpty() && unreferencedAttachments.isEmpty()) {
            Text(
                text = "Nothing to preview yet.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val headingStyle = when (block.level) {
                            1 -> MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            2 -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                            else -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                        }
                        SmartText(
                            text = normalizeUnderlineTags(block.text),
                            style = headingStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp)
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        SmartText(
                            text = normalizeUnderlineTags(block.text),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is MarkdownBlock.CodeBlock -> {
                        CodeBlockCard(
                            language = block.language,
                            code = block.code
                        )
                    }

                    is MarkdownBlock.BulletItem -> {
                        val startPadding = (block.indentLevel.coerceAtMost(4) * 16).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = startPadding),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            SmartText(
                                text = normalizeUnderlineTags(block.text),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.NumberedItem -> {
                        val startPadding = (block.indentLevel.coerceAtMost(4) * 16).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = startPadding),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = block.prefix,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            SmartText(
                                text = normalizeUnderlineTags(block.text),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.ChecklistItem -> {
                        val startPadding = (block.indentLevel.coerceAtMost(4) * 16).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = startPadding)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    role = Role.Checkbox,
                                    onClick = { onToggleChecklist(block.lineIndex) }
                                )
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = block.isChecked,
                                onCheckedChange = { onToggleChecklist(block.lineIndex) }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            SmartText(
                                text = normalizeUnderlineTags(block.text.ifBlank { "Task" }),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (block.isChecked) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textDecoration = if (block.isChecked) {
                                    TextDecoration.LineThrough
                                } else {
                                    TextDecoration.None
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.InlineAttachment -> {
                        val attachment = attachmentsById[block.attachmentId]
                        if (attachment != null) {
                            ReaderAttachmentCard(
                                attachment = attachment,
                                isPlaying = playingAudioPath == attachment.localPath,
                                playbackProgress = if (playingAudioPath == attachment.localPath) {
                                    audioPlaybackProgress
                                } else {
                                    0f
                                },
                                onOpenImagePreview = onOpenImagePreview,
                                onToggleAudio = onToggleAudio,
                                onOpenAttachment = onOpenAttachment
                            )
                        } else {
                            MissingAttachmentBadge(
                                label = block.fallbackLabel.ifBlank { block.attachmentId }
                            )
                        }
                    }
                }
            }

            if (unreferencedAttachments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Attachments",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    unreferencedAttachments.forEach { attachment ->
                        ReaderAttachmentCard(
                            attachment = attachment,
                            isPlaying = playingAudioPath == attachment.localPath,
                            playbackProgress = if (playingAudioPath == attachment.localPath) {
                                audioPlaybackProgress
                            } else {
                                0f
                            },
                            onOpenImagePreview = onOpenImagePreview,
                            onToggleAudio = onToggleAudio,
                            onOpenAttachment = onOpenAttachment
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (language.isNotBlank()) {
                Text(
                    text = language,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ReaderAttachmentCard(
    attachment: AttachmentModel,
    isPlaying: Boolean,
    playbackProgress: Float,
    onOpenImagePreview: (String) -> Unit,
    onToggleAudio: (String) -> Unit,
    onOpenAttachment: (AttachmentModel) -> Unit
) {
    val context = LocalContext.current
    when (attachment.kind) {
        AttachmentKind.IMAGE -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenImagePreview(attachment.localPath) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Column {
                    AsyncImage(
                        model = runCatching {
                            ImageRequest.Builder(context)
                                .data(AttachmentContentUris.forPath(context, attachment.localPath))
                                .diskCachePolicy(CachePolicy.DISABLED)
                                .build()
                        }.getOrNull(),
                        contentDescription = attachment.displayName ?: "Image attachment",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 280.dp),
                        contentScale = ContentScale.Crop
                    )
                    if (!attachment.displayName.isNullOrBlank()) {
                        Text(
                            text = attachment.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        AttachmentKind.VOICE, AttachmentKind.AUDIO -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    if (!attachment.displayName.isNullOrBlank()) {
                        Text(
                            text = attachment.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    VoiceMessageBubbleContent(
                        duration = attachment.durationMs ?: 0L,
                        waveformData = attachment.waveform.ifEmpty {
                            listOf(0.3f, 0.6f, 0.45f, 0.8f, 0.5f, 0.7f, 0.4f, 0.55f)
                        }.toPersistentList(),
                        contentColor = MaterialTheme.colorScheme.primary,
                        isPlaying = isPlaying,
                        progress = playbackProgress,
                        onTogglePlay = { onToggleAudio(attachment.localPath) }
                    )
                }
            }
        }

        else -> {
            val iconRes = when (attachment.kind) {
                AttachmentKind.VIDEO -> R.drawable.round_videocam_24
                AttachmentKind.PDF, AttachmentKind.DOCUMENT -> R.drawable.round_description_24
                else -> R.drawable.round_folder_24
            }
            val sizeLabel = attachment.sizeBytes?.let { formatReaderFileSize(it) }
            val subtitle = listOfNotNull(
                attachment.kind.lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                sizeLabel
            ).joinToString(" • ")

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenAttachment(attachment) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attachment.displayName ?: "Attachment",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingAttachmentBadge(label: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.round_broken_image_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    if (markdown.isBlank()) return emptyList()
    val lines = markdown.split("\n")
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphLines = mutableListOf<String>()

    var inCodeBlock = false
    var codeLang = ""
    val codeLines = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphLines.isNotEmpty()) {
            blocks += MarkdownBlock.Paragraph(paragraphLines.joinToString("\n"))
            paragraphLines.clear()
        }
    }

    lines.forEachIndexed { lineIndex, rawLine ->
        if (inCodeBlock) {
            if (CODE_FENCE_CLOSE_REGEX.matches(rawLine)) {
                blocks += MarkdownBlock.CodeBlock(
                    language = codeLang,
                    code = codeLines.joinToString("\n")
                )
                inCodeBlock = false
                codeLang = ""
                codeLines.clear()
            } else {
                codeLines += rawLine
            }
            return@forEachIndexed
        }

        val fenceMatch = CODE_FENCE_OPEN_REGEX.matchEntire(rawLine)
        if (fenceMatch != null) {
            flushParagraph()
            inCodeBlock = true
            codeLang = fenceMatch.groupValues[1]
            codeLines.clear()
            return@forEachIndexed
        }

        if (rawLine.isBlank()) {
            flushParagraph()
            return@forEachIndexed
        }

        HEADING_REGEX.matchEntire(rawLine)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.Heading(
                level = match.groupValues[1].length.coerceIn(1, 3),
                text = match.groupValues[2]
            )
            return@forEachIndexed
        }

        CHECKLIST_UNCHECKED_REGEX.matchEntire(rawLine)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.ChecklistItem(
                lineIndex = lineIndex,
                indentLevel = match.groupValues[1].length / 2,
                isChecked = false,
                text = match.groupValues[2]
            )
            return@forEachIndexed
        }

        CHECKLIST_CHECKED_REGEX.matchEntire(rawLine)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.ChecklistItem(
                lineIndex = lineIndex,
                indentLevel = match.groupValues[1].length / 2,
                isChecked = true,
                text = match.groupValues[2]
            )
            return@forEachIndexed
        }

        BULLET_REGEX.matchEntire(rawLine)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.BulletItem(
                indentLevel = match.groupValues[1].length / 2,
                text = match.groupValues[2]
            )
            return@forEachIndexed
        }

        NUMBERED_REGEX.matchEntire(rawLine)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.NumberedItem(
                indentLevel = match.groupValues[1].length / 2,
                prefix = match.groupValues[2],
                text = match.groupValues[3]
            )
            return@forEachIndexed
        }

        val attachmentMatches = INLINE_ATTACHMENT_REGEX.findAll(rawLine).toList()
        if (attachmentMatches.isNotEmpty()) {
            flushParagraph()
            var cursor = 0
            attachmentMatches.forEach { match ->
                val leading = rawLine.substring(cursor, match.range.first).trim()
                if (leading.isNotEmpty()) {
                    blocks += MarkdownBlock.Paragraph(leading)
                }
                blocks += MarkdownBlock.InlineAttachment(
                    attachmentId = match.groupValues[3],
                    fallbackLabel = match.groupValues[2],
                    isImageSyntax = match.groupValues[1] == "!"
                )
                cursor = match.range.last + 1
            }
            val trailing = rawLine.substring(cursor).trim()
            if (trailing.isNotEmpty()) {
                blocks += MarkdownBlock.Paragraph(trailing)
            }
            return@forEachIndexed
        }

        paragraphLines += rawLine
    }

    if (inCodeBlock) {
        blocks += MarkdownBlock.CodeBlock(
            language = codeLang,
            code = codeLines.joinToString("\n")
        )
    }
    flushParagraph()

    return blocks
}

private fun normalizeUnderlineTags(text: String): String =
    text.replace(UNDERLINE_OPEN_REGEX, "__")
        .replace(UNDERLINE_CLOSE_REGEX, "__")

private fun formatReaderFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.1f GB", gb)
}
