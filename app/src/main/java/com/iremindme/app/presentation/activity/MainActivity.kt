package com.iremindme.app.presentation.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iremindme.app.R
import com.iremindme.app.common.lock.AppLockManager
import com.iremindme.app.common.lock.BiometricResult
import com.iremindme.app.common.lock.LocalAppLockManager
import com.iremindme.app.common.lock.LocalBiometricManager
import com.iremindme.app.common.lock.setBiometricContent
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.share.ShareIntentParser
import com.iremindme.app.presentation.activity.components.AppLifecycleHandler
import com.iremindme.app.presentation.activity.components.MainView
import com.iremindme.app.presentation.event.MainUiEvent
import com.iremindme.app.presentation.screen.bug.CrashData
import com.iremindme.app.presentation.viewmodel.MainViewModel
import com.iremindme.app.presentation.viewmodel.MessagesViewModel
import com.iremindme.app.presentation.viewmodel.ShareCaptureViewModel
import com.iremindme.app.util.emptyString
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : AppCompatActivity() {

    private val viewModel by viewModel<MainViewModel>()
    private val messagesViewModel by viewModel<MessagesViewModel>()
    private val shareCaptureViewModel by viewModel<ShareCaptureViewModel>()
    private val shareIntentParser by inject<ShareIntentParser>()

    private var isAuthChecked by mutableStateOf(false)
    private var isAuthenticated by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val preferences = viewModel.preferences

        isAuthenticated = !preferences.lockEnabled
        isAuthChecked = !preferences.lockEnabled

        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        splashScreen.setKeepOnScreenCondition {
            !isAuthChecked || (isAuthenticated && messagesViewModel.uiState.value.isLoading)
        }

        enableEdgeToEdge()

        setBiometricContent {
            isAuthenticated = !preferences.lockEnabled || isAuthChecked

            val biometricManager = LocalBiometricManager.current
            val appLockManager = LocalAppLockManager.current

            val unlockedKeys by appLockManager.unlockedKeys.collectAsState()
            val lifecycleOwner = LocalLifecycleOwner.current
            val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()

            val isCurrentlyUnlocked =
                !preferences.lockEnabled || appLockManager.isUnlocked(AppLockManager.Keys.MAIN)

            var isAuthenticating by remember { mutableStateOf(false) }

            val authenticate = remember(biometricManager, appLockManager) {
                {
                    if (!isAuthenticating) {
                        isAuthenticating = true
                        biometricManager.authenticate(
                            titleRes = R.string.auth_title,
                            subtitleRes = R.string.auth_subtitle,
                        ) { result ->
                            isAuthenticating = false
                            isAuthChecked = true
                            if (result is BiometricResult.Success) {
                                appLockManager.setUnlocked(AppLockManager.Keys.MAIN)
                            }
                        }
                    }
                }
            }

            LaunchedEffect(isCurrentlyUnlocked, unlockedKeys) {
                isAuthenticated = isCurrentlyUnlocked
                if (!preferences.lockEnabled || isCurrentlyUnlocked) {
                    isAuthChecked = true
                }
            }

            LaunchedEffect(isCurrentlyUnlocked, lifecycleState) {
                if (lifecycleState == Lifecycle.State.RESUMED) {
                    isAuthenticating = false
                }
                if (preferences.lockEnabled && !isCurrentlyUnlocked && lifecycleState.isAtLeast(
                        Lifecycle.State.RESUMED
                    )
                ) {
                    authenticate()
                }
            }

            AppLifecycleHandler(
                prefs = preferences,
                window = window
            )

            MainView(
                viewModel = viewModel,
                isAuthenticated = isCurrentlyUnlocked,
                onRetryAuthentication = authenticate,
                crashData = intent.takeIf { it.hasExtra("EXTRA_CRASH_NAME") }?.let {
                    CrashData(
                        exceptionName = it.getStringExtra("EXTRA_CRASH_NAME") ?: "Unknown",
                        message = it.getStringExtra("EXTRA_CRASH_MESSAGE"),
                        stackTrace = it.getStringExtra("EXTRA_CRASH_STACKTRACE") ?: emptyString(),
                        threadName = it.getStringExtra("EXTRA_CRASH_THREAD") ?: "main"
                    )
                }
            )
        }
    }

    fun checkForUpdates() {
        viewModel.onEvent(MainUiEvent.CheckUpdate(isManual = true))
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        val navAction = intent.getStringExtra(ShareCaptureViewModel.EXTRA_NAV_ACTION)
        if (!navAction.isNullOrBlank()) {
            shareCaptureViewModel.onNavActionReceived(navAction)
            intent.removeExtra(ShareCaptureViewModel.EXTRA_NAV_ACTION)
        }

        val navSpaceId = intent.getStringExtra(AlarmScheduler.EXTRA_NAV_SPACE_ID)
        if (!navSpaceId.isNullOrBlank()) {
            val navItemId = intent.getStringExtra(AlarmScheduler.EXTRA_NAV_ITEM_ID)
            shareCaptureViewModel.onDeepLinkReceived(
                spaceId = navSpaceId,
                itemId = navItemId
            )
            intent.removeExtra(AlarmScheduler.EXTRA_NAV_SPACE_ID)
            intent.removeExtra(AlarmScheduler.EXTRA_NAV_ITEM_ID)
        }

        val sharePayload = shareIntentParser.parse(intent)
        if (sharePayload != null) {
            shareCaptureViewModel.onShareIntentReceived(sharePayload)
            intent.action = null
        }
    }
}