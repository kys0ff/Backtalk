package com.iremindme.app.presentation.viewmodel

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.R
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.dao.CommandRouteDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.MessageRuleDao
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.data.local.entity.CommandRouteEntity
import com.iremindme.app.data.local.entity.MessageRuleEntity
import com.iremindme.app.domain.messages.MessageRuleEngine
import com.iremindme.app.domain.messages.RuleMatchResult
import com.iremindme.app.domain.reminder.ReminderTier
import com.iremindme.app.domain.use_case.CaptureUseCases
import com.iremindme.app.util.SmsInboxReader
import com.iremindme.app.util.WhatsAppChatExportParser
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MessagesHubTab(
    @param:StringRes val labelRes: Int,
    val sources: List<String>
) {
    WHATSAPP(
        labelRes = R.string.messages_hub_tab_whatsapp,
        sources = listOf(CapturedMessageSource.WHATSAPP, CapturedMessageSource.WHATSAPP_BUSINESS)
    ),
    SMS(
        labelRes = R.string.messages_hub_tab_sms,
        sources = listOf(CapturedMessageSource.SMS)
    ),
    IMPORTED(
        labelRes = R.string.messages_hub_tab_imported,
        sources = listOf(CapturedMessageSource.IMPORTED_WHATSAPP)
    )
}

enum class MessagesHubFilter(@param:StringRes val labelRes: Int) {
    ALL(R.string.messages_hub_filter_all),
    UNSAVED(R.string.messages_hub_filter_unsaved),
    REMINDED(R.string.messages_hub_filter_reminded),
    CODES(R.string.messages_hub_filter_codes),
    LINKS(R.string.messages_hub_filter_links)
}

enum class MessagesHubViewMode {
    ALL,
    THREADS
}

enum class SmsImportRange(val label: String, val durationMs: Long?) {
    LAST_7_DAYS("Last 7 days", 7L * 24L * 60L * 60L * 1000L),
    LAST_30_DAYS("Last 30 days", 30L * 24L * 60L * 60L * 1000L),
    ALL_AVAILABLE("All available", null)
}

data class SmsImportProgress(
    val isRunning: Boolean = false,
    val readCount: Int = 0,
    val range: SmsImportRange = SmsImportRange.LAST_30_DAYS
)

data class RuleApplyPreview(
    val totalMessages: Int,
    val matchedCount: Int,
    val matches: List<Pair<String, RuleMatchResult>>
)

data class ConversationSummary(
    val title: String,
    val latestMessage: CapturedMessageEntity,
    val messageCount: Int,
    val unsavedCount: Int,
    val remindedCount: Int
)

data class MessagesHubUiState(
    val selectedTabIndex: Int = 0,
    val searchQuery: String = "",
    val activeFilter: MessagesHubFilter = MessagesHubFilter.ALL,
    val viewMode: MessagesHubViewMode = MessagesHubViewMode.THREADS,
    val selectedConversationTitle: String? = null,
    val messages: List<CapturedMessageEntity> = emptyList(),
    val filteredMessages: List<CapturedMessageEntity> = emptyList(),
    val filterCounts: Map<MessagesHubFilter, Int> = emptyMap(),
    val conversationSummaries: List<ConversationSummary> = emptyList(),
    val activeThreadMessages: List<CapturedMessageEntity> = emptyList(),
    val rules: List<MessageRuleEntity> = emptyList(),
    val commandRoutes: List<CommandRouteEntity> = emptyList(),
    val smsImportProgress: SmsImportProgress = SmsImportProgress(),
    val ruleApplyPreview: RuleApplyPreview? = null
) {
    val activeTab: MessagesHubTab
        get() = MessagesHubTab.entries.getOrElse(selectedTabIndex) { MessagesHubTab.WHATSAPP }
}

sealed interface MessagesHubEvent {
    data class ShowToast(
        @param:StringRes val messageRes: Int,
        val formatArgs: List<Any> = emptyList()
    ) : MessagesHubEvent

    data class ShowMessage(val message: String) : MessagesHubEvent

