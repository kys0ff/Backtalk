package off.kys.backtalk.presentation.screen.plugins

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import off.kys.backtalk.R
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.screen.plugins.components.PluginOptionsList
import off.kys.backtalk.presentation.screen.viewmode.components.documentString
import off.kys.backtalk.presentation.viewmodel.PluginOptionsViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The options one plugin asked for, answered one at a time.
 *
 * @param pluginId which plugin's declaration to show.
 */
class PluginOptionsScreen(private val pluginId: String) : Screen {

    // The trailing separator is the same guard [viewModeKey] needs: Voyager disposes saved state by
    // prefix, and this key must never match a screen opened from it. Plugin ids hold no `#`.
    override val key: String = "plugin-options/$pluginId#"

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val limits = koinInject<ApiLimits>()
        val viewModel = koinViewModel<PluginOptionsViewModel>(parameters = { parametersOf(pluginId) })
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = documentString(state.title, emptyMap())
                                ?: stringResource(R.string.plugin_options),
                            maxLines = 1
                        )
                    },
                    navigationIcon = {
                        HintTooltip(stringResource(R.string.common_back)) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_arrow_back_24),
                                    contentDescription = stringResource(R.string.common_back)
                                )
                            }
                        }
                    },
                    actions = {
                        HintTooltip(stringResource(R.string.plugin_options_reset)) {
                            IconButton(
                                onClick = viewModel::onReset,
                                enabled = state.isOverridden
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.round_autorenew_24),
                                    contentDescription = stringResource(R.string.plugin_options_reset)
                                )
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior
                )
            }
        ) { padding ->
            PluginOptionsList(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                state = state,
                limits = limits,
                onValueChange = viewModel::onValueChange
            )
        }
    }
}
