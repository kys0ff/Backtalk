package com.iremindme.app.presentation.screen.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.LibraryFilter
import com.iremindme.app.domain.model.TagWithCount
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.components.ShareActionsSheet
import com.iremindme.app.presentation.components.expressive.ExpressiveEmptyState
import com.iremindme.app.util.SharePayload
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.expressiveGroupShape
import com.iremindme.app.presentation.viewmodel.LibraryViewModel
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenStatistics: () -> Unit,
    onOpenImagePreview: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusMessage()
    }

    val spaceNames = remember(state.spaces) {
        state.spaces.associate { it.id to it.name }
    }
    var shareTargetItem by remember { mutableStateOf<InformationItemModel?>(null) }

    val filterLabels = remember {
        listOf(
            LibraryFilter.ALL to "All",
            LibraryFilter.NOTES to "Notes",
            LibraryFilter.DOCUMENTS to "Documents",
            LibraryFilter.IMAGES to "Images",
            LibraryFilter.VIDEOS to "Videos",
            LibraryFilter.AUDIO to "Audio",
            LibraryFilter.LINKS to "Links",
            LibraryFilter.FAVORITES to "Favorites",
            LibraryFilter.ARCHIVED to "Archived",
            LibraryFilter.TRASH to "Trash"
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.nav_library)) },
                actions = {
                    HintTooltip("Manage tags") {
                        IconButton(onClick = { viewModel.setTagManagerVisible(true) }) {
                            Icon(
                                painter = painterResource(R.drawable.round_tag_24),
                                contentDescription = "Manage tags"
                            )
                        }
                    }
                    HintTooltip("Filters") {
                        IconButton(onClick = { viewModel.toggleFiltersVisible() }) {
                            Icon(
                                painter = painterResource(R.drawable.round_search_24),
                                contentDescription = "Toggle filters"
                            )
                        }
                    }
                    HintTooltip(stringResource(R.string.statistics_title)) {
                        IconButton(onClick = onOpenStatistics) {
                            Icon(
                                painter = painterResource(R.drawable.round_insert_chart_outlined_24),
                                contentDescription = stringResource(R.string.statistics_title)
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
                .padding(padding)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("Search notes, tags, attachments...") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.round_search_24),
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(
                                painter = painterResource(R.drawable.round_close_24),
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filterLabels, key = { it.first.name }) { (filter, label) ->
                    val countSuffix = when (filter) {
                        LibraryFilter.ALL -> if (state.totalActiveCount > 0) " (${state.totalActiveCount})" else ""
                        LibraryFilter.FAVORITES -> if (state.favoritesCount > 0) " (${state.favoritesCount})" else ""
                        LibraryFilter.ARCHIVED -> if (state.archivedCount > 0) " (${state.archivedCount})" else ""
                        LibraryFilter.TRASH -> if (state.trashedCount > 0) " (${state.trashedCount})" else ""
                        else -> ""
                    }
                    FilterChip(
                        selected = state.selectedFilter == filter,
                        onClick = {
                            haptics.performSelection()
                            viewModel.selectFilter(filter)
                        },
                        label = { Text("$label$countSuffix") }
                    )
                }
            }

            if (state.showFilters || state.selectedPriority != null || state.selectedTagName != null || state.selectedSpaceId != null) {
                val priorities = listOf(
                    ItemPriority.CRITICAL,
                    ItemPriority.HIGH,
                    ItemPriority.NORMAL,
                    ItemPriority.LOW,
                    ItemPriority.DORMANT
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(priorities) { priority ->
                        FilterChip(
                            selected = state.selectedPriority == priority,
                            onClick = { viewModel.selectPriority(priority) },
                            label = { Text(priority.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                    if (state.selectedPriority != null || state.selectedTagName != null || state.selectedSpaceId != null) {
                        item {
                            AssistChip(
                                onClick = viewModel::clearExtraFilters,
                                label = { Text("Clear filters") }
                            )
                        }
                    }
                }

                if (state.tagsWithCounts.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.tagsWithCounts, key = { it.id }) { tag ->
                            FilterChip(
                                selected = state.selectedTagName == tag.name,
                                onClick = { viewModel.selectTag(tag.name) },
                                label = { Text("#${tag.name} (${tag.itemCount})") }
                            )
                        }
                    }
                }
            }

            if (state.items.isEmpty()) {
                ExpressiveEmptyState(
                    title = when (state.selectedFilter) {
                        LibraryFilter.TRASH -> "Trash is empty"
                        LibraryFilter.ARCHIVED -> "No archived items"
                        LibraryFilter.FAVORITES -> "No favorites yet"
                        else -> "No matching items"
                    },
                    subtitle = "Try adjusting your search or filter chips.",
                    iconPainter = painterResource(R.drawable.round_search_24)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val itemCount = state.items.size
                    itemsIndexed(state.items, key = { _, item -> item.id }) { index, item ->
                        LibraryItemCard(
                            item = item,
                            shape = expressiveGroupShape(index, itemCount),
                            spaceName = spaceNames[item.spaceId] ?: item.spaceId,
                            onToggleFavorite = { viewModel.toggleFavorite(item.id, item.isFavorite) },
                            onSetPriority = { priority -> viewModel.setPriority(item.id, priority) },
                            onArchive = { viewModel.archiveItem(item.id) },
                            onUnarchive = { viewModel.unarchiveItem(item.id) },
                            onShare = { shareTargetItem = item },
                            onTrash = { viewModel.trashItem(item.id) },
                            onRestoreFromTrash = { viewModel.restoreFromTrash(item.id) },
                            onRequestPermanentDelete = { viewModel.requestPermanentDelete(item.id) },
                            onTagClick = viewModel::selectTag,
                            onImageClick = onOpenImagePreview
                        )
                    }
                }
            }
        }
    }

    shareTargetItem?.let { item ->
        ShareActionsSheet(
            payload = SharePayload(
                title = item.title,
                body = item.plainText.ifBlank { item.bodyMarkdown.ifBlank { item.previewText } },
                markdownBody = item.bodyMarkdown.takeIf { it.isNotBlank() },
                attachments = item.attachments
            ),
            onDismiss = { shareTargetItem = null }
        )
    }

    if (state.pendingPermanentDeleteId != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPermanentDelete,
            title = { Text("Delete permanently?") },
            text = { Text("This item and any unreferenced attachments will be permanently removed and cannot be recovered.") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmPermanentDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPermanentDelete) {
                    Text("Cancel")
                }
            }
        )
    }

    if (state.showTagManager) {
        TagManagerDialog(
            tags = state.tagsWithCounts,
            onDismiss = { viewModel.setTagManagerVisible(false) },
            onRenameTag = viewModel::renameTag,
            onDeleteTag = viewModel::deleteTag
        )
    }
}

