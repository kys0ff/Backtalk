package off.kys.backtalk.presentation.screen.viewmode.components

import android.content.Context
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.Options
import okio.Buffer
import off.kys.backtalk.plugin.registry.PluginSourceReader

/**
 * One vector a plugin's own package ships, named the way the plugin names it: the package it came from
 * plus the file inside that package's `assets/`. Nothing else can be reached through this — a path, a URL
 * or another plugin's id never appear here, because the grammar only ever produces a validated file name.
 */
data class PluginAsset(val pluginId: String, val name: String) {

    /**
     * What Coil remembers this drawing under. The package version is part of the key, so replacing a
     * package cannot leave the old picture of a file name on screen; one key per file means a glyph
     * repeated down a long list is decoded once and shared by every row that draws it.
     */
    fun cacheKey(version: Int): String = "plugin-asset://$pluginId/$name@$version"
}

/**
 * Hands a package's own SVG bytes to Coil's `SvgDecoder`.
 *
 * Reading is [PluginSourceReader]'s job, so the same caps that guard a module guard a vector: an asset
 * that is absent, empty or larger than [off.kys.backtalk.plugin.registry.PackageLimits.MAX_ASSET_BYTES]
 * simply does not fetch, and the caller draws its fallback.
 */
class PluginAssetFetcher(
    private val asset: PluginAsset,
    private val options: Options,
    private val sources: PluginSourceReader
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val packageSource = sources.sources().firstOrNull { it.pluginId == asset.pluginId } ?: return null
        val bytes = sources.readAsset(packageSource, asset.name) ?: return null
        return SourceResult(
            source = ImageSource(Buffer().write(bytes), options.context),
            mimeType = SVG_MIME_TYPE,
            dataSource = DataSource.DISK
        )
    }

    class Factory(private val sources: PluginSourceReader) : Fetcher.Factory<PluginAsset> {

        override fun create(data: PluginAsset, options: Options, imageLoader: ImageLoader): Fetcher =
            PluginAssetFetcher(data, options, sources)
    }

    private companion object {
        const val SVG_MIME_TYPE = "image/svg+xml"
    }
}

/**
 * The start of every request for one package's glyph, so that what draws a vector and what reads it in
 * advance cannot disagree about where it is cached. The bytes already live in the package's own directory,
 * so a second copy in Coil's disk cache would only be a second thing to keep.
 */
internal fun pluginAssetRequest(context: Context, asset: PluginAsset, version: Int): ImageRequest.Builder =
    ImageRequest.Builder(context)
        .data(asset)
        .memoryCacheKey(asset.cacheKey(version))
        .diskCachePolicy(CachePolicy.DISABLED)
