package com.iremindme.app.presentation.screen.editor.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.iremindme.app.R

@Composable
fun MarkdownFormattingBar(
    onHeadingClick: (Int) -> Unit,
    onBoldClick: () -> Unit,
    onItalicClick: () -> Unit,
    onUnderlineClick: () -> Unit,
    onStrikethroughClick: () -> Unit,
    onBulletListClick: () -> Unit,
    onNumberedListClick: () -> Unit,
    onChecklistClick: () -> Unit,
    onLinkClick: () -> Unit,
    onCodeBlockClick: () -> Unit,
    onAttachClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FormatTextChip(
                label = "H1",
                description = "Heading 1",
                onClick = { onHeadingClick(1) }
            )
            FormatTextChip(
                label = "H2",
                description = "Heading 2",
                onClick = { onHeadingClick(2) }
            )
            FormatTextChip(
                label = "H3",
                description = "Heading 3",
                onClick = { onHeadingClick(3) }
            )

            BarDivider()

            FormatTextChip(
                label = "B",
                description = "Bold",
                fontWeight = FontWeight.ExtraBold,
                onClick = onBoldClick
            )
            FormatTextChip(
                label = "I",
                description = "Italic",
                fontStyle = FontStyle.Italic,
                onClick = onItalicClick
            )
            FormatTextChip(
                label = "U",
                description = "Underline",
                textDecoration = TextDecoration.Underline,
                onClick = onUnderlineClick
            )
            FormatTextChip(
                label = "S",
                description = "Strikethrough",
                textDecoration = TextDecoration.LineThrough,
                onClick = onStrikethroughClick
            )

            BarDivider()

            FormatTextChip(
                label = "• List",
                description = "Bullet list",
                onClick = onBulletListClick
            )
            FormatTextChip(
                label = "1. List",
                description = "Numbered list",
                onClick = onNumberedListClick
            )
            FormatTextChip(
                label = "☑ Task",
                description = "Checklist",
                onClick = onChecklistClick
            )

            BarDivider()

            FormatIconChip(
                iconRes = R.drawable.round_add_link_24,
                label = "Link",
                description = "Insert link",
                onClick = onLinkClick
            )
            FormatIconChip(
                iconRes = R.drawable.round_code_24,
                label = "Code",
                description = "Insert code block",
                onClick = onCodeBlockClick
            )
            FormatIconChip(
                iconRes = R.drawable.round_add_photo_alternate_24,
                label = stringResource(R.string.common_attach),
                description = stringResource(R.string.common_attach),
                onClick = onAttachClick
            )
        }
    }
}

@Composable
private fun BarDivider() {
    VerticalDivider(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .height(22.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

@Composable
private fun FormatChipSlot(
    description: String,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.9f else 1f,
        animationSpec = tween(100),
        label = "FormatChipScale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .scale(scale)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

@Composable
private fun FormatTextChip(
    label: String,
    description: String,
    fontWeight: FontWeight = FontWeight.SemiBold,
    fontStyle: FontStyle = FontStyle.Normal,
    textDecoration: TextDecoration = TextDecoration.None,
    onClick: () -> Unit
) {
    FormatChipSlot(description = description, onClick = onClick) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = fontWeight,
                fontStyle = fontStyle,
                textDecoration = textDecoration
            ),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}

@Composable
private fun FormatIconChip(
    @DrawableRes iconRes: Int,
    label: String,
    description: String,
    onClick: () -> Unit
) {
    FormatChipSlot(description = description, onClick = onClick) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}
