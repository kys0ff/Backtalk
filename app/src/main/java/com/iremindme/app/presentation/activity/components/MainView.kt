package com.iremindme.app.presentation.activity.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.presentation.components.status_scaffold.GlobalStatusHost
import com.iremindme.app.presentation.event.MainUiEvent
import com.iremindme.app.presentation.navigation.AppNavHost
import com.iremindme.app.presentation.screen.bug.BugScreen
import com.iremindme.app.presentation.screen.bug.CrashData
import com.iremindme.app.presentation.screen.messages.LocalAudioPlayer
import com.iremindme.app.presentation.state.main.MainUiState
import com.iremindme.app.presentation.theme.IRemindMeTheme
import com.iremindme.app.presentation.viewmodel.MainViewModel
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.toast
import org.koin.compose.koinInject

@Composable
fun MainView(
    viewModel: MainViewModel,
    isAuthenticated: Boolean,
    onRetryAuthentication: () -> Unit = {},
    crashData: CrashData? = null
) {
    val context = LocalContext.current
    val updateState by viewModel.mainUiState.collectAsStateWithLifecycle()
    val isDarkTheme = viewModel.preferences.themeMode.isDark(isSystemInDarkTheme())
    val dynamicColor = viewModel.preferences.dynamicColorEnabled
    val amoledMode = viewModel.preferences.amoledMode
    val audioPlayer = koinInject<AudioPlayer>()

    LaunchedEffect(updateState) {
        if (updateState is MainUiState.UpToDate) {
            context.toast(R.string.settings_up_to_date)
            viewModel.onEvent(MainUiEvent.DismissDialog)
        }
    }

    IRemindMeTheme(
        darkTheme = isDarkTheme,
        dynamicColor = dynamicColor,
        amoledMode = amoledMode,
        hapticsEnabled = viewModel.preferences.hapticFeedbackEnabled
    ) {
        CompositionLocalProvider(LocalAudioPlayer provides audioPlayer) {
            GlobalStatusHost {
                if (crashData != null) {
                    BugScreen(
                        exceptionName = crashData.exceptionName,
                        message = crashData.message,
                        stackTrace = crashData.stackTrace,
                        threadName = crashData.threadName
                    )
                } else {
                    Crossfade(targetState = isAuthenticated, label = "LoginState") { loggedIn ->
                        if (loggedIn) {
                            AppNavHost(isFirstLaunch = viewModel.preferences.firstLaunch)
                        } else {
                            LockView(onRetryAuthentication = onRetryAuthentication)
                        }
                    }
                }

                if (!viewModel.preferences.firstLaunch) {
                    (updateState as? MainUiState.UpdateAvailable)?.let { state ->
                        val url = state.result.downloadUrls.firstOrNull()?.browserDownloadUrl
                            ?: return@let
                        AppUpdateDialog(
                            updateResult = state.result,
                            onDismissRequest = { viewModel.onEvent(MainUiEvent.DismissDialog) },
                            onUpdateClick = { viewModel.onEvent(MainUiEvent.UpdateNow(url)) }
                        )
                    }
                }
            }
        }
    }
}
