package off.kys.backtalk.plugin.model

/** A plugin as the app sees it: what it declares, whether it loaded, and whether the user wants it. */
data class PluginEntry(
    val id: String,
    val source: PluginSource,
    val manifest: PluginManifest?,
    val error: PluginError?,
    val enabled: Boolean,
    val isBundled: Boolean
) {
    val title: Text?
        get() = manifest?.title

    val icon: IconRef
        get() = manifest?.icon ?: IconRef.App(PluginIcons.DEFAULT)

    val isEnabledByDefault: Boolean
        get() = manifest?.enabledByDefault ?: false

    val version: Int
        get() = manifest?.apiVersion ?: 0
}
