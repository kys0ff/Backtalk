package off.kys.backtalk.presentation.screen.plugins.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import off.kys.backtalk.R
import off.kys.backtalk.presentation.components.HintTooltip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginsTopAppBar(
    scrollBehavior: TopAppBarScrollBehavior,
    isBusy: Boolean,
    onNavigateBack: () -> Unit,
    onImportClick: () -> Unit
) {
    LargeTopAppBar(
        navigationIcon = {
            HintTooltip(stringResource(R.string.common_navigate_up)) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        painter = painterResource(R.drawable.round_arrow_back_24),
                        contentDescription = stringResource(R.string.common_navigate_up)
                    )
                }
            }
        },
        title = { Text(text = stringResource(R.string.settings_plugins)) },
        actions = {
            HintTooltip(stringResource(R.string.plugin_import)) {
                IconButton(onClick = onImportClick, enabled = !isBusy) {
                    if (isBusy) {
                        Icon(
                            painter = painterResource(R.drawable.round_refresh_24),
                            contentDescription = stringResource(R.string.common_please_wait)
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.round_file_upload_24),
                            contentDescription = stringResource(R.string.plugin_import)
                        )
                    }
                }
            }
        },
        scrollBehavior = scrollBehavior
    )
}
