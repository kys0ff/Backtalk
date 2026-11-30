package off.kys.backtalk.presentation.screen.viewmode.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.common.registry.CaptionWordsRegistry
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.AlignToken
import off.kys.backtalk.plugin.model.FitToken
import off.kys.backtalk.plugin.model.HostAction
import off.kys.backtalk.plugin.model.NodeBox
import off.kys.backtalk.plugin.model.NodeButton
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeChip
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeDate
import off.kys.backtalk.plugin.model.NodeGrid
import off.kys.backtalk.plugin.model.NodeIcon
import off.kys.backtalk.plugin.model.NodeList
import off.kys.backtalk.plugin.model.NodeMarker
import off.kys.backtalk.plugin.model.NodeMedia
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeRule
import off.kys.backtalk.plugin.model.NodeSpace
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.RuleOrientation
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.presentation.screen.messages.components.SmartText
import org.koin.compose.koinInject

/** Which way the container a node sits in lays its children out, so a `space` knows what to fill. */
internal enum class LayoutAxis { HORIZONTAL, VERTICAL }

/**
 * The whole drawing vocabulary: one node, then whatever its children are.
 *
 * A stream never reaches here. [renderRows] hoists its children into the scrolling list first, which is
 * what keeps a document to one scroll axis. Everything else nests as freely as a plugin wrote it, and each
 * node resolves its own tokens through [DocumentTokens.kt], so no shape can smuggle in a dimension or a
 * colour of its own.
 */
@Composable
internal fun NodeView(
    node: ViewNode,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    axis: LayoutAxis = LayoutAxis.VERTICAL,
    modifier: Modifier = Modifier
) {
    // A block a plugin named is a block worth finding: the same word that keys a lazy row becomes the tag
    // a test or the layout inspector reads back. It carries no appearance of its own.
    val tagged = node.key?.let { tag -> modifier.semantics { testTag = "doc:$tag" } } ?: modifier
    when (node) {
        is NodeList, is NodeGrid -> Unit
        is NodeRow -> RowNode(node, messages, actions, axis, tagged)
        is NodeColumn -> ColumnNode(node, messages, actions, axis, tagged)
        is NodeBox -> BoxNode(node, messages, actions, axis, tagged)
        is NodeCard -> CardNode(node, messages, actions, axis, tagged)
        is NodeButton -> ButtonNode(node, messages, actions, axis, tagged)
        is NodeText -> TextNode(node, messages, tagged)
        is NodeIcon -> IconNode(node, actions, tagged)
        is NodeChip -> ChipNode(node, messages, actions, tagged)
        is NodeMarker -> MarkerNode(node, messages, tagged)
        is NodeMedia -> MediaNode(node, messages, tagged)
        is NodeDate -> DateNode(node, messages, tagged)
        is NodeRule -> RuleNode(node, tagged)
        is NodeSpace -> SpaceNode(node, axis, tagged)
    }
}

@Composable
private fun RowNode(
    node: NodeRow,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    axis: LayoutAxis,
    modifier: Modifier
) {
    val drawn = nodeStyle(node.style)
    Row(
        modifier = modifier
            .fitted(node.style, axis)
            .applyNodeStyle(drawn)
            .padding(drawn.padding)
            .then(if (needsIntrinsicHeight(node.style.align, node.children)) Modifier.height(IntrinsicSize.Min) else Modifier),
        horizontalArrangement = rowArrangement(drawn.gap, node.style.justify),
        verticalAlignment = mainAlignment(node.style.align)
    ) {
        node.children.forEach { child ->
            InRow(child, node.style.align == AlignToken.STRETCH) {
                NodeView(child, messages, actions, LayoutAxis.HORIZONTAL)
            }
        }
    }
}

@Composable
private fun ColumnNode(
    node: NodeColumn,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    axis: LayoutAxis,
    modifier: Modifier
) {
    val drawn = nodeStyle(node.style)
    // A column never weights its children: a list item is measured with no height to share out.
    Column(
        modifier = modifier
            .fitted(node.style, axis)
            .applyNodeStyle(drawn)
            .padding(drawn.padding),
        horizontalAlignment = crossAlignment(node.style.align),
        verticalArrangement = columnArrangement(drawn.gap, node.style.justify)
    ) {
        node.children.forEach { child ->
            NodeView(child, messages, actions, LayoutAxis.VERTICAL)
        }
    }
}

