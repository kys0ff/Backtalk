package off.kys.backtalk.presentation.screen.viewmode.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.common.registry.CaptionWordsRegistry
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.ActionItem
import off.kys.backtalk.plugin.model.Avatar
import off.kys.backtalk.plugin.model.Card
import off.kys.backtalk.plugin.model.CardVariant
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.TextBlock
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.presentation.screen.messages.components.SmartText
import org.koin.compose.koinInject

/**
 * Draws one document row. The plugin chose the shape and may have named an appearance, but every value
 * shown here is resolved from the real message, so edited text, caption suppression and date formats
 * behave exactly as they do in chat.
 */
@Composable
internal fun DocumentCard(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = cardStyle(card.appearance)
    when (card.variant) {
        CardVariant.FEED -> FeedCard(card, style, messages, onOpen, onCopy, onShare, onScrollTo, modifier)
        CardVariant.DETAIL_HEAD -> HeadCard(card, style, messages, onOpen, onCopy, onShare, onScrollTo, modifier)
        CardVariant.DETAIL_REPLY -> ReplyCard(card, style, messages, onOpen, onCopy, onShare, onScrollTo, modifier)
        CardVariant.CELL -> CellCard(card, style, messages, onOpen, onCopy, onShare, onScrollTo, modifier)
    }
}

@Composable
private fun FeedCard(
    card: Card,
    style: CardStyle,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardSurface(style)
            .then(clickModifier(card, onOpen)),
        horizontalAlignment = style.alignment
    ) {
        Row(
            modifier = Modifier.padding(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp * style.density,
                bottom = 8.dp * style.density
            ),
            verticalAlignment = Alignment.Top
        ) {
            CardAvatar(card.avatar, 42.dp, 8.dp)
            if (card.avatar != Avatar.NONE) Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                HeaderLine(card, messages, bodyLarge = true)
                CardBody(card, style, messages, onOpen, onCopy, onShare, onScrollTo)
            }
        }
        CardDivider(closingDivider(card, style), MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    }
}

@Composable
private fun HeadCard(
    card: Card,
    style: CardStyle,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardSurface(style)
            .padding(16.dp * style.density),
        horizontalAlignment = style.alignment
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardAvatar(card.avatar, 48.dp, 10.dp)
            if (card.avatar != Avatar.NONE) Spacer(modifier = Modifier.width(12.dp))
            Column {
                card.title?.let { title ->
                    Text(
                        text = documentString(title, messages).orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                card.subtitle?.let { subtitle ->
                    Text(
                        text = documentString(subtitle, messages).orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp * style.density))
        CardBody(
            card,
            style,
            messages,
            onOpen,
            onCopy,
            onShare,
            onScrollTo,
            quotedTop = 16.dp * style.density,
            badgeStyle = BadgeStyle.TIME
        )

        val divider = closingDivider(card, style)
        if (divider == DividerToken.NONE) {
            CardActions(card, messages, onOpen, onCopy, onShare, onScrollTo, Arrangement.spacedBy(24.dp))
        } else {
            CardDivider(divider, MaterialTheme.colorScheme.outlineVariant, Modifier.padding(vertical = 16.dp))
            CardActions(card, messages, onOpen, onCopy, onShare, onScrollTo, Arrangement.SpaceAround)
            CardDivider(divider, MaterialTheme.colorScheme.outlineVariant, Modifier.padding(top = 16.dp))
        }
    }
}

@Composable
private fun ReplyCard(
    card: Card,
    style: CardStyle,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit,
    modifier: Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cardSurface(style)
            .padding(horizontal = 16.dp)
            .height(IntrinsicSize.Min)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxHeight()
        ) {
            CardAvatar(card.avatar, 36.dp, 8.dp)
            if (card.connector) {
                VerticalDivider(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(2.dp)
                        .padding(vertical = 2.dp),
                    color = style.accentColor
                )
            }
        }

        if (card.avatar != Avatar.NONE) Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .padding(bottom = 12.dp * style.density)
                .then(clickModifier(card, onOpen)),
            horizontalAlignment = style.alignment
        ) {
            HeaderLine(card, messages, bodyLarge = false)
            Spacer(modifier = Modifier.height(2.dp))
            CardBody(card, style, messages, onOpen, onCopy, onShare, onScrollTo)
        }
    }
}

