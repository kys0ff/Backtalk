package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.R
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.SpacePolicyDao
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.SpacePolicyEntity
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ReminderScheduleType
import com.iremindme.app.domain.reminder.BulkApplyPreview
import com.iremindme.app.domain.reminder.ReminderTier
import com.iremindme.app.domain.reminder.ReminderWindowConfig
import com.iremindme.app.domain.reminder.ResurfacingStateMachine
import com.iremindme.app.domain.reminder.ReviewDecision
import com.iremindme.app.domain.reminder.SpaceScheduleLearner
import com.iremindme.app.domain.reminder.TieredReminderScheduler
import com.iremindme.app.domain.repository.InformationItemRepository
import com.iremindme.app.presentation.state.review.ReviewCardModel
import com.iremindme.app.presentation.state.review.ReviewStatusMessage
import com.iremindme.app.presentation.state.review.ReviewTab
import com.iremindme.app.presentation.state.review.ReviewUiState
import java.time.ZoneId
import java.util.UUID
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReviewTierFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    THIS_WEEK("This week"),
    LATER("Later"),
    MONTHLY_REVIEW("Monthly review"),
    OVERDUE("Overdue");

    fun toTierOrNull(): ReminderTier? = when (this) {
        TODAY -> ReminderTier.TODAY
        THIS_WEEK -> ReminderTier.THIS_WEEK
        LATER -> ReminderTier.LATER
        MONTHLY_REVIEW -> ReminderTier.MONTHLY_REVIEW
        ALL, OVERDUE -> null
    }
}

data class TieredReviewUiState(
    val selectedFilter: ReviewTierFilter = ReviewTierFilter.ALL,
    val cards: List<ReviewCardModel> = emptyList(),
    val counts: Map<ReviewTierFilter, Int> = emptyMap(),
    val dueCount: Int = 0,
    val overdueCount: Int = 0,
    val isLoading: Boolean = true,
    val statusText: String? = null,
    val canUndo: Boolean = false,
    val spacePolicies: List<SpacePolicyEntity> = emptyList(),
    val availableSpaceIds: List<String> = emptyList(),
    val bulkApplyPreview: BulkApplyPreview? = null,
    val bulkApplyTargetSpaceId: String? = null,
    val hasSpacePolicySupport: Boolean = false
)

private data class PendingUndoAction(
    val policiesToRestore: List<ReminderPolicyEntity> = emptyList(),
    val policyItemIdsToDelete: List<String> = emptyList(),
    val prioritiesToRestore: List<Pair<String, String>> = emptyList(),
    val itemStatusesToRestore: List<Pair<String, String>> = emptyList()
)

