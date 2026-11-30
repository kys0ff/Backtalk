package off.kys.backtalk.plugin.model

import kotlinx.serialization.Serializable

/**
 * Text a plugin wants displayed. A package owns its words: either one string it wrote, or a table of the
 * same string per language. Nothing here names the app's own resources, so a view mode carries its
 * translations with itself and the app's string table stays the app's business.
 */
@Serializable
sealed interface TextRef {
    @Serializable
    data class Literal(val value: String) : TextRef

    /** Language code to text, chosen by the renderer from the user's locale. */
    @Serializable
    data class Localized(val values: Map<String, String>) : TextRef
}

/** A value the renderer substitutes into a label. */
@Serializable
sealed interface TextArg {
    @Serializable
    data class Literal(val value: String) : TextArg

    @Serializable
    data class Number(val value: Long) : TextArg

    /** Rendered with the app's date formatter, so locale and user date format are respected. */
    @Serializable
    data class Timestamp(val sourceId: String, val style: DateStyle) : TextArg
}

/**
 * How the renderer shows a message timestamp. The app owns the formats; a plugin only picks which one,
 * so locale and the user's date and time settings always win.
 */
@Serializable
enum class DateStyle { DATE, TIME, FULL }

/** A text reference plus the arguments the renderer fills in. */
@Serializable
data class Text(val ref: TextRef, val args: List<TextArg> = emptyList())
