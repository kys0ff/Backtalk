package off.kys.backtalk.presentation.screen.viewmode.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.ConfigurationCompat
import off.kys.backtalk.R
import off.kys.backtalk.common.lock.LocalDateFormatter
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.util.DateFormatter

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
            is TextArg.Timestamp -> timestampOf(messages[arg.sourceId], arg.style, formatter)
        }
    }

    return when (val ref = text.ref) {
        is TextRef.Res -> resourceString(context, ref.key, args)
        is TextRef.Literal -> formatLiteral(ref.value, args)
        is TextRef.Localized -> formatLiteral(localizedString(context, ref), args)
    }
}

private fun timestampOf(message: MessageEntity?, style: DateStyle, formatter: DateFormatter): String =
    message?.let {
        when (style) {
            DateStyle.THREAD_DATE -> formatter.formatThreadDate(it.timestamp)
            DateStyle.MESSAGE_TIME -> formatter.formatMessageTime(it.timestamp)
            DateStyle.DATE_TIME -> formatter.formatDateTime(it.timestamp)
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

/** A plugin icon name, or [fallback] when the app has no drawable with that name. */
@Composable
internal fun documentIcon(name: String?, fallback: Int): Int {
    val context = LocalContext.current
    val key = name ?: return fallback
    return remember(key) {
        context.resources.getIdentifier(key, "drawable", context.packageName).takeIf { it != 0 } ?: fallback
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
                is PluginError.CompileFailed -> R.string.plugin_error_compile
                is PluginError.ScriptFailed -> R.string.plugin_error_script
                is PluginError.OutOfBudget -> R.string.plugin_error_budget
                is PluginError.InvalidDocument -> R.string.plugin_error_document
                is PluginError.TooLarge -> R.string.plugin_error_too_large
            },
            reason = when (error) {
                is PluginError.InvalidManifest -> error.reason
                is PluginError.CompileFailed -> error.reason
                is PluginError.ScriptFailed -> error.reason
                is PluginError.InvalidDocument -> error.reason
                else -> null
            }
        )
    }
}