    data object ShowUndoDelete : MessagesHubEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesHubViewModel(
    application: Application,
    private val capturedMessageDao: CapturedMessageDao,
    private val captureUseCases: CaptureUseCases,
    private val alarmScheduler: AlarmScheduler,
    private val messageRuleDao: MessageRuleDao? = null,
    private val commandRouteDao: CommandRouteDao? = null,
    private val informationItemDao: InformationItemDao? = null
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MessagesHubUiState())
    val uiState: StateFlow<MessagesHubUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MessagesHubEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MessagesHubEvent> = _events.asSharedFlow()

    private var lastDeletedMessage: CapturedMessageEntity? = null
    private var smsImportJob: Job? = null

    init {
        viewModelScope.launch {
            _uiState
                .map { it.activeTab to it.searchQuery.trim() }
                .distinctUntilChanged()
                .flatMapLatest { (tab, query) ->
                    if (query.isBlank()) {
                        capturedMessageDao.observeBySources(tab.sources)
                    } else {
                        capturedMessageDao.searchBySources(tab.sources, query)
                    }
                }
                .flowOn(Dispatchers.IO)
                .collect { items ->
                    _uiState.update { state ->
                        state.withDerived(messages = items)
                    }
                }
        }

        messageRuleDao?.let { dao ->
            viewModelScope.launch {
                runCatching {
                    dao.observeAll()
                        .flowOn(Dispatchers.IO)
                        .collect { rules ->
                            _uiState.update { it.copy(rules = rules) }
                        }
                }
            }
        }

        commandRouteDao?.let { dao ->
            viewModelScope.launch {
                runCatching {
                    dao.observeAll()
                        .flowOn(Dispatchers.IO)
                        .collect { routes ->
                            _uiState.update { it.copy(commandRoutes = routes) }
                        }
                }
            }
        }
    }

    fun selectTab(index: Int) {
        val clamped = index.coerceIn(0, MessagesHubTab.entries.lastIndex)
        _uiState.update { state ->
            state.withDerived(selectedTabIndex = clamped, selectedConversationTitle = null)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectFilter(filter: MessagesHubFilter) {
        _uiState.update { state ->
            state.withDerived(activeFilter = filter)
        }
    }

    fun toggleViewMode() {
        _uiState.update { state ->
            val nextMode = if (state.viewMode == MessagesHubViewMode.THREADS) {
                MessagesHubViewMode.ALL
            } else {
                MessagesHubViewMode.THREADS
            }
            state.withDerived(viewMode = nextMode, selectedConversationTitle = null)
        }
    }

    fun openConversation(title: String) {
        _uiState.update { state ->
            state.withDerived(selectedConversationTitle = title)
        }
    }

    fun closeConversation() {
        _uiState.update { state ->
            state.withDerived(selectedConversationTitle = null)
        }
    }

    fun toggleStar(msg: CapturedMessageEntity) {
        val newStarred = !msg.isStarred
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                capturedMessageDao.setStarred(msg.id, newStarred)
                msg.savedItemId?.let { itemId ->
                    runCatching { informationItemDao?.updateFavorite(itemId, newStarred, now) }
                }
                val reminderItemId = msg.reminderItemId
                if (reminderItemId != null && reminderItemId != msg.savedItemId) {
                    runCatching { informationItemDao?.updateFavorite(reminderItemId, newStarred, now) }
                }
            }
        }
    }

