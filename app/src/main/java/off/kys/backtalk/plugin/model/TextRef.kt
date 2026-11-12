package off.kys.backtalk.plugin.model

import kotlinx.serialization.Serializable

/**
 * Text a plugin wants displayed. Localizable labels reference the app's own string resources so the
 * existing translations keep working; third-party plugins may ship literals or their own tables.
 */
@Serializable
sealed interface TextRef {
    @Serializable
    data class Res(val key: String) : TextRef

    @Serializable
    data class Literal(val value: String) : TextRef

    @Serializable
    data class Localized(val values: Map<String, String>) : TextRef
}

/** A value substituted into a string resource by the native renderer. */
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
