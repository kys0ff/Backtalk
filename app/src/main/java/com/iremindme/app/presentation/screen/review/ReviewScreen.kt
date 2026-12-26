package com.iremindme.app.presentation.screen.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.data.local.entity.SpacePolicyEntity
import com.iremindme.app.domain.reminder.BulkApplyPreview
import com.iremindme.app.domain.reminder.ReminderTier
import com.iremindme.app.domain.reminder.ReviewDecision
import com.iremindme.app.domain.reminder.SpaceScheduleLearner
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.components.expressive.ExpressiveLoadingIndicator
import com.iremindme.app.presentation.state.review.ReviewCardModel
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.ReviewTierFilter
import com.iremindme.app.presentation.viewmodel.ReviewViewModel
import java.util.Locale
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    modifier: Modifier = Modifier,
    onOpenItem: (spaceId: String, itemId: String) -> Unit = { _, _ -> },
    viewModel: ReviewViewModel = koinViewModel()
) {
    val legacyState by viewModel.uiState.collectAsStateWithLifecycle()
    val state by viewModel.tieredState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current

    var showSpaceSchedulesSheet by remember { mutableStateOf(false) }

    val legacyStatus = legacyState.statusMessage
    val legacyStatusText = legacyStatus?.let { status ->
        if (status.formatArg != null) {
            stringResource(status.messageRes, status.formatArg)
        } else {
            stringResource(status.messageRes)
        }
    }
    val undoActionLabel = stringResource(R.string.common_undo)
    val effectiveStatusText = state.statusText ?: legacyStatusText
    val effectiveCanUndo = if (state.statusText != null) state.canUndo else (legacyStatus?.canUndo == true)

    LaunchedEffect(effectiveStatusText, effectiveCanUndo) {
        val message = effectiveStatusText ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = if (effectiveCanUndo) undoActionLabel else null,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed && effectiveCanUndo) {
            viewModel.undoLastDecision()
        }
        viewModel.clearStatusMessage()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.nav_review)) },
                actions = {
                    if (state.hasSpacePolicySupport || state.availableSpaceIds.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                haptics.performSelection()
                                showSpaceSchedulesSheet = true
                            },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text("Schedules")
                        }
                    }
                    if (state.dueCount > 0 && state.selectedFilter == ReviewTierFilter.TODAY) {
                        TextButton(
                            onClick = {
                                haptics.performConfirm()
                                viewModel.batchMarkDueReviewed()
                            },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text(stringResource(R.string.review_all_count, state.dueCount))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.overdueCount > 0 && state.selectedFilter != ReviewTierFilter.OVERDUE) {
                Card(
                    onClick = {
                        haptics.performSelection()
                        viewModel.selectTierFilter(ReviewTierFilter.OVERDUE)
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Spacing.minTouchTarget)
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.review_digest_title, state.overdueCount),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.review_digest_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.review_digest_open),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                items(ReviewTierFilter.entries) { filter ->
                    val count = state.counts[filter] ?: 0
                    val label = if (count > 0) "${filter.label} ($count)" else filter.label
                    FilterChip(
                        selected = state.selectedFilter == filter,
                        onClick = {
                            haptics.performSelection()
                            viewModel.selectTierFilter(filter)
                        },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                    )
                }
            }

            if (state.spacePolicies.isNotEmpty() && state.selectedFilter == ReviewTierFilter.ALL) {
                SpaceScheduleSummaryCard(
                    policies = state.spacePolicies,
                    onOpenSheet = {
                        haptics.performSelection()
                        showSpaceSchedulesSheet = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
                )
            }

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveLoadingIndicator()
                    }
                }
                state.cards.isEmpty() -> {
                    val emptyTitle = when (state.selectedFilter) {
                        ReviewTierFilter.ALL, ReviewTierFilter.TODAY ->
                            stringResource(R.string.review_empty_due_title)
                        ReviewTierFilter.OVERDUE ->
                            stringResource(R.string.review_empty_overdue_title)
                        ReviewTierFilter.THIS_WEEK, ReviewTierFilter.LATER ->
                            stringResource(R.string.review_empty_upcoming_title)
                        ReviewTierFilter.MONTHLY_REVIEW ->
                            stringResource(R.string.review_empty_dormant_title)
                    }
                    ExpressiveEmptyState(
                        title = emptyTitle,
                        subtitle = stringResource(R.string.review_empty_subtitle),
                        iconPainter = painterResource(R.drawable.round_calendar_clock_24)
                    )
                }
                else -> {
                    val total = state.cards.size
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        itemsIndexed(state.cards, key = { _, card -> card.item.id }) { index, card ->
                            val resolvedTier = viewModel.resolveTier(card.policy)
                            ReviewItemCard(
                                index = index,
                                total = total,
                                card = card,
                                tier = resolvedTier,
                                onOpen = { onOpenItem(card.item.spaceId, card.item.id) },
                                onDone = {
                                    haptics.performConfirm()
                                    viewModel.applyTieredDecision(card, ReviewDecision.MARK_DONE)
                                },
                                onRemindLater = {
                                    haptics.performSelection()
                                    viewModel.applyTieredDecision(card, ReviewDecision.REMIND_LATER)
                                },
                                onKeepInLibrary = {
                                    haptics.performSelection()
                                    viewModel.applyTieredDecision(card, ReviewDecision.KEEP_IN_LIBRARY)
                                },
                                onChangeTier = { newTier ->
                                    haptics.performSelection()
                                    viewModel.applyTieredDecision(
                                        card = card,
                                        decision = ReviewDecision.CHANGE_PRIORITY,
                                        targetTier = newTier
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSpaceSchedulesSheet) {
        SpaceSchedulesBottomSheet(
            policies = state.spacePolicies,
            availableSpaceIds = state.availableSpaceIds,
            onDismiss = { showSpaceSchedulesSheet = false },
            onToggleLearning = { spaceId, enabled ->
                haptics.performToggle()
                viewModel.toggleSpaceLearning(spaceId, enabled)
            },
            onResetLearning = { spaceId ->
                haptics.performSelection()
                viewModel.resetSpaceLearning(spaceId)
            },
            onRequestBulkApply = { spaceId ->
                haptics.performSelection()
                showSpaceSchedulesSheet = false
                viewModel.requestBulkApplyPreview(spaceId)
            }
        )
    }

    state.bulkApplyPreview?.let { preview ->
        BulkApplyPreviewDialog(
            preview = preview,
            onSelectTier = { tier ->
                haptics.performSelection()
                viewModel.requestBulkApplyPreview(preview.spaceId, tier)
            },
            onDismiss = { viewModel.dismissBulkApplyPreview() },
            onConfirm = {
                haptics.performConfirm()
                viewModel.confirmBulkApply()
            }
        )
    }
}

@Composable
private fun SpaceScheduleSummaryCard(
    policies: List<SpacePolicyEntity>,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val learnedCount = policies.count {
        it.learningEnabled &&
            it.learnedHour != null &&
            it.learnedMinute != null &&
            it.learnedPatternCount >= SpaceScheduleLearner.MIN_PATTERNS_FOR_LEARNING
    }
    Card(
        onClick = onOpenSheet,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.minTouchTarget)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Space schedules",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${policies.size} configured · $learnedCount learned",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Manage",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewItemCard(
    index: Int,
    total: Int,
    card: ReviewCardModel,
    tier: ReminderTier,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    onRemindLater: () -> Unit,
    onKeepInLibrary: () -> Unit,
    onChangeTier: (ReminderTier) -> Unit
) {
    val dateFormatter = LocalDateFormatter.current
    var tierMenuExpanded by remember { mutableStateOf(false) }

    val tierAccent = when {
        card.isOverdue -> MaterialTheme.colorScheme.error
        tier == ReminderTier.TODAY -> MaterialTheme.colorScheme.tertiary
        tier == ReminderTier.THIS_WEEK -> MaterialTheme.colorScheme.primary
        tier == ReminderTier.LATER -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val nextDemotion = tier.nextDemotion()
    val remindLaterLabel = if (nextDemotion != tier) {
        "Remind later · ${nextDemotion.displayLabel}"
    } else {
        "Remind later"
    }

    ExpressiveGroupedCard(index = index, count = total) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(tierAccent)
                    )
                    Surface(
                        color = if (card.isOverdue) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (card.isOverdue) {
                                stringResource(R.string.review_tab_overdue)
                            } else {
                                tier.displayLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (card.isOverdue) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (card.policy.deferralCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "Deferred ${card.policy.deferralCount}×",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                card.policy.nextTriggerAt?.let { triggerAt ->
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = dateFormatter.formatDate(triggerAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!card.item.title.isNullOrBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = card.item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = card.item.previewText.ifBlank { stringResource(R.string.review_untitled_item) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(Spacing.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Button(
                    onClick = onDone,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Done")
                }
                FilledTonalButton(
                    onClick = onRemindLater,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text(remindLaterLabel)
                }
                OutlinedButton(
                    onClick = onKeepInLibrary,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Keep in Library")
                }
                Box {
                    AssistChip(
                        onClick = { tierMenuExpanded = true },
                        label = { Text("Tier: ${tier.displayLabel}") },
                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                    )
                    DropdownMenu(
                        expanded = tierMenuExpanded,
                        onDismissRequest = { tierMenuExpanded = false }
                    ) {
                        ReminderTier.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayLabel) },
                                onClick = {
                                    tierMenuExpanded = false
                                    onChangeTier(option)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpaceSchedulesBottomSheet(
    policies: List<SpacePolicyEntity>,
    availableSpaceIds: List<String>,
    onDismiss: () -> Unit,
    onToggleLearning: (spaceId: String, enabled: Boolean) -> Unit,
    onResetLearning: (spaceId: String) -> Unit,
    onRequestBulkApply: (spaceId: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val policyBySpace = remember(policies) { policies.associateBy { it.spaceId } }
    val spaceIds = remember(policies, availableSpaceIds) {
        (policies.map { it.spaceId } + availableSpaceIds).distinct().sorted()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl)
        ) {
            Text(
                text = "Space learned schedules",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "On-device learning activates after ${SpaceScheduleLearner.MIN_PATTERNS_FOR_LEARNING} consistent choices.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.md))

            if (spaceIds.isEmpty()) {
                Text(
                    text = "No Spaces found yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.lg)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    items(spaceIds, key = { it }) { spaceId ->
                        val policy = policyBySpace[spaceId]
                        val defaultTierLabel = ReminderTier.resolveExplicit(policy?.defaultTier)?.displayLabel
                            ?: "Unscheduled"
                        val effectiveTime = if (policy != null) {
                            val (h, m) = SpaceScheduleLearner.effectivePreferredTime(policy)
                            formatHourMinute(h, m)
                        } else {
                            formatHourMinute(9, 0)
                        }
                        val learnedReady = policy != null &&
                            policy.learnedHour != null &&
                            policy.learnedMinute != null &&
                            policy.learnedPatternCount >= SpaceScheduleLearner.MIN_PATTERNS_FOR_LEARNING
                        val learningStatus = when {
                            policy == null -> "Not configured"
                            !policy.learningEnabled -> "Learning paused"
                            learnedReady -> "Learned $effectiveTime (${policy.learnedPatternCount} choices)"
                            else -> "Learning ${policy.candidatePatternCount}/${SpaceScheduleLearner.MIN_PATTERNS_FOR_LEARNING}"
                        }

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = spaceId,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$defaultTierLabel · Default $effectiveTime · $learningStatus",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = policy?.learningEnabled ?: true,
                                        onCheckedChange = { enabled ->
                                            onToggleLearning(spaceId, enabled)
                                        }
                                    )
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    TextButton(
                                        onClick = { onRequestBulkApply(spaceId) },
                                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                                    ) {
                                        Text("Bulk apply")
                                    }
                                    if (policy != null) {
                                        TextButton(
                                            onClick = { onResetLearning(spaceId) },
                                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                                        ) {
                                            Text("Reset learning")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkApplyPreviewDialog(
    preview: BulkApplyPreview,
    onSelectTier: (ReminderTier) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val timeLabel = formatHourMinute(preview.effectiveHour, preview.effectiveMinute)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apply Space default tier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = "Space: ${preview.spaceId}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    ReminderTier.entries.forEach { tier ->
                        FilterChip(
                            selected = preview.targetTier == tier,
                            onClick = { onSelectTier(tier) },
                            label = { Text(tier.displayLabel) },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        )
                    }
                }
                HorizontalDivider()
                Text(
                    text = "Eligible unscheduled items: ${preview.eligibleItemCount}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Excluded (explicit override): ${preview.excludedOverrideCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Excluded (already scheduled): ${preview.excludedScheduledCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Effective tier: ${preview.targetTier.displayLabel} at $timeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Estimated daily reminders: ${preview.estimatedDailyReminders}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = preview.eligibleItemCount > 0,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
            ) {
                Text(stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
            ) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

private fun formatHourMinute(hour: Int, minute: Int): String {
    return String.format(Locale.getDefault(), "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
}
