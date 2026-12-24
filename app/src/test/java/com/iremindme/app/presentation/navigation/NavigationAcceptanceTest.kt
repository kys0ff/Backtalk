package com.iremindme.app.presentation.navigation

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.R
import com.iremindme.app.common.lock.AppLockManager
import com.iremindme.app.common.lock.LocalAppLockManager
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.util.LibraryProvider
import com.iremindme.app.domain.repository.MessagesRepository
import com.iremindme.app.domain.use_case.GetAllMessages
import com.iremindme.app.domain.use_case_bundle.MessagesUseCases
import com.iremindme.app.presentation.components.status_scaffold.GlobalStatusHost
import com.iremindme.app.presentation.screen.library.LibraryScreen
import com.iremindme.app.presentation.screen.preferences.components.SettingsScreenContent
import com.iremindme.app.presentation.screen.reminders.RemindersScreen
import com.iremindme.app.presentation.screen.review.ReviewScreen
import com.iremindme.app.presentation.state.preferences.SettingsUiState
import com.iremindme.app.presentation.theme.IRemindMeTheme
import com.iremindme.app.presentation.viewmodel.RemindersViewModel
import com.iremindme.app.presentation.viewmodel.SharedMediaViewModel
import com.iremindme.app.presentation.viewmodel.StatisticsViewModel
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.DateFormatter
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class NavigationAcceptanceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        stopKoin()
    }

    @After
    fun tearDown() {
        stopKoin()
        Dispatchers.resetMain()
    }

    @Test
    fun `AppBottomBar renders four primary destinations and dispatches navigation without Voyager`() {
        val dispatched = mutableListOf<TopLevelDestination>()
        lateinit var navController: NavHostController

        composeRule.setContent {
            val controller = rememberNavController()
            navController = controller
            val backStackEntry by controller.currentBackStackEntryAsState()

            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                Scaffold(
                    bottomBar = {
                        AppBottomBar(
                            currentDestination = backStackEntry?.destination,
                            onNavigate = { destination ->
                                dispatched.add(destination)
                                controller.navigate(destination.route) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                ) { padding ->
                    NavHost(
                        navController = controller,
                        startDestination = Route.Spaces,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        composable<Route.Spaces> { Box(Modifier.fillMaxSize()) { Text("spaces_host") } }
                        composable<Route.Review> { Box(Modifier.fillMaxSize()) { Text("review_host") } }
                        composable<Route.Library> { Box(Modifier.fillMaxSize()) { Text("library_host") } }
                        composable<Route.Settings> { Box(Modifier.fillMaxSize()) { Text("settings_host") } }
                    }
                }
            }
        }

        val expectedLabels = listOf(
            context.getString(R.string.nav_spaces),
            context.getString(R.string.nav_review),
            context.getString(R.string.nav_library),
            context.getString(R.string.nav_settings),
        )
        expectedLabels.forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }

        assertEquals(4, composeRule.onAllNodes(isSelectable()).fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodes(isSelected()).fetchSemanticsNodes().size)
        composeRule.onAllNodes(isSelectable())[0].assertIsSelected()

        TopLevelDestination.entries.forEachIndexed { index, destination ->
            val label = context.getString(destination.labelRes)
            composeRule.onNodeWithText(label).performClick()
            composeRule.waitForIdle()

            assertEquals(destination, dispatched.last())
            assertTrue(
                "Expected active route ${destination.route} after clicking $label",
                navController.currentBackStackEntry?.destination?.hasRoute(destination.route::class) == true
            )
            composeRule.onAllNodes(isSelectable())[index].assertIsSelected()
        }

        assertEquals(TopLevelDestination.entries, dispatched)
    }

    @Test
    fun `ReviewScreen hides back arrow as primary tab and RemindersScreen toggles it via showBackButton`() {
        val useCases = mockk<MessagesUseCases>(relaxed = true)
        every { useCases.getAllScheduledMessages() } returns flowOf(emptyList())
        val itemRepository = mockk<com.iremindme.app.domain.repository.InformationItemRepository>(relaxed = true)
        every { itemRepository.observeAllItemsWithDetails() } returns flowOf(emptyList())
        val reminderPolicyDao = mockk<com.iremindme.app.data.local.dao.ReminderPolicyDao>(relaxed = true)
        every { reminderPolicyDao.observeEnabledPolicies() } returns flowOf(emptyList())
        every { reminderPolicyDao.observeDormantPolicies() } returns flowOf(emptyList())
        val alarmScheduler = mockk<com.iremindme.app.common.manager.AlarmScheduler>(relaxed = true)
        val dateFormatter = DateFormatter(context, AppPreferences(context))

        startKoin {
            modules(
                module {
                    viewModel { RemindersViewModel(useCases) }
                    viewModel {
                        com.iremindme.app.presentation.viewmodel.ReviewViewModel(
                            itemRepository,
                            reminderPolicyDao,
                            alarmScheduler
                        )
                    }
                }
            )
        }

        val backDesc = context.getString(R.string.common_back)

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalDateFormatter provides dateFormatter) {
                    ReviewScreen()
                }
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.nav_review)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(backDesc).assertDoesNotExist()
    }

    @Test
    fun `RemindersScreen shows back arrow and invokes callback only when showBackButton is true`() {
        val useCases = mockk<MessagesUseCases>(relaxed = true)
        every { useCases.getAllScheduledMessages() } returns flowOf(emptyList())
        val viewModel = RemindersViewModel(useCases)
        val dateFormatter = DateFormatter(context, AppPreferences(context))
        var backClicks = 0

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalDateFormatter provides dateFormatter) {
                    RemindersScreen(
                        showBackButton = true,
                        onNavigateBack = { backClicks++ },
                        viewModel = viewModel
                    )
                }
            }
        }

        val backDesc = context.getString(R.string.common_back)
        composeRule.onNodeWithContentDescription(backDesc).assertIsDisplayed().performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun `SettingsScreenContent hides back arrow when showBackButton is false`() {
        val fragmentActivity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
        val appLockManager = mockk<AppLockManager>(relaxed = true)

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                GlobalStatusHost {
                    CompositionLocalProvider(
                        LocalContext provides fragmentActivity,
                        LocalAppLockManager provides appLockManager,
                    ) {
                        SettingsScreenContent(
                            state = SettingsUiState(),
                            onEvent = {},
                            onNavigateBack = {},
                            onChangelogClick = {},
                            onSeeOnboarding = {},
                            onLicenseClicked = {},
                            onSimulateCrashClicked = {},
                            onCheckUpdates = {},
                            showBackButton = false
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_appearance)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.common_navigate_up))
            .assertDoesNotExist()
    }

    @Test
    fun `SettingsScreenContent shows back arrow and invokes callback when showBackButton is true`() {
        val fragmentActivity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
        val appLockManager = mockk<AppLockManager>(relaxed = true)
        var backClicks = 0

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                GlobalStatusHost {
                    CompositionLocalProvider(
                        LocalContext provides fragmentActivity,
                        LocalAppLockManager provides appLockManager,
                    ) {
                        SettingsScreenContent(
                            state = SettingsUiState(),
                            onEvent = {},
                            onNavigateBack = { backClicks++ },
                            onChangelogClick = {},
                            onSeeOnboarding = {},
                            onLicenseClicked = {},
                            onSimulateCrashClicked = {},
                            onCheckUpdates = {},
                            showBackButton = true
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.common_navigate_up))
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun `LibraryScreen renders overview and dispatches Statistics navigation callbacks`() {
        val itemRepository = mockk<com.iremindme.app.domain.repository.InformationItemRepository>(relaxed = true)
        every { itemRepository.observeAllItemsWithDetails() } returns flowOf(emptyList())
        every { itemRepository.observeAllTags() } returns flowOf(emptyList())
        val spaceRepository = mockk<com.iremindme.app.domain.repository.SpaceRepository>(relaxed = true)
        every { spaceRepository.observeSpaces(any()) } returns flowOf(emptyList())

        val libraryViewModel = com.iremindme.app.presentation.viewmodel.LibraryViewModel(
            organizationUseCases = com.iremindme.app.domain.use_case.OrganizationUseCases(itemRepository),
            spaceUseCases = com.iremindme.app.domain.use_case.SpaceUseCases(spaceRepository)
        )
        var statsClicks = 0

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                LibraryScreen(
                    onOpenStatistics = { statsClicks++ },
                    onOpenImagePreview = {},
                    viewModel = libraryViewModel,
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.nav_library)).assertIsDisplayed()
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Notes").assertIsDisplayed()
        composeRule.onNodeWithText("Documents").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Manage tags").assertIsDisplayed()

        composeRule.onNodeWithContentDescription(context.getString(R.string.statistics_title))
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, statsClicks)
    }

    @Test
    fun `application identity, manifest permissions, and LibraryProvider reflect Phase 1 cleanup`() {
        assertTrue(
            "Expected packageName starting with com.iremindme.app, got ${context.packageName}",
            context.packageName.startsWith("com.iremindme.app")
        )
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected app_name to contain iRemindMe, got $appName", appName.contains("iRemindMe"))
        assertFalse("Expected app_name not to contain Backtalk, got $appName", appName.contains("Backtalk", ignoreCase = true))

        @Suppress("DEPRECATION")
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requestedPermissions = packageInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse(requestedPermissions.contains("android.permission.ACCESS_WIFI_STATE"))
        assertFalse(requestedPermissions.contains("android.permission.CHANGE_WIFI_MULTICAST_STATE"))

        val libraryNames = LibraryProvider.libraries.map { it.name }
        assertTrue(libraryNames.any { it.equals("Navigation Compose", ignoreCase = true) })
        assertFalse(libraryNames.any { it.contains("Voyager", ignoreCase = true) })
        assertFalse(libraryNames.any { it.contains("LuaJ", ignoreCase = true) })

        val removedClasses = listOf(
            "cafe.adriel.voyager.navigator.Navigator",
            "org.luaj.vm2.Globals",
            "com.iremindme.app.sync.NsdHelper",
            "com.iremindme.app.sync.SyncSocketManager",
        )
        removedClasses.forEach { className ->
            val exists = try {
                Class.forName(className)
                true
            } catch (_: ClassNotFoundException) {
                false
            }
            assertFalse("Expected removed class $className to be absent", exists)
        }
    }
}
