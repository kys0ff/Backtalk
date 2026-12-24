package com.iremindme.app.presentation.screen.messageshub

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.iremindme.app.R
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.components.ShareActionsSheet
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.presentation.screen.timeline.components.QuickReminderPickerDialog
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.util.SharePayload
import com.iremindme.app.util.SmsInboxReader
import com.iremindme.app.util.WhatsAppChatExportParser
import com.iremindme.app.util.toast
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private enum class MessagesHubTab(val label: String, val sources: List<String>) {
    WHATSAPP("WhatsApp", listOf(CapturedMessageSource.WHATSAPP, CapturedMessageSource.WHATSAPP_BUSINESS)),
    SMS("SMS", listOf(CapturedMessageSource.SMS)),
    IMPORTED("Imported", listOf(CapturedMessageSource.IMPORTED_WHATSAPP))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesHubScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    capturedMessageDao: CapturedMessageDao = koinInject(),
    captureUseCases: CaptureUseCases = koinInject(),
    alarmScheduler: AlarmScheduler = koinInject()
) {
    val context = LocalContext.current
    val haptics = LocalAppHaptics.current
    val scope = rememberCoroutineScope()
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<CapturedMessageEntity?>(null) }
    var reminderTarget by remember { mutableStateOf<CapturedMessageEntity?>(null) }

    val activeTab = MessagesHubTab.entries[selectedTabIndex]
    val messagesFlow = remember(activeTab, searchQuery) {
        if (searchQuery.isBlank()) {
            capturedMessageDao.observeBySources(activeTab.sources)
        } else {
            capturedMessageDao.searchBySources(activeTab.sources, searchQuery.trim())
        }
    }
    val messages by messagesFlow.collectAsState(initial = emptyList())

    val isNotificationAccessEnabled = remember(selectedTabIndex) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    val importTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: return@runCatching 0
                    val title = uri.lastPathSegment?.substringAfterLast('/')?.removeSuffix(".txt") ?: "WhatsApp Chat"
                    val parsed = WhatsAppChatExportParser.parse(content, title)
                    capturedMessageDao.insertAll(parsed)
                    parsed.size
                }.getOrDefault(0)
            }
            context.toast(if (count > 0) "Imported $count messages" else "No WhatsApp messages found in file")
            if (count > 0) selectedTabIndex = 2
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            context.toast("SMS permission denied")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val res = SmsInboxReader.readRecentMessages(context)
            res.onSuccess { list ->
                withContext(Dispatchers.IO) { capturedMessageDao.insertAll(list) }
                context.toast("Synced ${list.size} SMS messages")
            }.onFailure {
                context.toast("Could not read SMS inbox")
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            LargeTopAppBar(
                title = { Text("Messages Hub") },
                navigationIcon = {
                    HintTooltip(stringResource(R.string.common_back)) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                painter = painterResource(R.drawable.round_arrow_back_24),
                                contentDescription = stringResource(R.string.common_back)
                            )
                        }
                    }
                },
                actions = {
                    if (messages.isNotEmpty()) {
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { capturedMessageDao.deleteBySources(activeTab.sources) }
                                context.toast("Cleared ${activeTab.label} history")
                            }
                        }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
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
            PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                MessagesHubTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = {
                            haptics.performSelection()
                            selectedTabIndex = index
                        },
                        text = { Text(tab.label) }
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
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (isNotificationAccessEnabled) "Notification Access ON" else "Enable Notification Access")
                                }
                            }
                            MessagesHubTab.SMS -> {
                                FilledTonalButton(
                                    onClick = {
                                        if (SmsInboxReader.hasReadSmsPermission(context)) {
                                            scope.launch {
                                                SmsInboxReader.readRecentMessages(context).onSuccess { list ->
                                                    withContext(Dispatchers.IO) { capturedMessageDao.insertAll(list) }
                                                    context.toast("Synced ${list.size} SMS messages")
                                                }
                                            }
                                        } else {
                                            smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Sync SMS Inbox")
                                }
                            }
                            MessagesHubTab.IMPORTED -> {
                                FilledTonalButton(
                                    onClick = { importTxtLauncher.launch(arrayOf("text/plain", "*/*")) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Import WhatsApp .txt")
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search ${activeTab.label} messages...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (messages.isEmpty()) {
                ExpressiveEmptyState(
                    iconPainter = painterResource(R.drawable.round_chat_bubble_outline_24),
                    title = "No ${activeTab.label} messages yet",
                    subtitle = when (activeTab) {
                        MessagesHubTab.WHATSAPP -> "Grant Notification Access above to capture incoming WhatsApp messages with your consent."
                        MessagesHubTab.SMS -> "Tap Sync SMS Inbox (optional permission) or enable Notification Access to view SMS here."
                        MessagesHubTab.IMPORTED -> "Export any chat from WhatsApp as .txt and import it here to search and set reminders."
                    },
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
                        bottom = padding.calculateBottomPadding() + Spacing.lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    items(messages, key = { it.id }) { msg ->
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
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    OutlinedButton(onClick = {
                                        haptics.performConfirm()
                                        scope.launch {
                                            val result = captureUseCases.captureQuickItem(
                                                spaceId = "inbox",
                                                text = "${msg.sender} (${msg.conversationTitle}):\n${msg.body}"
                                            )
                                            val item = result.getOrNull()
                                            if (item != null) {
                                                withContext(Dispatchers.IO) {
                                                    capturedMessageDao.markSaved(msg.id, item.id)
                                                }
                                                context.toast(if (msg.isSavedToVault) "Saved again to Inbox" else "Saved to Inbox")
                                            } else {
                                                context.toast("Could not save message")
                                            }
                                        }
                                    }) {
                                        Text(if (msg.isSavedToVault) "Saved" else "Save")
                                    }
                                    OutlinedButton(onClick = { reminderTarget = msg }) {
                                        Text(if (msg.reminderItemId != null) "Reminded" else "Remind")
                                    }
                                    TextButton(onClick = { replyTarget = msg }) {
                                        Text("Reply")
                                    }
                                    TextButton(onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { capturedMessageDao.deleteById(msg.id) }
                                        }
                                    }) {
                                        Text("Delete", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    replyTarget?.let { msg ->
        ShareActionsSheet(
            payload = SharePayload(
                title = "Re: ${msg.sender}",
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
                    scope.launch {
                        val result = captureUseCases.captureQuickItem(
                            spaceId = "inbox",
                            text = "${msg.sender} (${msg.conversationTitle}):\n${msg.body}",
                            reminderTriggerAt = triggerAt
                        )
                        val item = result.getOrNull()
                        if (item != null) {
                            alarmScheduler.scheduleItemReminder(item.id, triggerAt)
                            withContext(Dispatchers.IO) {
                                capturedMessageDao.markSaved(msg.id, item.id)
                                capturedMessageDao.markReminderSet(msg.id, item.id)
                            }
                            context.toast("Reminder scheduled")
                        } else {
                            context.toast("Could not schedule reminder")
                        }
                    }
                }
            }
        )
    }
}
