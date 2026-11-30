package off.kys.backtalk.plugin.model

/** A plugin as the app sees it: what it declares, whether it loaded, and whether the user wants it. */
data class PluginEntry(
    val id: String,
    val source: PluginSource,
    val manifest: PluginManifest?,
    val error: PluginError?,
    val enabled: Boolean
) {
    val title: Text?
        get() = manifest?.title

    /**
     * The vector the package ships for itself, or nothing when it declared none — the app's own glyph then
     * stands in, which is the app drawing its list rather than a plugin naming one of the app's drawables.
     */
    val icon: IconRef?
        get() = manifest?.icon

    val isEnabledByDefault: Boolean
        get() = manifest?.enabledByDefault ?: false

    val version: Int
        get() = manifest?.apiVersion ?: 0
}
