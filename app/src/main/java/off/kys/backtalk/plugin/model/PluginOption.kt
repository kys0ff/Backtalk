package off.kys.backtalk.plugin.model

import kotlinx.serialization.Serializable

/**
 * One setting a plugin offers the user. The declaration is the whole contract: it is what the options
 * screen draws, what the store validates a saved answer against, and what `config` hands back to the
 * script, so those three can never disagree about what a key means.
 *
 * A plugin never answers its own options. A value only ever arrives from the user, through the app.
 */
@Serializable
sealed class PluginOption {

    /** The name the script asks `config` for, and the name the answer is stored under. */
    abstract val key: String

    /** What the settings screen shows beside the control. */
    abstract val label: Text

    /** The kind's own name, used in the declaration and stored beside the answer, so an option re-declared
     * as something else is dropped rather than reinterpreted. */
    abstract val kind: String

    @Serializable
    data class Toggle(
        override val key: String,
        override val label: Text,
        val default: Boolean
    ) : PluginOption() {
        override val kind: String get() = KIND_BOOLEAN
    }

    @Serializable
    data class Number(
        override val key: String,
        override val label: Text,
        val default: Double,
        val min: Double,
        val max: Double,
        val integral: Boolean
    ) : PluginOption() {
        override val kind: String get() = KIND_NUMBER
    }

    @Serializable
    data class Choice(
        override val key: String,
        override val label: Text,
        val default: String,
        val choices: List<Alt>
    ) : PluginOption() {
        override val kind: String get() = KIND_ENUM

        /** One answer: the value the script reads, and the label the user chooses. */
        @Serializable
        data class Alt(val value: String, val label: Text)
    }

    @Serializable
    data class TextEntry(
        override val key: String,
        override val label: Text,
        val default: String
    ) : PluginOption() {
        override val kind: String get() = KIND_TEXT
    }

    /** The declared default as a value, so nothing downstream has to know which kind it is. */
    fun defaultValue(): OptionValue = when (this) {
        is Toggle -> OptionValue.Flag(default)
        is Number -> OptionValue.Number(default)
        is Choice -> OptionValue.Text(default)
        is TextEntry -> OptionValue.Text(default)
    }

    companion object {
        const val KIND_BOOLEAN = "boolean"
        const val KIND_NUMBER = "number"
        const val KIND_ENUM = "enum"
        const val KIND_TEXT = "text"
    }
}
