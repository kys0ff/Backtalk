package com.iremindme.app.presentation.screen.timeline

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.SpaceReminderDefault
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.components.ShareActionsSheet
import com.iremindme.app.util.SharePayload
import com.iremindme.app.presentation.components.status_scaffold.LocalStatusController
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.error
import com.iremindme.app.presentation.screen.messages.components.ScrollToBottomFab
import com.iremindme.app.presentation.screen.messages.components.TimestampHeader
import com.iremindme.app.presentation.screen.spaces.components.SpaceIconMapper
import com.iremindme.app.presentation.screen.spaces.components.SpaceReminderDefaultsDialog
import com.iremindme.app.presentation.screen.timeline.components.DeleteTimelineItemsDialog
import com.iremindme.app.presentation.screen.timeline.components.PinnedItemsListDialog
import com.iremindme.app.presentation.screen.timeline.components.QuickCaptureComposer
import com.iremindme.app.presentation.screen.timeline.components.QuickReminderPickerDialog
import com.iremindme.app.presentation.screen.timeline.components.SpacePickerSheet
import com.iremindme.app.presentation.screen.timeline.components.TimelineItemCard
import com.iremindme.app.presentation.screen.timeline.components.TimelineItemContextSheet
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.timeline.SpaceTimelineArgs
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.SpaceTimelineViewModel
import com.iremindme.app.util.AttachmentViewerLauncher
import com.iremindme.app.util.compose.rememberScrollToBottomVisibility
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceTimelineScreen(
    spaceId: String,
    highlightItemId: String? = null,
    capturedImageUri: String? = null,
    onCapturedImageConsumed: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenNoteEditor: (NoteEditorArgs) -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenImagePreview: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SpaceTimelineViewModel = koinViewModel(
        key = "timeline_$spaceId",
        parameters = { parametersOf(SpaceTimelineArgs(spaceId, highlightItemId)) }
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val statusController = LocalStatusController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    LaunchedEffect(spaceId) {
        focusManager.clearFocus(force = true)
    }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTagFilter by remember { mutableStateOf(false) }
    var showPinnedListDialog by remember { mutableStateOf(false) }
    var shareTargetItem by remember { mutableStateOf<com.iremindme.app.domain.model.InformationItemModel?>(null) }
    var activeMediaFilter by remember { mutableStateOf("ALL") }
    var composerHeight by remember { mutableStateOf(72.dp) }
    var hasDisplayedStatus by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.scaffoldStatus, uiState.scaffoldMessage, uiState.scaffoldAction) {
        val message = uiState.scaffoldMessage
        if (message != null && uiState.scaffoldStatus != ScaffoldStatus.None) {
            hasDisplayedStatus = true
            statusController.show(
                status = uiState.scaffoldStatus,
                message = message,
                action = uiState.scaffoldAction
            )
        } else if (hasDisplayedStatus) {
            hasDisplayedStatus = false
            statusController.dismiss()
        }
    }

    LaunchedEffect(highlightItemId) {
        if (highlightItemId != null) {
            viewModel.onHighlightItemRequested(highlightItemId)
        }
    }

    LaunchedEffect(capturedImageUri) {
        val uriString = capturedImageUri ?: return@LaunchedEffect
        viewModel.importAttachments(listOf(Uri.parse(uriString)), "image/jpeg")
        onCapturedImageConsumed()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.saveComposerDraftNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.scrollToTrigger, uiState.scrollTargetItemId) {
        val targetId = uiState.scrollTargetItemId
        if (uiState.scrollToTrigger > 0L && targetId != null) {
            val targetIndex = uiState.filteredItems.indexOfFirst { it.id == targetId }
            if (targetIndex != -1) {
                listState.animateScrollToItem(targetIndex)
            }
            viewModel.consumedScrollTarget()
        }
    }

    LaunchedEffect(uiState.scrollToBottomTrigger) {
        if (uiState.scrollToBottomTrigger > 0L && uiState.filteredItems.isNotEmpty()) {
            delay(50)
            listState.animateScrollToItem(0)
        }
    }

    val hasActiveOverlay = uiState.contextMenuItem != null ||
        uiState.isSelectionMode ||
        uiState.isSearchActive ||
        uiState.showMoveToSpaceSheet ||
        uiState.showDeleteConfirmation ||
        uiState.quickReminderTargetItemId != null ||
        uiState.showSpaceReminderDefaultDialog ||
        showPinnedListDialog

    BackHandler(enabled = hasActiveOverlay) {
        when {
            uiState.contextMenuItem != null -> viewModel.showContextMenu(null)
            uiState.isSelectionMode -> viewModel.clearSelection()
            uiState.isSearchActive -> viewModel.toggleSearch(false)
            uiState.showMoveToSpaceSheet -> viewModel.dismissMoveToSpaceSheet()
            uiState.showDeleteConfirmation -> viewModel.dismissDeleteConfirmation()
            uiState.quickReminderTargetItemId != null -> viewModel.dismissQuickReminderDialog()
            uiState.showSpaceReminderDefaultDialog -> viewModel.dismissSpaceReminderDefaultDialog()
            showPinnedListDialog -> showPinnedListDialog = false
        }
    }

    val itemsById = remember(uiState.timelineItems) {
        uiState.timelineItems.associateBy { it.id }
    }
    val showScrollToBottom = rememberScrollToBottomVisibility(listState)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            Column {
                when {
                    uiState.isSearchActive -> {
                        TimelineSearchTopBar(
                            query = uiState.searchQuery,
                            resultCount = uiState.searchResultIds.size,
                            currentIndex = uiState.currentSearchResultIndex,
                            onQueryChange = viewModel::updateSearchQuery,
                            onNavigate = viewModel::navigateSearch,
                            onClose = { viewModel.toggleSearch(false) }
                        )
                    }

                    uiState.isSelectionMode -> {
                        val selectedList = remember(uiState.selectedItemIds) {
                            uiState.selectedItemIds.toList()
                        }
                        val singleSelected = if (selectedList.size == 1) {
                            itemsById[selectedList.first()]
                        } else null

                        TopAppBar(
                            title = { Text("${uiState.selectedItemIds.size} selected") },
                            navigationIcon = {
                                IconButton(onClick = viewModel::clearSelection) {
                                    Icon(
                                        painter = painterResource(R.drawable.round_close_24),
                                        contentDescription = stringResource(R.string.common_close)
                                    )
                                }
                            },
                            actions = {
                                HintTooltip("Move to space") {
                                    IconButton(
                                        onClick = { viewModel.openMoveToSpaceSheet(selectedList) }
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_folder_24),
                                            contentDescription = "Move to space"
                                        )
                                    }
                                }
                                if (singleSelected != null) {
                                    HintTooltip(if (singleSelected.isPinned) "Unpin" else "Pin") {
                                        IconButton(
                                            onClick = {
                                                viewModel.togglePinItem(
                                                    singleSelected.id,
                                                    !singleSelected.isPinned
                                                )
                                            }
                                        ) {
                                            Icon(
                                                painter = painterResource(
                                                    if (singleSelected.isPinned) R.drawable.round_keep_off_24
                                                    else R.drawable.round_push_pin_24
                                                ),
                                                contentDescription = stringResource(R.string.common_pin)
                                            )
                                        }
                                    }
                                }
                                HintTooltip(stringResource(R.string.common_copy)) {
                                    IconButton(onClick = { viewModel.copyItems(selectedList) }) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_content_copy_24),
                                            contentDescription = stringResource(R.string.common_copy)
                                        )
                                    }
                                }
                                HintTooltip(stringResource(R.string.common_delete)) {
                                    IconButton(onClick = { viewModel.requestDeleteItems(selectedList) }) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_delete_24),
                                            contentDescription = stringResource(R.string.common_delete),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        )
                    }

                    else -> {
                        val space = uiState.space
                        val palette = SpaceIconMapper.paletteFor(space?.colorToken)
                        TopAppBar(
                            navigationIcon = {
                                HintTooltip(stringResource(R.string.common_back)) {
                                    IconButton(onClick = onBack) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_arrow_back_24),
                                            contentDescription = stringResource(R.string.common_back)
                                        )
                                    }
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(palette.container),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(SpaceIconMapper.iconResFor(space?.icon)),
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = space?.name ?: "Space",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subtitle = buildString {
                                            val total = uiState.timelineItems.size
                                            append(if (total == 1) "1 item" else "$total items")
                                            val pending = space?.pendingReviewCount ?: 0
                                            if (pending > 0) {
                                                append(" · $pending reminder(s)")
                                            }
                                        }
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            },
                            actions = {
                                HintTooltip(stringResource(R.string.common_search)) {
                                    IconButton(onClick = { viewModel.toggleSearch(true) }) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_search_24),
                                            contentDescription = stringResource(R.string.common_search)
                                        )
                                    }
                                }
                                HintTooltip("New Full Note") {
                                    IconButton(
                                        onClick = { onOpenNoteEditor(NoteEditorArgs(spaceId = spaceId)) }
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.round_docs_24),
                                            contentDescription = "New Full Note"
                                        )
                                    }
                                }
                                Box {
                                    HintTooltip(stringResource(R.string.common_more)) {
                                        IconButton(onClick = { showOverflowMenu = true }) {
                                            Icon(
                                                painter = painterResource(R.drawable.round_more_vert_24),
                                                contentDescription = stringResource(R.string.common_more)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Space reminder defaults") },
                                            leadingIcon = {
                                                Icon(
                                                    painter = painterResource(R.drawable.round_access_alarm_24),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.openSpaceReminderDefaultDialog()
                                            }
                                        )
                                        if (uiState.availableTags.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(if (showTagFilter) "Hide tag filter" else "Filter by tag")
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        painter = painterResource(R.drawable.round_tag_24),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showTagFilter = !showTagFilter
                                                }
                                            )
                                        }
                                    }
                                }
                            },
                            scrollBehavior = scrollBehavior
                        )
                    }
                }

                // Tag filter strip
                AnimatedVisibility(
                    visible = (showTagFilter || uiState.selectedTag != null) && uiState.availableTags.isNotEmpty()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.selectedTag != null) {
                            item(key = "tag_clear") {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.selectTag(null) },
                                    label = { Text("All") }
                                )
                            }
                        }
                        items(uiState.availableTags, key = { it }) { tag ->
                            FilterChip(
                                selected = uiState.selectedTag == tag,
                                onClick = { viewModel.selectTag(tag) },
                                label = { Text("#$tag") }
                            )
                        }
                    }
                }

                // Rich Media Vault Filter Strip (All / Media / Links / Files / Voice)
                val mediaFilters = remember {
                    listOf("ALL" to "All", "MEDIA" to "Media", "LINKS" to "Links", "FILES" to "Files", "VOICE" to "Voice")
                }
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    items(mediaFilters, key = { it.first }) { (key, label) ->
                        FilterChip(
                            selected = activeMediaFilter == key,
                            onClick = { activeMediaFilter = key },
                            label = { Text(label) }
                        )
                    }
                }

                // Pinned item strip
                if (uiState.pinnedItems.isNotEmpty()) {
                    PinnedTimelineItemBar(
                        pinnedItems = uiState.pinnedItems,
                        activeIndex = uiState.activePinnedIndex.coerceIn(0, uiState.pinnedItems.lastIndex),
                        onClick = viewModel::navigatePinned,
                        onListClick = { showPinnedListDialog = true }
                    )
                }
            }
        }
    ) { scaffoldPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .consumeWindowInsets(scaffoldPadding)
                .imePadding()
        ) {
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (uiState.filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = composerHeight + Spacing.xl, start = Spacing.xl, end = Spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(
                            painter = painterResource(
                                SpaceIconMapper.iconResFor(uiState.space?.icon)
                            ),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (uiState.selectedTag != null) {
                                "No items tagged #${uiState.selectedTag}"
                            } else {
                                "Nothing captured in ${uiState.space?.name ?: "this space"} yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Type a note, snap a photo, record voice, or attach any file below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            } else {
                val displayedItems = remember(uiState.filteredItems, activeMediaFilter) {
                    when (activeMediaFilter) {
                        "MEDIA" -> uiState.filteredItems.filter { it.attachments.any { a -> a.kind == "IMAGE" || a.kind == "VIDEO" } }
                        "LINKS" -> uiState.filteredItems.filter { it.itemType == "LINK" || it.plainText.contains("http://") || it.plainText.contains("https://") }
                        "FILES" -> uiState.filteredItems.filter { it.attachments.any { a -> a.kind == "PDF" || a.kind == "DOCUMENT" || a.kind == "FILE" } }
                        "VOICE" -> uiState.filteredItems.filter { it.attachments.any { a -> a.kind == "VOICE" || a.kind == "AUDIO" } }
                        else -> uiState.filteredItems
                    }
                }
                if (displayedItems.isEmpty() && activeMediaFilter != "ALL") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = composerHeight + Spacing.xl),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No ${activeMediaFilter.lowercase()} items in this space yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        end = Spacing.md,
                        top = Spacing.md,
                        bottom = composerHeight + Spacing.md
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        count = displayedItems.size,
                        key = { index -> displayedItems[index].id }
                    ) { index ->
                        val item = displayedItems[index]
                        val olderItem = displayedItems.getOrNull(index + 1)
                        val showDateHeader = olderItem == null || !isSameCalendarDay(item.createdAt, olderItem.createdAt)

                        Column(
                            modifier = Modifier.animateItem(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (showDateHeader) {
                                TimestampHeader(timestamp = item.createdAt)
                            }

                            val swipeState = rememberSwipeToDismissBoxState()
                            LaunchedEffect(swipeState.currentValue) {
                                when (swipeState.currentValue) {
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        viewModel.openQuickReminderDialog(item.id)
                                        swipeState.snapTo(SwipeToDismissBoxValue.Settled)
                                    }
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        viewModel.requestDeleteItems(listOf(item.id))
                                        swipeState.snapTo(SwipeToDismissBoxValue.Settled)
                                    }
                                    SwipeToDismissBoxValue.Settled -> Unit
                                }
                            }

                            SwipeToDismissBox(
                                state = swipeState,
                                enableDismissFromStartToEnd = !uiState.isSelectionMode,
                                enableDismissFromEndToStart = !uiState.isSelectionMode,
                                modifier = Modifier.semantics {
                                    customActions = listOf(
                                        CustomAccessibilityAction("Quick remind") {
                                            viewModel.openQuickReminderDialog(item.id)
                                            true
                                        },
                                        CustomAccessibilityAction("Delete item") {
                                            viewModel.requestDeleteItems(listOf(item.id))
                                            true
                                        }
                                    )
                                },
                                backgroundContent = {
                                    val target = swipeState.targetValue
                                    val bgColor = when (target) {
                                        SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                                        SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                                        SwipeToDismissBoxValue.Settled -> androidx.compose.ui.graphics.Color.Transparent
                                    }
                                    val alignment = if (target == SwipeToDismissBoxValue.StartToEnd) {
                                        Alignment.CenterStart
                                    } else {
                                        Alignment.CenterEnd
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(vertical = 3.dp)
                                            .background(bgColor, MaterialTheme.shapes.medium)
                                            .padding(horizontal = Spacing.lg),
                                        contentAlignment = alignment
                                    ) {
                                        if (target == SwipeToDismissBoxValue.StartToEnd) {
                                            Icon(
                                                painter = painterResource(R.drawable.round_access_alarm_24),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        } else if (target == SwipeToDismissBoxValue.EndToStart) {
                                            Icon(
                                                painter = painterResource(R.drawable.round_delete_24),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            ) {
                                TimelineItemCard(
                                item = item,
                                replyToItem = item.replyToItemId?.let { itemsById[it] },
                                isSelected = item.id in uiState.selectedItemIds,
                                isSelectionMode = uiState.isSelectionMode,
                                isBlinking = item.id == uiState.blinkItemId,
                                searchQuery = if (uiState.isSearchActive) uiState.searchQuery else "",
                                playingAudioPath = uiState.playingAudioPath,
                                audioPlaybackProgress = uiState.audioPlaybackProgress,
                                audioPlaybackSpeed = uiState.audioPlaybackSpeed,
                                reactions = uiState.itemReactions[item.id].orEmpty(),
                                hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
                                externalLinkWarningEnabled = uiState.externalLinkWarningEnabled,
                                onClick = {
                                    if (uiState.isSelectionMode) {
                                        viewModel.toggleSelection(item.id)
                                    } else {
                                        viewModel.showContextMenu(item)
                                    }
                                },
                                onLongClick = {
                                    if (uiState.isSelectionMode) {
                                        viewModel.toggleSelection(item.id)
                                    } else {
                                        viewModel.showContextMenu(item)
                                    }
                                },
                                onReplyPreviewClick = { replyId -> viewModel.scrollToItem(replyId) },
                                onOpenNoteEditor = {
                                    onOpenNoteEditor(
                                        NoteEditorArgs(spaceId = spaceId, itemId = item.id)
                                    )
                                },
                                onOpenImagePreview = onOpenImagePreview,
                                onOpenAttachment = { attachment ->
                                    AttachmentViewerLauncher.openAttachment(context, attachment)
                                        .onFailure { error ->
                                            statusController.error(
                                                error.message ?: "No installed app can open this file"
                                            )
                                        }
                                },
                                onToggleAudioPlayback = viewModel::toggleAudioPlayback,
                                onCycleAudioSpeed = viewModel::cycleAudioPlaybackSpeed,
                                onSeekAudioToFraction = viewModel::seekAudioTo,
                                onToggleReaction = { key -> viewModel.toggleItemReaction(item.id, key) },
                                onToggleChecklistItem = { lineIndex ->
                                    viewModel.toggleChecklistItem(item.id, lineIndex)
                                },
                                onTagClick = { tag -> viewModel.selectTag(tag) }
                            )
                            }
                        }
                    }
                }
                }
            }

            ScrollToBottomFab(
                isVisible = showScrollToBottom,
                onClick = {
                    scope.launch {
                        if (uiState.filteredItems.isNotEmpty()) {
                            listState.animateScrollToItem(0)
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = composerHeight + Spacing.md, end = Spacing.lg)
            )

            QuickCaptureComposer(
                uiState = uiState,
                onTextChange = viewModel::updateComposerText,
                onTitleChange = viewModel::updateComposerTitle,
                onPriorityChange = viewModel::updateComposerPriority,
                onAddTag = viewModel::addComposerTag,
                onRemoveTag = viewModel::removeComposerTag,
                onToggleMetadata = viewModel::toggleMetadataExpanded,
                onSetReminder = viewModel::setComposerReminder,
                onCancelReply = { viewModel.setReplyToItem(null) },
                onImportAttachments = viewModel::importAttachments,
                onCancelImport = viewModel::cancelAttachmentImport,
                onRemoveAttachment = viewModel::removeStagedAttachment,
                onStartRecording = viewModel::startVoiceRecording,
                onStopRecording = viewModel::stopVoiceRecording,
                onCancelRecording = viewModel::cancelVoiceRecording,
                onToggleAudioPlayback = viewModel::toggleAudioPlayback,
                onSend = viewModel::sendQuickCapture,
                onExpandToNoteEditor = {
                    viewModel.prepareExpandToNoteEditor { editorArgs ->
                        onOpenNoteEditor(editorArgs)
                    }
                },
                onOpenCamera = onOpenCamera,
                onOpenImagePreview = onOpenImagePreview,
                onDismissDraftBanner = viewModel::dismissRestoredDraftBanner,
                onDiscardDraft = viewModel::discardComposerDraft,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onGloballyPositioned { coordinates ->
                        composerHeight = with(density) { coordinates.size.height.toDp() }
                    }
            )
        }
    }

    uiState.contextMenuItem?.let { targetItem ->
        TimelineItemContextSheet(
            item = targetItem,
            onDismiss = { viewModel.showContextMenu(null) },
            onOpenEditor = {
                viewModel.showContextMenu(null)
                onOpenNoteEditor(NoteEditorArgs(spaceId = spaceId, itemId = targetItem.id))
            },
            onReply = { viewModel.setReplyToItem(targetItem) },
            onMoveToSpace = { viewModel.openMoveToSpaceSheet(listOf(targetItem.id)) },
            onTogglePin = { viewModel.togglePinItem(targetItem.id, !targetItem.isPinned) },
            onToggleFavorite = { viewModel.toggleFavoriteItem(targetItem.id, !targetItem.isFavorite) },
            onCopy = { viewModel.copyItems(listOf(targetItem.id)) },
            onShare = {
                viewModel.showContextMenu(null)
                shareTargetItem = targetItem
            },
            onSetReminder = { viewModel.openQuickReminderDialog(targetItem.id) },
            onSelect = {
                viewModel.showContextMenu(null)
                viewModel.toggleSelection(targetItem.id)
            },
            onDelete = { viewModel.requestDeleteItems(listOf(targetItem.id)) }
        )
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

    if (uiState.showMoveToSpaceSheet) {
        SpacePickerSheet(
            spaces = uiState.availableSpaces,
            currentSpaceId = spaceId,
            itemCount = uiState.moveTargetItemIds.size,
            onSelectSpace = viewModel::moveItemsToSpace,
            onDismiss = viewModel::dismissMoveToSpaceSheet
        )
    }

    if (uiState.showDeleteConfirmation) {
        DeleteTimelineItemsDialog(
            count = uiState.pendingDeleteItemIds.size,
            onConfirm = viewModel::confirmDeleteItems,
            onDismiss = viewModel::dismissDeleteConfirmation
        )
    }

    uiState.quickReminderTargetItemId?.let { targetId ->
        val existingTrigger = itemsById[targetId]?.reminderPolicy?.takeIf { it.isEnabled }?.nextTriggerAt
        QuickReminderPickerDialog(
            currentTriggerAt = existingTrigger,
            onSetReminder = { triggerAt -> viewModel.setItemQuickReminder(targetId, triggerAt) },
            onDismiss = viewModel::dismissQuickReminderDialog
        )
    }

    if (uiState.showSpaceReminderDefaultDialog) {
        val currentSpace = uiState.space
        SpaceReminderDefaultsDialog(
            spaceName = currentSpace?.name ?: "Space",
            initialDefault = currentSpace?.reminderDefault ?: SpaceReminderDefault(),
            onDismiss = viewModel::dismissSpaceReminderDefaultDialog,
            onSave = viewModel::updateSpaceReminderDefault
        )
    }

    if (showPinnedListDialog) {
        PinnedItemsListDialog(
            pinnedItems = uiState.pinnedItems,
            onSelectItem = { itemId ->
                showPinnedListDialog = false
                viewModel.scrollToItem(itemId)
            },
            onDismiss = { showPinnedListDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimelineSearchTopBar(
    query: String,
    resultCount: Int,
    currentIndex: Int,
    onQueryChange: (String) -> Unit,
    onNavigate: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    TopAppBar(
        navigationIcon = {
            HintTooltip(stringResource(R.string.common_back)) {
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.round_arrow_back_24),
                        contentDescription = stringResource(R.string.common_back)
                    )
                }
            }
        },
        title = {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = LocalContentColor.current,
                    textDirection = TextDirection.Content
                ),
                cursorBrush = SolidColor(LocalContentColor.current),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onNavigate(true) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search in space…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = LocalContentColor.current.copy(alpha = 0.5f)
                            )
                        }
                        innerTextField()
                    }
                }
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.round_close_24),
                        contentDescription = stringResource(R.string.common_clear)
                    )
                }
                Text(
                    text = if (resultCount > 0) "${currentIndex + 1} of $resultCount" else "0 of 0",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                IconButton(onClick = { onNavigate(true) }, enabled = resultCount > 0) {
                    Icon(
                        painter = painterResource(R.drawable.round_expand_less_24),
                        contentDescription = stringResource(R.string.search_previous)
                    )
                }
                IconButton(onClick = { onNavigate(false) }, enabled = resultCount > 0) {
                    Icon(
                        painter = painterResource(R.drawable.round_expand_more_24),
                        contentDescription = stringResource(R.string.search_next)
                    )
                }
            }
        }
    )
}

