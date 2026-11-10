package off.kys.backtalk.plugin.model

/**
 * The resolved answers for exactly one plugin: one value per declared option, in declaration order, with
 * the plugin's own default wherever the user has not answered or a stored answer turned out unusable.
 *
 * This is the only shape of settings a plugin ever sees, and it names the plugin it belongs to so a caller
 * cannot mix two plugins' answers by accident.
 */
data class PluginSettings(
    val pluginId: String,
    val values: Map<String, OptionValue>
) {
    operator fun get(key: String): OptionValue? = values[key]

    companion object {
        /** A plugin that declared nothing, which is also what a build gets when nothing is bound to it. */
        fun empty(pluginId: String) = PluginSettings(pluginId, emptyMap())

        /** One entry per declared option in declaration order: the answer if there is one, else the default. */
        fun of(manifest: PluginManifest, answers: Map<String, OptionValue> = emptyMap()) = PluginSettings(
            pluginId = manifest.id,
            values = manifest.options.associate { option -> option.key to (answers[option.key] ?: option.defaultValue()) }
        )
    }
}
