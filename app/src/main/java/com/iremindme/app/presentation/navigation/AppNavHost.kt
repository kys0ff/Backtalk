package com.iremindme.app.presentation.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.iremindme.app.presentation.screen.library.LibraryScreen
import com.iremindme.app.presentation.screen.license.LicenseScreen
import com.iremindme.app.presentation.screen.onboarding.OnboardingScreen
import com.iremindme.app.presentation.screen.preferences.SettingsScreen
import com.iremindme.app.presentation.screen.preview.ImagePreviewScreen
import com.iremindme.app.presentation.screen.review.ReviewScreen
import com.iremindme.app.presentation.screen.spaces.SpacesScreen
import com.iremindme.app.presentation.screen.statistics.StatisticsScreen

private const val CAPTURED_IMAGE_URI_KEY = "captured_image_uri"

@Composable
fun AppNavHost(
    isFirstLaunch: Boolean,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelRoute = TopLevelDestination.entries.any { destination ->
        currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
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
