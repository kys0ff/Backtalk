package com.iremindme.app.presentation.screen.past

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.components.expressive.ExpressiveLoadingIndicator
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.PastItemsViewModel
import java.text.DateFormat
import java.util.Date
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastItemsScreen(
    onNavigateBack: () -> Unit,
    onOpenItem: (spaceId: String, itemId: String) -> Unit = { _, _ -> },
    viewModel: PastItemsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Past & Completed",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptics.performSelection()
                            onNavigateBack()
                        },
                        modifier = Modifier.size(Spacing.minTouchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_arrow_back_24),
                            contentDescription = "Back",
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ExpressiveLoadingIndicator()
                    }
                }

                uiState.items.isEmpty() -> {
                    ExpressiveEmptyState(
                        title = "No past or completed items",
                        subtitle = "Items marked past or completed appear here so you can review or reopen them anytime.",
                        iconPainter = painterResource(R.drawable.round_calendar_clock_24),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = Spacing.lg,
                            vertical = Spacing.md,
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    ) {
                        itemsIndexed(
                            items = uiState.items,
                            key = { _, item -> item.id },
                        ) { index, item ->
                            ExpressiveGroupedCard(
                                index = index,
                                count = uiState.items.size,
                            ) {
                                PastItemRow(
                                    item = item,
                                    onOpen = {
                                        haptics.performSelection()
                                        onOpenItem(item.spaceId, item.id)
                                    },
                                    onReopen = {
                                        haptics.performConfirm()
                                        viewModel.reopenItem(item.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PastItemRow(
    item: InformationItemEntity,
    onOpen: () -> Unit,
    onReopen: () -> Unit,
) {
    val isCompleted = item.status.equals("COMPLETED", ignoreCase = true)
    val statusLabel = if (isCompleted) "Completed" else "Past"
    val formattedDate = remember(item.updatedAt) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.updatedAt))
    }
    val displayTitle = item.title?.takeIf { it.isNotBlank() }
        ?: item.previewText.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
        ?: item.itemType.lowercase().replaceFirstChar { it.uppercase() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = statusLabel,
                isCompleted = isCompleted,
            )
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.previewText.isNotBlank() && item.previewText != displayTitle) {
                Text(
                    text = item.previewText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onReopen,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.round_refresh_24),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Spacing.xs))
                Text("Reopen")
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    isCompleted: Boolean,
) {
    val containerColor = if (isCompleted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (isCompleted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Icon(
                painter = painterResource(
                    if (isCompleted) R.drawable.round_check_24 else R.drawable.round_calendar_clock_24
                ),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
            )
        }
    }
}
