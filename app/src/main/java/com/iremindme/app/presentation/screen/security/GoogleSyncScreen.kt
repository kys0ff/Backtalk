package com.iremindme.app.presentation.screen.security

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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.data.local.entity.GoogleSyncOutboxEntity
import com.iremindme.app.data.local.entity.GoogleSyncState
import com.iremindme.app.data.local.entity.GoogleSyncTarget
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.components.expressive.ExpressiveLoadingIndicator
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.GoogleSyncSpaceRowUiModel
import com.iremindme.app.presentation.viewmodel.GoogleSyncViewModel
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleSyncScreen(
    onNavigateBack: () -> Unit,
    viewModel: GoogleSyncViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current
    var showResetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Google Tasks & Calendar") },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptics.performSelection()
                            onNavigateBack()
                        },
                        modifier = Modifier.sizeIn(
                            minWidth = Spacing.minTouchTarget,
                            minHeight = Spacing.minTouchTarget,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_arrow_back_24),
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                ExpressiveLoadingIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    horizontal = Spacing.lg,
                    vertical = Spacing.md,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item(key = "connection_status") {
                    ConnectionStatusCard(
                        oauthClientConfigured = state.oauthClientConfigured,
                        onDisconnectClick = {
                            haptics.performSelection()
                            showResetDialog = true
                        },
                    )
                }

                item(key = "spaces_header") {
                    Spacer(Modifier.height(Spacing.xs))
                    SectionHeader(
                        title = "Space destinations",
                        subtitle = "Choose where reminders in each Space may sync.",
                    )
                }

                if (state.spaces.isEmpty()) {
                    item(key = "spaces_empty") {
                        ExpressiveGroupedCard(index = 0, count = 1) {
                            Text(
                                text = "No active Spaces yet. Create a Space to configure optional sync targets.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(Spacing.lg),
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = state.spaces,
                        key = { _, space -> "space_${space.spaceId}" },
                    ) { index, space ->
                        SpaceSyncCard(
                            space = space,
                            index = index,
                            count = state.spaces.size,
                            onTargetSelected = { target ->
                                haptics.performSelection()
                                viewModel.setSpaceTarget(space.spaceId, target)
                            },
                            onIncludePaymentDetailsChanged = { include ->
                                haptics.performToggle()
                                viewModel.setSpaceIncludePaymentDetails(space.spaceId, include)
                            },
                        )
                    }
                }

                item(key = "outbox_header") {
                    Spacer(Modifier.height(Spacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionHeader(
                                title = "Sync health & outbox",
                                subtitle = "${state.pendingOutbox.size} pending item${if (state.pendingOutbox.size == 1) "" else "s"}",
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.performSelection()
                                viewModel.retryQueued()
                            },
                            enabled = !state.isFlushing,
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_refresh_24),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(if (state.isFlushing) "Syncing…" else "Retry queued")
                        }
                    }
                }

                if (state.pendingOutbox.isEmpty()) {
                    item(key = "outbox_empty") {
                        ExpressiveGroupedCard(index = 0, count = 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.round_check_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "No pending sync actions in the offline outbox.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = state.pendingOutbox,
                        key = { _, entry -> "outbox_${entry.id}" },
                    ) { index, entry ->
                        OutboxEntryCard(
                            entry = entry,
                            index = index,
                            count = state.pendingOutbox.size,
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(Spacing.xl))
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.round_link_off_24),
                    contentDescription = null,
                )
            },
            title = { Text("Disconnect & reset sync?") },
            text = {
                Text(
                    "This clears Google sync links and queued outbox actions on this device. " +
                        "Your local vault items, Spaces, and reminders will not be deleted.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.performConfirm()
                        viewModel.disconnectAndReset()
                        showResetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text("Reset sync")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ConnectionStatusCard(
    oauthClientConfigured: Boolean,
    onDisconnectClick: () -> Unit,
) {
    ExpressiveGroupedCard(index = 0, count = 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(
                    painter = painterResource(
                        if (oauthClientConfigured) R.drawable.round_sync_24
                        else R.drawable.round_sync_problem_24,
                    ),
                    contentDescription = null,
                    tint = if (oauthClientConfigured) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                )
                Text(
                    text = "Optional Google Sync",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(
                    label = if (oauthClientConfigured) "Configured" else "Not configured",
                    isWarning = !oauthClientConfigured,
                )
            }

            Text(
                text = "No Google account is required for core offline vault, reminder, or backup features. " +
                    "When enabled with a configured OAuth client, iRemindMe requests least-privilege access only " +
                    "to Google Tasks (tasks) and Google Calendar events (calendar.events).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!oauthClientConfigured) {
                Surface(
                    shape = RoundedCornerShape(Spacing.sm),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_info_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "No live Google OAuth client ID is configured in this source build. " +
                                "Sign-in is disabled until configured; you can still pre-set per-Space privacy defaults below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDisconnectClick,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_link_off_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Disconnect / Reset")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpaceSyncCard(
    space: GoogleSyncSpaceRowUiModel,
    index: Int,
    count: Int,
    onTargetSelected: (String) -> Unit,
    onIncludePaymentDetailsChanged: (Boolean) -> Unit,
) {
    ExpressiveGroupedCard(index = index, count = count) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(
                    painter = painterResource(R.drawable.round_folder_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = space.spaceName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (space.isDefault) {
                    StatusBadge(label = "Default", isWarning = false)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                val options = listOf(
                    GoogleSyncTarget.NONE to "Off",
                    GoogleSyncTarget.TASKS to "Tasks",
                    GoogleSyncTarget.CALENDAR to "Calendar",
                    GoogleSyncTarget.BOTH to "Both",
                )
                options.forEach { (target, label) ->
                    FilterChip(
                        selected = space.providerTarget == target,
                        onClick = { onTargetSelected(target) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.minTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = Spacing.md)) {
                    Text(
                        text = "Include payment details",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (space.includePaymentDetails) {
                            "Warning: amounts, payment labels, receipts, and source text may be sent to Google."
                        } else {
                            "Default off: payment amounts, labels, receipts, and message bodies stay local."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (space.includePaymentDetails) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Switch(
                    checked = space.includePaymentDetails,
                    onCheckedChange = onIncludePaymentDetailsChanged,
                )
            }
        }
    }
}

@Composable
private fun OutboxEntryCard(
    entry: GoogleSyncOutboxEntity,
    index: Int,
    count: Int,
) {
    val isWarning = entry.status == GoogleSyncState.NEEDS_ATTENTION ||
        entry.status == GoogleSyncState.RECONNECT ||
        entry.status == GoogleSyncState.REMOTE_MISSING
    ExpressiveGroupedCard(index = index, count = count) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${entry.operation} • ${entry.providerTarget}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(label = entry.status, isWarning = isWarning)
            }
            Text(
                text = "Item: ${entry.itemId} • Attempts: ${entry.attemptCount}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!entry.lastError.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_warning_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = entry.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusBadge(
    label: String,
    isWarning: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isWarning) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (isWarning) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        )
    }
}
