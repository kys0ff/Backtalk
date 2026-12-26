package com.iremindme.app.presentation.screen.spaces

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iremindme.app.R
import com.iremindme.app.domain.model.SpaceModel
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.iremindme.app.common.lock.AppLockManager
import com.iremindme.app.common.lock.BiometricResult
import com.iremindme.app.common.lock.LocalAppLockManagerOrNull
import com.iremindme.app.common.lock.LocalBiometricManagerOrNull
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.components.status_scaffold.LocalStatusController
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.screen.spaces.components.QuickCaptureSheet
import com.iremindme.app.presentation.screen.spaces.components.SpaceCard
import com.iremindme.app.presentation.screen.spaces.components.SpaceEditorDialog
import com.iremindme.app.presentation.screen.spaces.components.SpaceReminderDefaultsDialog
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.viewmodel.SpacesViewModel
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpacesScreen(
    capturedImageUri: String? = null,
    onCapturedImageConsumed: () -> Unit = {},
    onOpenSpace: (String) -> Unit = {},
    onOpenNoteEditor: (NoteEditorArgs) -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenImagePreview: (String) -> Unit = {},
    onStatisticsClick: () -> Unit = {},
    onReviewClick: () -> Unit = {},
    todayDueCount: Int? = null,
    todayOverdueCount: Int = 0,
    onSettingsClick: () -> Unit = {},
    onRemindersClick: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SpacesViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val statusController = LocalStatusController.current
    val biometricManager = LocalBiometricManagerOrNull.current
    val appLockManager = LocalAppLockManagerOrNull.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val openSpaceWithLockCheck: (SpaceModel) -> Unit = { space ->
        val lockKey = AppLockManager.Keys.spaceKey(space.id)
        if (
            space.isBiometricLocked &&
            biometricManager != null &&
            appLockManager != null &&
            !appLockManager.isUnlocked(lockKey)
        ) {
            biometricManager.authenticate(
                titleRes = R.string.auth_title,
                subtitleRes = R.string.auth_subtitle,
                onResult = { result ->
                    if (result is BiometricResult.Success) {
                        appLockManager.setUnlocked(lockKey)
                        onOpenSpace(space.id)
                    }
                }
            )
        } else {
            onOpenSpace(space.id)
        }
    }

    var isSearchVisible by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val quickCaptureLabel = stringResource(R.string.spaces_quick_capture)
    var reminderDefaultsTarget by remember { mutableStateOf<SpaceModel?>(null) }
    var hasDisplayedStatus by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.scaffoldStatus, uiState.scaffoldMessage) {
        val message = uiState.scaffoldMessage
        if (message != null && uiState.scaffoldStatus != ScaffoldStatus.None) {
            hasDisplayedStatus = true
            statusController.show(
                status = uiState.scaffoldStatus,
                message = message
            )
        } else if (hasDisplayedStatus) {
            hasDisplayedStatus = false
            statusController.dismiss()
        }
    }

    LaunchedEffect(capturedImageUri) {
        val uriString = capturedImageUri ?: return@LaunchedEffect
        if (uiState.quickCaptureSheet == null) {
            viewModel.openQuickCaptureSheet()
        }
        viewModel.importQuickCaptureAttachments(
            uris = listOf(Uri.parse(uriString)),
            mimeTypeHint = "image/jpeg"
        )
        onCapturedImageConsumed()
    }

    BackHandler(enabled = isSearchVisible) {
        isSearchVisible = false
        viewModel.onSearchQueryChange("")
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Spaces",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    HintTooltip(stringResource(R.string.common_search)) {
                        IconButton(
                            onClick = {
                                if (isSearchVisible) {
                                    isSearchVisible = false
                                    viewModel.onSearchQueryChange("")
                                } else {
                                    isSearchVisible = true
                                }
                            }
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isSearchVisible) R.drawable.round_close_24
                                    else R.drawable.round_search_24
                                ),
                                contentDescription = stringResource(R.string.common_search)
                            )
                        }
                    }

                    HintTooltip(stringResource(R.string.spaces_create)) {
                        IconButton(onClick = { viewModel.openCreateSpaceDialog() }) {
                            Icon(
                                painter = painterResource(R.drawable.round_add_24),
                                contentDescription = stringResource(R.string.spaces_create)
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
                                text = { Text(stringResource(R.string.spaces_menu_library)) },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_docs_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onRemindersClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.spaces_menu_statistics)) },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_insert_chart_outlined_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onStatisticsClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.nav_settings)) },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_settings_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onSettingsClick()
                                }
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.openQuickCaptureSheet() },
                modifier = Modifier
                    .padding(bottom = 96.dp)
                    .semantics { contentDescription = quickCaptureLabel },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.round_add_24),
                        contentDescription = null
                    )
                },
                text = { Text(quickCaptureLabel) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(visible = isSearchVisible) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.spaces_search_placeholder)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.round_search_24),
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_close_24),
                                    contentDescription = stringResource(R.string.common_clear)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                )
            }

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (
                uiState.allSpaces.isEmpty() &&
                uiState.archivedSpaces.isEmpty()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(Spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_folder_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (uiState.searchQuery.isNotBlank()) {
                                "No spaces match \"${uiState.searchQuery}\""
                            } else {
                                "No spaces yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.searchQuery.isNotBlank()) {
                            TextButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Text(stringResource(R.string.spaces_clear_search))
                            }
                        } else {
                            TextButton(onClick = { viewModel.openCreateSpaceDialog() }) {
                                Text(stringResource(R.string.spaces_create_first))
                            }
                        }
                    }
                }
            } else {
                val activeOrderIds = remember(uiState.allSpaces) {
                    uiState.allSpaces.map { it.id }
                }
                val isFiltering = uiState.searchQuery.isNotBlank()
                val listState = rememberLazyListState()
                var didSnapToToday by remember { mutableStateOf(false) }

                LaunchedEffect(todayDueCount != null, isFiltering) {
                    if (!isFiltering && todayDueCount != null && !didSnapToToday) {
                        didSnapToToday = true
                        listState.scrollToItem(0)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = Spacing.sm,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    if (!isFiltering && todayDueCount != null) {
                        item(key = "today_focus") {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                shape = MaterialTheme.shapes.extraLarge,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.spaces_today_focus_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (todayDueCount > 0) {
                                                stringResource(
                                                    R.string.spaces_today_focus_count,
                                                    todayDueCount,
                                                    todayOverdueCount
                                                )
                                            } else {
                                                stringResource(R.string.spaces_today_focus_clear)
                                            },
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    TextButton(
                                        onClick = onReviewClick,
                                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                                    ) {
                                        Text(stringResource(R.string.spaces_today_review))
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.pinnedSpaces.isNotEmpty()) {
                        item(key = "header_pinned") {
                            SectionHeader(title = stringResource(R.string.spaces_section_pinned))
                        }
                        items(
                            items = uiState.pinnedSpaces,
                            key = { "pinned_${it.id}" }
                        ) { space ->
                            val orderIndex = activeOrderIds.indexOf(space.id)
                            SpaceCard(
                                space = space,
                                canMoveUp = !isFiltering && orderIndex > 0,
                                canMoveDown = !isFiltering && orderIndex in 0 until activeOrderIds.lastIndex,
                                onClick = { openSpaceWithLockCheck(space) },
                                onEdit = { viewModel.openEditSpaceDialog(space) },
                                onEditReminderDefaults = { reminderDefaultsTarget = space },
                                onTogglePin = { viewModel.togglePinSpace(space.id) },
                                onMoveUp = { viewModel.moveSpaceOrder(space.id, moveUp = true) },
                                onMoveDown = { viewModel.moveSpaceOrder(space.id, moveUp = false) },
                                onToggleArchive = {
                                    viewModel.setSpaceArchived(space.id, archived = !space.isArchived)
                                },
                                onDelete = { viewModel.requestDeleteSpace(space) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (uiState.recentSpaces.isNotEmpty()) {
                        item(key = "header_recent") {
                            SectionHeader(title = stringResource(R.string.spaces_section_recent))
                        }
                        items(
                            items = uiState.recentSpaces,
                            key = { "recent_${it.id}" }
                        ) { space ->
                            val orderIndex = activeOrderIds.indexOf(space.id)
                            SpaceCard(
                                space = space,
                                canMoveUp = !isFiltering && orderIndex > 0,
                                canMoveDown = !isFiltering && orderIndex in 0 until activeOrderIds.lastIndex,
                                onClick = { openSpaceWithLockCheck(space) },
                                onEdit = { viewModel.openEditSpaceDialog(space) },
                                onEditReminderDefaults = { reminderDefaultsTarget = space },
                                onTogglePin = { viewModel.togglePinSpace(space.id) },
                                onMoveUp = { viewModel.moveSpaceOrder(space.id, moveUp = true) },
                                onMoveDown = { viewModel.moveSpaceOrder(space.id, moveUp = false) },
                                onToggleArchive = {
                                    viewModel.setSpaceArchived(space.id, archived = !space.isArchived)
                                },
                                onDelete = { viewModel.requestDeleteSpace(space) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (uiState.allSpaces.isNotEmpty()) {
                        item(key = "header_all") {
                            SectionHeader(title = stringResource(R.string.spaces_section_all))
                        }
                        items(
                            items = uiState.allSpaces,
                            key = { "all_${it.id}" }
                        ) { space ->
                            val orderIndex = activeOrderIds.indexOf(space.id)
                            SpaceCard(
                                space = space,
                                canMoveUp = !isFiltering && orderIndex > 0,
                                canMoveDown = !isFiltering && orderIndex in 0 until activeOrderIds.lastIndex,
                                onClick = { openSpaceWithLockCheck(space) },
                                onEdit = { viewModel.openEditSpaceDialog(space) },
                                onEditReminderDefaults = { reminderDefaultsTarget = space },
                                onTogglePin = { viewModel.togglePinSpace(space.id) },
                                onMoveUp = { viewModel.moveSpaceOrder(space.id, moveUp = true) },
                                onMoveDown = { viewModel.moveSpaceOrder(space.id, moveUp = false) },
                                onToggleArchive = {
                                    viewModel.setSpaceArchived(space.id, archived = !space.isArchived)
                                },
                                onDelete = { viewModel.requestDeleteSpace(space) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (uiState.archivedSpaces.isNotEmpty()) {
                        item(key = "header_archived") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Spacing.sm)
                                    .clickable { viewModel.toggleArchivedSection() }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Archived Spaces (${uiState.archivedSpaces.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        painter = painterResource(
                                            if (uiState.showArchivedSection) R.drawable.round_expand_less_24
                                            else R.drawable.round_expand_more_24
                                        ),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (uiState.showArchivedSection) {
                            items(
                                items = uiState.archivedSpaces,
                                key = { "archived_${it.id}" }
                            ) { space ->
                                SpaceCard(
                                    space = space,
                                    canMoveUp = false,
                                    canMoveDown = false,
                                    onClick = { openSpaceWithLockCheck(space) },
                                    onEdit = { viewModel.openEditSpaceDialog(space) },
                                    onEditReminderDefaults = { reminderDefaultsTarget = space },
                                    onTogglePin = { viewModel.togglePinSpace(space.id) },
                                    onMoveUp = {},
                                    onMoveDown = {},
                                    onToggleArchive = {
                                        viewModel.setSpaceArchived(space.id, archived = false)
                                    },
                                    onDelete = { viewModel.requestDeleteSpace(space) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }

                    item(key = "bottom_spacer") {
                        Spacer(Modifier.height(Spacing.md))
                    }
                }
            }
        }
    }

    uiState.editorDialog?.let { editorState ->
        SpaceEditorDialog(
            state = editorState,
            onNameChange = viewModel::updateEditorName,
            onDescriptionChange = viewModel::updateEditorDescription,
            onIconSelect = viewModel::updateEditorIcon,
            onColorSelect = viewModel::updateEditorColor,
            onBiometricLockChange = viewModel::updateEditorBiometricLock,
            onReminderDefaultChange = viewModel::updateEditorReminderDefault,
            onDismiss = viewModel::dismissSpaceEditor,
            onSave = viewModel::saveSpaceEditor
        )
    }

    reminderDefaultsTarget?.let { targetSpace ->
        SpaceReminderDefaultsDialog(
            spaceName = targetSpace.name,
            initialDefault = targetSpace.reminderDefault ?: SpaceReminderDefault(),
            onDismiss = { reminderDefaultsTarget = null },
            onSave = { updated ->
                reminderDefaultsTarget = null
                viewModel.updateSpaceReminderDefault(targetSpace.id, updated)
            }
        )
    }

    uiState.spacePendingDelete?.let { spaceToDelete ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteSpace,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.round_delete_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.spaces_delete_title, spaceToDelete.name)) },
            text = {
                Text(stringResource(R.string.spaces_delete_message))
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDeleteSpace,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteSpace) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    uiState.quickCaptureSheet?.let { sheetState ->
        QuickCaptureSheet(
            sheetState = sheetState,
            spaces = uiState.allSpaces,
            onSelectSpace = viewModel::setQuickCaptureSpace,
            onTextChange = viewModel::updateQuickCaptureText,
            onTitleChange = viewModel::updateQuickCaptureTitle,
            onPriorityChange = viewModel::updateQuickCapturePriority,
            onAddTag = viewModel::addQuickCaptureTag,
            onRemoveTag = viewModel::removeQuickCaptureTag,
            onSetReminder = viewModel::setQuickCaptureReminder,
            onImportAttachments = viewModel::importQuickCaptureAttachments,
            onCancelImport = viewModel::cancelQuickCaptureImport,
            onRemoveAttachment = viewModel::removeQuickCaptureAttachment,
            onStartRecording = viewModel::startQuickCaptureVoiceRecording,
            onStopRecording = viewModel::stopQuickCaptureVoiceRecording,
            onCancelRecording = viewModel::cancelQuickCaptureVoiceRecording,
            onToggleVoicePlayback = viewModel::toggleVoicePlayback,
            onOpenCamera = onOpenCamera,
            onPreviewImage = onOpenImagePreview,
            onExpandToNoteEditor = {
                viewModel.prepareExpandToNoteEditor { editorArgs ->
                    onOpenNoteEditor(editorArgs)
                }
            },
            onSave = {
                viewModel.submitQuickCapture()
            },
            onDismiss = viewModel::dismissQuickCaptureSheet
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.xs)
    )
}