class ReviewViewModel(
    private val itemRepository: InformationItemRepository,
    private val reminderPolicyDao: ReminderPolicyDao,
    private val alarmScheduler: AlarmScheduler,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val spacePolicyDao: SpacePolicyDao? = null,
    private val informationItemDao: InformationItemDao? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private val _tieredState = MutableStateFlow(
        TieredReviewUiState(hasSpacePolicySupport = spacePolicyDao != null)
    )
    val tieredState: StateFlow<TieredReviewUiState> = _tieredState.asStateFlow()

    private val selectedTabFlow = MutableStateFlow(ReviewTab.DUE)
    private val selectedTierFilterFlow = MutableStateFlow(ReviewTierFilter.ALL)

    private var latestDueCards: List<ReviewCardModel> = emptyList()
    private var latestSpacePoliciesBySpaceId: Map<String, SpacePolicyEntity> = emptyMap()
    private var latestBulkApplyConfig: ReminderWindowConfig = ReminderWindowConfig()
    private var pendingUndo: PendingUndoAction? = null

    init {
        val spacePoliciesFlow = spacePolicyDao?.observeAllPolicies() ?: flowOf(emptyList())

        viewModelScope.launch {
            combine(
                itemRepository.observeAllItemsWithDetails(),
                reminderPolicyDao.observeEnabledPolicies(),
                reminderPolicyDao.observeDormantPolicies(),
                selectedTabFlow,
                selectedTierFilterFlow
            ) { allItems, enabledPolicies, dormantPolicies, tab, tierFilter ->
                val now = nowProvider()
                val activeItemMap = allItems
                    .filter { it.status == ItemStatus.ACTIVE }
                    .associateBy { it.id }

                val enabledCards = enabledPolicies.mapNotNull { policy ->
                    val item = activeItemMap[policy.itemId] ?: return@mapNotNull null
                    val triggerAt = policy.nextTriggerAt ?: return@mapNotNull null
                    ReviewCardModel(
                        item = item,
                        policy = policy,
                        isOverdue = triggerAt <= now
                    )
                }

                val overdueCards = enabledCards.filter { it.isOverdue }
                val dueCards = enabledCards.filter {
                    (it.policy.nextTriggerAt ?: Long.MAX_VALUE) <= now + ResurfacingStateMachine.MILLIS_PER_DAY
                }
                val upcomingCards = enabledCards.filter { (it.policy.nextTriggerAt ?: 0L) > now }
                val dormantCards = dormantPolicies.mapNotNull { policy ->
                    val item = activeItemMap[policy.itemId] ?: return@mapNotNull null
                    ReviewCardModel(item = item, policy = policy, isOverdue = false)
                }

                latestDueCards = dueCards

                val visibleLegacy = when (tab) {
                    ReviewTab.DUE -> dueCards
                    ReviewTab.OVERDUE -> overdueCards
                    ReviewTab.UPCOMING -> upcomingCards
                    ReviewTab.DORMANT -> dormantCards
                }

                val legacyState = ReviewUiState(
                    selectedTab = tab,
                    cards = visibleLegacy.toPersistentList(),
                    dueCount = dueCards.size,
                    overdueCount = overdueCards.size,
                    upcomingCount = upcomingCards.size,
                    dormantCount = dormantCards.size,
                    statusMessage = _uiState.value.statusMessage,
                    isLoading = false
                )

                // Deduplicate enabled + dormant cards for tiered view
                val allTieredCards = buildList {
                    val seen = mutableSetOf<String>()
                    enabledCards.forEach { card ->
                        if (seen.add(card.item.id)) add(card)
                    }
                    dormantCards.forEach { card ->
                        if (seen.add(card.item.id)) add(card)
                    }
                }

                val todayCards = allTieredCards.filter { resolveTier(it.policy) == ReminderTier.TODAY }
                val thisWeekCards = allTieredCards.filter { resolveTier(it.policy) == ReminderTier.THIS_WEEK }
                val laterCards = allTieredCards.filter { resolveTier(it.policy) == ReminderTier.LATER }
                val monthlyCards = allTieredCards.filter { resolveTier(it.policy) == ReminderTier.MONTHLY_REVIEW }
                val tieredOverdueCards = allTieredCards.filter { it.isOverdue }

                val counts = mapOf(
                    ReviewTierFilter.ALL to allTieredCards.size,
                    ReviewTierFilter.TODAY to todayCards.size,
                    ReviewTierFilter.THIS_WEEK to thisWeekCards.size,
                    ReviewTierFilter.LATER to laterCards.size,
                    ReviewTierFilter.MONTHLY_REVIEW to monthlyCards.size,
                    ReviewTierFilter.OVERDUE to tieredOverdueCards.size
                )

                val visibleTiered = when (tierFilter) {
                    ReviewTierFilter.ALL -> allTieredCards
                    ReviewTierFilter.TODAY -> todayCards
                    ReviewTierFilter.THIS_WEEK -> thisWeekCards
                    ReviewTierFilter.LATER -> laterCards
                    ReviewTierFilter.MONTHLY_REVIEW -> monthlyCards
                    ReviewTierFilter.OVERDUE -> tieredOverdueCards
                }.sortedWith(
                    compareByDescending<ReviewCardModel> { it.isOverdue }
                        .thenBy { it.policy.nextTriggerAt ?: Long.MAX_VALUE }
                )

                val activeSpaceIds = activeItemMap.values
                    .map { it.spaceId }
                    .distinct()
                    .sorted()

                Pair(
                    legacyState,
                    _tieredState.value.copy(
                        selectedFilter = tierFilter,
                        cards = visibleTiered,
                        counts = counts,
                        dueCount = dueCards.size,
                        overdueCount = overdueCards.size,
                        isLoading = false,
                        availableSpaceIds = (activeSpaceIds + latestSpacePoliciesBySpaceId.keys).distinct().sorted(),
                        hasSpacePolicySupport = spacePolicyDao != null
                    )
                )
            }.collect { (legacyState, tiered) ->
                _uiState.value = legacyState
                _tieredState.value = tiered
            }
        }

        if (spacePolicyDao != null) {
            viewModelScope.launch {
                spacePoliciesFlow.collect { policies ->
                    latestSpacePoliciesBySpaceId = policies.associateBy { it.spaceId }
                    _tieredState.update { current ->
                        current.copy(
                            spacePolicies = policies.sortedBy { it.spaceId },
                            availableSpaceIds = (current.availableSpaceIds + policies.map { it.spaceId })
                                .distinct()
                                .sorted(),
                            hasSpacePolicySupport = true
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: ReviewTab) {
        selectedTabFlow.value = tab
        val mapped = when (tab) {
            ReviewTab.DUE -> ReviewTierFilter.TODAY
            ReviewTab.OVERDUE -> ReviewTierFilter.OVERDUE
            ReviewTab.UPCOMING -> ReviewTierFilter.THIS_WEEK
            ReviewTab.DORMANT -> ReviewTierFilter.MONTHLY_REVIEW
        }
        selectedTierFilterFlow.value = mapped
    }

    fun selectTierFilter(filter: ReviewTierFilter) {
        selectedTierFilterFlow.value = filter
        selectedTabFlow.value = when (filter) {
            ReviewTierFilter.ALL, ReviewTierFilter.TODAY -> ReviewTab.DUE
            ReviewTierFilter.OVERDUE -> ReviewTab.OVERDUE
            ReviewTierFilter.THIS_WEEK, ReviewTierFilter.LATER -> ReviewTab.UPCOMING
            ReviewTierFilter.MONTHLY_REVIEW -> ReviewTab.DORMANT
        }
    }

    fun resolveTier(policy: ReminderPolicyEntity): ReminderTier {
        return ReminderTier.resolveExplicit(policy.tier)
            ?: ReminderTier.fromLegacyPriorityForDisplay(policy.priority)
            ?: ReminderTier.THIS_WEEK
    }

    fun applyDecision(
        policy: ReminderPolicyEntity,
        decision: ReviewDecision,
        nextTriggerAtMillis: Long? = null,
        newPriority: String? = null
    ) {
        viewModelScope.launch {
            val now = nowProvider()
            pendingUndo = PendingUndoAction(
                policiesToRestore = listOf(policy),
                prioritiesToRestore = if (newPriority != null || policy.priority.isNotBlank()) {
                    listOf(policy.itemId to policy.priority)
                } else {
                    emptyList()
                }
            )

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

            syncAlarmForPolicy(transition.updatedPolicy)

            val msgRes = when {
                transition.demotedToDormant -> R.string.review_status_dormant
                decision == ReviewDecision.MARK_REVIEWED -> R.string.review_status_reviewed
                decision == ReviewDecision.REMIND_LATER && nextTriggerAtMillis != null ->
                    R.string.review_status_snoozed_custom
                decision == ReviewDecision.REMIND_LATER -> R.string.review_status_snoozed_1d
                decision == ReviewDecision.KEEP -> R.string.review_status_kept
                decision == ReviewDecision.DISABLE_REMINDERS -> R.string.review_status_disabled
                decision == ReviewDecision.CHANGE_PRIORITY -> R.string.review_status_priority_updated
                else -> R.string.review_status_updated
            }
            _uiState.update { it.copy(statusMessage = ReviewStatusMessage(msgRes, canUndo = true)) }
            _tieredState.update { it.copy(statusText = null, canUndo = true) }
        }
    }

    /**
     * Applies a stage-aware tiered reminder decision via [ResurfacingStateMachine.applyTiered].
     */
    fun applyTieredDecision(
        card: ReviewCardModel,
        decision: ReviewDecision,
        targetTier: ReminderTier? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        viewModelScope.launch {
            val now = nowProvider()
            val policy = card.policy
            val spacePolicy = latestSpacePoliciesBySpaceId[card.item.spaceId]
            val (preferredHour, preferredMinute) = if (spacePolicy != null) {
                SpaceScheduleLearner.effectivePreferredTime(spacePolicy)
            } else {
                ReminderWindowConfig.DEFAULT_HOUR to ReminderWindowConfig.DEFAULT_MINUTE
            }

            val previousStatus = card.item.status
            pendingUndo = PendingUndoAction(
                policiesToRestore = listOf(policy),
                itemStatusesToRestore = if (decision == ReviewDecision.MARK_DONE) {
                    listOf(card.item.id to previousStatus)
                } else {
                    emptyList()
                }
            )

            val transition = ResurfacingStateMachine.applyTiered(
                policy = policy,
                decision = decision,
                nowMillis = now,
                zoneId = zoneId,
                targetTier = targetTier,
                preferredHour = preferredHour,
                preferredMinute = preferredMinute
            )

            reminderPolicyDao.recordReviewAndUpdatePolicy(
                event = transition.event,
                updatedPolicy = transition.updatedPolicy
            )

            if (transition.movedToPast) {
                informationItemDao?.updateStatus(
                    id = card.item.id,
                    status = ItemStatus.PAST,
                    updatedAt = now,
                    trashedAt = null
                )
            }

            syncAlarmForPolicy(transition.updatedPolicy)

            val statusLabel = when {
                decision == ReviewDecision.REMIND_LATER && transition.demotedToTier != null ->
                    "Moved to ${transition.demotedToTier.displayLabel}"
                decision == ReviewDecision.KEEP_IN_LIBRARY ->
                    "Kept in Library (reminders stopped)"
                decision == ReviewDecision.MARK_DONE ->
                    "Marked Done and moved to Past"
                decision == ReviewDecision.CHANGE_PRIORITY && targetTier != null ->
                    "Reminder set to ${targetTier.displayLabel}"
                else -> "Reminder updated"
            }

            _tieredState.update { it.copy(statusText = statusLabel, canUndo = true) }
        }
    }

    fun batchMarkDueReviewed() {
        val toMark = latestDueCards.toList()
        if (toMark.isEmpty()) return
        viewModelScope.launch {
            val now = nowProvider()
            pendingUndo = PendingUndoAction(policiesToRestore = toMark.map { it.policy })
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
            _uiState.update {
                it.copy(
                    statusMessage = ReviewStatusMessage(
                        messageRes = R.string.review_status_batch_reviewed,
                        formatArg = toMark.size,
                        canUndo = true
                    )
                )
            }
            _tieredState.update {
                it.copy(
                    statusText = "Reviewed ${toMark.size} due item(s)",
                    canUndo = true
                )
            }
        }
    }

    fun undoLastDecision() {
        val undo = pendingUndo ?: return
        pendingUndo = null
        viewModelScope.launch {
            if (undo.policiesToRestore.isNotEmpty()) {
                reminderPolicyDao.upsertPolicies(undo.policiesToRestore)
            }
            undo.policyItemIdsToDelete.forEach { itemId ->
                reminderPolicyDao.deletePolicyByItemId(itemId)
                alarmScheduler.cancelItemReminder(itemId)
            }
            undo.prioritiesToRestore.forEach { (itemId, priority) ->
                itemRepository.setItemPriority(itemId, priority)
            }
            val now = nowProvider()
            undo.itemStatusesToRestore.forEach { (itemId, status) ->
                informationItemDao?.updateStatus(
                    id = itemId,
                    status = status,
                    updatedAt = now,
                    trashedAt = null
                )
            }
            undo.policiesToRestore.forEach { policy ->
                syncAlarmForPolicy(policy)
            }
            _uiState.update {
                it.copy(statusMessage = ReviewStatusMessage(R.string.review_status_undone, canUndo = false))
            }
            _tieredState.update {
                it.copy(statusText = "Action undone", canUndo = false)
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
        _tieredState.update { it.copy(statusText = null) }
    }

    fun requestBulkApplyPreview(
        spaceId: String,
        targetTier: ReminderTier? = null
    ) {
        viewModelScope.launch {
            val spacePolicy = spacePolicyDao?.getPolicyBySpaceId(spaceId)
                ?: latestSpacePoliciesBySpaceId[spaceId]
            val resolvedTier = targetTier
                ?: ReminderTier.resolveExplicit(spacePolicy?.defaultTier)
                ?: ReminderTier.THIS_WEEK
            val (preferredHour, preferredMinute) = if (spacePolicy != null) {
                SpaceScheduleLearner.effectivePreferredTime(spacePolicy)
            } else {
                ReminderWindowConfig.DEFAULT_HOUR to ReminderWindowConfig.DEFAULT_MINUTE
            }
            val config = ReminderWindowConfig(
                preferredHour = preferredHour,
                preferredMinute = preferredMinute,
                windowStartMinute = spacePolicy?.windowStartMinute,
                windowEndMinute = spacePolicy?.windowEndMinute,
                repeatCount = spacePolicy?.repeatCount ?: 1,
                repeatSpacingMinutes = spacePolicy?.repeatSpacingMinutes
                    ?: ReminderWindowConfig.DEFAULT_TODAY_SPACING_MINUTES
            ).normalizedFor(resolvedTier)
            latestBulkApplyConfig = config

            val items: List<InformationItemEntity> = informationItemDao?.getActiveItemsForSpaceSync(spaceId)
                ?: emptyList()
            val allPolicies = reminderPolicyDao.getAllPoliciesSync().associateBy { it.itemId }

            val preview = TieredReminderScheduler.buildBulkApplyPreview(
                spaceId = spaceId,
                items = items,
                policiesByItemId = allPolicies,
                targetTier = resolvedTier,
                config = config
            )

            _tieredState.update {
                it.copy(
                    bulkApplyPreview = preview,
                    bulkApplyTargetSpaceId = spaceId
                )
            }
        }
    }

    fun dismissBulkApplyPreview() {
        _tieredState.update {
            it.copy(
                bulkApplyPreview = null,
                bulkApplyTargetSpaceId = null
            )
        }
    }

    fun confirmBulkApply(zoneId: ZoneId = ZoneId.systemDefault()) {
        val preview = _tieredState.value.bulkApplyPreview ?: return
        val spaceId = preview.spaceId
        val config = latestBulkApplyConfig
        dismissBulkApplyPreview()

        viewModelScope.launch {
            val dao = informationItemDao ?: run {
                _tieredState.update {
                    it.copy(statusText = "Bulk apply unavailable in this build", canUndo = false)
                }
                return@launch
            }
            val now = nowProvider()
            val items = dao.getActiveItemsForSpaceSync(spaceId)
            val policiesByItemId = reminderPolicyDao.getAllPoliciesSync().associateBy { it.itemId }

            val schedule = TieredReminderScheduler.scheduleForTier(
                tier = preview.targetTier,
                nowMillis = now,
                zoneId = zoneId,
                config = config
            )
            if (!schedule.canSchedule || schedule.nextTriggerAt == null) {
                _tieredState.update {
                    it.copy(
                        statusText = schedule.couldNotFitReason ?: "No time left in window to schedule",
                        canUndo = false
                    )
                }
                return@launch
            }

            val previousPolicies = mutableListOf<ReminderPolicyEntity>()
            val createdPolicyItemIds = mutableListOf<String>()
            val toUpsert = mutableListOf<ReminderPolicyEntity>()

            for (item in items) {
                val existing = policiesByItemId[item.id]
                val isEligible = when {
                    existing == null -> true
                    existing.isUserOverride -> false
                    existing.isEnabled && existing.nextTriggerAt != null -> false
                    else -> true
                }
                if (!isEligible) continue

                if (existing != null) {
                    previousPolicies.add(existing)
                    toUpsert.add(
                        existing.copy(
                            tier = preview.targetTier.storageValue,
                            isEnabled = true,
                            nextTriggerAt = schedule.nextTriggerAt,
                            windowEndAt = schedule.windowEndAt,
                            windowStartMinute = config.windowStartMinute,
                            windowEndMinute = config.windowEndMinute,
                            repeatCountInWindow = config.repeatCount,
                            repeatSpacingMinutes = config.repeatSpacingMinutes,
                            keepInLibrary = false,
                            isDormant = preview.targetTier == ReminderTier.MONTHLY_REVIEW,
                            updatedAt = now
                        )
                    )
                } else {
                    createdPolicyItemIds.add(item.id)
                    toUpsert.add(
                        ReminderPolicyEntity(
                            id = "pol_${UUID.randomUUID()}",
                            itemId = item.id,
                            scheduleType = ReminderScheduleType.ONE_SHOT,
                            nextTriggerAt = schedule.nextTriggerAt,
                            priority = ItemPriority.NORMAL,
                            isEnabled = true,
                            isDormant = preview.targetTier == ReminderTier.MONTHLY_REVIEW,
                            createdAt = now,
                            updatedAt = now,
                            tier = preview.targetTier.storageValue,
                            isUserOverride = false,
                            windowStartMinute = config.windowStartMinute,
                            windowEndMinute = config.windowEndMinute,
                            repeatCountInWindow = config.repeatCount,
                            repeatSpacingMinutes = config.repeatSpacingMinutes,
                            windowEndAt = schedule.windowEndAt,
                            keepInLibrary = false
                        )
                    )
                }
            }

            if (toUpsert.isEmpty()) {
                _tieredState.update {
                    it.copy(statusText = "No unscheduled items eligible", canUndo = false)
                }
                return@launch
            }

            pendingUndo = PendingUndoAction(
                policiesToRestore = previousPolicies,
                policyItemIdsToDelete = createdPolicyItemIds
            )
            reminderPolicyDao.upsertPolicies(toUpsert)
            toUpsert.forEach { policy ->
                syncAlarmForPolicy(policy)
            }

            _tieredState.update {
                it.copy(
                    statusText = "Applied ${preview.targetTier.displayLabel} to ${toUpsert.size} item(s)",
                    canUndo = true
                )
            }
        }
    }

    fun toggleSpaceLearning(spaceId: String, enabled: Boolean) {
        val dao = spacePolicyDao ?: return
        viewModelScope.launch {
            val now = nowProvider()
            val existing = dao.getPolicyBySpaceId(spaceId) ?: SpacePolicyEntity(
                spaceId = spaceId,
                updatedAt = now
            )
            val updated = SpaceScheduleLearner.setLearningEnabled(existing, enabled, now)
            dao.upsertPolicy(updated)
            _tieredState.update {
                it.copy(
                    statusText = if (enabled) {
                        "Schedule learning resumed for $spaceId"
                    } else {
                        "Schedule learning paused for $spaceId"
                    },
                    canUndo = false
                )
            }
        }
    }

    fun resetSpaceLearning(spaceId: String) {
        val dao = spacePolicyDao ?: return
        viewModelScope.launch {
            val now = nowProvider()
            val existing = dao.getPolicyBySpaceId(spaceId) ?: return@launch
            val updated = SpaceScheduleLearner.resetLearning(existing, now)
            dao.upsertPolicy(updated)
            _tieredState.update {
                it.copy(
                    statusText = "Learned schedule reset for $spaceId",
                    canUndo = false
                )
            }
        }
    }

    private fun syncAlarmForPolicy(policy: ReminderPolicyEntity) {
        val triggerAt = policy.nextTriggerAt
        if (policy.isEnabled && triggerAt != null) {
            alarmScheduler.scheduleItemReminder(policy.itemId, triggerAt)
        } else {
            alarmScheduler.cancelItemReminder(policy.itemId)
        }
    }
}
