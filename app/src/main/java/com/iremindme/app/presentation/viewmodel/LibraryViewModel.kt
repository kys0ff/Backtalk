package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.LibraryFilter
import com.iremindme.app.domain.model.TagWithCount
import com.iremindme.app.domain.organization.LibraryQuery
import com.iremindme.app.domain.organization.LibrarySearchFilter
import com.iremindme.app.domain.use_case.OrganizationUseCases
import com.iremindme.app.domain.use_case.SpaceUseCases
import com.iremindme.app.presentation.state.library.LibraryUiState
import java.util.Locale
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val organizationUseCases: OrganizationUseCases,
    private val spaceUseCases: SpaceUseCases
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val queryState = MutableStateFlow(LibraryQuery())

    init {
        viewModelScope.launch {
            combine(
                organizationUseCases.observeAllItemsWithDetails(),
                spaceUseCases.observeSpaces(includeArchived = true),
                organizationUseCases.observeAllTags(),
                queryState
            ) { allItems, spaces, tags, query ->
                val filtered = LibrarySearchFilter.filter(allItems, query)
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

                Triple(
                    filtered,
                    Triple(spaces, tagCounts, activeItems),
                    Triple(
                        allItems.count { it.status == ItemStatus.ACTIVE && it.isFavorite },
                        allItems.count { it.status == ItemStatus.ARCHIVED },
                        allItems.count { it.status == ItemStatus.TRASHED }
                    )
                )
            }.collect { (filtered, meta, counts) ->
                val (spaces, tagCounts, activeItems) = meta
                val (favCount, archCount, trashCount) = counts
                _uiState.update { state ->
                    state.copy(
                        items = filtered.toPersistentList(),
                        spaces = spaces.toPersistentList(),
                        tagsWithCounts = tagCounts.toPersistentList(),
                        totalActiveCount = activeItems.size,
                        favoritesCount = favCount,
                        archivedCount = archCount,
                        trashedCount = trashCount,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun selectFilter(filter: LibraryFilter) {
        queryState.update { it.copy(filter = filter) }
        _uiState.update { it.copy(selectedFilter = filter) }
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
}
