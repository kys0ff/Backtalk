package com.iremindme.app.presentation.screen.review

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.reminder.ResurfacingStateMachine
import com.iremindme.app.domain.reminder.ReviewDecision
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.components.expressive.ExpressiveLoadingIndicator
import com.iremindme.app.presentation.state.review.ReviewCardModel
import com.iremindme.app.presentation.state.review.ReviewTab
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.ReviewViewModel
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    modifier: Modifier = Modifier,
    viewModel: ReviewViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.nav_review)) },
                actions = {
                    if (state.dueCount > 0 && state.selectedTab == ReviewTab.DUE) {
                        TextButton(
                            onClick = {
                                haptics.performConfirm()
                                viewModel.batchMarkDueReviewed()
                            },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text("Review All (${state.dueCount})")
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
            if (state.overdueCount > 0 && state.selectedTab != ReviewTab.OVERDUE) {
                Card(
                    onClick = { viewModel.selectTab(ReviewTab.OVERDUE) },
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
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily Digest: ${state.overdueCount} missed reminder(s)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tap to review calmly in one place",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Text(
                            text = "Open",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            val tabs = listOf(
                ReviewTab.DUE to "Due (${state.dueCount})",
                ReviewTab.OVERDUE to "Overdue (${state.overdueCount})",
                ReviewTab.UPCOMING to "Upcoming (${state.upcomingCount})",
                ReviewTab.DORMANT to "Dormant (${state.dormantCount})"
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                itemsIndexed(tabs) { _, (tab, label) ->
                    FilterChip(
                        selected = state.selectedTab == tab,
                        onClick = {
                            haptics.performSelection()
                            viewModel.selectTab(tab)
                        },
                        label = { Text(label) }
                    )
                }
            }

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveLoadingIndicator()
                    }
                }
                state.cards.isEmpty() -> {
                    ExpressiveEmptyState(
                        title = when (state.selectedTab) {
                            ReviewTab.DUE -> "All caught up"
                            ReviewTab.OVERDUE -> "No overdue reminders"
                            ReviewTab.UPCOMING -> "No upcoming reminders"
                            ReviewTab.DORMANT -> "Dormant queue is empty"
                        },
                        subtitle = "Items with reminders or resurfaced schedules appear here automatically.",
                        iconPainter = painterResource(R.drawable.round_calendar_clock_24)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        val total = state.cards.size
                        itemsIndexed(state.cards, key = { _, card -> card.item.id }) { index, card ->
                            ReviewItemCard(
                                index = index,
                                total = total,
                                card = card,
                                onMarkReviewed = {
                                    haptics.performConfirm()
                                    viewModel.applyDecision(card.policy, ReviewDecision.MARK_REVIEWED)
                                },
                                onRemindLater = {
                                    haptics.performSelection()
                                    viewModel.applyDecision(card.policy, ReviewDecision.REMIND_LATER)
                                },
                                onKeep = {
                                    haptics.performSelection()
                                    viewModel.applyDecision(card.policy, ReviewDecision.KEEP)
                                },
                                onChangePriority = { priority ->
                                    haptics.performSelection()
                                    viewModel.applyDecision(
                                        card.policy,
                                        ReviewDecision.CHANGE_PRIORITY,
                                        newPriority = priority
                                    )
                                },
                                onDisable = {
                                    haptics.performToggle()
                                    viewModel.applyDecision(card.policy, ReviewDecision.DISABLE_REMINDERS)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewItemCard(
    index: Int,
    total: Int,
    card: ReviewCardModel,
    onMarkReviewed: () -> Unit,
    onRemindLater: () -> Unit,
    onKeep: () -> Unit,
    onChangePriority: (String) -> Unit,
    onDisable: () -> Unit
) {
    val dateFormatter = LocalDateFormatter.current
    var priorityMenuExpanded by remember { mutableStateOf(false) }

    ExpressiveGroupedCard(index = index, count = total) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Surface(
                        color = if (card.isOverdue) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (card.isOverdue) "Overdue" else card.policy.priority,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (card.isOverdue) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (card.policy.deferralCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "Deferred ${card.policy.deferralCount}/${ResurfacingStateMachine.DEFERRALS_BEFORE_DORMANT}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                card.policy.nextTriggerAt?.let { triggerAt ->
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
                text = card.item.previewText.ifBlank { "(Untitled item)" },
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
                    onClick = onMarkReviewed,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Mark Reviewed")
                }
                FilledTonalButton(
                    onClick = onRemindLater,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Snooze +1d")
                }
                OutlinedButton(
                    onClick = onKeep,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Keep")
                }
                Box {
                    AssistChip(
                        onClick = { priorityMenuExpanded = true },
                        label = { Text("Priority: ${card.policy.priority}") }
                    )
                    DropdownMenu(
                        expanded = priorityMenuExpanded,
                        onDismissRequest = { priorityMenuExpanded = false }
                    ) {
                        listOf(
                            ItemPriority.CRITICAL,
                            ItemPriority.HIGH,
                            ItemPriority.NORMAL,
                            ItemPriority.LOW
                        ).forEach { priority ->
                            DropdownMenuItem(
                                text = { Text(priority) },
                                onClick = {
                                    priorityMenuExpanded = false
                                    onChangePriority(priority)
                                }
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onDisable,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Disable")
                }
            }
        }
    }
}