@Composable
private fun CellCard(
    card: Card,
    style: CardStyle,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit,
    modifier: Modifier
) {
    // A cell that was given its own box needs room between that box and the media, so it stops hugging it.
    val inner = if (style.surface == SurfaceToken.NONE) 4.dp else 12.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardSurface(style)
            .padding(inner * style.density)
            .then(clickModifier(card, onOpen)),
        horizontalAlignment = style.alignment
    ) {
        card.title?.let { title ->
            Text(
                text = documentString(title, messages).orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CardBody(
            card,
            style,
            messages,
            onOpen,
            onCopy,
            onShare,
            onScrollTo,
            textMaxLines = card.text?.maxLines ?: 3
        )
        CardActions(card, messages, onOpen, onCopy, onShare, onScrollTo, Arrangement.spacedBy(12.dp))
    }
}

@Composable
private fun HeaderLine(card: Card, messages: Map<String, MessageEntity>, bodyLarge: Boolean) {
    val title = card.title ?: return
    val subtitle = card.subtitle
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = documentString(title, messages).orEmpty(),
            style = if (bodyLarge) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        if (subtitle != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = documentString(subtitle, messages).orEmpty(),
                style = if (bodyLarge) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = MaterialTheme.colorScheme.outline,
                maxLines = if (bodyLarge) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CardBody(
    card: Card,
    style: CardStyle,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit,
    quotedTop: Dp = 12.dp,
    badgeStyle: BadgeStyle = BadgeStyle.LABEL,
    textMaxLines: Int? = null
) {
    val message = messages[card.id]

    MarkerRow(card.markers, message, style.bodyColor)

    card.text?.let { block ->
        val text = displayMessageText(block, messages[block.sourceId] ?: message)
        if (text.isNotEmpty()) {
            val blockStyle = bodyTextStyle(block.tier, style, card.variant)
            SmartText(
                text = text,
                style = blockStyle,
                color = style.bodyColor,
                maxLines = textMaxLines ?: block.maxLines ?: Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
                lineHeight = if (block.tier == TextTier.HEADLINE || block.tier == TextTier.LEAD) {
                    blockStyle.lineHeight
                } else {
                    TextUnit.Unspecified
                }
            )
        }
    }

    card.media?.let { block ->
        (messages[block.sourceId] ?: message)?.let { MediaView(message = it) }
    }

    card.quoted?.let { block ->
        messages[block.sourceId]?.let { quoted ->
            QuotedMessage(
                message = quoted,
                modifier = Modifier.padding(top = quotedTop),
                replyCount = block.replyCount?.toInt() ?: 0,
                author = documentString(block.author, messages),
                caption = documentString(block.caption, messages),
                onClick = block.onClick?.let { target -> { onOpen(target) } }
            )
        }
    }

    card.badge?.let { badge ->
        val text = documentString(badge, messages)
        if (!text.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(if (badgeStyle == BadgeStyle.TIME) 16.dp else 4.dp))
            Text(
                text = text,
                style = if (badgeStyle == BadgeStyle.TIME) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    MaterialTheme.typography.labelMedium
                },
                color = if (badgeStyle == BadgeStyle.TIME) {
                    MaterialTheme.colorScheme.outline
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }
    }

    if (card.variant != CardVariant.DETAIL_HEAD && card.variant != CardVariant.FEED) {
        CardDivider(
            closingDivider(card, style),
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            Modifier.padding(top = 8.dp)
        )
    }

    if (card.actions.isNotEmpty() && card.variant != CardVariant.DETAIL_HEAD) {
        CardActions(card, messages, onOpen, onCopy, onShare, onScrollTo, Arrangement.SpaceBetween)
    }
}

@Composable
private fun CardActions(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onScrollTo: (String) -> Unit,
    arrangement: Arrangement.Horizontal
) {
    if (card.actions.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp),
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.CenterVertically
    ) {
        card.actions.forEach { action ->
            val label = documentString(action.label, messages).orEmpty()
            val icon = documentIcon(action.icon, actionIconFallback(action))
            when (action) {
                is ActionItem.Label -> ActionIcon(icon, label)
                is ActionItem.Copy -> ActionIcon(icon, label) {
                    onCopy(copyTextOf(messages[action.sourceId]))
                }

                is ActionItem.Share -> ActionIcon(icon, label) {
                    onShare(copyTextOf(messages[action.sourceId]))
                }

                is ActionItem.Open -> ActionIcon(icon, label) { onOpen(action.target) }

                is ActionItem.ScrollTo -> ActionIcon(icon, label) { onScrollTo(action.sourceId) }
            }
        }
    }
}

@Composable
private fun CardAvatar(avatar: Avatar, size: Dp, iconPadding: Dp) {
    if (avatar == Avatar.NONE) return
    val container: Color
    val content: Color
    when (avatar) {
        Avatar.PERSON_PRIMARY -> {
            container = MaterialTheme.colorScheme.primaryContainer
            content = MaterialTheme.colorScheme.onPrimaryContainer
        }

        else -> {
            container = MaterialTheme.colorScheme.secondaryContainer
            content = MaterialTheme.colorScheme.onSecondaryContainer
        }
    }

    Surface(
        modifier = Modifier
            .size(size)
            .clip(CircleShape),
        color = container
    ) {
        Icon(
            painter = painterResource(R.drawable.round_person_24),
            contentDescription = null,
            modifier = Modifier.padding(iconPadding),
            tint = content
        )
    }
}

@Composable
private fun displayMessageText(block: TextBlock, message: MessageEntity?): String {
    val captions = koinInject<CaptionWordsRegistry>()
    val text = message?.let { it.editedText ?: it.text }.orEmpty()
    if (text.isEmpty()) return text

    val hasImages = !message?.mediaPath.isNullOrEmpty() || !message?.mediaPaths.isNullOrEmpty()
    val hasVoice = message?.voicePath != null
    return if ((hasImages || hasVoice) && captions.isRestricted(text)) "" else text
}

/** The line a card closes with: only when the row asked for one and its appearance allows it. */
private fun closingDivider(card: Card, style: CardStyle) =
    if (card.divider) style.divider else DividerToken.NONE

@Composable
private fun CardDivider(kind: DividerToken, color: Color, modifier: Modifier = Modifier) {
    if (kind == DividerToken.NONE) return
    HorizontalDivider(
        modifier = modifier.then(
            if (kind == DividerToken.INSET) Modifier.padding(start = 16.dp) else Modifier
        ),
        thickness = 0.5.dp,
        color = color
    )
}

private fun actionIconFallback(action: ActionItem) = when (action) {
    is ActionItem.Copy -> R.drawable.round_content_copy_24
    is ActionItem.Share -> R.drawable.round_share_24
    is ActionItem.ScrollTo -> R.drawable.round_arrow_downward_24
    else -> R.drawable.round_chat_bubble_outline_24
}

private fun clickModifier(card: Card, onOpen: (OpenTarget) -> Unit) =
    card.onClick?.let { target -> Modifier.clickable { onOpen(target) } } ?: Modifier

private enum class BadgeStyle { TIME, LABEL }
