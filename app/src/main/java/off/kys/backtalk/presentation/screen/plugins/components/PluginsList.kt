package off.kys.backtalk.presentation.screen.plugins.components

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
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.plugin.model.PluginEntry
import off.kys.backtalk.presentation.screen.preferences.components.SettingsIcon
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentError
import off.kys.backtalk.presentation.screen.viewmode.components.documentIcon
import off.kys.backtalk.presentation.screen.viewmode.components.documentString
import off.kys.backtalk.presentation.state.plugins.PluginsUiState

@Composable
fun PluginsList(
    padding: PaddingValues,
    state: PluginsUiState,
    onToggle: (pluginId: String, enabled: Boolean) -> Unit,
    onMove: (pluginId: String, upwards: Boolean) -> Unit,
    onOptions: (String) -> Unit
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
                    onOptions = { onOptions(entry.id) }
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
    onOptions: () -> Unit
) {
    // A plugin that declares nothing has nothing to configure, so it gets no way into an empty screen.
    val hasOptions = entry.manifest?.options?.isNotEmpty() == true
    ListItem(
        modifier = Modifier.toggleable(
            value = entry.enabled,
            onValueChange = onToggle,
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
            // A plugin whose meta could not be harvested stays listed, and says why it is missing
            // from the menu instead of silently disappearing.
            Text(
                text = entry.error
                    ?.let { stringResource(DocumentError.of(it).labelRes) }
                    ?: stringResource(
                        if (entry.isBundled) R.string.plugin_source_bundled
                        else R.string.plugin_source_installed
                    ),
                color = if (entry.error != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingContent = {
            SettingsIcon(painter = painterResource(documentIcon(entry.icon, R.drawable.round_thread_24px)))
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
