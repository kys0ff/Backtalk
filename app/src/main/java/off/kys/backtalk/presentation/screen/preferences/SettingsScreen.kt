package off.kys.backtalk.presentation.screen.preferences

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import off.kys.backtalk.presentation.activity.MainActivity
import off.kys.backtalk.presentation.screen.changelog.ChangelogScreen
import off.kys.backtalk.presentation.screen.license.LicenseScreen
import off.kys.backtalk.presentation.screen.onboarding.OnboardingScreen
import off.kys.backtalk.presentation.screen.preferences.components.SettingsScreenContent
import off.kys.backtalk.presentation.screen.plugins.PluginsScreen
import off.kys.backtalk.R
import off.kys.backtalk.presentation.screen.sync.SyncScreen
import off.kys.backtalk.presentation.state.preferences.SettingsUiState
import off.kys.backtalk.presentation.viewmodel.SettingsViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * The settings screen of the application.
 */
class SettingsScreen : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val viewModel = koinViewModel<SettingsViewModel>()
        val state by viewModel.state.collectAsState(SettingsUiState())
        val navigator = LocalNavigator.currentOrThrow
        val mainActivity = LocalActivity.current as? MainActivity

        SettingsScreenContent(
            state = state,
            onEvent = viewModel::onEvent,
            onNavigateBack = { navigator.pop() },
            onSyncClicked = { navigator += SyncScreen() },
            onPluginsClicked = { navigator += PluginsScreen() },
            onChangelogClick = { navigator += ChangelogScreen() },
            onSeeOnboarding = { navigator.replaceAll(OnboardingScreen()) },
            onLicenseClicked = { navigator += LicenseScreen() },
            onSimulateCrashClicked = { throw Exception(mainActivity?.getString(R.string.settings_simulate_crash_sample_message)) },
            onCheckUpdates = { mainActivity?.checkForUpdates() }
        )
    }
}
