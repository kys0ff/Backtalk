package off.kys.backtalk.plugin.model

/**
 * Text a plugin wants displayed. Localizable labels reference the app's own string resources so the
 * existing translations keep working; third-party plugins may ship literals or their own tables.
 */
sealed interface TextRef {
    data class Res(val key: String) : TextRef

    data class Literal(val value: String) : TextRef

    data class Localized(val values: Map<String, String>) : TextRef
}

/** A value substituted into a string resource by the native renderer. */
sealed interface TextArg {
    data class Literal(val value: String) : TextArg

    data class Number(val value: Long) : TextArg

    /** Rendered with the app's date formatter, so locale and user date format are respected. */
    data class Timestamp(val sourceId: String, val style: DateStyle) : TextArg
}

/**
 * How the renderer shows a message timestamp. The app owns the formats; a plugin only picks which one,
 * so locale and the user's date and time settings always win.
 */
enum class DateStyle { DATE, TIME, FULL }

/** A text reference plus the arguments the renderer fills in. */
data class Text(val ref: TextRef, val args: List<TextArg> = emptyList())
