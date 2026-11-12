package off.kys.backtalk.plugin.model

import kotlinx.serialization.Serializable

/**
 * A node of a view-mode document.
 *
 * Nodes are the whole vocabulary a plugin has: there is no widget layer above them and nothing below
 * them, so whatever a document displays is drawn by the native renderer out of these shapes and no
 * other. Every value here comes from untrusted Lua and has already passed through coercion, which means
 * the words are closed, the numbers are clamped and the only message data a node can name is an id the
 * host resolves itself.
 */
sealed interface ViewNode {

    /** A plugin-chosen name: the stable lazy key for a hoisted row, and a `scroll_to` target. */
    val key: String?

    val style: NodeStyle

    /** Pinned while the rows under it scroll past. Meaningful only on a root row or a stream's heading. */
    val sticky: Boolean
}

/**
 * A node whose children become scrolling rows rather than being laid out inside one item.
 *
 * Streams are the only lazy regions in a document and coercion keeps them direct children of the root,
 * which is what gives a view mode exactly one scroll axis. Their decoration — [NodeStyle]'s gap, pad,
 * surface and shape — is applied by the host to every row they produce, so a plugin states the "all these
 * rows look alike" opinion once instead of on each child.
 */
sealed interface StreamNode : ViewNode {

    /** A heading drawn above the stream's rows, or null when the plugin wants none. */
    val title: Text?

    /** Whether [title] stays pinned is the [ViewNode.sticky] on the stream itself. */
    val children: List<ViewNode>
}

data class NodeList(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    override val title: Text?,
    override val children: List<ViewNode>
) : StreamNode

data class NodeGrid(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    override val title: Text?,
    val columns: Int,
    override val children: List<ViewNode>
) : StreamNode

data class NodeRow(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val children: List<ViewNode>
) : ViewNode

data class NodeColumn(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val children: List<ViewNode>
) : ViewNode

/** An overlay: the first child sizes the box and the rest are placed inside it. */
data class NodeBox(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val children: List<ViewNode>
) : ViewNode

/**
 * The box a row of a document reads inside: a feed row, a quote, a note.
 *
 * A card is a primitive, not a widget — its content is only ever the children it is handed, and it can
 * ask the host for nothing but a closed verb. It differs from a plain column in that it frames itself:
 * the host draws no gutter around a card that is a row of its own, which is what lets the rows of a
 * dense list sit flush against one another and close themselves with a separator.
 */
data class NodeCard(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,

    /** The separator drawn flush with the card's own edges, outside its padding. */
    val divider: DividerToken,

    /** Null means the card is not interactive at all — nothing to tap, so no touch ripple to promise. */
    val action: HostAction?,
    val children: List<ViewNode>
) : ViewNode

/**
 * The only interactive node. Childless it is an icon action; with children it wraps them and the whole
 * area becomes the tap target, which is how a tappable group is built without a privileged card path.
 */
data class NodeButton(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val action: HostAction,
    val label: Text?,
    val icon: IconRef?,
    val children: List<ViewNode>
) : ViewNode

data class NodeText(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val tier: TextTier,
    val value: TextContent
) : ViewNode

data class NodeIcon(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val name: IconRef?
) : ViewNode

/** An inert pill: a badge, a counter, a tag. */
data class NodeChip(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val label: Text?,
    val icon: IconRef?
) : ViewNode

/**
 * A state the host verifies before drawing. A plugin may name one and point at a message; it cannot
 * assert that the message really is pinned, reminded, edited or scheduled.
 */
data class NodeMarker(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val state: Marker,
    val sourceId: String
) : ViewNode

/** The images and the voice bubble of a message, resolved and wired by the host. */
data class NodeMedia(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val sourceId: String
) : ViewNode

data class NodeDate(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val sourceId: String,
    val dateStyle: DateStyle,
    val tier: TextTier
) : ViewNode

data class NodeRule(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean,
    val orientation: RuleOrientation,
    val inset: Boolean,

    /** A horizontal rule is a soft separation by default; `solid` is the one that carries full weight. */
    val solid: Boolean
) : ViewNode

