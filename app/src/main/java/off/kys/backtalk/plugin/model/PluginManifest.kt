package off.kys.backtalk.plugin.model

/** Menu entry harvested from a plugin's `meta` table without running any of its code. */
data class PluginManifest(
    val id: String,
    val title: Text,
    val icon: String,
    val order: Int,
    val enabledByDefault: Boolean,
    val apiVersion: Int,
    val description: Text?,
    val options: List<PluginOption> = emptyList()
)
