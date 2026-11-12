package off.kys.backtalk.presentation.screen.viewmode.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.core.os.ConfigurationCompat
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import off.kys.backtalk.R
import off.kys.backtalk.common.lock.LocalDateFormatter
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.registry.PluginSourceReader
import off.kys.backtalk.util.DateFormatter
import org.koin.compose.koinInject

/**
 * Resolution of plugin values against what the app already owns: string resources, the user's locale,
 * the configured date formats and the app's own drawables. A plugin can name these, never define them.
 */

/** The text to copy or share for a message: the edit if there is one, exactly like the chat screen. */
internal fun copyTextOf(message: MessageEntity?): String =
    message?.let { it.editedText ?: it.text }.orEmpty()

/**
 * A plugin label, rendered. Resource references keep the app's own translations, and a mismatched
 * format call falls back to the unformatted string, because the arguments came from a plugin.
 */
@Composable
internal fun documentString(text: Text?, messages: Map<String, MessageEntity>): String? {
    if (text == null) return null
    val context = LocalContext.current
    val formatter = LocalDateFormatter.current
    val args = text.args.map { arg ->
        when (arg) {
            is TextArg.Literal -> arg.value
            is TextArg.Number -> arg.value
            is TextArg.Timestamp -> dateText(messages[arg.sourceId], arg.style, formatter)
        }
    }

    return when (val ref = text.ref) {
        is TextRef.Res -> resourceString(context, ref.key, args)
        is TextRef.Literal -> formatLiteral(ref.value, args)
        is TextRef.Localized -> formatLiteral(localizedString(context, ref), args)
    }
}

/**
 * A message's timestamp in one of the user's configured formats. Both a `date` node and a timestamp
 * inside a label come through here, so a heading that names a day and the row under it can never disagree.
 */
@Composable
internal fun dateText(sourceId: String, style: DateStyle, messages: Map<String, MessageEntity>): String =
    dateText(messages[sourceId], style, LocalDateFormatter.current)

private fun dateText(message: MessageEntity?, style: DateStyle, formatter: DateFormatter): String =
    message?.let {
        when (style) {
            DateStyle.DATE -> formatter.formatDate(it.timestamp)
            DateStyle.TIME -> formatter.formatMessageTime(it.timestamp)
            DateStyle.FULL -> formatter.formatDateTime(it.timestamp)
        }
    }.orEmpty()

@Composable
private fun resourceString(context: Context, key: String, args: List<Any>): String {
    val id = remember(key) { context.resources.getIdentifier(key, "string", context.packageName) }
    if (id == 0) return key
    return remember(key, args) {
        runCatching {
            if (args.isEmpty()) context.getString(id) else context.getString(id, *args.toTypedArray())
        }.getOrElse { context.getString(id) }
    }
}

private fun formatLiteral(value: String, args: List<Any>): String =
    if (args.isEmpty()) value else runCatching { value.format(*args.toTypedArray()) }.getOrDefault(value)

@Composable
private fun localizedString(context: Context, ref: TextRef.Localized): String {
    val language = remember(context) {
        ConfigurationCompat.getLocales(context.resources.configuration)[0]?.language.orEmpty()
    }
    return ref.values[language] ?: ref.values["en"] ?: ref.values.values.firstOrNull().orEmpty()
}

/**
 * The painter a plugin's icon name points at. An app drawable comes from the app's own resources; a vector
 * the package ships itself comes through Coil, and either way the caller keeps the tint — a plugin names
 * art, it never colours it. A name that resolves to nothing, in either half, draws [fallback].
 */
@Composable
internal fun documentPainter(icon: IconRef?, pluginId: String, fallback: Int): Painter = when (icon) {
    is IconRef.App -> painterResource(documentIcon(icon.name, fallback))
    is IconRef.Plugin -> pluginPainter(PluginAsset(pluginId, icon.name), fallback)
    null -> painterResource(fallback)
}

@Composable
private fun pluginPainter(asset: PluginAsset, fallback: Int): Painter {
    val context = LocalContext.current
    val sources = koinInject<PluginSourceReader>()
    val version = sources.assetVersion(asset.pluginId)
    val request = remember(asset, version, context) {
        ImageRequest.Builder(context)
            .data(asset)
            .crossfade(false)
            .memoryCacheKey(asset.cacheKey(version))
            // The bytes are already a local file, so a second copy of them in Coil's disk cache would only
            // be a second thing to keep. The painter asks for the box it is drawn into, which is what keeps
            // a vector with a huge viewBox from being rendered at that size.
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
    val painter = rememberAsyncImagePainter(request)
    // Nothing is drawn until the bytes are, and a package that never shipped the file would leave a hole
    // in the row, so only a finished load replaces the glyph the host would have used.
    return if (painter.state is AsyncImagePainter.State.Success) painter else painterResource(fallback)
}

/** A plugin icon name, or [fallback] when the app has no drawable with that name. */
@Composable
private fun documentIcon(name: String, fallback: Int): Int {
    val context = LocalContext.current
    return remember(name) {
        context.resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 } ?: fallback
    }
}

/** Why a plugin failed, as a translated headline plus the raw reason the script produced. */
internal data class DocumentError(
    @StringRes val labelRes: Int,
    val reason: String?
) {
    companion object {
        fun of(error: PluginError): DocumentError = DocumentError(
            labelRes = when (error) {
                is PluginError.NotFound -> R.string.plugin_error_not_found
                is PluginError.Unreadable -> R.string.plugin_error_unreadable
                is PluginError.InvalidManifest -> R.string.plugin_error_manifest
                is PluginError.InvalidPackage -> R.string.plugin_error_package
                is PluginError.CompileFailed -> R.string.plugin_error_compile
                is PluginError.ScriptFailed -> R.string.plugin_error_script
                is PluginError.OutOfBudget -> R.string.plugin_error_budget
                is PluginError.InvalidDocument -> R.string.plugin_error_document
                is PluginError.TooLarge -> R.string.plugin_error_too_large
            },
            reason = when (error) {
                is PluginError.InvalidManifest -> error.reason
                is PluginError.InvalidPackage -> error.reason
                is PluginError.CompileFailed -> error.reason
                is PluginError.ScriptFailed -> error.reason
                is PluginError.InvalidDocument -> error.reason
                else -> null
            }
        )
    }
}
