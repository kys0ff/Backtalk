package com.iremindme.app.presentation.screen.preferences

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.iremindme.app.R
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.presentation.activity.MainActivity
import com.iremindme.app.presentation.screen.preferences.components.SettingsCategoryKey
import com.iremindme.app.presentation.screen.preferences.components.SettingsHubContent
import com.iremindme.app.presentation.screen.preferences.components.SettingsScreenContent
import com.iremindme.app.presentation.state.preferences.SettingsUiState
import com.iremindme.app.presentation.viewmodel.SettingsViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The settings screen of the application.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    showBackButton: Boolean = true,
    onNavigateBack: () -> Unit = {},
    onChangelogClick: () -> Unit = {},
    onSeeOnboarding: () -> Unit = {},
    onLicenseClicked: () -> Unit = {},
    onPrivacyPolicyClicked: () -> Unit = {},
    onTermsOfUseClicked: () -> Unit = {},
    onSecurityRecoveryClicked: () -> Unit = {},
    onMessagesHubClicked: () -> Unit = {},
    onCrashLogHistoryClicked: () -> Unit = {},
    categoryKey: SettingsCategoryKey? = null,
    useHubMode: Boolean = false,
    onOpenCategory: (SettingsCategoryKey) -> Unit = {},
    onOpenPastItems: (() -> Unit)? = null,
    onOpenUpcomingApps: (() -> Unit)? = null,
    onOpenGoogleSync: (() -> Unit)? = null,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState(SettingsUiState())
    val mainActivity = LocalActivity.current as? MainActivity
    val preferences: AppPreferences = koinInject()

    if (useHubMode && categoryKey == null) {
        SettingsHubContent(
            state = state,
            onOpenCategory = onOpenCategory,
            onNavigateBack = onNavigateBack,
            showBackButton = showBackButton,
            onOpenPastItems = onOpenPastItems,
            onOpenUpcomingApps = onOpenUpcomingApps,
            onOpenGoogleSync = onOpenGoogleSync,
            preferences = preferences
        )
        return
    }

    SettingsScreenContent(
        state = state,
        onEvent = viewModel::onEvent,
        onNavigateBack = onNavigateBack,
        onChangelogClick = onChangelogClick,
        onSeeOnboarding = onSeeOnboarding,
        onLicenseClicked = onLicenseClicked,
        onPrivacyPolicyClicked = onPrivacyPolicyClicked,
        onTermsOfUseClicked = onTermsOfUseClicked,
        onSecurityRecoveryClicked = onSecurityRecoveryClicked,
        onMessagesHubClicked = onMessagesHubClicked,
        onCrashLogHistoryClicked = onCrashLogHistoryClicked,
        onSimulateCrashClicked = { throw Exception(mainActivity?.getString(R.string.settings_simulate_crash_sample_message)) },
        onCheckUpdates = { mainActivity?.checkForUpdates() },
        showBackButton = showBackButton,
        categoryKey = categoryKey
    )
}
