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
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.TextBlock
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.presentation.screen.messages.components.SmartText
import org.koin.compose.koinInject

/**
 * Draws one document row. The plugin chose the shape, every value shown here is resolved from the real
 * message, so edited text, caption suppression and date formats behave exactly as they do in chat.
 */
@Composable
internal fun DocumentCard(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (card.variant) {
        CardVariant.FEED -> FeedCard(card, messages, onOpen, onCopy, onShare, modifier)
        CardVariant.DETAIL_HEAD -> HeadCard(card, messages, onOpen, onCopy, onShare, modifier)
        CardVariant.DETAIL_REPLY -> ReplyCard(card, messages, onOpen, onCopy, onShare, modifier)
        CardVariant.CELL -> CellCard(card, messages, onOpen, onCopy, onShare, modifier)
    }
}

@Composable
private fun FeedCard(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier(card, onOpen))
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            CardAvatar(card.avatar, 42.dp, 8.dp)
            if (card.avatar != Avatar.NONE) Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                HeaderLine(card, messages, bodyLarge = true)
                CardBody(card, messages, onOpen, onCopy, onShare)
            }
        }
        if (card.divider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
        }
    }
}

@Composable
private fun HeadCard(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(16.dp)) {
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

        Spacer(modifier = Modifier.height(16.dp))
        CardBody(card, messages, onOpen, onCopy, onShare, quotedTop = 16.dp, badgeStyle = BadgeStyle.TIME)

        if (card.divider) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            CardActions(card, messages, onOpen, onCopy, onShare, Arrangement.SpaceAround)
            HorizontalDivider(
                modifier = Modifier.padding(top = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        } else {
            CardActions(card, messages, onOpen, onCopy, onShare, Arrangement.spacedBy(24.dp))
        }
    }
}

@Composable
private fun ReplyCard(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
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
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }

        if (card.avatar != Avatar.NONE) Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.padding(bottom = 12.dp).then(clickModifier(card, onOpen))) {
            HeaderLine(card, messages, bodyLarge = false)
            Spacer(modifier = Modifier.height(2.dp))
            CardBody(card, messages, onOpen, onCopy, onShare)
        }
    }
}

@Composable
private fun CellCard(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(4.dp)
            .then(clickModifier(card, onOpen))
    ) {
        card.title?.let { title ->
            Text(
                text = documentString(title, messages).orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CardBody(card, messages, onOpen, onCopy, onShare, textMaxLines = card.text?.maxLines ?: 3)
        CardActions(card, messages, onOpen, onCopy, onShare, Arrangement.spacedBy(12.dp))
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
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    quotedTop: Dp = 12.dp,
    badgeStyle: BadgeStyle = BadgeStyle.LABEL,
    textMaxLines: Int? = null
) {
    val message = messages[card.id]

    card.text?.let { block ->
        val text = displayMessageText(block, messages[block.sourceId] ?: message)
        if (text.isNotEmpty()) {
            SmartText(
                text = text,
                style = textStyle(block, card.variant),
                maxLines = textMaxLines ?: block.maxLines ?: Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
                lineHeight = if (block.tier == TextTier.HEADLINE) {
                    MaterialTheme.typography.headlineSmall.lineHeight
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

    if (card.divider && card.variant != CardVariant.DETAIL_HEAD && card.variant != CardVariant.FEED) {
        HorizontalDivider(
            modifier = Modifier.padding(top = 8.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    }

    if (card.actions.isNotEmpty() && card.variant != CardVariant.DETAIL_HEAD) {
        CardActions(card, messages, onOpen, onCopy, onShare, Arrangement.SpaceBetween)
    }
}

@Composable
private fun CardActions(
    card: Card,
    messages: Map<String, MessageEntity>,
    onOpen: (OpenTarget) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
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

@Composable
private fun textStyle(block: TextBlock, variant: CardVariant) = when (block.tier) {
    TextTier.HEADLINE -> MaterialTheme.typography.headlineSmall
    TextTier.BODY -> when (variant) {
        CardVariant.CELL -> MaterialTheme.typography.bodyMedium
        else -> MaterialTheme.typography.bodyLarge
    }
}

private fun actionIconFallback(action: ActionItem) = when (action) {
    is ActionItem.Copy -> R.drawable.round_content_copy_24
    is ActionItem.Share -> R.drawable.round_share_24
    else -> R.drawable.round_chat_bubble_outline_24
}

private fun clickModifier(card: Card, onOpen: (OpenTarget) -> Unit) =
    card.onClick?.let { target -> Modifier.clickable { onOpen(target) } } ?: Modifier

private enum class BadgeStyle { TIME, LABEL }