    fun saveRule(rule: MessageRuleEntity) {
        val dao = messageRuleDao ?: return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val isNew = _uiState.value.rules.none { it.id == rule.id }
            val entity = if (isNew) {
                rule.copy(
                    priorityOrder = _uiState.value.rules.size,
                    createdAt = if (rule.createdAt == 0L) now else rule.createdAt,
                    updatedAt = now
                )
            } else {
                rule.copy(updatedAt = now)
            }
            withContext(Dispatchers.IO) {
                dao.upsert(entity)
            }
            _events.emit(MessagesHubEvent.ShowMessage("Saved rule \"${entity.name}\""))
        }
    }

    fun toggleRuleEnabled(id: String, enabled: Boolean) {
        val dao = messageRuleDao ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.setEnabled(id, enabled, System.currentTimeMillis())
            }
        }
    }

    fun moveRuleUp(id: String) {
        reorderRuleByOffset(id, -1)
    }

    fun moveRuleDown(id: String) {
        reorderRuleByOffset(id, 1)
    }

    private fun reorderRuleByOffset(id: String, offset: Int) {
        val dao = messageRuleDao ?: return
        val current = _uiState.value.rules
        val index = current.indexOfFirst { it.id == id }
        if (index == -1) return
        val targetIndex = (index + offset).coerceIn(0, current.lastIndex)
        if (targetIndex == index) return

        val reordered = current.toMutableList()
        val moved = reordered.removeAt(index)
        reordered.add(targetIndex, moved)
        val orderedIds = reordered.map { it.id }

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.reorder(orderedIds, System.currentTimeMillis())
            }
        }
    }

    fun deleteRule(id: String) {
        val dao = messageRuleDao ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.deleteById(id)
            }
            _events.emit(MessagesHubEvent.ShowMessage("Rule deleted"))
        }
    }

    fun addExampleRules() {
        val dao = messageRuleDao ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.insertAllIgnore(MessageRuleEngine.defaultExampleRules(System.currentTimeMillis()))
            }
            _events.emit(MessagesHubEvent.ShowMessage("Added 3 disabled example rules"))
        }
    }

    fun previewApplyRulesToExisting() {
        val dao = messageRuleDao ?: return
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) {
                val rules = dao.getEnabledSync()
                val allMessages = capturedMessageDao.getAllSync()
                val matches = allMessages.mapNotNull { msg ->
                    val match = MessageRuleEngine.evaluate(
                        source = msg.source,
                        sender = msg.sender,
                        conversationTitle = msg.conversationTitle,
                        body = msg.body,
                        rules = rules
                    )
                    if (match != null) msg.id to match else null
                }
                RuleApplyPreview(
                    totalMessages = allMessages.size,
                    matchedCount = matches.size,
                    matches = matches
                )
            }
            _uiState.update { it.copy(ruleApplyPreview = preview) }
        }
    }

    fun confirmApplyRulesToExisting() {
        val preview = _uiState.value.ruleApplyPreview ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                preview.matches.forEach { (messageId, result) ->
                    capturedMessageDao.setRuleMatch(messageId, result.rule.id, result.reason)
                }
            }
            _uiState.update { it.copy(ruleApplyPreview = null) }
            _events.emit(
                MessagesHubEvent.ShowMessage(
                    "Tagged ${preview.matchedCount} of ${preview.totalMessages} existing messages"
                )
            )
        }
    }

    fun dismissRuleApplyPreview() {
        _uiState.update { it.copy(ruleApplyPreview = null) }
    }

    fun buildRuleDraftFromMessage(msg: CapturedMessageEntity): MessageRuleEntity {
        val snippet = msg.body
            .trim()
            .replace('\n', ' ')
            .take(40)
            .trim()
        return MessageRuleEntity(
            id = "rule_${UUID.randomUUID().toString().take(8)}",
            name = "From ${msg.sender}".take(48),
            sourceApp = msg.source,
            senderFilter = msg.sender,
            conversationFilter = msg.conversationTitle.takeIf { it.isNotBlank() && it != msg.sender },
            includePhrases = snippet,
            excludePhrases = "",
            destinationSpaceId = "inbox",
            tier = ReminderTier.TODAY.storageValue,
            priorityOrder = _uiState.value.rules.size,
            isEnabled = false,
            isExample = false
        )
    }

    fun setSmsDefaultRoute(enabled: Boolean, destinationSpaceId: String) {
        val dao = commandRouteDao ?: return
        val now = System.currentTimeMillis()
        val safeSpace = destinationSpaceId.trim().ifBlank { "inbox" }
        val existing = _uiState.value.commandRoutes.firstOrNull {
            it.source.equals(CapturedMessageSource.SMS, ignoreCase = true) && it.conversationKey == "*"
        }
        val route = CommandRouteEntity(
            id = existing?.id ?: SMS_DEFAULT_ROUTE_ID,
            source = CapturedMessageSource.SMS,
            conversationKey = "*",
            destinationSpaceId = safeSpace,
            isEnabled = enabled,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.upsert(route) }
        }
    }

    fun addConversationRoute(
        source: String,
        conversationKey: String,
        destinationSpaceId: String
    ) {
        val dao = commandRouteDao ?: return
        val trimmedConversation = conversationKey.trim()
        if (trimmedConversation.isEmpty() || trimmedConversation == "*") {
            _events.tryEmit(MessagesHubEvent.ShowMessage("Enter an exact WhatsApp conversation name"))
            return
        }
        val now = System.currentTimeMillis()
        val route = CommandRouteEntity(
            id = "route_${UUID.randomUUID().toString().take(8)}",
            source = source,
            conversationKey = trimmedConversation,
            destinationSpaceId = destinationSpaceId.trim().ifBlank { "inbox" },
            isEnabled = true,
            createdAt = now,
            updatedAt = now
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.upsert(route) }
            _events.emit(MessagesHubEvent.ShowMessage("Added command route for \"$trimmedConversation\""))
        }
    }

    fun toggleCommandRouteEnabled(id: String, enabled: Boolean) {
        val dao = commandRouteDao ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.setEnabled(id, enabled, System.currentTimeMillis())
            }
        }
    }

    fun deleteCommandRoute(id: String) {
        val dao = commandRouteDao ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.deleteById(id)
            }
        }
    }

    fun importWhatsAppExport(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val content = app.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: return@runCatching 0
                    val defaultTitle = app.getString(R.string.messages_hub_default_chat_title)
                    val title = uri.lastPathSegment
                        ?.substringAfterLast('/')
                        ?.removeSuffix(".txt")
                        ?.takeIf { it.isNotBlank() }
                        ?: defaultTitle
                    val parsed = WhatsAppChatExportParser.parse(content, title)
                    if (parsed.isNotEmpty()) {
                        capturedMessageDao.insertAll(parsed)
                    }
                    parsed.size
                }.getOrDefault(0)
            }
            if (count > 0) {
                _events.emit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_imported, listOf(count)))
                _uiState.update { state ->
                    state.withDerived(
                        selectedTabIndex = MessagesHubTab.IMPORTED.ordinal,
                        selectedConversationTitle = null
                    )
                }
            } else {
                _events.emit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_import_empty))
            }
        }
    }

    fun syncSmsInbox(range: SmsImportRange = SmsImportRange.LAST_30_DAYS) {
        if (smsImportJob?.isActive == true) return
        val app = getApplication<Application>()
        val fromTimeMs = range.durationMs?.let { System.currentTimeMillis() - it }

        smsImportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    smsImportProgress = SmsImportProgress(
                        isRunning = true,
                        readCount = 0,
                        range = range
                    )
                )
            }
            try {
                val result = SmsInboxReader.readMessages(
                    context = app,
                    fromTimeMs = fromTimeMs,
                    toTimeMs = null,
                    limit = null,
                    onProgress = { count ->
                        _uiState.update { state ->
                            state.copy(
                                smsImportProgress = state.smsImportProgress.copy(readCount = count)
                            )
                        }
                    }
                )
                result
                    .onSuccess { list ->
                        withContext(Dispatchers.IO) { capturedMessageDao.insertAll(list) }
                        _events.emit(
                            MessagesHubEvent.ShowToast(R.string.messages_hub_toast_sms_synced, listOf(list.size))
                        )
                    }
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        _events.emit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_sms_failed))
                    }
            } catch (_: CancellationException) {
                _events.emit(MessagesHubEvent.ShowMessage("SMS import cancelled"))
            } finally {
                _uiState.update {
                    it.copy(smsImportProgress = SmsImportProgress(isRunning = false, readCount = 0, range = range))
                }
                smsImportJob = null
            }
        }
    }

    fun cancelSmsImport() {
        smsImportJob?.cancel()
    }

    fun onSmsPermissionDenied() {
        _events.tryEmit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_sms_denied))
    }

    fun clearActiveTab() {
        val activeTab = _uiState.value.activeTab
        val tabLabel = getApplication<Application>().getString(activeTab.labelRes)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { capturedMessageDao.deleteBySources(activeTab.sources) }
            _uiState.update { it.withDerived(selectedConversationTitle = null) }
            _events.emit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_cleared, listOf(tabLabel)))
        }
    }

    fun saveToVault(msg: CapturedMessageEntity) {
        viewModelScope.launch {
            val result = captureUseCases.captureQuickItem(
                spaceId = "inbox",
                text = "${msg.sender} (${msg.conversationTitle}):\n${msg.body}"
            )
            val item = result.getOrNull()
            if (item != null) {
                withContext(Dispatchers.IO) {
                    capturedMessageDao.markSaved(msg.id, item.id)
                }
                val toastRes = if (msg.isSavedToVault) {
                    R.string.messages_hub_toast_saved_again
                } else {
                    R.string.messages_hub_toast_saved
                }
                _events.emit(MessagesHubEvent.ShowToast(toastRes))
            } else {
                _events.emit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_save_failed))
            }
        }
    }

    fun scheduleReminder(msg: CapturedMessageEntity, triggerAt: Long) {
        viewModelScope.launch {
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
                _events.emit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_reminder_scheduled))
            } else {
                _events.emit(MessagesHubEvent.ShowToast(R.string.messages_hub_toast_reminder_failed))
            }
        }
    }

    fun deleteMessage(id: String) {
        val target = _uiState.value.messages.firstOrNull { it.id == id }
        lastDeletedMessage = target
        viewModelScope.launch {
            withContext(Dispatchers.IO) { capturedMessageDao.deleteById(id) }
            if (target != null) {
                _events.emit(MessagesHubEvent.ShowUndoDelete)
            }
        }
    }

    fun undoDeleteMessage() {
        val toRestore = lastDeletedMessage ?: return
        lastDeletedMessage = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { capturedMessageDao.insert(toRestore) }
        }
    }

    private fun MessagesHubUiState.withDerived(
        selectedTabIndex: Int = this.selectedTabIndex,
        activeFilter: MessagesHubFilter = this.activeFilter,
        viewMode: MessagesHubViewMode = this.viewMode,
        selectedConversationTitle: String? = this.selectedConversationTitle,
        messages: List<CapturedMessageEntity> = this.messages
    ): MessagesHubUiState {
        val filtered = messages.filter { msg -> matchesFilter(msg, activeFilter) }
        val filterCounts = filterCounts(messages)
        val summaries = filtered
            .groupBy { it.conversationTitle.ifBlank { it.sender } }
            .map { (title, list) ->
                val latest = list.maxByOrNull { it.receivedAt } ?: list.first()
                ConversationSummary(
                    title = title,
                    latestMessage = latest,
                    messageCount = list.size,
                    unsavedCount = list.count { !it.isSavedToVault },
                    remindedCount = list.count { it.reminderItemId != null }
                )
            }
            .sortedByDescending { it.latestMessage.receivedAt }
        val activeThread = if (selectedConversationTitle != null) {
            filtered
                .filter { (it.conversationTitle.ifBlank { it.sender }) == selectedConversationTitle }
                .sortedBy { it.receivedAt }
        } else {
            emptyList()
        }
        return copy(
            selectedTabIndex = selectedTabIndex,
            activeFilter = activeFilter,
            viewMode = viewMode,
            selectedConversationTitle = selectedConversationTitle,
            messages = messages,
            filteredMessages = filtered,
            filterCounts = filterCounts,
            conversationSummaries = summaries,
            activeThreadMessages = activeThread
        )
    }

    companion object {
        const val SMS_DEFAULT_ROUTE_ID = "route_sms_default"

        private val CODE_KEYWORD_REGEX = Regex(
            """\b(otp|code|pin|verification|verify|passcode|2fa|one[- ]time|password|security code)\b""",
            RegexOption.IGNORE_CASE
        )
        private val DIGITS_4_TO_8_REGEX = Regex("""\b\d{4,8}\b""")
        private val DIGITS_6_REGEX = Regex("""\b\d{6}\b""")
        private val URL_REGEX = Regex("""https?://\S+|www\.\S+""", RegexOption.IGNORE_CASE)

        internal fun matchesFilter(msg: CapturedMessageEntity, filter: MessagesHubFilter): Boolean =
            when (filter) {
                MessagesHubFilter.ALL -> true
                MessagesHubFilter.UNSAVED -> !msg.isSavedToVault
                MessagesHubFilter.REMINDED -> msg.reminderItemId != null
                MessagesHubFilter.CODES ->
                    DIGITS_6_REGEX.containsMatchIn(msg.body) ||
                        (CODE_KEYWORD_REGEX.containsMatchIn(msg.body) && DIGITS_4_TO_8_REGEX.containsMatchIn(msg.body))
                MessagesHubFilter.LINKS -> URL_REGEX.containsMatchIn(msg.body)
            }

        internal fun filterCounts(messages: List<CapturedMessageEntity>): Map<MessagesHubFilter, Int> =
            MessagesHubFilter.entries.associateWith { filter ->
                messages.count { message -> matchesFilter(message, filter) }
            }
    }
}
