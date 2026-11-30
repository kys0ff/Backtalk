package off.kys.backtalk.presentation.screen.viewmode.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.core.os.ConfigurationCompat
import coil.compose.rememberAsyncImagePainter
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
 * Resolution of plugin values against what the app already owns: the user's locale, the configured date
 * formats and the package's own files. A plugin writes its words and ships its art; it never names
 * anything in the app's resources.
 */

/** The text to copy or share for a message: the edit if there is one, exactly like the chat screen. */
internal fun copyTextOf(message: MessageEntity?): String =
    message?.let { it.editedText ?: it.text }.orEmpty()

/**
 * A plugin label, rendered. A mismatched format call falls back to the unformatted string, because the
 * arguments came from a plugin.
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
 * The painter a plugin's icon name points at: a vector the package ships itself, read through Coil, while
 * the caller keeps the tint — a plugin names art, it never colours it. A name the package never shipped,
 * or an action that asked for no art at all, draws [fallback].
 */
@Composable
internal fun documentPainter(icon: IconRef?, pluginId: String, fallback: Int): Painter =
    if (icon == null) painterResource(fallback)
    else pluginPainter(PluginAsset(pluginId, icon.name), fallback)

@Composable
private fun pluginPainter(asset: PluginAsset, fallback: Int): Painter {
    val context = LocalContext.current
    val sources = koinInject<PluginSourceReader>()
    val version = sources.assetVersion(asset.pluginId)
    val request = remember(asset, version, context) {
        pluginAssetRequest(context, asset, version)
            .crossfade(false)
            // The host's glyph travels inside the request as the picture to show while it runs and the one
            // to keep when there is nothing to read. It cannot be chosen beside the painter instead: an
            // async painter only learns the box it is drawn into once it is placed in one, and its request
            // waits for that box before it reads a byte — so holding the fallback up until the load had
            // finished asked the art to arrive before there was anywhere for it to be drawn, and no package
            // ever drew its own.
            .placeholder(fallback)
            .error(fallback)
            .build()
    }
    return rememberAsyncImagePainter(request)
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