@Composable
private fun BoxNode(
    node: NodeBox,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    axis: LayoutAxis,
    modifier: Modifier
) {
    val drawn = nodeStyle(node.style)
    Box(
        modifier = modifier
            .fitted(node.style, axis)
            .applyNodeStyle(drawn)
            .padding(drawn.padding),
        contentAlignment = placeOf(node.style.place)
    ) {
        node.children.forEach { child ->
            NodeView(child, messages, actions, LayoutAxis.VERTICAL)
        }
    }
}

/**
 * A card is the one box that frames itself: its room belongs to its content, and the line that closes it
 * runs the full width of the box rather than stopping short at that room. With a verb the whole thing —
 * separator included — is the tap target, which is how a feed row opens without a widget for feed rows.
 */
@Composable
private fun CardNode(
    node: NodeCard,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    axis: LayoutAxis,
    modifier: Modifier
) {
    val drawn = nodeStyle(node.style)
    val divider = dividerColor(node.divider, MaterialTheme.colorScheme)
    val click = node.action?.let { action -> clickFor(action, messages, actions) }
    Column(
        modifier = modifier
            .fitted(node.style, axis)
            .applyNodeStyle(drawn)
            .then(if (click != null) Modifier.clickable(onClick = click) else Modifier)
    ) {
        Column(
            modifier = Modifier.fitted(node.style, LayoutAxis.VERTICAL).padding(drawn.padding),
            horizontalAlignment = crossAlignment(node.style.align),
            verticalArrangement = columnArrangement(drawn.gap, node.style.justify)
        ) {
            node.children.forEach { child -> NodeView(child, messages, actions, LayoutAxis.VERTICAL) }
        }
        if (divider != null) {
            HorizontalDivider(
                modifier = Modifier.fillMaxWidth().semantics { testTag = DIVIDER_TAG },
                thickness = HAIRLINE,
                color = divider
            )
        }
    }
}

@Composable
private fun ButtonNode(
    node: NodeButton,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    axis: LayoutAxis,
    modifier: Modifier
) {
    val click = clickFor(node.action, messages, actions)
    val label = documentString(node.label, messages).orEmpty()
    if (node.children.isEmpty()) {
        IconButton(node, label, click, actions, modifier)
        return
    }

    // A button wraps its children the way the container around it does, so it never adds an axis of its own.
    val drawn = nodeStyle(node.style)
    val box = modifier
        .fitted(node.style, axis)
        .applyNodeStyle(drawn)
        .padding(drawn.padding)
        .clickable(onClick = click)
    if (axis == LayoutAxis.HORIZONTAL) {
        Row(
            modifier = box.then(
                if (needsIntrinsicHeight(node.style.align, node.children)) Modifier.height(IntrinsicSize.Min) else Modifier
            ),
            horizontalArrangement = rowArrangement(drawn.gap, node.style.justify),
            verticalAlignment = mainAlignment(node.style.align)
        ) {
            node.children.forEach { child ->
                InRow(child, node.style.align == AlignToken.STRETCH) {
                    NodeView(child, messages, actions, LayoutAxis.HORIZONTAL)
                }
            }
        }
    } else {
        Column(
            modifier = box,
            horizontalAlignment = crossAlignment(node.style.align),
            verticalArrangement = columnArrangement(drawn.gap, node.style.justify)
        ) {
            node.children.forEach { child ->
                NodeView(child, messages, actions, LayoutAxis.VERTICAL)
            }
        }
    }
}

/**
 * A button with nothing in it is an action. Left unstyled it is the action bar of a row, drawn exactly
 * as the renderer drew it before nodes existed; a button that names a surface becomes a real pill instead.
 * A plugin ships its own art, so an action with no `icon` is its word alone — and one with neither a word
 * nor a glyph is nothing at all, which the renderer leaves out rather than drawing a hole in the row.
 */
