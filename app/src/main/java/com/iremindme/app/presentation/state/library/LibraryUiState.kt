package com.iremindme.app.presentation.state.library

import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.LibraryFilter
import com.iremindme.app.domain.model.SpaceModel
import com.iremindme.app.domain.model.TagWithCount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class LibraryUiState(
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val searchQuery: String = "",
    val selectedSpaceId: String? = null,
    val selectedTagName: String? = null,
    val selectedPriority: String? = null,
    val showFilters: Boolean = false,
    val showTagManager: Boolean = false,
    val items: ImmutableList<InformationItemModel> = persistentListOf(),
    val spaces: ImmutableList<SpaceModel> = persistentListOf(),
    val tagsWithCounts: ImmutableList<TagWithCount> = persistentListOf(),
    val totalActiveCount: Int = 0,
    val favoritesCount: Int = 0,
    val archivedCount: Int = 0,
    val trashedCount: Int = 0,
    val pendingPermanentDeleteId: String? = null,
    val statusMessage: String? = null,
    val isLoading: Boolean = true
)
