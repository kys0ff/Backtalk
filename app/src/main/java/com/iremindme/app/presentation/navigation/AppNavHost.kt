package com.iremindme.app.presentation.navigation

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import com.iremindme.app.presentation.screen.changelog.ChangelogScreen
import com.iremindme.app.presentation.screen.editor.NoteEditorScreen
import com.iremindme.app.presentation.screen.library.LibraryScreen
import com.iremindme.app.presentation.screen.license.LicenseScreen
import com.iremindme.app.presentation.screen.onboarding.OnboardingScreen
import com.iremindme.app.presentation.screen.preferences.SettingsScreen
import com.iremindme.app.presentation.screen.preview.ImagePreviewScreen
import com.iremindme.app.presentation.screen.review.ReviewScreen
import com.iremindme.app.presentation.screen.share.ShareCaptureBottomSheet
import com.iremindme.app.presentation.screen.spaces.SpacesScreen
import com.iremindme.app.presentation.screen.statistics.StatisticsScreen
import com.iremindme.app.presentation.screen.timeline.SpaceTimelineScreen
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.viewmodel.ShareCaptureViewModel
import org.koin.compose.viewmodel.koinViewModel

private const val CAPTURED_IMAGE_URI_KEY = "captured_image_uri"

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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (isTopLevelRoute) {
                AppBottomBar(
                    currentDestination = currentDestination,
                    onNavigate = { destination ->
                        navController.navigateToTopLevel(destination.route)
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            composable<Route.Spaces> { backStackEntry ->
                val capturedImageUri by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(CAPTURED_IMAGE_URI_KEY, null)
                    .collectAsStateWithLifecycle()

                SpacesScreen(
                    capturedImageUri = capturedImageUri,
                    onCapturedImageConsumed = {
                        backStackEntry.savedStateHandle.remove<String>(CAPTURED_IMAGE_URI_KEY)
                    },
                    onOpenSpace = { spaceId ->
                        navController.navigate(Route.SpaceTimeline(spaceId = spaceId))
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
                    onRemindersClick = { navController.navigateToTopLevel(Route.Review) },
                    onStatisticsClick = { navController.navigate(Route.Statistics) },
                    onOpenCamera = { navController.navigate(Route.CameraCapture) },
                    onOpenImagePreview = { imagePath ->
                        navController.navigate(Route.ImagePreview(imagePath))
                    },
                    onNavigateToOnboarding = {
                        navController.navigate(Route.Onboarding) {
                            popUpTo(0) { inclusive = true }
                        }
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
                ReviewScreen()
            }

            composable<Route.Library> {
                LibraryScreen(
                    onOpenStatistics = { navController.navigate(Route.Statistics) },
                    onOpenImagePreview = { imagePath ->
                        navController.navigate(Route.ImagePreview(imagePath))
                    }
                )
            }

            composable<Route.Settings> {
                SettingsScreen(
                    showBackButton = false,
                    onNavigateBack = { navController.popBackStack() },
                    onChangelogClick = { navController.navigate(Route.Changelog) },
                    onSeeOnboarding = {
                        navController.navigate(Route.Onboarding) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onLicenseClicked = { navController.navigate(Route.License) }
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

            composable<Route.Statistics> {
                StatisticsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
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
