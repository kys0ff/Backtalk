package off.kys.backtalk.plugin.model

/** A view mode: whatever the plugin returns, the native renderer draws it and never runs its code. */
data class ViewDocument(
    val title: Text?,
    val emptyText: Text?,
    val body: List<Layout>
)

sealed interface Layout {

    /** A heading drawn above this layout, or null when the plugin wants none. */
    val title: Text?

    /** Whether that heading stays pinned while the rows under it scroll past. */
    val sticky: Boolean

    data class Feed(
        val items: List<Card>,
        override val title: Text?,
        override val sticky: Boolean
    ) : Layout

    /** One conversation: the first card is the head, the rest are replies hanging off it. */
    data class Thread(
        val items: List<Card>,
        override val title: Text?,
        override val sticky: Boolean
    ) : Layout

    data class Grid(
        val items: List<Card>,
        val columns: Int,
        override val title: Text?,
        override val sticky: Boolean
    ) : Layout

    /** Each group brings its own heading; [title] and [sticky] head the whole timeline. */
    data class Timeline(
        val groups: List<TimelineGroup>,
        override val title: Text?,
        override val sticky: Boolean
    ) : Layout
}

data class TimelineGroup(val title: Text?, val sticky: Boolean, val items: List<Card>)

/**
 * How a card should look, named from a closed vocabulary. A plugin picks words; the renderer owns every
 * colour, corner and gap, so a script can restyle a row without ever reaching for a dp or a hex value.
 */
data class Appearance(
    val surface: SurfaceToken?,
    val accent: AccentToken?,
    val tone: ToneToken?,
    val size: SizeToken?,
    val density: DensityToken?,
    val shape: ShapeToken?,
    val align: AlignToken?,
    val divider: DividerToken?
)

enum class SurfaceToken { NONE, CARD, OUTLINE, ELEVATED }

/** The colour a card's own border and connector are drawn with. */
enum class AccentToken { PRIMARY, SECONDARY, TERTIARY, ERROR, OUTLINE }

enum class ToneToken { DEFAULT, MUTED, EMPHASIZED }

enum class SizeToken { COMPACT, NORMAL, PROMINENT }

enum class DensityToken { TIGHT, NORMAL, ROOMY }

enum class ShapeToken { SQUARE, ROUNDED, PILL }

enum class AlignToken { START, CENTER, END }

enum class DividerToken { NONE, LINE, INSET }

/**
 * A state the message itself is in. A plugin may only ask the renderer to show one; whether the message
 * really is pinned, reminded, edited or scheduled stays the renderer's call.
 */
enum class Marker { PINNED, REMINDER, EDITED, SCHEDULED }

enum class CardVariant { FEED, DETAIL_HEAD, DETAIL_REPLY, CELL }

enum class Avatar { PERSON_PRIMARY, PERSON_SECONDARY, NONE }

enum class TextTier { BODY, HEADLINE, LEAD, CAPTION }

/**
 * A row of a view mode. Everything that must stay correct for the user's locale or privacy rules is
 * resolved natively from [TextBlock], [MediaBlock] and [QuotedBlock] source ids, not from plugin text.
 */
data class Card(
    val id: String,
    val variant: CardVariant,
    val avatar: Avatar,
    val appearance: Appearance?,
    val markers: List<Marker>,
    val title: Text?,
    val subtitle: Text?,
    val connector: Boolean,
    val divider: Boolean,
    val text: TextBlock?,
    val media: MediaBlock?,
    val quoted: QuotedBlock?,
    val badge: Text?,
    val actions: List<ActionItem>,
    val onClick: OpenTarget?
)

/** The visible body text of a message, with the caption suppression rule applied by the renderer. */
data class TextBlock(val sourceId: String, val maxLines: Int?, val tier: TextTier)

/** Images and the voice bubble of a message, including playback wiring. */
data class MediaBlock(val sourceId: String)

/**
 * A quoted message. [author] and [caption] are labels the plugin chooses; the quote body itself is
 * always the real message, resolved by the renderer.
 */
data class QuotedBlock(
    val sourceId: String,
    val replyCount: Long?,
    val author: Text?,
    val caption: Text?,
    val onClick: OpenTarget?
)

/** Where a click lands. An empty [focusId] is the plugin's own feed. */
data class OpenTarget(val pluginId: String, val focusId: String)

sealed interface ActionItem {
    val icon: String
    val label: Text?

    data class Label(override val icon: String, override val label: Text?) : ActionItem

    data class Copy(
        override val icon: String,
        override val label: Text?,
        val sourceId: String
    ) : ActionItem

    data class Share(
        override val icon: String,
        override val label: Text?,
        val sourceId: String
    ) : ActionItem

    data class Open(
        override val icon: String,
        override val label: Text?,
        val target: OpenTarget
    ) : ActionItem

    /** Moves the reader to another row of the same document, without leaving it. */
    data class ScrollTo(
        override val icon: String,
        override val label: Text?,
        val sourceId: String
    ) : ActionItem
}
