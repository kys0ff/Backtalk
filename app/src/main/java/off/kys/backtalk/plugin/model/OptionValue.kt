package off.kys.backtalk.plugin.model

/**
 * An answer to a [PluginOption]. Three shapes, because that is all `config` has to hand back: the answer
 * to a choice is the value the plugin declared for it, so it arrives as text, and a number stays a number
 * rather than becoming a string a script has to convert.
 */
sealed interface OptionValue {
    data class Flag(val value: Boolean) : OptionValue
    data class Number(val value: Double) : OptionValue
    data class Text(val value: String) : OptionValue
}
