package com.iremindme.app.presentation.screen.messageshub

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iremindme.app.R
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.data.local.entity.CommandRouteEntity
import com.iremindme.app.data.local.entity.MessageRuleEntity
import com.iremindme.app.domain.reminder.ReminderTier
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.components.ShareActionsSheet
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.screen.timeline.components.QuickReminderPickerDialog
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.ConversationSummary
import com.iremindme.app.presentation.viewmodel.MessagesHubEvent
import com.iremindme.app.presentation.viewmodel.MessagesHubFilter
import com.iremindme.app.presentation.viewmodel.MessagesHubTab
import com.iremindme.app.presentation.viewmodel.MessagesHubViewMode
import com.iremindme.app.presentation.viewmodel.MessagesHubViewModel
import com.iremindme.app.presentation.viewmodel.SmsImportRange
import com.iremindme.app.util.SharePayload
import com.iremindme.app.util.SmsInboxReader
import com.iremindme.app.util.toast
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesHubScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MessagesHubViewModel = koinViewModel(),
    onOpenUpcomingApps: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalAppHaptics.current
    val snackbarHostState = remember { SnackbarHostState() }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    val uiState by viewModel.uiState.collectAsState()
    val activeTab = uiState.activeTab
    val activeTabLabel = stringResource(activeTab.labelRes)

    var replyTarget by remember { mutableStateOf<CapturedMessageEntity?>(null) }
    var reminderTarget by remember { mutableStateOf<CapturedMessageEntity?>(null) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showRulesSheet by remember { mutableStateOf(false) }
    var showCommandsDialog by remember { mutableStateOf(false) }
    var showSmsImportDialog by remember { mutableStateOf(false) }
    var editingRuleDraft by remember { mutableStateOf<MessageRuleEntity?>(null) }

    var isNotificationAccessEnabled by remember {
        mutableStateOf(
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        )
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isNotificationAccessEnabled =
                    NotificationManagerCompat.getEnabledListenerPackages(context)
                        .contains(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MessagesHubEvent.ShowToast -> {
                    val message = if (event.formatArgs.isEmpty()) {
                        context.getString(event.messageRes)
                    } else {
                        context.getString(event.messageRes, *event.formatArgs.toTypedArray())
                    }
                    context.toast(message)
                }

                is MessagesHubEvent.ShowMessage -> {
                    context.toast(event.message)
                }

                MessagesHubEvent.ShowUndoDelete -> {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.messages_hub_message_deleted),
                        actionLabel = context.getString(R.string.common_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDeleteMessage()
                    }
                }
            }
        }
    }

    val importTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importWhatsAppExport(uri)
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showSmsImportDialog = true
        } else {
            viewModel.onSmsPermissionDenied()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = uiState.selectedConversationTitle
                            ?: stringResource(R.string.messages_hub_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    HintTooltip(stringResource(R.string.common_back)) {
                        IconButton(
                            onClick = {
                                if (uiState.selectedConversationTitle != null) {
                                    viewModel.closeConversation()
                                } else {
                                    onNavigateBack()
                                }
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_arrow_back_24),
                                contentDescription = stringResource(R.string.common_back)
                            )
                        }
                    }
                },
                actions = {
                    if (onOpenUpcomingApps != null && uiState.selectedConversationTitle == null) {
                        HintTooltip("App compatibility") {
                            IconButton(onClick = onOpenUpcomingApps) {
                                Icon(
                                    painter = painterResource(R.drawable.round_info_24),
                                    contentDescription = "App compatibility"
                                )
                            }
                        }
                    }
                    if (uiState.messages.isNotEmpty() && uiState.selectedConversationTitle == null) {
                        TextButton(
                            onClick = { showClearConfirmDialog = true },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text(
                                text = stringResource(R.string.common_clear),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            if (uiState.selectedConversationTitle == null) {
                PrimaryTabRow(selectedTabIndex = uiState.selectedTabIndex) {
                    MessagesHubTab.entries.forEachIndexed { index, tab ->
                        Tab(
                            selected = uiState.selectedTabIndex == index,
                            onClick = {
                                haptics.performSelection()
                                viewModel.selectTab(index)
                            },
                            text = { Text(stringResource(tab.labelRes)) }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (activeTab) {
                                MessagesHubTab.WHATSAPP -> {
                                    FilledTonalButton(
                                        onClick = {
                                            try {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            } catch (_: ActivityNotFoundException) {
                                                context.toast(
                                                    context.getString(
                                                        R.string.messages_hub_notification_settings_unavailable
                                                    )
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = Spacing.minTouchTarget)
                                    ) {
                                        Text(
                                            stringResource(
                                                if (isNotificationAccessEnabled) {
                                                    R.string.messages_hub_manage_notification_access
                                                } else {
                                                    R.string.messages_hub_enable_notification_access
                                                }
                                            )
                                        )
                                    }
                                }

                                MessagesHubTab.SMS -> {
                                    FilledTonalButton(
                                        onClick = {
                                            if (SmsInboxReader.hasReadSmsPermission(context)) {
                                                showSmsImportDialog = true
                                            } else {
                                                smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = Spacing.minTouchTarget)
                                    ) {
                                        Text(stringResource(R.string.messages_hub_sync_sms_inbox))
                                    }
                                }

                                MessagesHubTab.IMPORTED -> {
                                    FilledTonalButton(
                                        onClick = { importTxtLauncher.launch(arrayOf("text/plain", "*/*")) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = Spacing.minTouchTarget)
                                    ) {
                                        Text(stringResource(R.string.messages_hub_import_whatsapp_txt))
                                    }
                                }
                            }
                        }
                    }

                    // Quick access row for local Rules & P1/P2/P3 Command routes
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        item(key = "rules_chip") {
                            FilterChip(
                                selected = showRulesSheet,
                                onClick = {
                                    haptics.performSelection()
                                    showRulesSheet = true
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_filter_list_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text("Rules (${uiState.rules.count { it.isEnabled }})") }
                            )
                        }
                        item(key = "commands_chip") {
                            FilterChip(
                                selected = showCommandsDialog,
                                onClick = {
                                    haptics.performSelection()
                                    showCommandsDialog = true
                                },
                                label = {
                                    Text("Commands P1–P3 (${uiState.commandRoutes.count { it.isEnabled }})")
                                }
                            )
                        }
                    }

                    Text(
                        text = stringResource(
                            when (activeTab) {
                                MessagesHubTab.WHATSAPP -> R.string.messages_hub_whatsapp_source_info
                                MessagesHubTab.SMS -> R.string.messages_hub_sms_source_info
                                MessagesHubTab.IMPORTED -> R.string.messages_hub_imported_source_info
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xs)
                    )

                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        placeholder = {
                            Text(stringResource(R.string.messages_hub_search_placeholder, activeTabLabel))
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.round_search_24),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                    Icon(
                                        painter = painterResource(R.drawable.round_close_24),
                                        contentDescription = stringResource(R.string.common_clear),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        item(key = "view_mode") {
                            FilterChip(
                                selected = uiState.viewMode == MessagesHubViewMode.THREADS,
                                onClick = {
                                    haptics.performSelection()
                                    viewModel.toggleViewMode()
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (uiState.viewMode == MessagesHubViewMode.THREADS) {
                                                R.string.messages_hub_view_threads
                                            } else {
                                                R.string.messages_hub_view_all
                                            }
                                        )
                                    )
                                }
                            )
                        }
                        items(MessagesHubFilter.entries, key = { it.name }) { filter ->
                            FilterChip(
                                selected = uiState.activeFilter == filter,
                                onClick = {
                                    haptics.performSelection()
                                    viewModel.selectFilter(filter)
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.messages_hub_filter_count,
                                            stringResource(filter.labelRes),
                                            uiState.filterCounts[filter] ?: 0
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }

            when {
                uiState.selectedConversationTitle != null -> {
                    if (uiState.activeThreadMessages.isEmpty()) {
                        ExpressiveEmptyState(
                            iconPainter = painterResource(R.drawable.round_chat_bubble_outline_24),
                            title = stringResource(R.string.messages_hub_empty_filtered_title),
                            subtitle = stringResource(R.string.messages_hub_empty_filtered_subtitle),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = padding.calculateBottomPadding())
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = Spacing.md,
                                end = Spacing.md,
                                top = Spacing.xs,
                                bottom = padding.calculateBottomPadding() + Spacing.lg
                            ),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            items(uiState.activeThreadMessages, key = { it.id }) { msg ->
                                ThreadMessageBubble(
                                    msg = msg,
                                    dateFormat = dateFormat,
                                    onSave = {
                                        haptics.performConfirm()
                                        viewModel.saveToVault(msg)
                                    },
                                    onRemind = { reminderTarget = msg },
                                    onReply = { replyTarget = msg },
                                    onToggleStar = {
                                        haptics.performSelection()
                                        viewModel.toggleStar(msg)
                                    },
                                    onCreateRule = {
                                        editingRuleDraft = viewModel.buildRuleDraftFromMessage(msg)
                                    },
                                    onDelete = { viewModel.deleteMessage(msg.id) }
                                )
                            }
                        }
                    }
                }

                uiState.filteredMessages.isEmpty() -> {
                    val isFilteredEmpty = uiState.messages.isNotEmpty()
                    ExpressiveEmptyState(
                        iconPainter = painterResource(R.drawable.round_chat_bubble_outline_24),
                        title = if (isFilteredEmpty) {
                            stringResource(R.string.messages_hub_empty_filtered_title)
                        } else {
                            stringResource(R.string.messages_hub_empty_title, activeTabLabel)
                        },
                        subtitle = if (isFilteredEmpty) {
                            stringResource(R.string.messages_hub_empty_filtered_subtitle)
                        } else {
                            stringResource(
                                when (activeTab) {
                                    MessagesHubTab.WHATSAPP -> R.string.messages_hub_empty_whatsapp
                                    MessagesHubTab.SMS -> R.string.messages_hub_empty_sms
                                    MessagesHubTab.IMPORTED -> R.string.messages_hub_empty_imported
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = padding.calculateBottomPadding())
                    )
                }

                uiState.viewMode == MessagesHubViewMode.THREADS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Spacing.md,
                            end = Spacing.md,
                            bottom = padding.calculateBottomPadding() + Spacing.lg
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        items(uiState.conversationSummaries, key = { it.title }) { summary ->
                            ConversationSummaryCard(
                                summary = summary,
                                dateFormat = dateFormat,
                                onClick = {
                                    haptics.performSelection()
                                    viewModel.openConversation(summary.title)
                                }
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Spacing.md,
                            end = Spacing.md,
                            bottom = padding.calculateBottomPadding() + Spacing.lg
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        items(uiState.filteredMessages, key = { it.id }) { msg ->
                            MessageCard(
                                msg = msg,
                                dateFormat = dateFormat,
                                onSave = {
                                    haptics.performConfirm()
                                    viewModel.saveToVault(msg)
                                },
                                onRemind = { reminderTarget = msg },
                                onReply = { replyTarget = msg },
                                onToggleStar = {
                                    haptics.performSelection()
                                    viewModel.toggleStar(msg)
                                },
                                onCreateRule = {
                                    editingRuleDraft = viewModel.buildRuleDraftFromMessage(msg)
                                },
                                onDelete = { viewModel.deleteMessage(msg.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(stringResource(R.string.messages_hub_clear_dialog_title, activeTabLabel)) },
            text = { Text(stringResource(R.string.messages_hub_clear_dialog_body, activeTabLabel)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        viewModel.clearActiveTab()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.common_clear),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showRulesSheet) {
        RulesManagementSheet(
            rules = uiState.rules,
            onDismiss = { showRulesSheet = false },
            onAddRule = {
                editingRuleDraft = MessageRuleEntity(
                    id = "rule_${UUID.randomUUID().toString().take(8)}",
                    name = "",
                    sourceApp = null,
                    includePhrases = "",
                    excludePhrases = "",
                    destinationSpaceId = "inbox",
                    tier = ReminderTier.TODAY.storageValue,
                    priorityOrder = uiState.rules.size,
                    isEnabled = true
                )
            },
            onEditRule = { rule -> editingRuleDraft = rule },
            onToggleEnabled = viewModel::toggleRuleEnabled,
            onMoveUp = viewModel::moveRuleUp,
            onMoveDown = viewModel::moveRuleDown,
            onDeleteRule = viewModel::deleteRule,
            onAddExamples = viewModel::addExampleRules,
            onPreviewApply = viewModel::previewApplyRulesToExisting
        )
    }

    uiState.ruleApplyPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRuleApplyPreview,
            title = { Text("Apply rules to existing messages") },
            text = {
                Text(
                    "Enabled rules match ${preview.matchedCount} of ${preview.totalMessages} local messages. " +
                        "Continue to tag matching messages with their rule name and reason?"
                )
            },
            confirmButton = {
                FilledTonalButton(
                    onClick = viewModel::confirmApplyRulesToExisting,
                    enabled = preview.matchedCount > 0
                ) {
                    Text("Tag ${preview.matchedCount} matches")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRuleApplyPreview) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    editingRuleDraft?.let { draft ->
        RuleEditorDialog(
            initialRule = draft,
            onDismiss = { editingRuleDraft = null },
            onSave = { updated ->
                viewModel.saveRule(updated)
                editingRuleDraft = null
            }
        )
    }

    if (showCommandsDialog) {
        CommandRoutesDialog(
            routes = uiState.commandRoutes,
            onDismiss = { showCommandsDialog = false },
            onSaveSmsDefault = viewModel::setSmsDefaultRoute,
            onAddConversationRoute = viewModel::addConversationRoute,
            onToggleRoute = viewModel::toggleCommandRouteEnabled,
            onDeleteRoute = viewModel::deleteCommandRoute
        )
    }

    if (showSmsImportDialog) {
        SmsImportDialog(
            isRunning = uiState.smsImportProgress.isRunning,
            readCount = uiState.smsImportProgress.readCount,
            onDismiss = {
                if (!uiState.smsImportProgress.isRunning) {
                    showSmsImportDialog = false
                }
            },
            onStartImport = { range ->
                viewModel.syncSmsInbox(range)
            },
            onCancelImport = {
                viewModel.cancelSmsImport()
            }
        )
    }

    replyTarget?.let { msg ->
        ShareActionsSheet(
            payload = SharePayload(
                title = stringResource(R.string.messages_hub_reply_prefix, msg.sender),
                body = ""
            ),
            onDismiss = { replyTarget = null }
        )
    }

    reminderTarget?.let { msg ->
        QuickReminderPickerDialog(
            currentTriggerAt = System.currentTimeMillis() + 3_600_000L,
            onDismiss = { reminderTarget = null },
            onSetReminder = { triggerAt ->
                reminderTarget = null
                if (triggerAt != null) {
                    viewModel.scheduleReminder(msg, triggerAt)
                }
            }
        )
    }
}

@Composable
private fun ConversationSummaryCard(
    summary: ConversationSummary,
    dateFormat: DateFormat,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(Spacing.xs))
                Text(
                    text = dateFormat.format(Date(summary.latestMessage.receivedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Text(
                text = "${summary.latestMessage.sender}: ${summary.latestMessage.body}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = stringResource(R.string.messages_hub_thread_count, summary.messageCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (summary.remindedCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = stringResource(R.string.messages_hub_reminded_count, summary.remindedCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (summary.unsavedCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = stringResource(
                                R.string.messages_hub_unsaved_count,
                                summary.unsavedCount
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageCard(
    msg: CapturedMessageEntity,
    dateFormat: DateFormat,
    onSave: () -> Unit,
    onRemind: () -> Unit,
    onReply: () -> Unit,
    onToggleStar: () -> Unit,
    onCreateRule: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${msg.sender} · ${msg.conversationTitle}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(Spacing.xs))
                Text(
                    text = dateFormat.format(Date(msg.receivedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Text(
                text = msg.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            MessageMetadataBadges(msg)
            Spacer(Modifier.height(2.dp))
            MessageActionsRow(
                msg = msg,
                onSave = onSave,
                onRemind = onRemind,
                onReply = onReply,
                onToggleStar = onToggleStar,
                onCreateRule = onCreateRule,
                onDelete = onDelete
            )
        }
    }
}

@Composable
private fun ThreadMessageBubble(
    msg: CapturedMessageEntity,
    dateFormat: DateFormat,
    onSave: () -> Unit,
    onRemind: () -> Unit,
    onReply: () -> Unit,
    onToggleStar: () -> Unit,
    onCreateRule: () -> Unit,
    onDelete: () -> Unit
) {
    val containerColor = if (msg.isFromMe) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (msg.isFromMe) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (msg.isFromMe) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(
                modifier = Modifier.padding(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg.sender,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.size(Spacing.sm))
                    Text(
                        text = dateFormat.format(Date(msg.receivedAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.72f)
                    )
                }
                Text(
                    text = msg.body,
                    style = MaterialTheme.typography.bodyMedium
                )
                MessageMetadataBadges(msg)
                MessageActionsRow(
                    msg = msg,
                    onSave = onSave,
                    onRemind = onRemind,
                    onReply = onReply,
                    onToggleStar = onToggleStar,
                    onCreateRule = onCreateRule,
                    onDelete = onDelete
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageMetadataBadges(msg: CapturedMessageEntity) {
    val hasRule = !msg.matchReason.isNullOrBlank()
    val hasCommand = !msg.commandTier.isNullOrBlank()
    if (!hasRule && !hasCommand) return

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(top = 2.dp)
    ) {
        if (hasCommand) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = "Command: ${msg.commandTier}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        if (hasRule) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = msg.matchReason.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageActionsRow(
    msg: CapturedMessageEntity,
    onSave: () -> Unit,
    onRemind: () -> Unit,
    onReply: () -> Unit,
    onToggleStar: () -> Unit,
    onCreateRule: () -> Unit,
    onDelete: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onToggleStar,
            modifier = Modifier.size(Spacing.minTouchTarget)
        ) {
            Icon(
                painter = painterResource(R.drawable.round_star_24),
                contentDescription = if (msg.isStarred) "Unstar message" else "Star message",
                tint = if (msg.isStarred) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                }
            )
        }
        OutlinedButton(
            onClick = onSave,
            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
        ) {
            Text(
                stringResource(
                    if (msg.isSavedToVault) R.string.messages_hub_saved else R.string.messages_hub_save
                )
            )
        }
        OutlinedButton(
            onClick = onRemind,
            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
        ) {
            Text(
                stringResource(
                    if (msg.reminderItemId != null) R.string.messages_hub_reminded else R.string.messages_hub_remind
                )
            )
        }
        TextButton(
            onClick = onCreateRule,
            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
        ) {
            Text("Create rule")
        }
        TextButton(
            onClick = onReply,
            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
        ) {
            Text(stringResource(R.string.common_reply))
        }
        TextButton(
            onClick = onDelete,
            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
        ) {
            Text(
                text = stringResource(R.string.common_delete),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RulesManagementSheet(
    rules: List<MessageRuleEntity>,
    onDismiss: () -> Unit,
    onAddRule: () -> Unit,
    onEditRule: (MessageRuleEntity) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onDeleteRule: (String) -> Unit,
    onAddExamples: () -> Unit,
    onPreviewApply: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Local message rules",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Rules run on-device in order. First enabled match wins; exclusions always override includes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                FilledTonalButton(
                    onClick = onAddRule,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_add_24),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(Spacing.xs))
                    Text("New rule")
                }
                OutlinedButton(
                    onClick = onAddExamples,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Add examples")
                }
                OutlinedButton(
                    onClick = onPreviewApply,
                    enabled = rules.any { it.isEnabled },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Preview & apply")
                }
            }

            if (rules.isEmpty()) {
                Text(
                    text = "No rules yet. Create a rule or add disabled example templates to get started.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.md)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    itemsIndexed(rules, key = { _, rule -> rule.id }) { index, rule ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rule.name.ifBlank { "Untitled rule" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val summary = buildString {
                                            append(rule.sourceApp ?: "Any source")
                                            append(" · ")
                                            append(rule.tier)
                                            if (rule.isExample) append(" · Example")
                                        }
                                        Text(
                                            text = summary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = rule.isEnabled,
                                        onCheckedChange = { enabled -> onToggleEnabled(rule.id, enabled) }
                                    )
                                }
                                if (rule.includePhrases.isNotBlank()) {
                                    Text(
                                        text = "Include: ${rule.includePhrases}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (rule.excludePhrases.isNotBlank()) {
                                    Text(
                                        text = "Exclude: ${rule.excludePhrases}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onMoveUp(rule.id) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(Spacing.minTouchTarget)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_keyboard_arrow_up_24),
                                            contentDescription = "Move rule up"
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveDown(rule.id) },
                                        enabled = index < rules.lastIndex,
                                        modifier = Modifier.size(Spacing.minTouchTarget)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_keyboard_arrow_down_24),
                                            contentDescription = "Move rule down"
                                        )
                                    }
                                    IconButton(
                                        onClick = { onEditRule(rule) },
                                        modifier = Modifier.size(Spacing.minTouchTarget)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_edit_24),
                                            contentDescription = "Edit rule"
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteRule(rule.id) },
                                        modifier = Modifier.size(Spacing.minTouchTarget)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_delete_24),
                                            contentDescription = "Delete rule",
                                            tint = MaterialTheme.colorScheme.error
                                        )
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
private fun RuleEditorDialog(
    initialRule: MessageRuleEntity,
    onDismiss: () -> Unit,
    onSave: (MessageRuleEntity) -> Unit
) {
    var name by remember(initialRule.id) { mutableStateOf(initialRule.name) }
    var sourceApp by remember(initialRule.id) { mutableStateOf(initialRule.sourceApp.orEmpty()) }
    var senderFilter by remember(initialRule.id) { mutableStateOf(initialRule.senderFilter.orEmpty()) }
    var conversationFilter by remember(initialRule.id) { mutableStateOf(initialRule.conversationFilter.orEmpty()) }
    var includePhrases by remember(initialRule.id) { mutableStateOf(initialRule.includePhrases) }
    var excludePhrases by remember(initialRule.id) { mutableStateOf(initialRule.excludePhrases) }
    var destinationSpaceId by remember(initialRule.id) { mutableStateOf(initialRule.destinationSpaceId) }
    var tier by remember(initialRule.id) { mutableStateOf(initialRule.tier) }
    var isEnabled by remember(initialRule.id) { mutableStateOf(initialRule.isEnabled) }

    val sourceOptions = listOf(
        "" to "Any",
        CapturedMessageSource.WHATSAPP to "WhatsApp",
        CapturedMessageSource.WHATSAPP_BUSINESS to "WA Biz",
        CapturedMessageSource.SMS to "SMS"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialRule.name.isBlank()) "Create message rule" else "Edit message rule") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Source app", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    sourceOptions.forEach { (value, label) ->
                        FilterChip(
                            selected = sourceApp.equals(value, ignoreCase = true),
                            onClick = { sourceApp = value },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = senderFilter,
                    onValueChange = { senderFilter = it },
                    label = { Text("Sender contains (comma/pipe separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = conversationFilter,
                    onValueChange = { conversationFilter = it },
                    label = { Text("Conversation contains") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = includePhrases,
                    onValueChange = { includePhrases = it },
                    label = { Text("Include phrases (comma/newline/pipe)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = excludePhrases,
                    onValueChange = { excludePhrases = it },
                    label = { Text("Exclude phrases (always override)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = destinationSpaceId,
                    onValueChange = { destinationSpaceId = it },
                    label = { Text("Destination Space ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Reminder tier", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    listOf(ReminderTier.TODAY, ReminderTier.THIS_WEEK, ReminderTier.LATER).forEach { option ->
                        FilterChip(
                            selected = tier.equals(option.storageValue, ignoreCase = true),
                            onClick = { tier = option.storageValue },
                            label = { Text(option.displayLabel) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable rule now", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = {
                    onSave(
                        initialRule.copy(
                            name = name.trim().ifBlank { "Untitled rule" },
                            sourceApp = sourceApp.trim().takeIf { it.isNotEmpty() },
                            senderFilter = senderFilter.trim().takeIf { it.isNotEmpty() },
                            conversationFilter = conversationFilter.trim().takeIf { it.isNotEmpty() },
                            includePhrases = includePhrases.trim(),
                            excludePhrases = excludePhrases.trim(),
                            destinationSpaceId = destinationSpaceId.trim().ifBlank { "inbox" },
                            tier = tier,
                            isEnabled = isEnabled
                        )
                    )
                }
            ) {
                Text("Save rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommandRoutesDialog(
    routes: List<CommandRouteEntity>,
    onDismiss: () -> Unit,
    onSaveSmsDefault: (enabled: Boolean, destinationSpaceId: String) -> Unit,
    onAddConversationRoute: (source: String, conversationKey: String, destinationSpaceId: String) -> Unit,
    onToggleRoute: (id: String, enabled: Boolean) -> Unit,
    onDeleteRoute: (id: String) -> Unit
) {
    val smsDefault = routes.firstOrNull {
        it.source.equals(CapturedMessageSource.SMS, ignoreCase = true) && it.conversationKey == "*"
    }
    var smsEnabled by remember(smsDefault?.isEnabled) { mutableStateOf(smsDefault?.isEnabled ?: false) }
    var smsSpaceId by remember(smsDefault?.destinationSpaceId) {
        mutableStateOf(smsDefault?.destinationSpaceId ?: "inbox")
    }

    var newSource by remember { mutableStateOf(CapturedMessageSource.WHATSAPP) }
    var newConversation by remember { mutableStateOf("") }
    var newSpaceId by remember { mutableStateOf("inbox") }

    val waRoutes = routes.filter {
        it.source.equals(CapturedMessageSource.WHATSAPP, ignoreCase = true) ||
            it.source.equals(CapturedMessageSource.WHATSAPP_BUSINESS, ignoreCase = true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Live commands (P1 / P2 / P3)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = "Only live messages starting with P1 (Today), P2 (This week), or P3 (Later) " +
                        "followed by space or colon trigger routing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("SMS default route (*)", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = smsEnabled,
                                onCheckedChange = { enabled ->
                                    smsEnabled = enabled
                                    onSaveSmsDefault(enabled, smsSpaceId)
                                }
                            )
                        }
                        OutlinedTextField(
                            value = smsSpaceId,
                            onValueChange = { smsSpaceId = it },
                            label = { Text("SMS destination Space") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            onClick = { onSaveSmsDefault(smsEnabled, smsSpaceId) },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                        ) {
                            Text("Save SMS route")
                        }
                    }
                }

                Text(
                    text = "WhatsApp allowlisted chats (exact match)",
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    FilterChip(
                        selected = newSource == CapturedMessageSource.WHATSAPP,
                        onClick = { newSource = CapturedMessageSource.WHATSAPP },
                        label = { Text("WhatsApp") }
                    )
                    FilterChip(
                        selected = newSource == CapturedMessageSource.WHATSAPP_BUSINESS,
                        onClick = { newSource = CapturedMessageSource.WHATSAPP_BUSINESS },
                        label = { Text("WA Business") }
                    )
                }
                OutlinedTextField(
                    value = newConversation,
                    onValueChange = { newConversation = it },
                    label = { Text("Exact conversation title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newSpaceId,
                    onValueChange = { newSpaceId = it },
                    label = { Text("Destination Space") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(
                    onClick = {
                        onAddConversationRoute(newSource, newConversation, newSpaceId)
                        newConversation = ""
                    },
                    enabled = newConversation.isNotBlank(),
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Add allowlisted chat")
                }

                waRoutes.forEach { route ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = route.conversationKey,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${route.source} → ${route.destinationSpaceId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = route.isEnabled,
                                onCheckedChange = { enabled -> onToggleRoute(route.id, enabled) }
                            )
                            IconButton(
                                onClick = { onDeleteRoute(route.id) },
                                modifier = Modifier.size(Spacing.minTouchTarget)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.round_delete_24),
                                    contentDescription = "Delete route",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmsImportDialog(
    isRunning: Boolean,
    readCount: Int,
    onDismiss: () -> Unit,
    onStartImport: (SmsImportRange) -> Unit,
    onCancelImport: () -> Unit
) {
    var selectedRange by remember { mutableStateOf(SmsImportRange.LAST_30_DAYS) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.messages_hub_sync_sms_inbox)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = "Choose how far back to import SMS messages locally. " +
                        "You can cancel at any time while reading.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    SmsImportRange.entries.forEach { range ->
                        FilterChip(
                            selected = selectedRange == range,
                            onClick = { if (!isRunning) selectedRange = range },
                            label = { Text(range.label) }
                        )
                    }
                }
                if (isRunning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Read $readCount messages…",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        },
        confirmButton = {
            if (isRunning) {
                FilledTonalButton(
                    onClick = onCancelImport,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            } else {
                FilledTonalButton(
                    onClick = { onStartImport(selectedRange) },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Import SMS")
                }
            }
        },
        dismissButton = {
            if (!isRunning) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    )
}