@Composable
private fun IconButton(
    node: NodeButton,
    label: String,
    click: () -> Unit,
    actions: DocumentActions,
    modifier: Modifier
) {
    val styled = node.style.surface != SurfaceToken.NONE || node.style.shape != ShapeToken.ROUNDED ||
        node.style.tone != ToneToken.DEFAULT
    val painter = node.icon?.let { documentPainter(it, actions.pluginId, iconFallback(node.action)) }
    if (!styled) {
        if (painter == null && label.isEmpty()) return
        ActionIcon(painter, label, click)
        return
    }

    val drawn = nodeStyle(node.style)
    Row(
        modifier = modifier
            .clip(drawn.shape)
            .background(drawn.containerColor)
            .clickable(onClick = click)
            .padded(drawn, TOUCH_PAD),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(drawn.gap)
    ) {
        painter?.let {
            Icon(
                painter = it,
                contentDescription = null,
                modifier = Modifier.size(drawn.glyphSize),
                tint = drawn.contentColor
            )
        }
        if (label.isNotEmpty()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = drawn.contentColor,
                fontWeight = drawn.contentWeight
            )
        }
    }
}

@Composable
private fun TextNode(node: NodeText, messages: Map<String, MessageEntity>, modifier: Modifier) {
    val drawn = nodeStyle(node.style)
    val voice = textStyle(node.tier, node.style)
    val lineHeight = textLineHeight(node.tier, node.style)
    val box = modifier
        .applyNodeStyle(drawn)
        .padding(drawn.padding)

    val text = when (val content = node.value) {
        is TextContent.Static -> documentString(content.text, messages).orEmpty()
        is TextContent.FromMessage -> displayMessageText(content.sourceId, messages)
    }
    if (text.isEmpty()) return

    SmartText(
        text = text,
        modifier = box,
        style = voice,
        color = drawn.contentColor,
        maxLines = node.value.maxLines ?: Int.MAX_VALUE,
        overflow = TextOverflow.Ellipsis,
        lineHeight = lineHeight
    )
}

/**
 * An avatar and a plain glyph are the same node: with a surface and a pill it is the round badge a message
 * is drawn with, and `size` then names the edge of that badge rather than the glyph inside it. The padding
 * a plugin asks for is the room the glyph keeps, which is how one word reaches 20 dp of mini avatar and
 * 48 dp of head avatar without a script ever naming a dp.
 */
@Composable
private fun IconNode(node: NodeIcon, actions: DocumentActions, modifier: Modifier) {
    val drawn = nodeStyle(node.style)
    val painter = documentPainter(node.name, actions.pluginId, PluginIconFallback)
    if (node.style.surface == SurfaceToken.NONE) {
        Icon(
            painter = painter,
            contentDescription = null,
            modifier = modifier.size(drawn.glyphSize),
            tint = drawn.contentColor
        )
        return
    }

    val glyph = framedGlyph(drawn.containerSize, node.style.pad)
    Surface(
        modifier = modifier.size(drawn.containerSize),
        shape = drawn.shape,
        color = drawn.containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.size(glyph),
                tint = drawn.contentColor
            )
        }
    }
}

@Composable
private fun ChipNode(
    node: NodeChip,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions,
    modifier: Modifier
) {
    val label = documentString(node.label, messages)
    if (label.isNullOrEmpty() && node.icon == null) return
    val drawn = nodeStyle(node.style)
    val painter = node.icon?.let { documentPainter(it, actions.pluginId, PluginIconFallback) }
    // A chip reads as a highlight rather than as text, so its unstyled voice is the accent.
    val tint = if (node.style.tone == ToneToken.DEFAULT) MaterialTheme.colorScheme.primary
    else drawn.contentColor

    Surface(modifier = modifier, color = tint.copy(alpha = 0.15f), shape = drawn.shape) {
        Row(
            modifier = Modifier.padded(drawn, CHIP_PAD),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(drawn.gap)
        ) {
            painter?.let {
                Icon(
                    painter = it,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = tint
                )
            }
            if (!label.isNullOrEmpty()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = tint,
                    fontWeight = drawn.contentWeight
                )
            }
        }
    }
}

