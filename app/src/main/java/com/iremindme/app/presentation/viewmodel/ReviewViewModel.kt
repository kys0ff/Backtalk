package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.reminder.ResurfacingStateMachine
import com.iremindme.app.domain.reminder.ReviewDecision
import com.iremindme.app.domain.repository.InformationItemRepository
import com.iremindme.app.presentation.state.review.ReviewCardModel
import com.iremindme.app.presentation.state.review.ReviewTab
import com.iremindme.app.presentation.state.review.ReviewUiState
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReviewViewModel(
    private val itemRepository: InformationItemRepository,
    private val reminderPolicyDao: ReminderPolicyDao,
    private val alarmScheduler: AlarmScheduler,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private val selectedTabFlow = MutableStateFlow(ReviewTab.DUE)
    private var latestDueCards: List<ReviewCardModel> = emptyList()

    init {
        viewModelScope.launch {
            combine(
                itemRepository.observeAllItemsWithDetails(),
                reminderPolicyDao.observeEnabledPolicies(),
                reminderPolicyDao.observeDormantPolicies(),
                selectedTabFlow
            ) { allItems, enabledPolicies, dormantPolicies, tab ->
                val now = nowProvider()
                val itemMap = allItems
                    .filter { it.status == ItemStatus.ACTIVE }
                    .associateBy { it.id }

                val enabledCards = enabledPolicies.mapNotNull { policy ->
                    val item = itemMap[policy.itemId] ?: return@mapNotNull null
                    val triggerAt = policy.nextTriggerAt ?: return@mapNotNull null
                    ReviewCardModel(
                        item = item,
                        policy = policy,
                        isOverdue = triggerAt <= now
                    )
                }

                val overdueCards = enabledCards.filter { it.isOverdue }
                val dueCards = enabledCards.filter { (it.policy.nextTriggerAt ?: Long.MAX_VALUE) <= now + ResurfacingStateMachine.MILLIS_PER_DAY }
                val upcomingCards = enabledCards.filter { (it.policy.nextTriggerAt ?: 0L) > now }
                val dormantCards = dormantPolicies.mapNotNull { policy ->
                    val item = itemMap[policy.itemId] ?: return@mapNotNull null
                    ReviewCardModel(item = item, policy = policy, isOverdue = false)
                }

                latestDueCards = dueCards

                val visible = when (tab) {
                    ReviewTab.DUE -> dueCards
                    ReviewTab.OVERDUE -> overdueCards
                    ReviewTab.UPCOMING -> upcomingCards
                    ReviewTab.DORMANT -> dormantCards
                }

                ReviewUiState(
                    selectedTab = tab,
                    cards = visible.toPersistentList(),
                    dueCount = dueCards.size,
                    overdueCount = overdueCards.size,
                    upcomingCount = upcomingCards.size,
                    dormantCount = dormantCards.size,
                    statusMessage = _uiState.value.statusMessage,
                    isLoading = false
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun selectTab(tab: ReviewTab) {
        selectedTabFlow.value = tab
    }

    fun applyDecision(
        policy: ReminderPolicyEntity,
        decision: ReviewDecision,
        nextTriggerAtMillis: Long? = null,
        newPriority: String? = null
    ) {
        viewModelScope.launch {
            val now = nowProvider()
            val transition = ResurfacingStateMachine.apply(
                policy = policy,
                decision = decision,
                nowMillis = now,
                nextTriggerAtMillis = nextTriggerAtMillis,
                newPriority = newPriority
            )
            reminderPolicyDao.recordReviewAndUpdatePolicy(
                event = transition.event,
                updatedPolicy = transition.updatedPolicy
            )
            if (newPriority != null) {
                itemRepository.setItemPriority(policy.itemId, newPriority)
            } else if (transition.demotedToDormant) {
                itemRepository.setItemPriority(policy.itemId, transition.updatedPolicy.priority)
            }

            val updatedTrigger = transition.updatedPolicy.nextTriggerAt
            if (transition.updatedPolicy.isEnabled && updatedTrigger != null) {
                alarmScheduler.scheduleItemReminder(policy.itemId, updatedTrigger)
            } else {
                alarmScheduler.cancelItemReminder(policy.itemId)
            }

            val msg = when {
                transition.demotedToDormant -> "Moved to Dormant weekly queue"
                decision == ReviewDecision.MARK_REVIEWED -> "Marked reviewed"
                decision == ReviewDecision.REMIND_LATER -> "Snoozed for +1 day"
                decision == ReviewDecision.KEEP -> "Scheduled for next review"
                decision == ReviewDecision.DISABLE_REMINDERS -> "Reminders disabled"
                decision == ReviewDecision.CHANGE_PRIORITY -> "Priority updated"
                else -> "Updated"
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    fun batchMarkDueReviewed() {
        val toMark = latestDueCards.toList()
        if (toMark.isEmpty()) return
        viewModelScope.launch {
            val now = nowProvider()
            toMark.forEach { card ->
                val transition = ResurfacingStateMachine.apply(
                    policy = card.policy,
                    decision = ReviewDecision.MARK_REVIEWED,
                    nowMillis = now,
                    nextTriggerAtMillis = null
                )
                reminderPolicyDao.recordReviewAndUpdatePolicy(transition.event, transition.updatedPolicy)
                alarmScheduler.cancelItemReminder(card.item.id)
            }
            _uiState.update { it.copy(statusMessage = "Reviewed ${toMark.size} due item(s)") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
