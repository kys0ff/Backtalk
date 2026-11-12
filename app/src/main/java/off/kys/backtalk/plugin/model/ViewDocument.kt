package off.kys.backtalk.plugin.model

/**
 * A view mode: the rows a plugin asked for, in the order it asked for them.
 *
 * A row is any [ViewNode], including a stream, so a plugin may emit plain rows or wrap them in a `list`
 * to get a heading and shared decoration in one place. There is no widget layer above these rows and
 * nothing below them: whatever the reader sees is drawn out of primitives by the native renderer.
 */
data class ViewDocument(
    val title: Text?,
    val emptyText: Text?,
    val rows: List<ViewNode>
)

enum class SurfaceToken {
    NONE,

    /** A raised box: `surfaceContainerLow` on a rounded corner. */
    CARD,

    /**
     * A box drawn on its own colour and edged with a hairline — the shape a quote or a note is read in.
     * A border is never drawn on its own, because an edge with nothing behind it is not a container.
     */
    OUTLINE,
    ELEVATED,

    /** The tinted containers a chip or an avatar is drawn on. */
    PRIMARY_CONTAINER, SECONDARY_CONTAINER, INVERSE
}

/** The colour a node's own border, connector or rule is drawn with. */
enum class AccentToken { PRIMARY, SECONDARY, TERTIARY, ERROR, OUTLINE, OUTLINE_VARIANT }

enum class ToneToken { DEFAULT, MUTED, EMPHASIZED, ACCENT }

/**
 * How big a node is — the one word a plugin may use for size, and the renderer decides what it means for
 * the kind of node it is. On a glyph it is the glyph; on a container around a glyph it is the container,
 * and on a piece of text it is the step within its tier.
 */
enum class SizeToken { TINY, COMPACT, NORMAL, PROMINENT }

/** Whether a node takes the room it is given or only the room its content needs. */
enum class FitToken { FILL, HUG }

/** How heavily a piece of text is drawn. Colour and weight are separate words on purpose. */
enum class WeightToken { REGULAR, MEDIUM, SEMIBOLD, BOLD }

enum class AlignToken { START, CENTER, END, STRETCH }

enum class ShapeToken { SQUARE, ROUNDED, PILL }

/**
 * A state the message itself is in. A plugin may only ask the renderer to show one; whether the message
 * really is pinned, reminded, edited or scheduled stays the renderer's call.
 */
enum class Marker { PINNED, REMINDER, EDITED, SCHEDULED }

/** How loudly a piece of text is read. The renderer owns the type scale behind each tier. */
enum class TextTier { BODY, HEADLINE, LEAD, CAPTION, LABEL, MICRO }

/** Where a click lands. An empty [focusId] is the plugin's own feed. */
data class OpenTarget(val pluginId: String, val focusId: String)