/** Draws only what the message really is: naming a state never asserts one. */
@Composable
private fun MarkerNode(
    node: NodeMarker,
    messages: Map<String, MessageEntity>,
    modifier: Modifier
) {
    val message = messages[node.sourceId] ?: return
    if (!node.state.isRealFor(message)) return
    MarkerChip(node.state, nodeStyle(node.style).contentColor, modifier)
}

@Composable
private fun MediaNode(node: NodeMedia, messages: Map<String, MessageEntity>, modifier: Modifier) {
    val message = messages[node.sourceId] ?: return
    val drawn = nodeStyle(node.style)
    val box = modifier.padding(drawn.padding)
    if (node.style.size == SizeToken.COMPACT) {
        MediaTeaser(message, drawn, box)
        return
    }
    MediaView(message = message, modifier = box, contentColor = drawn.contentColor)
}

/**
 * The one-line reading of a message's attachments, for a quote that shows the shape of what it left out.
 * Which glyph and which placeholder appear is decided from what the message really carries, so a script
 * asks for the compact reading without learning whether there were pictures, a voice note or neither —
 * and, unlike a full media block, this draws nothing that has to be read from disk.
 */
@Composable
private fun MediaTeaser(message: MessageEntity, drawn: DrawnStyle, modifier: Modifier) {
    val glyph: Int
    val label: Int
    when {
        message.voicePath != null -> {
            glyph = R.drawable.round_keyboard_voice_24
            label = R.string.chat_media_voice
        }

        !message.mediaPath.isNullOrEmpty() || !message.mediaPaths.isNullOrEmpty() -> {
            glyph = R.drawable.round_image_24
            label = R.string.chat_media_image
        }

        else -> return
    }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(glyph),
            contentDescription = null,
            modifier = Modifier.size(TEASER_GLYPH),
            tint = drawn.contentColor
        )
        Spacer(modifier = Modifier.width(spacingOf(SpacingToken.TIGHT)))
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = drawn.contentColor
        )
    }
}

@Composable
private fun DateNode(node: NodeDate, messages: Map<String, MessageEntity>, modifier: Modifier) {
    val drawn = nodeStyle(node.style)
    Text(
        text = dateText(node.sourceId, node.dateStyle, messages),
        modifier = modifier.applyNodeStyle(drawn).padding(drawn.padding),
        style = textStyle(node.tier, node.style),
        color = drawn.contentColor
    )
}

/**
 * A separator used as content. Horizontal it is a soft step down unless `solid` asks for the line that
 * ends a block, and vertical it is the rail that joins one reply to the next, which is the only thing
 * that ever has to reach the full height of the row beside it.
 */
@Composable
private fun RuleNode(node: NodeRule, modifier: Modifier) {
    val vertical = node.orientation == RuleOrientation.VERTICAL
    val drawn = nodeStyle(node.style)
    val color = ruleColor(drawn.accentColor, vertical, node.solid)
    if (vertical) {
        VerticalDivider(
            modifier = modifier
                .padding(drawn.padding)
                .fillMaxHeight()
                .width(RAIL)
                .padding(vertical = RAIL_NOTCH),
            color = color
        )
    } else {
        HorizontalDivider(
            modifier = modifier
                .padding(drawn.padding)
                .fillMaxWidth()
                .then(if (node.inset) Modifier.padding(start = spacingOf(SpacingToken.WIDE)) else Modifier),
            thickness = HAIRLINE,
            color = color
        )
    }
}

@Composable
private fun SpaceNode(node: NodeSpace, axis: LayoutAxis, modifier: Modifier) {
    val gap = spacingOf(node.style.gap)
    when {
        node.style.flex > 0 && axis == LayoutAxis.HORIZONTAL -> Spacer(modifier = modifier.fillMaxWidth())
        axis == LayoutAxis.HORIZONTAL -> Spacer(modifier = modifier.width(gap))
        else -> Spacer(modifier = modifier.height(gap))
    }
}

/**
 * A weighted child is given its share of a row's width and takes it in full: `flex` is how a plugin says
 * "the rest of the room", which is what keeps a body beside an avatar from being squeezed by it. A row
 * that stretches its children hands out height instead, which is how a connector reaches the next reply.
 */
