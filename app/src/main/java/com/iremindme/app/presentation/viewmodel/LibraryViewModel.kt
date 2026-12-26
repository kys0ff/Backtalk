package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.LibraryFilter
import com.iremindme.app.domain.model.TagWithCount
import com.iremindme.app.domain.organization.LibraryQuery
import com.iremindme.app.domain.organization.LibrarySearchFilter
import com.iremindme.app.domain.use_case.OrganizationUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.presentation.state.library.LibraryUiState
import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibrarySortMode(val label: String) {
    RELEVANCE("Relevance"),
    NEWEST("Newest")
}

enum class LibraryUnifiedFilter {
    MESSAGES,
    PAST
}

data class LibraryUnifiedState(
    val unifiedFilter: LibraryUnifiedFilter? = null,
    val sortMode: LibrarySortMode = LibrarySortMode.RELEVANCE,
    val pastItems: ImmutableList<InformationItemModel> = persistentListOf(),
    val capturedMessages: ImmutableList<CapturedMessageEntity> = persistentListOf(),
    val pastCount: Int = 0,
    val messagesCount: Int = 0,
    val hasCapturedMessageDao: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val organizationUseCases: OrganizationUseCases,
    private val spaceUseCases: SpaceUseCases,
    private val capturedMessageDao: CapturedMessageDao? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _unifiedState = MutableStateFlow(
        LibraryUnifiedState(hasCapturedMessageDao = capturedMessageDao != null)
    )
    val unifiedState: StateFlow<LibraryUnifiedState> = _unifiedState.asStateFlow()

    private val queryState = MutableStateFlow(LibraryQuery())
    private val sortModeState = MutableStateFlow(LibrarySortMode.RELEVANCE)
    private val unifiedFilterState = MutableStateFlow<LibraryUnifiedFilter?>(null)

    init {
        val capturedMessagesFlow = if (capturedMessageDao == null) {
            flowOf(emptyList())
        } else {
            queryState
                .map { it.searchText.trim() }
                .distinctUntilChanged()
                .flatMapLatest { trimmed ->
                    if (trimmed.isBlank()) {
                        capturedMessageDao.observeBySources(ALL_CAPTURED_SOURCES)
                    } else {
                        capturedMessageDao.searchBySources(ALL_CAPTURED_SOURCES, trimmed)
                    }
                }
        }

        val itemsMetaFlow = combine(
            organizationUseCases.observeAllItemsWithDetails(),
            spaceUseCases.observeSpaces(includeArchived = true),
            organizationUseCases.observeAllTags(),
            queryState,
            sortModeState
        ) { allItems, spaces, tags, query, sortMode ->
            val needle = query.searchText.trim().lowercase(Locale.ROOT)
            val filtered = sortItems(
                items = LibrarySearchFilter.filter(allItems, query),
                needle = needle,
                sortMode = sortMode
            )
            val normalizedTag = query.tagName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
            val pastMatches = sortItems(
                items = allItems.filter { item ->
                    item.status == ItemStatus.PAST &&
                        (query.spaceId == null || item.spaceId == query.spaceId) &&
                        (query.priority == null || item.priority == query.priority) &&
                        (normalizedTag == null || item.tags.any { it.name.lowercase(Locale.ROOT) == normalizedTag }) &&
                        (needle.isEmpty() || matchesItemNeedle(item, needle))
                },
                needle = needle,
                sortMode = sortMode
            )
            val activeItems = allItems.filter { it.status == ItemStatus.ACTIVE }
            val tagCounts = tags.map { tag ->
                val normalized = tag.name.lowercase(Locale.ROOT)
                val count = activeItems.count { item ->
                    item.tags.any { it.name.lowercase(Locale.ROOT) == normalized }
                }
                TagWithCount(
                    id = tag.id,
                    name = tag.name,
                    colorToken = tag.colorToken,
                    itemCount = count
                )
            }.sortedWith(compareByDescending<TagWithCount> { it.itemCount }.thenBy { it.name })

            LibraryComputedData(
                filtered = filtered,
                pastMatches = pastMatches,
                spaces = spaces,
                tagCounts = tagCounts,
                totalActiveCount = activeItems.size,
                favoritesCount = allItems.count { it.status == ItemStatus.ACTIVE && it.isFavorite },
                archivedCount = allItems.count { it.status == ItemStatus.ARCHIVED },
                trashedCount = allItems.count { it.status == ItemStatus.TRASHED },
                pastTotalCount = allItems.count { it.status == ItemStatus.PAST }
            )
        }

        viewModelScope.launch {
            combine(
                itemsMetaFlow,
                capturedMessagesFlow,
                sortModeState,
                unifiedFilterState,
                queryState
            ) { computed, messages, sortMode, unifiedFilter, query ->
                val needle = query.searchText.trim().lowercase(Locale.ROOT)
                val sortedMessages = sortMessages(messages, needle, sortMode)
                Triple(computed, sortedMessages, sortMode to unifiedFilter)
            }.collect { (computed, sortedMessages, controls) ->
                val (sortMode, unifiedFilter) = controls
                _uiState.update { state ->
                    state.copy(
                        items = computed.filtered.toPersistentList(),
                        spaces = computed.spaces.toPersistentList(),
                        tagsWithCounts = computed.tagCounts.toPersistentList(),
                        totalActiveCount = computed.totalActiveCount,
                        favoritesCount = computed.favoritesCount,
                        archivedCount = computed.archivedCount,
                        trashedCount = computed.trashedCount,
                        isLoading = false
                    )
                }
                _unifiedState.update { state ->
                    state.copy(
                        unifiedFilter = unifiedFilter,
                        sortMode = sortMode,
                        pastItems = computed.pastMatches.toPersistentList(),
                        capturedMessages = sortedMessages.toPersistentList(),
                        pastCount = computed.pastTotalCount,
                        messagesCount = sortedMessages.size,
                        hasCapturedMessageDao = capturedMessageDao != null
                    )
                }
            }
        }
    }

    fun selectFilter(filter: LibraryFilter) {
        unifiedFilterState.value = null
        queryState.update { it.copy(filter = filter) }
        _uiState.update { it.copy(selectedFilter = filter) }
        _unifiedState.update { it.copy(unifiedFilter = null) }
    }

    fun selectUnifiedFilter(filter: LibraryUnifiedFilter?) {
        unifiedFilterState.value = filter
        _unifiedState.update { it.copy(unifiedFilter = filter) }
    }

    fun setSortMode(mode: LibrarySortMode) {
        sortModeState.value = mode
        _unifiedState.update { it.copy(sortMode = mode) }
    }

    fun toggleSortMode() {
        val next = if (sortModeState.value == LibrarySortMode.RELEVANCE) {
            LibrarySortMode.NEWEST
        } else {
            LibrarySortMode.RELEVANCE
        }
        setSortMode(next)
    }

    fun updateSearchQuery(query: String) {
        queryState.update { it.copy(searchText = query) }
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectSpace(spaceId: String?) {
        queryState.update { it.copy(spaceId = spaceId) }
        _uiState.update { it.copy(selectedSpaceId = spaceId) }
    }

    fun selectTag(tagName: String?) {
        val next = if (_uiState.value.selectedTagName == tagName) null else tagName
        queryState.update { it.copy(tagName = next) }
        _uiState.update { it.copy(selectedTagName = next) }
    }

    fun selectPriority(priority: String?) {
        val next = if (_uiState.value.selectedPriority == priority) null else priority
        queryState.update { it.copy(priority = next) }
        _uiState.update { it.copy(selectedPriority = next) }
    }

    fun toggleFiltersVisible() {
        _uiState.update { it.copy(showFilters = !it.showFilters) }
    }

    fun setTagManagerVisible(visible: Boolean) {
        _uiState.update { it.copy(showTagManager = visible) }
    }

    fun clearExtraFilters() {
        queryState.update { it.copy(spaceId = null, tagName = null, priority = null) }
        _uiState.update {
            it.copy(selectedSpaceId = null, selectedTagName = null, selectedPriority = null)
        }
    }

    fun toggleFavorite(itemId: String, currentFavorite: Boolean) {
        viewModelScope.launch {
            organizationUseCases.toggleFavorite(itemId, !currentFavorite)
        }
    }

    fun setPriority(itemId: String, priority: String) {
        viewModelScope.launch {
            organizationUseCases.setPriority(itemId, priority)
            _uiState.update { it.copy(statusMessage = "Priority updated to $priority") }
        }
    }

    fun archiveItem(itemId: String) {
        viewModelScope.launch {
            organizationUseCases.archiveItems(listOf(itemId))
                .onSuccess { _uiState.update { it.copy(statusMessage = "Moved to Archive") } }
                .onFailure { e -> _uiState.update { it.copy(statusMessage = e.message ?: "Archive failed") } }
        }
    }

    fun unarchiveItem(itemId: String) {
        viewModelScope.launch {
            organizationUseCases.unarchiveItems(listOf(itemId))
                .onSuccess { _uiState.update { it.copy(statusMessage = "Restored from Archive") } }
                .onFailure { e -> _uiState.update { it.copy(statusMessage = e.message ?: "Restore failed") } }
        }
    }

    fun trashItem(itemId: String) {
        viewModelScope.launch {
            organizationUseCases.trashItems(listOf(itemId))
                .onSuccess { _uiState.update { it.copy(statusMessage = "Moved to Trash") } }
                .onFailure { e -> _uiState.update { it.copy(statusMessage = e.message ?: "Move to Trash failed") } }
        }
    }

    fun restoreFromTrash(itemId: String) {
        viewModelScope.launch {
            organizationUseCases.restoreFromTrash(listOf(itemId))
                .onSuccess { _uiState.update { it.copy(statusMessage = "Restored from Trash") } }
                .onFailure { e -> _uiState.update { it.copy(statusMessage = e.message ?: "Restore failed") } }
        }
    }

    fun requestPermanentDelete(itemId: String) {
        _uiState.update { it.copy(pendingPermanentDeleteId = itemId) }
    }

    fun dismissPermanentDelete() {
        _uiState.update { it.copy(pendingPermanentDeleteId = null) }
    }

    fun confirmPermanentDelete() {
        val itemId = _uiState.value.pendingPermanentDeleteId ?: return
        _uiState.update { it.copy(pendingPermanentDeleteId = null) }
        viewModelScope.launch {
            organizationUseCases.permanentlyDeleteItems(listOf(itemId))
                .onSuccess { _uiState.update { it.copy(statusMessage = "Permanently deleted") } }
                .onFailure { e -> _uiState.update { it.copy(statusMessage = e.message ?: "Delete failed") } }
        }
    }

    fun renameTag(tagId: String, newName: String) {
        viewModelScope.launch {
            organizationUseCases.renameTag(tagId, newName)
                .onSuccess { _uiState.update { it.copy(statusMessage = "Tag renamed") } }
                .onFailure { e -> _uiState.update { it.copy(statusMessage = e.message ?: "Rename failed") } }
        }
    }

    fun deleteTag(tagId: String) {
        viewModelScope.launch {
            organizationUseCases.deleteTag(tagId)
                .onSuccess {
                    val deletedTag = _uiState.value.tagsWithCounts.firstOrNull { it.id == tagId }?.name
                    if (deletedTag != null && _uiState.value.selectedTagName == deletedTag) {
                        selectTag(null)
                    }
                    _uiState.update { it.copy(statusMessage = "Tag deleted") }
                }
                .onFailure { e -> _uiState.update { it.copy(statusMessage = e.message ?: "Delete failed") } }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private data class LibraryComputedData(
        val filtered: List<InformationItemModel>,
        val pastMatches: List<InformationItemModel>,
        val spaces: List<com.iremindme.app.domain.model.SpaceModel>,
        val tagCounts: List<TagWithCount>,
        val totalActiveCount: Int,
        val favoritesCount: Int,
        val archivedCount: Int,
        val trashedCount: Int,
        val pastTotalCount: Int
    )

    companion object {
        private val ALL_CAPTURED_SOURCES = listOf(
            CapturedMessageSource.WHATSAPP,
            CapturedMessageSource.WHATSAPP_BUSINESS,
            CapturedMessageSource.SMS,
            CapturedMessageSource.IMPORTED_WHATSAPP
        )

        private fun matchesItemNeedle(item: InformationItemModel, needle: String): Boolean {
            if (item.title?.lowercase(Locale.ROOT)?.contains(needle) == true) return true
            if (item.previewText.lowercase(Locale.ROOT).contains(needle)) return true
            if (item.plainText.lowercase(Locale.ROOT).contains(needle)) return true
            if (item.bodyMarkdown.lowercase(Locale.ROOT).contains(needle)) return true
            if (item.tags.any { it.name.lowercase(Locale.ROOT).contains(needle) }) return true
            if (item.attachments.any { it.displayName?.lowercase(Locale.ROOT)?.contains(needle) == true }) return true
            return false
        }

        private fun itemRelevanceScore(item: InformationItemModel, needle: String): Int {
            if (needle.isEmpty()) return 0
            val title = item.title?.lowercase(Locale.ROOT).orEmpty()
            var score = 0
            when {
                title == needle -> score += 100
                title.startsWith(needle) -> score += 70
                title.contains(needle) -> score += 45
            }
            if (item.tags.any { it.name.lowercase(Locale.ROOT) == needle }) {
                score += 35
            } else if (item.tags.any { it.name.lowercase(Locale.ROOT).contains(needle) }) {
                score += 20
            }
            if (item.previewText.lowercase(Locale.ROOT).contains(needle)) score += 15
            if (item.plainText.lowercase(Locale.ROOT).contains(needle)) score += 12
            if (item.bodyMarkdown.lowercase(Locale.ROOT).contains(needle)) score += 10
            if (item.attachments.any { it.displayName?.lowercase(Locale.ROOT)?.contains(needle) == true }) score += 8
            if (item.isPinned) score += 4
            return score
        }

        private fun sortItems(
            items: List<InformationItemModel>,
            needle: String,
            sortMode: LibrarySortMode
        ): List<InformationItemModel> {
            return when (sortMode) {
                LibrarySortMode.NEWEST -> items.sortedWith(
                    compareByDescending<InformationItemModel> { it.updatedAt }
                        .thenByDescending { it.createdAt }
                )
                LibrarySortMode.RELEVANCE -> if (needle.isEmpty()) {
                    items.sortedWith(
                        compareByDescending<InformationItemModel> { it.isPinned }
                            .thenByDescending { it.updatedAt }
                            .thenByDescending { it.createdAt }
                    )
                } else {
                    items.sortedWith(
                        compareByDescending<InformationItemModel> { itemRelevanceScore(it, needle) }
                            .thenByDescending { it.isPinned }
                            .thenByDescending { it.updatedAt }
                    )
                }
            }
        }

        private fun messageRelevanceScore(message: CapturedMessageEntity, needle: String): Int {
            if (needle.isEmpty()) return 0
            var score = 0
            val sender = message.sender.lowercase(Locale.ROOT)
            val conv = message.conversationTitle.lowercase(Locale.ROOT)
            val body = message.body.lowercase(Locale.ROOT)
            if (sender.contains(needle)) score += 30
            if (conv.contains(needle)) score += 25
            if (body.contains(needle)) score += 20
            if (message.isStarred) score += 10
            return score
        }

        private fun sortMessages(
            messages: List<CapturedMessageEntity>,
            needle: String,
            sortMode: LibrarySortMode
        ): List<CapturedMessageEntity> {
            return when (sortMode) {
                LibrarySortMode.NEWEST -> messages.sortedByDescending { it.receivedAt }
                LibrarySortMode.RELEVANCE -> if (needle.isEmpty()) {
                    messages.sortedByDescending { it.receivedAt }
                } else {
                    messages.sortedWith(
                        compareByDescending<CapturedMessageEntity> { messageRelevanceScore(it, needle) }
                            .thenByDescending { it.receivedAt }
                    )
                }
            }
        }
    }
}
