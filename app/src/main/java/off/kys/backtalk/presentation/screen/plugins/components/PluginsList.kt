package off.kys.backtalk.presentation.screen.plugins.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.state.ToggleableState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.presentation.screen.preferences.components.SettingsIcon
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentError
import off.kys.backtalk.presentation.screen.viewmode.components.documentPainter
import off.kys.backtalk.presentation.screen.viewmode.components.documentString
import off.kys.backtalk.presentation.state.plugins.PluginsUiState

@Composable
fun PluginsList(
    padding: PaddingValues,
    state: PluginsUiState,
    onToggle: (pluginId: String, enabled: Boolean) -> Unit,
    onMove: (pluginId: String, upwards: Boolean) -> Unit,
    onOptions: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .padding(padding)
            .fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.plugin_settings_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }

        // The only way out of a row costs a press-and-hold, so the list says so where it describes itself.
        item {
            Text(
                text = stringResource(R.string.plugin_list_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        if (state.isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                }
            }
        } else {
            itemsIndexed(state.entries, key = { _, entry -> entry.id }) { index, entry ->
                PluginRow(
                    entry = entry,
                    canMoveUp = index > 0,
                    canMoveDown = index < state.entries.lastIndex,
                    onToggle = { enabled -> onToggle(entry.id, enabled) },
                    onMove = { upwards -> onMove(entry.id, upwards) },
                    onOptions = { onOptions(entry.id) },
                    onRemove = { onRemove(entry.id) }
                )
            }
        }
    }
}

@Composable
private fun PluginRow(
    entry: PluginEntry,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMove: (Boolean) -> Unit,
    onOptions: () -> Unit,
    onRemove: () -> Unit
) {
    // A press-and-hold reaches the removal, which is how a message row reaches its own secondary actions;
    // the row keeps publishing the switch state, so a screen reader still reads that out.
    val removeLabel = stringResource(R.string.plugin_remove)
    val enabledState = if (entry.enabled) ToggleableState.On else ToggleableState.Off
    // A plugin that declares nothing has nothing to configure, so it gets no way into an empty screen.
    val hasOptions = entry.manifest?.options?.isNotEmpty() == true
    ListItem(
        modifier = Modifier
            .semantics { toggleableState = enabledState }
            .combinedClickable(
                onClick = { onToggle(!entry.enabled) },
                onLongClick = onRemove,
                onLongClickLabel = removeLabel,
                role = Role.Switch
            ),
        headlineContent = {
            Text(
                text = documentString(entry.title, emptyMap()) ?: entry.id,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        },
        supportingContent = {
            // A plugin whose meta could not be harvested stays listed, and says why it is missing from the
            // menu instead of silently disappearing. An entry that loaded needs nothing under its own name:
            // every package on this list is one the user handed the app.
            entry.error?.let { error ->
                Text(
                    text = stringResource(DocumentError.of(error).labelRes),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        leadingContent = {
            SettingsIcon(painter = documentPainter(entry.icon, entry.id, R.drawable.round_thread_24px))
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hasOptions) {
                    IconButton(onClick = onOptions) {
                        Icon(
                            painter = painterResource(R.drawable.round_settings_24),
                            contentDescription = stringResource(R.string.plugin_options)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { onMove(true) }, enabled = canMoveUp) {
                        Icon(
                            painter = painterResource(R.drawable.round_keyboard_arrow_up_24),
                            contentDescription = stringResource(R.string.plugin_move_up)
                        )
                    }
                    IconButton(onClick = { onMove(false) }, enabled = canMoveDown) {
                        Icon(
                            painter = painterResource(R.drawable.round_keyboard_arrow_down_24),
                            contentDescription = stringResource(R.string.plugin_move_down)
                        )
                    }
                }
                Switch(
                    checked = entry.enabled,
                    onCheckedChange = null,
                    thumbContent = {
                        Icon(
                            painter = painterResource(
                                if (entry.enabled) R.drawable.round_check_24 else R.drawable.round_close_24
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}
