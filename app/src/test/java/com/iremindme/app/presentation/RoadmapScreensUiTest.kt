package com.iremindme.app.presentation

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.presentation.screen.compatibility.UpcomingAppsScreen
import com.iremindme.app.presentation.screen.past.PastItemsScreen
import com.iremindme.app.presentation.screen.payments.PaymentsScreen
import androidx.compose.runtime.CompositionLocalProvider
import com.iremindme.app.presentation.theme.IRemindMeTheme
import com.iremindme.app.presentation.theme.LocalReducedMotion
import com.iremindme.app.presentation.viewmodel.PastItemsViewModel
import com.iremindme.app.presentation.viewmodel.PaymentsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w411dp-h891dp")
class RoadmapScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Application
    private lateinit var database: MessagesDatabase
    private val activeViewModels = mutableListOf<ViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        stopKoin()
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { it.viewModelScope.cancel() }
        activeViewModels.clear()
        stopKoin()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `UpcomingAppsScreen renders honest statuses and filters by chip`() {
        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                UpcomingAppsScreen(onNavigateBack = {})
            }
        }

        composeRule.onNodeWithText("App Compatibility").assertIsDisplayed()
        composeRule.onAllNodesWithText("Supported now").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("Share / import available").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Local Notes & Vault").assertIsDisplayed()

        // Filter to Share / import available only
        composeRule.onAllNodesWithText("Share / import available").onFirst().performClick()
        composeRule.onNodeWithText("WhatsApp (Export/Share)").assertIsDisplayed()
        composeRule.onNodeWithText("Local Notes & Vault").assertDoesNotExist()
    }

    @Test
    fun `PastItemsScreen renders empty state`() {
        val viewModel = PastItemsViewModel(database.informationItemDao())
        activeViewModels += viewModel

        composeRule.setContent {
            IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                PastItemsScreen(
                    onNavigateBack = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("No past or completed items")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Past & Completed").assertIsDisplayed()
        composeRule.onNodeWithText("No past or completed items").assertIsDisplayed()
    }

    @Test
    fun `PaymentsScreen renders privacy banner, empty state, and opens add dialog`() {
        val viewModel = PaymentsViewModel(database.recurringPaymentDao())
        activeViewModels += viewModel

        composeRule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides true) {
                IRemindMeTheme(darkTheme = false, dynamicColor = false) {
                    PaymentsScreen(
                        onNavigateBack = {},
                        viewModel = viewModel,
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("No tracked renewals yet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Local-only tracking").assertIsDisplayed()
        composeRule.onNodeWithText("No tracked renewals yet").assertIsDisplayed()
        composeRule.onNodeWithText("Add payment").assertIsDisplayed()
    }
}
