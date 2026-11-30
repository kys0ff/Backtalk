package off.kys.backtalk.presentation.screen.plugins.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import off.kys.backtalk.R
import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.presentation.screen.viewmode.components.documentString

/**
 * The step a removal cannot skip: what goes is a package the app runs, not the file the user imported it
 * from, and the dialog is where that difference is said out loud.
 */
@Composable
fun PluginRemoveDialog(
    entry: PluginEntry,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val name = documentString(entry.title, emptyMap()) ?: entry.id

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.round_delete_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(text = stringResource(R.string.plugin_remove_title)) },
        text = {
            Text(
                text = stringResource(R.string.plugin_remove_message, name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(text = stringResource(R.string.plugin_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
            }
        }
    )
}
