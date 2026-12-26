package com.iremindme.app.presentation.viewmodel

import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.ReminderScheduleType
import com.iremindme.app.domain.repository.InformationItemRepository
import com.iremindme.app.presentation.state.review.ReviewTab
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import androidx.lifecycle.viewModelScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val itemRepository: InformationItemRepository = mockk(relaxed = true)
    private val reminderPolicyDao: ReminderPolicyDao = mockk(relaxed = true)
    private val alarmScheduler: AlarmScheduler = mockk(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `computes due overdue upcoming and dormant tabs accurately and supports batch review`() = runBlocking {
        val now = 1_000_000_000L
        val items = listOf(
            InformationItemModel(
                id = "item_overdue",
                spaceId = "inbox",
                itemType = ItemType.NOTE,
                previewText = "Overdue note",
                status = ItemStatus.ACTIVE,
                createdAt = 1L,
                updatedAt = 1L
            ),
            InformationItemModel(
                id = "item_upcoming",
                spaceId = "work",
                itemType = ItemType.TEXT,
                previewText = "Future reminder",
                status = ItemStatus.ACTIVE,
                createdAt = 1L,
                updatedAt = 1L
            ),
            InformationItemModel(
                id = "item_dormant",
                spaceId = "personal",
                itemType = ItemType.TEXT,
                previewText = "Dormant note",
                priority = ItemPriority.DORMANT,
                status = ItemStatus.ACTIVE,
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        val overduePolicy = ReminderPolicyEntity(
            id = "p_over",
            itemId = "item_overdue",
            scheduleType = ReminderScheduleType.ONE_SHOT,
            nextTriggerAt = now - 5_000L,
            priority = ItemPriority.HIGH,
            isEnabled = true,
            createdAt = 1L,
            updatedAt = 1L
        )
        val upcomingPolicy = ReminderPolicyEntity(
            id = "p_up",
            itemId = "item_upcoming",
            scheduleType = ReminderScheduleType.ONE_SHOT,
            nextTriggerAt = now + 500_000_000L,
            priority = ItemPriority.NORMAL,
            isEnabled = true,
            createdAt = 1L,
            updatedAt = 1L
        )
        val dormantPolicy = ReminderPolicyEntity(
            id = "p_dormant",
            itemId = "item_dormant",
            scheduleType = ReminderScheduleType.RECURRING,
            nextTriggerAt = now + 600_000_000L,
            priority = ItemPriority.DORMANT,
            deferralCount = 6,
            isDormant = true,
            isEnabled = true,
            createdAt = 1L,
            updatedAt = 1L
        )

        every { itemRepository.observeAllItemsWithDetails() } returns flowOf(items)
        every { reminderPolicyDao.observeEnabledPolicies() } returns flowOf(listOf(overduePolicy, upcomingPolicy))
        every { reminderPolicyDao.observeDormantPolicies() } returns flowOf(listOf(dormantPolicy))

        val vm = ReviewViewModel(itemRepository, reminderPolicyDao, alarmScheduler, nowProvider = { now })
        try {
            assertEquals(1, vm.uiState.value.overdueCount)
            assertEquals(1, vm.uiState.value.dueCount)
            assertEquals(1, vm.uiState.value.upcomingCount)
            assertEquals(1, vm.uiState.value.dormantCount)

            vm.selectTab(ReviewTab.DORMANT)
            assertEquals(listOf("item_dormant"), vm.uiState.value.cards.map { it.item.id })

            vm.batchMarkDueReviewed()
            coVerify(exactly = 1) { reminderPolicyDao.recordReviewAndUpdatePolicy(any(), match { it.itemId == "item_overdue" && it.reviewCount == 1 }) }
            verify(exactly = 1) { alarmScheduler.cancelItemReminder("item_overdue") }

            vm.undoLastDecision()
            coVerify(exactly = 1) { reminderPolicyDao.upsertPolicies(listOf(overduePolicy)) }
            verify(exactly = 1) { alarmScheduler.scheduleItemReminder("item_overdue", overduePolicy.nextTriggerAt!!) }
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