@Composable
private fun LibraryItemCard(
    item: InformationItemModel,
    shape: RoundedCornerShape,
    spaceName: String,
    onToggleFavorite: () -> Unit,
    onSetPriority: (String) -> Unit,
    onArchive: () -> Unit,
    onUnarchive: () -> Unit,
    onShare: () -> Unit,
    onTrash: () -> Unit,
    onRestoreFromTrash: () -> Unit,
    onRequestPermanentDelete: () -> Unit,
    onTagClick: (String) -> Unit,
    onImageClick: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    ExpressiveGroupedCard(
        index = 0,
        count = 1,
        shape = shape
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = spaceName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = item.itemType,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (item.priority != ItemPriority.NORMAL) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = item.priority,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.status == ItemStatus.ACTIVE) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_push_pin_24),
                                contentDescription = if (item.isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (item.isFavorite) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.round_more_vert_24),
                                contentDescription = "Item actions",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            when (item.status) {
                                ItemStatus.ACTIVE -> {
                                    DropdownMenuItem(
                                        text = { Text(if (item.isFavorite) "Unfavorite" else "Favorite") },
                                        onClick = {
                                            menuExpanded = false
                                            onToggleFavorite()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Set High Priority") },
                                        onClick = {
                                            menuExpanded = false
                                            onSetPriority(ItemPriority.HIGH)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Set Normal Priority") },
                                        onClick = {
                                            menuExpanded = false
                                            onSetPriority(ItemPriority.NORMAL)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Set Dormant") },
                                        onClick = {
                                            menuExpanded = false
                                            onSetPriority(ItemPriority.DORMANT)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share / WhatsApp / SMS") },
                                        onClick = {
                                            menuExpanded = false
                                            onShare()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Archive") },
                                        onClick = {
                                            menuExpanded = false
                                            onArchive()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuExpanded = false
                                            onTrash()
                                        }
                                    )
                                }
                                ItemStatus.ARCHIVED -> {
                                    DropdownMenuItem(
                                        text = { Text("Unarchive") },
                                        onClick = {
                                            menuExpanded = false
                                            onUnarchive()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuExpanded = false
                                            onTrash()
                                        }
                                    )
                                }
                                ItemStatus.TRASHED -> {
                                    DropdownMenuItem(
                                        text = { Text("Restore") },
                                        onClick = {
                                            menuExpanded = false
                                            onRestoreFromTrash()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete permanently", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuExpanded = false
                                            onRequestPermanentDelete()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!item.title.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = item.previewText.ifBlank { "(Empty item)" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (item.checklist.isNotEmpty()) {
                val doneCount = item.checklist.count { it.isChecked }
                val totalCount = item.checklist.size
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { doneCount.toFloat() / totalCount.toFloat() },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$doneCount/$totalCount done",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (item.tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(item.tags, key = { it.id }) { tag ->
                        AssistChip(
                            onClick = { onTagClick(tag.name) },
                            label = {
                                Text(
                                    text = "#${tag.name}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            val firstImage = item.attachments.firstOrNull { it.kind == "IMAGE" }
            if (firstImage != null) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { onImageClick(firstImage.localPath) }) {
                    Text("Preview image")
                }
            }
        }
    }
}

@Composable
private fun TagManagerDialog(
    tags: List<TagWithCount>,
    onDismiss: () -> Unit,
    onRenameTag: (String, String) -> Unit,
    onDeleteTag: (String) -> Unit
) {
    var editingTagId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage Tags") },
        text = {
            if (tags.isEmpty()) {
                Text("No tags yet. Add #hashtags in quick capture or notes.")
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(tags, key = { it.id }) { tag ->
                        if (editingTagId == tag.id) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = renameText,
                                    onValueChange = { renameText = it },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(4.dp))
                                TextButton(onClick = {
                                    onRenameTag(tag.id, renameText)
                                    editingTagId = null
                                }) {
                                    Text("Save")
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "#${tag.name} (${tag.itemCount})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    editingTagId = tag.id
                                    renameText = tag.name
                                }) {
                                    Text("Rename")
                                }
                                TextButton(onClick = { onDeleteTag(tag.id) }) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error)
                                }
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