@Composable
private fun PinnedTimelineItemBar(
    pinnedItems: List<InformationItemModel>,
    activeIndex: Int,
    onClick: () -> Unit,
    onListClick: () -> Unit
) {
    val current = pinnedItems.getOrNull(activeIndex) ?: return
    val labelText = if (pinnedItems.size > 1) {
        "Pinned (${activeIndex + 1}/${pinnedItems.size})"
    } else {
        "Pinned"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                AnimatedContent(
                    targetState = current,
                    transitionSpec = {
                        (slideInVertically { it } + fadeIn()) togetherWith
                            (slideOutVertically { -it } + fadeOut())
                    },
                    label = "PinnedTimelineItemTransition"
                ) { pinned ->
                    Text(
                        text = pinned.title?.takeIf { it.isNotBlank() }
                            ?: pinned.previewText.ifBlank { pinned.itemType },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onListClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(R.drawable.round_list_24),
                    contentDescription = "All pinned items",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun isSameCalendarDay(firstMillis: Long, secondMillis: Long): Boolean {
    val zone = ZoneId.systemDefault()
    val firstDate = Instant.ofEpochMilli(firstMillis).atZone(zone).toLocalDate()
    val secondDate = Instant.ofEpochMilli(secondMillis).atZone(zone).toLocalDate()
    return firstDate == secondDate
}
