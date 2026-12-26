package com.iremindme.app.presentation.navigation

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import com.iremindme.app.presentation.components.expressive.FloatingExpressiveNavBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.LocalReducedMotion
import com.iremindme.app.presentation.theme.MotionTokens
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.iremindme.app.presentation.screen.camera.CameraCaptureScreen
import com.iremindme.app.presentation.screen.compatibility.UpcomingAppsScreen
import com.iremindme.app.presentation.screen.bug.CrashLogHistoryScreen
import com.iremindme.app.presentation.screen.changelog.ChangelogScreen
import com.iremindme.app.presentation.screen.editor.NoteEditorScreen
import com.iremindme.app.presentation.screen.legal.LegalDocumentScreen
import com.iremindme.app.presentation.screen.library.LibraryScreen
import com.iremindme.app.presentation.screen.messageshub.MessagesHubScreen
import com.iremindme.app.presentation.screen.past.PastItemsScreen
import com.iremindme.app.presentation.screen.payments.PaymentsScreen
import com.iremindme.app.presentation.screen.security.GoogleSyncScreen
import com.iremindme.app.presentation.screen.security.RecoveryAndDriveScreen
import com.iremindme.app.presentation.screen.license.LicenseScreen
import com.iremindme.app.presentation.screen.onboarding.OnboardingScreen
import com.iremindme.app.presentation.screen.preferences.SettingsScreen
import com.iremindme.app.presentation.screen.preview.ImagePreviewScreen
import com.iremindme.app.presentation.screen.review.ReviewScreen
import com.iremindme.app.presentation.screen.share.ShareCaptureBottomSheet
import com.iremindme.app.presentation.screen.spaces.AdaptiveSpacesDestination
import com.iremindme.app.presentation.screen.statistics.StatisticsScreen
import com.iremindme.app.presentation.screen.timeline.SpaceTimelineScreen
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.viewmodel.ShareCaptureViewModel
import org.koin.compose.viewmodel.koinViewModel

