package off.kys.backtalk.presentation.screen.viewmode.components

import android.content.Context
import coil.Coil
import coil.size.Size
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import off.kys.backtalk.plugin.registry.PluginSourceReader
import kotlin.math.roundToInt

/**
 * Reads a document's glyphs into the image cache before any row draws them.
 *
 * A package's vectors are files like any other, so the first row that names one shows the host's own
 * placeholder while the bytes are read and drawn. That is a beat of the wrong picture on every view mode
 * opened, and it is only a beat because warming happens while the screen is still making the mode ready —
 * the one moment a short wait costs nothing the reader can see.
 *
 * Every name is read at the biggest box a glyph is ever drawn into, which is the container of a
 * `prominent` icon node: a cached picture serves any smaller box, while one read too small is refused and
 * decoded again. The key is the package's own file name, so the size only decides how sharp the copy on
 * screen is, never which picture it is.
 */
class PluginGlyphWarmer(private val context: Context, private val sources: PluginSourceReader) {

    /** Reads [names] for [pluginId] together, and suspends until each one is either cached or missing. */
    suspend fun warm(pluginId: String, names: Set<String>) {
        if (names.isEmpty()) return
        val version = sources.assetVersion(pluginId)
        val loader = Coil.imageLoader(context)
        val box = (MAX_GLYPH_BOX_DP * context.resources.displayMetrics.density).roundToInt()
        coroutineScope {
            names.forEach { name ->
                launch {
                    // No target and nothing to show: a warm asks for the picture only so that it is there a
                    // moment later. A name the package never shipped ends here, in a cache miss.
                    loader.execute(
                        pluginAssetRequest(context, PluginAsset(pluginId, name), version)
                            .size(Size(box, box))
                            .build()
                    )
                }
            }
        }
    }

    private companion object {
        /** `containerOf(SizeToken.PROMINENT)`, the widest edge any plugin glyph is drawn into. */
        const val MAX_GLYPH_BOX_DP = 48f
    }
}
