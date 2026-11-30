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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import off.kys.backtalk.R
import off.kys.backtalk.presentation.components.status_scaffold.LocalStatusController
import off.kys.backtalk.presentation.components.status_scaffold.ScaffoldStatus
import off.kys.backtalk.presentation.components.status_scaffold.StatusAction
import off.kys.backtalk.presentation.components.status_scaffold.StatusMessage
import off.kys.backtalk.presentation.components.status_scaffold.error
import off.kys.backtalk.presentation.components.status_scaffold.info
import off.kys.backtalk.presentation.screen.plugins.components.PluginRemoveDialog
import off.kys.backtalk.presentation.screen.plugins.components.PluginsList
import off.kys.backtalk.presentation.screen.plugins.components.PluginsTopAppBar
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentError
import off.kys.backtalk.presentation.state.plugins.ImportNotice
import off.kys.backtalk.presentation.state.plugins.UninstallNotice
import off.kys.backtalk.presentation.viewmodel.PluginsViewModel
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.ui.res.stringResource

/**
 * Which view modes the user wants, in which order, plus the way to bring a hand-written one in.
 *
 * Everything here is a name and a preference: no plugin code is compiled until a mode is imported or
 * opened from the chat menu. Importing is the one action that can take a visible moment — a package is
 * unpacked, run in the sandbox, and only then filed away — so the screen names the file it is checking
 * while it waits, and says which rule a refusal broke. Removing one asks first, because what goes is the
 * copy the app runs rather than the file the user imported it from.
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
        var removalId by rememberSaveable { mutableStateOf<String?>(null) }

        val importLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            uri?.let(viewModel::onImport)
        }

        LaunchedEffect(state.importName) {
            val name = state.importName ?: return@LaunchedEffect
            statusController.show(
                status = ScaffoldStatus.Loading,
                message = StatusMessage.Res(R.string.plugin_import_progress, listOf(name)),
                autoDismissMillis = null
            )
        }

        // Resolved while composing, because a refusal names the rule the package broke with words the app
        // already carries, plus the reason the script gave — a resource id alone would have to drop one.
        val notice = state.notice
        val retryLabel = stringResource(R.string.plugin_import_retry)
        val noticeMessage: String? = when (notice) {
            null -> null

            is ImportNotice.Imported -> stringResource(
                if (notice.replaced) R.string.plugin_import_updated else R.string.plugin_import_success
            )

            is ImportNotice.Rejected -> {
                val details = DocumentError.of(notice.error)
                val reason = details.reason?.takeIf(String::isNotBlank)
                val label = stringResource(details.labelRes)
                if (reason == null) label
                else stringResource(R.string.plugin_error_with_reason, label, reason)
            }

            ImportNotice.TooLarge -> stringResource(R.string.plugin_import_too_large)

            ImportNotice.Unreadable -> stringResource(R.string.plugin_import_unreadable)

            ImportNotice.Unwritable -> stringResource(R.string.plugin_import_failed)
        }

        LaunchedEffect(notice) {
            val message = noticeMessage ?: return@LaunchedEffect
            if (notice is ImportNotice.Imported) {
                statusController.info(StatusMessage.Text(message))
            } else {
                // Retrying means picking the file again: a refusal wrote nothing, so the package the user
                // already had is still in place and worth re-checking once they fix it.
                statusController.error(
                    StatusMessage.Text(message),
                    action = StatusAction(retryLabel) { importLauncher.launch(ACCEPTED_TYPES) }
                )
            }
            viewModel.onNoticeShown()
        }

        val uninstallNotice = state.uninstallNotice
        val uninstallMessage = when (uninstallNotice) {
            null -> null

            UninstallNotice.Removed -> stringResource(R.string.plugin_removed)

            // The directory stayed, so the mode is still in the menu and nothing has been lost.
            UninstallNotice.Failed -> stringResource(R.string.plugin_remove_failed)
        }

        LaunchedEffect(uninstallNotice) {
            val message = uninstallMessage ?: return@LaunchedEffect
            if (uninstallNotice is UninstallNotice.Removed) statusController.info(StatusMessage.Text(message))
            else statusController.error(StatusMessage.Text(message))
            viewModel.onUninstallNoticeShown()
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
                onOptions = { pluginId -> navigator.push(PluginOptionsScreen(pluginId)) },
                onRemove = { pluginId -> removalId = pluginId }
            )

            // Kept by id, so the dialog follows the entry it names: a list refresh that drops the package
            // for any other reason takes the question about it away too.
            state.entries.firstOrNull { it.id == removalId }?.let { entry ->
                PluginRemoveDialog(
                    entry = entry,
                    onConfirm = {
                        removalId = null
                        viewModel.onUninstall(entry.id)
                    },
                    onDismiss = { removalId = null }
                )
            }
        }
    }

    private companion object {
        /** A Lua file has no registered mime type, so the picker has to accept anything. */
        val ACCEPTED_TYPES = arrayOf("*/*")
    }
}