/** A gap: a fixed step from [NodeStyle.gap], or a weighted one when [NodeStyle.flex] asks for room. */
data class NodeSpace(
    override val key: String?,
    override val style: NodeStyle,
    override val sticky: Boolean
) : ViewNode

enum class RuleOrientation { HORIZONTAL, VERTICAL }

/** What a plugin wrote in a `text` node: its own words, or a pointer at a real message. */
sealed interface TextContent {

    /** How many lines to keep, clamped by coercion. Null lets the text run as far as it wants. */
    val maxLines: Int?

    data class Static(val text: Text, override val maxLines: Int?) : TextContent

    /**
     * The visible body of a message. The renderer applies edited-text precedence and caption suppression,
     * so a script can ask for a message's text but cannot replace it or reveal a restricted one.
     */
    data class FromMessage(val sourceId: String, override val maxLines: Int?) : TextContent
}

/**
 * The closed set of things a button may do. There is no callback into Lua, so a document stays immutable
 * and a plugin can never hold state or run code after it has returned.
 */
sealed interface HostAction {

    data class Copy(val sourceId: String) : HostAction

    data class Share(val sourceId: String) : HostAction

    data class Open(val target: OpenTarget) : HostAction

    /** Moves the reader to the row that draws this message, without leaving the document. */
    data class ScrollTo(val sourceId: String) : HostAction

    /** Displays a label and count, and does nothing. */
    data object Inert : HostAction
}

/**
 * An icon a plugin asked for. A plugin-supplied asset carries no package id: the renderer resolves it
 * against the source of the plugin that produced the document, so one package cannot point into another.
 *
 * The only node value that is serializable, because a manifest names its menu icon and a manifest is
 * something the app keeps between runs.
 */
@Serializable
sealed interface IconRef {

    /** A drawable that ships with the app. */
    @Serializable
    data class App(val name: String) : IconRef

    /** `assets/<name>.svg` inside this plugin's own package. */
    @Serializable
    data class Plugin(val name: String) : IconRef
}

/**
 * How a node should look, named from a closed vocabulary. A plugin picks words and small structural
 * numbers; the renderer owns every dimension and colour, so nothing here can carry a dp, an sp or a hex.
 */
data class NodeStyle(
    /** Main-axis weight inside a `row`, or the growth of a `space`. Zero means "take what you need". */
    val flex: Int = 0,

    /** How many columns a `grid` child occupies. */
    val span: Int = 1,
    val gap: SpacingToken = SpacingToken.NONE,
    val pad: SpacingToken = SpacingToken.NONE,

    /**
     * Padding for one edge, which wins over [pad] there and only there. A card's room is rarely even —
     * a row of type hugs the screen with 16 dp at the sides and less below — and this is the word that
     * says so without a plugin ever naming a dimension.
     */
    val padStart: SpacingToken? = null,
    val padTop: SpacingToken? = null,
    val padEnd: SpacingToken? = null,
    val padBottom: SpacingToken? = null,
    val align: AlignToken = AlignToken.START,
    val justify: JustifyToken = JustifyToken.START,
    val fit: FitToken = FitToken.FILL,
    val surface: SurfaceToken = SurfaceToken.NONE,
    val accent: AccentToken = AccentToken.OUTLINE_VARIANT,
    val tone: ToneToken = ToneToken.DEFAULT,
    val shape: ShapeToken = ShapeToken.ROUNDED,
    val size: SizeToken = SizeToken.NORMAL,
    val weight: WeightToken? = null,
    val place: PlaceToken = PlaceToken.TOP_START
)

enum class SpacingToken { NONE, TIGHT, NORMAL, ROOMY, WIDE }

/** How a card separates itself from the row after it. Both words draw one line, flush with the box. */
enum class DividerToken { NONE, HAIRLINE, SOLID }

enum class JustifyToken { START, CENTER, END, SPACE_BETWEEN, SPACE_AROUND }

/** Where a `box` places a child. Named for the corner, so `TOP_START` is Compose's `TopStart`. */
enum class PlaceToken {
    TOP_START, TOP_CENTER, TOP_END,
    CENTER_START, CENTER, CENTER_END,
    BOTTOM_START, BOTTOM_CENTER, BOTTOM_END
}