private const val CAPTURED_IMAGE_URI_KEY = "captured_image_uri"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppNavHost(
    isFirstLaunch: Boolean,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    shareCaptureViewModel: ShareCaptureViewModel = koinViewModel(
        viewModelStoreOwner = (LocalActivity.current as? ViewModelStoreOwner)
            ?: checkNotNull(LocalViewModelStoreOwner.current)
    ),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelRoute = TopLevelDestination.entries.any { destination ->
        currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
    }
    val isOnboarding = currentDestination?.hierarchy?.any {
        it.hasRoute(Route.Onboarding::class)
    } == true

    val shareUiState by shareCaptureViewModel.uiState.collectAsStateWithLifecycle()
    val pendingDeepLink by shareCaptureViewModel.pendingDeepLink.collectAsStateWithLifecycle()
    val pendingNavAction by shareCaptureViewModel.pendingNavAction.collectAsStateWithLifecycle()

    LaunchedEffect(pendingNavAction, isOnboarding, currentDestination) {
        val action = pendingNavAction ?: return@LaunchedEffect
        if (currentDestination != null && !isOnboarding) {
            when (action) {
                ShareCaptureViewModel.NAV_ACTION_OPEN_REVIEW -> {
                    navController.navigateToTopLevel(Route.Review)
                }
                ShareCaptureViewModel.NAV_ACTION_SEARCH_LIBRARY -> {
                    navController.navigateToTopLevel(Route.Library)
                }
                ShareCaptureViewModel.NAV_ACTION_QUICK_CAPTURE -> {
                    navController.navigateToTopLevel(Route.Spaces)
                    navController.navigate(
                        Route.NoteEditor(spaceId = ShareCaptureViewModel.DEFAULT_SPACE_ID)
                    )
                }
            }
            shareCaptureViewModel.consumeNavAction()
        }
    }

    LaunchedEffect(pendingDeepLink, isOnboarding, currentDestination) {
        val deepLink = pendingDeepLink ?: return@LaunchedEffect
        if (currentDestination != null && !isOnboarding) {
            navController.navigate(
                Route.SpaceTimeline(
                    spaceId = deepLink.spaceId,
                    highlightItemId = deepLink.itemId
                )
            ) {
                launchSingleTop = true
            }
            shareCaptureViewModel.consumeDeepLink()
        }
    }

    val startDestination: Route = remember {
        if (isFirstLaunch) Route.Onboarding else Route.Spaces
    }
    var isSpacesDetailOpen by remember { mutableStateOf(false) }
    val isImeVisible = WindowInsets.isImeVisible
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalAppHaptics.current
    val transitionDuration = MotionTokens.durationMillis(MotionTokens.MediumDurationMillis, reducedMotion)

    val navContent: @Composable (Modifier) -> Unit = { hostModifier ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            enterTransition = {
                if (reducedMotion) EnterTransition.None
                else fadeIn(tween(transitionDuration)) + slideInHorizontally(
                    animationSpec = MotionTokens.intOffsetSpatialSpring(false),
                    initialOffsetX = { it / 12 }
                )
            },
            exitTransition = {
                if (reducedMotion) ExitTransition.None
                else fadeOut(tween(MotionTokens.FastDurationMillis))
            },
            popEnterTransition = {
                if (reducedMotion) EnterTransition.None
                else fadeIn(tween(transitionDuration)) + slideInHorizontally(
                    animationSpec = MotionTokens.intOffsetSpatialSpring(false),
                    initialOffsetX = { -it / 12 }
                )
            },
            popExitTransition = {
                if (reducedMotion) ExitTransition.None
                else fadeOut(tween(MotionTokens.FastDurationMillis)) + slideOutHorizontally(
                    animationSpec = MotionTokens.intOffsetSpatialSpring(false),
                    targetOffsetX = { it / 12 }
                )
            },
            modifier = hostModifier
        ) {
            composable<Route.Spaces> { backStackEntry ->
                val capturedImageUri by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(CAPTURED_IMAGE_URI_KEY, null)
                    .collectAsStateWithLifecycle()

                AdaptiveSpacesDestination(
                    capturedImageUri = capturedImageUri,
                    onCapturedImageConsumed = {
                        backStackEntry.savedStateHandle.remove<String>(CAPTURED_IMAGE_URI_KEY)
                    },
                    onOpenNoteEditor = { args ->
                        navController.navigate(
                            Route.NoteEditor(
                                spaceId = args.spaceId,
                                itemId = args.itemId,
                                initialTitle = args.initialTitle,
                                initialBody = args.initialBody
                            )
                        )
                    },
                    onSettingsClick = { navController.navigateToTopLevel(Route.Settings) },
                    onReviewClick = { navController.navigateToTopLevel(Route.Review) },
                    onRemindersClick = { navController.navigateToTopLevel(Route.Library) },
                    onStatisticsClick = { navController.navigate(Route.Statistics) },
                    onOpenCamera = { navController.navigate(Route.CameraCapture) },
                    onOpenImagePreview = { imagePath ->
                        navController.navigate(Route.ImagePreview(imagePath))
                    },
                    onNavigateToOnboarding = {
                        navController.navigate(Route.Onboarding) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onDetailPaneVisibilityChanged = { isOpen ->
                        isSpacesDetailOpen = isOpen
                    }
                )
            }

            composable<Route.SpaceTimeline> { backStackEntry ->
                val route = backStackEntry.toRoute<Route.SpaceTimeline>()
                val capturedImageUri by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(CAPTURED_IMAGE_URI_KEY, null)
                    .collectAsStateWithLifecycle()

                SpaceTimelineScreen(
                    spaceId = route.spaceId,
                    highlightItemId = route.highlightItemId,
                    capturedImageUri = capturedImageUri,
                    onCapturedImageConsumed = {
                        backStackEntry.savedStateHandle.remove<String>(CAPTURED_IMAGE_URI_KEY)
                    },
                    onBack = { navController.popBackStack() },
                    onOpenNoteEditor = { args ->
                        navController.navigate(
                            Route.NoteEditor(
                                spaceId = args.spaceId,
                                itemId = args.itemId,
                                initialTitle = args.initialTitle,
                                initialBody = args.initialBody
                            )
                        )
                    },
                    onOpenCamera = { navController.navigate(Route.CameraCapture) },
                    onOpenImagePreview = { imagePath ->
                        navController.navigate(Route.ImagePreview(imagePath))
                    }
                )
            }

            composable<Route.NoteEditor> { backStackEntry ->
                val route = backStackEntry.toRoute<Route.NoteEditor>()
                val capturedImageUri by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(CAPTURED_IMAGE_URI_KEY, null)
                    .collectAsStateWithLifecycle()

                NoteEditorScreen(
                    args = NoteEditorArgs(
                        spaceId = route.spaceId,
                        itemId = route.itemId,
                        initialTitle = route.initialTitle,
                        initialBody = route.initialBody
                    ),
                    capturedImageUri = capturedImageUri,
                    onCapturedImageConsumed = {
                        backStackEntry.savedStateHandle.remove<String>(CAPTURED_IMAGE_URI_KEY)
                    },
                    onBack = { navController.popBackStack() },
                    onOpenCamera = { navController.navigate(Route.CameraCapture) },
                    onOpenImagePreview = { imagePath ->
                        navController.navigate(Route.ImagePreview(imagePath))
                    }
                )
            }

            composable<Route.Review> {
                ReviewScreen(
                    onOpenItem = { spaceId, itemId ->
                        navController.navigate(
                            Route.SpaceTimeline(
                                spaceId = spaceId,
                                highlightItemId = itemId
                            )
                        ) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<Route.Library> {
                LibraryScreen(
                    onOpenStatistics = { navController.navigate(Route.Statistics) },
                    onOpenImagePreview = { imagePath ->
                        navController.navigate(Route.ImagePreview(imagePath))
                    },
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPayments = { navController.navigate(Route.Payments) },
                    onOpenPastItems = { navController.navigate(Route.PastItems) },
                    onOpenUpcomingApps = { navController.navigate(Route.UpcomingApps) }
                )
            }

            composable<Route.Settings> {
                SettingsScreen(
                    showBackButton = true,
                    useHubMode = true,
                    onOpenCategory = { category ->
                        if (category == com.iremindme.app.presentation.screen.preferences.components.SettingsCategoryKey.MESSAGES_HUB) {
                            navController.navigate(Route.MessagesHub)
                        } else {
                            navController.navigate(Route.SettingsCategory(category.name))
                        }
                    },
                    onNavigateBack = { navController.popBackStack() },
                    onChangelogClick = { navController.navigate(Route.Changelog) },
                    onSeeOnboarding = {
                        navController.navigate(Route.Onboarding) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onLicenseClicked = { navController.navigate(Route.License) },
                    onPrivacyPolicyClicked = { navController.navigate(Route.PrivacyPolicy) },
                    onTermsOfUseClicked = { navController.navigate(Route.TermsOfUse) },
                    onSecurityRecoveryClicked = { navController.navigate(Route.SecurityRecovery) },
                    onMessagesHubClicked = { navController.navigate(Route.MessagesHub) },
                    onCrashLogHistoryClicked = { navController.navigate(Route.CrashLogHistory) },
                    onOpenPastItems = { navController.navigate(Route.PastItems) },
                    onOpenUpcomingApps = { navController.navigate(Route.UpcomingApps) },
                    onOpenGoogleSync = { navController.navigate(Route.GoogleSync) }
                )
            }

            composable<Route.SettingsCategory> { backStackEntry ->
                val route = backStackEntry.toRoute<Route.SettingsCategory>()
                val categoryKey = runCatching {
                    com.iremindme.app.presentation.screen.preferences.components.SettingsCategoryKey.valueOf(route.category)
                }.getOrNull()
                SettingsScreen(
                    showBackButton = true,
                    categoryKey = categoryKey,
                    onNavigateBack = { navController.popBackStack() },
                    onChangelogClick = { navController.navigate(Route.Changelog) },
                    onSeeOnboarding = {
                        navController.navigate(Route.Onboarding) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onLicenseClicked = { navController.navigate(Route.License) },
                    onPrivacyPolicyClicked = { navController.navigate(Route.PrivacyPolicy) },
                    onTermsOfUseClicked = { navController.navigate(Route.TermsOfUse) },
                    onSecurityRecoveryClicked = { navController.navigate(Route.SecurityRecovery) },
                    onMessagesHubClicked = { navController.navigate(Route.MessagesHub) },
                    onCrashLogHistoryClicked = { navController.navigate(Route.CrashLogHistory) },
                    onOpenPastItems = { navController.navigate(Route.PastItems) },
                    onOpenUpcomingApps = { navController.navigate(Route.UpcomingApps) },
                    onOpenGoogleSync = { navController.navigate(Route.GoogleSync) }
                )
            }

            composable<Route.Onboarding> {
                OnboardingScreen(
                    onComplete = {
                        navController.navigate(Route.Spaces) {
                            popUpTo<Route.Onboarding> { inclusive = true }
                        }
                    }
                )
            }

            composable<Route.CameraCapture> {
                CameraCaptureScreen(
                    onClose = { navController.popBackStack() },
                    onImageCaptured = { uri ->
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set(CAPTURED_IMAGE_URI_KEY, uri.toString())
                        navController.popBackStack()
                    }
                )
            }

            composable<Route.ImagePreview> { backStackEntry ->
                val route = backStackEntry.toRoute<Route.ImagePreview>()
                ImagePreviewScreen(
                    imagePath = route.imagePath,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.Changelog> {
                ChangelogScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.License> {
                LicenseScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.PrivacyPolicy> {
                LegalDocumentScreen(
                    title = "Privacy Policy",
                    assetFileName = "privacy_policy.md",
                    fallbackText = "iRemindMe is offline-first and private by default. No analytics, ads, or mandatory accounts.",
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.TermsOfUse> {
                LegalDocumentScreen(
                    title = "Terms of Use",
                    assetFileName = "terms_of_use.md",
                    fallbackText = "iRemindMe is open-source software licensed under the MIT License and provided AS IS.",
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.SecurityRecovery> {
                RecoveryAndDriveScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.MessagesHub> {
                MessagesHubScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenUpcomingApps = { navController.navigate(Route.UpcomingApps) }
                )
            }

            composable<Route.GoogleSync> {
                GoogleSyncScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.CrashLogHistory> {
                CrashLogHistoryScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.Statistics> {
                StatisticsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.Payments> {
                PaymentsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.UpcomingApps> {
                UpcomingAppsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<Route.PastItems> {
                PastItemsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenItem = { spaceId, itemId ->
                        navController.navigate(Route.SpaceTimeline(spaceId = spaceId, highlightItemId = itemId))
                    }
                )
            }
        }
    }

    if (isTopLevelRoute) {
        val selectedTopLevel = TopLevelDestination.entries.firstOrNull { destination ->
            currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
        }
        val showFloatingNavBar = !isImeVisible && !(
            currentDestination?.hierarchy?.any { it.hasRoute(Route.Spaces::class) } == true &&
                isSpacesDetailOpen
            )
        Box(modifier = modifier.fillMaxSize()) {
            navContent(Modifier.fillMaxSize())
            AnimatedVisibility(
                visible = showFloatingNavBar,
                enter = if (reducedMotion) EnterTransition.None else slideInVertically { it } + fadeIn(),
                exit = if (reducedMotion) ExitTransition.None else slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
            ) {
                FloatingExpressiveNavBar(
                    destinations = TopLevelDestination.entries,
                    selectedDestination = selectedTopLevel,
                    onSelect = { destination ->
                        navController.navigateToTopLevel(destination.route)
                    }
                )
            }
        }
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            navContent(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            )
        }
    }

    if (shareUiState.pendingShare != null && currentDestination != null && !isOnboarding) {
        ShareCaptureBottomSheet(
            uiState = shareUiState,
            onSelectSpace = shareCaptureViewModel::selectSpace,
            onCaptionChange = shareCaptureViewModel::updateCaption,
            onCancelImport = shareCaptureViewModel::cancelActiveImport,
            onDismissError = shareCaptureViewModel::dismissError,
            onSaveToSpace = {
                shareCaptureViewModel.saveShareToSpace { spaceId, itemId ->
                    navController.navigate(
                        Route.SpaceTimeline(
                            spaceId = spaceId,
                            highlightItemId = itemId
                        )
                    ) {
                        launchSingleTop = true
                    }
                }
            },
            onOpenInNoteEditor = {
                shareCaptureViewModel.openInNoteEditor { editorArgs ->
                    navController.navigate(
                        Route.NoteEditor(
                            spaceId = editorArgs.spaceId,
                            itemId = editorArgs.itemId,
                            initialTitle = editorArgs.initialTitle,
                            initialBody = editorArgs.initialBody
                        )
                    )
                }
            },
            onDismiss = shareCaptureViewModel::dismissShare
        )
    }
}

private fun NavHostController.navigateToTopLevel(route: Route) {
    val startDestination = graph.findStartDestination()
    val useSpacesRoot = startDestination.hasRoute(Route.Onboarding::class)
    navigate(route) {
        if (useSpacesRoot) {
            popUpTo<Route.Spaces> {
                saveState = true
            }
        } else {
            popUpTo(startDestination.id) {
                saveState = true
            }
        }
        launchSingleTop = true
        restoreState = true
    }
}