@Composable
private fun RowScope.InRow(child: ViewNode, stretch: Boolean, content: @Composable () -> Unit) {
    val flex = child.style.flex
    val full_height = if (stretch) Modifier.fillMaxHeight() else Modifier
    when {
        flex > 0 -> Box(modifier = Modifier.weight(flex.toFloat()).fillMaxWidth().then(full_height)) { content() }
        stretch -> Box(modifier = Modifier.fillMaxHeight()) { content() }
        else -> content()
    }
}

/** A row only sizes itself to its tallest child when something in it has to reach the full height. */
private fun needsIntrinsicHeight(align: AlignToken, children: List<ViewNode>): Boolean =
    align == AlignToken.STRETCH ||
        children.any { it is NodeRule && it.orientation == RuleOrientation.VERTICAL }

/**
 * A block takes the whole width it is given, unless `fit = "hug"` asks it to stop at its own content. A
 * container standing *beside* others in a row is never a block: it hugs, and `flex` is the only way it is
 * given the rest of the room — otherwise a rail beside a post would eat the width the post is drawn in.
 */
private fun Modifier.fitted(style: NodeStyle, axis: LayoutAxis): Modifier =
    if (axis == LayoutAxis.VERTICAL && style.fit == FitToken.FILL) fillMaxWidth() else this

/** A pill and an icon action keep a finger's worth of room even when the plugin asked for no padding. */
private fun Modifier.padded(drawn: DrawnStyle, fallback: PaddingValues): Modifier =
    if (drawn.hasPadding) padding(drawn.padding) else padding(fallback)

private fun clickFor(
    action: HostAction,
    messages: Map<String, MessageEntity>,
    actions: DocumentActions
): () -> Unit = when (action) {
    is HostAction.Copy -> { -> actions.copy(copyTextOf(messages[action.sourceId])) }
    is HostAction.Share -> { -> actions.share(copyTextOf(messages[action.sourceId])) }
    is HostAction.Open -> { -> actions.open(action.target) }
    is HostAction.ScrollTo -> { -> actions.scrollTo(action.sourceId) }
    HostAction.Inert -> { -> }
}

/**
 * The body of a message as chat shows it: the edit if there is one, and nothing at all when the text is
 * only a caption on media the user asked to keep out of the reading views.
 */
@Composable
private fun displayMessageText(sourceId: String, messages: Map<String, MessageEntity>): String {
    val captions = koinInject<CaptionWordsRegistry>()
    val message = messages[sourceId] ?: return ""
    val text = message.editedText ?: message.text
    if (text.isEmpty()) return text

    val hasImages = !message.mediaPath.isNullOrEmpty() || !message.mediaPaths.isNullOrEmpty()
    val hasVoice = message.voicePath != null
    return if ((hasImages || hasVoice) && captions.isRestricted(text)) "" else text
}

/**
 * The app's own glyph for a verb, standing in when a package names a vector it never shipped. The plugin
 * did not pick this drawable — the renderer is covering for a missing file — so no script can reach it.
 */
private fun iconFallback(action: HostAction): Int = when (action) {
    is HostAction.Copy -> R.drawable.round_content_copy_24
    is HostAction.Share -> R.drawable.round_share_24
    is HostAction.ScrollTo -> R.drawable.round_arrow_downward_24
    else -> R.drawable.round_chat_bubble_outline_24
}

private val PluginIconFallback = R.drawable.round_thread_24px

/** The line a card closes with, and the one a rule draws: hair-weight, never thicker. */
private val HAIRLINE = 0.5.dp

/**
 * The tag a card's closing line draws under. It is the one piece of a card that is not a node a plugin
 * named, so without it the hair-weight and the flush width the card is closed with could not be read back.
 */
internal const val DIVIDER_TAG = "doc:divider"

/** The rail that joins one reply to the next, and the small notch it keeps from the content beside it. */
private val RAIL = 2.dp
private val RAIL_NOTCH = 2.dp

/** The glyph a compact media line draws, which is the size an attachment name reads at in chat. */
private val TEASER_GLYPH = 16.dp

/** What an icon action gets for touch room when the plugin named no padding word. */
private val TOUCH_PAD = PaddingValues(horizontal = 8.dp, vertical = 4.dp)

private val CHIP_PAD = PaddingValues(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
