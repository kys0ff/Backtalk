package off.kys.backtalk.presentation.screen.plugins

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import off.kys.backtalk.R
import off.kys.backtalk.presentation.components.status_scaffold.LocalStatusController
import off.kys.backtalk.presentation.components.status_scaffold.StatusMessage
import off.kys.backtalk.presentation.components.status_scaffold.error
import off.kys.backtalk.presentation.components.status_scaffold.info
import off.kys.backtalk.presentation.screen.plugins.components.PluginsList
import off.kys.backtalk.presentation.screen.plugins.components.PluginsTopAppBar
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentError
import off.kys.backtalk.presentation.state.plugins.ImportNotice
import off.kys.backtalk.presentation.viewmodel.PluginsViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Which view modes the user wants, in which order, plus the way to bring a hand-written one in.
 *
 * Everything here is a name and a preference: no plugin code is compiled until a mode is imported or
 * opened from the chat menu.
 */
class PluginsScreen : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val viewModel = koinViewModel<PluginsViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val navigator = LocalNavigator.currentOrThrow
        val statusController = LocalStatusController.current
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

        val importLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            uri?.let(viewModel::onImport)
        }

        LaunchedEffect(state.notice) {
            state.notice?.let { notice ->
                when (notice) {
                    is ImportNotice.Imported -> statusController.info(
                        StatusMessage.Res(
                            if (notice.replacesBundled) R.string.plugin_import_replaced
                            else R.string.plugin_import_success
                        )
                    )

                    is ImportNotice.Rejected -> statusController.error(
                        StatusMessage.Res(DocumentError.of(notice.error).labelRes)
                    )

                    ImportNotice.TooLarge -> statusController.error(
                        StatusMessage.Res(R.string.plugin_import_too_large)
                    )

                    ImportNotice.Unreadable -> statusController.error(
                        StatusMessage.Res(R.string.plugin_import_unreadable)
                    )

                    ImportNotice.Unwritable -> statusController.error(
                        StatusMessage.Res(R.string.plugin_import_failed)
                    )
                }
                viewModel.onNoticeShown()
            }
        }

        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                PluginsTopAppBar(
                    scrollBehavior = scrollBehavior,
                    isBusy = state.isBusy,
                    onNavigateBack = { navigator.pop() },
                    onImportClick = { importLauncher.launch(ACCEPTED_TYPES) }
                )
            }
        ) { padding ->
            PluginsList(
                padding = padding,
                state = state,
                onToggle = viewModel::onToggle,
                onMove = viewModel::onMove,
                onOptions = { pluginId -> navigator.push(PluginOptionsScreen(pluginId)) }
            )
        }
    }

    private companion object {
        /** A Lua file has no registered mime type, so the picker has to accept anything. */
        val ACCEPTED_TYPES = arrayOf("*/*")
    }
}
