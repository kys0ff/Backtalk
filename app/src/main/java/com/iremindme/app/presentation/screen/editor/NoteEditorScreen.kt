package com.iremindme.app.presentation.screen.editor

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.iremindme.app.R
import com.iremindme.app.common.lock.LocalDateFormatter
import com.iremindme.app.domain.model.AttachmentImportState
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.presentation.components.status_scaffold.LocalStatusController
import com.iremindme.app.presentation.components.status_scaffold.ScaffoldStatus
import com.iremindme.app.presentation.components.status_scaffold.error
import com.iremindme.app.presentation.components.status_scaffold.warning
import com.iremindme.app.presentation.components.ShareActionsSheet
import com.iremindme.app.presentation.screen.editor.components.LinkInsertDialog
import com.iremindme.app.util.SharePayload
import com.iremindme.app.presentation.screen.editor.components.MarkdownFormattingBar
import com.iremindme.app.presentation.screen.editor.components.MarkdownReaderView
import com.iremindme.app.presentation.screen.messages.components.MessageSchedulingDialogs
import com.iremindme.app.presentation.state.editor.NoteEditorArgs
import com.iremindme.app.presentation.state.editor.NoteSaveStatus
import com.iremindme.app.presentation.status.SchedulingStage
import com.iremindme.app.presentation.viewmodel.NoteEditorViewModel
import com.iremindme.app.util.AttachmentViewerLauncher
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    args: NoteEditorArgs,
    capturedImageUri: String? = null,
    onCapturedImageConsumed: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenImagePreview: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: NoteEditorViewModel = koinViewModel(
        key = "editor_${args.spaceId}_${args.itemId ?: "new"}",
        parameters = { parametersOf(args) }
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val statusController = LocalStatusController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dateFormatter = LocalDateFormatter.current

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showPriorityDialog by remember { mutableStateOf(false) }
    var customSchedulingStage by remember { mutableStateOf(SchedulingStage.Hidden) }
    var hasDisplayedStatus by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAttachments(uris, insertInline = true)
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAttachments(uris, insertInline = true)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onOpenCamera()
        } else {
            statusController.warning("Camera permission is needed to take photos")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            statusController.warning("Allow notifications in Settings so reminders can alert you")
        }
        viewModel.openReminderDialog()
    }

    fun launchCameraWithPermission() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onOpenCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun openReminderWithPermissionCheck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.openReminderDialog()
    }

    LaunchedEffect(capturedImageUri) {
        val uri = capturedImageUri
        if (uri != null) {
            viewModel.importAttachments(
                uris = listOf(Uri.parse(uri)),
                insertInline = true,
                mimeTypeHint = "image/jpeg"
            )
            onCapturedImageConsumed()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.saveDraftNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(state.scaffoldStatus, state.scaffoldMessage) {
        val message = state.scaffoldMessage
        if (message != null && state.scaffoldStatus != ScaffoldStatus.None) {
            hasDisplayedStatus = true
            statusController.show(
                status = state.scaffoldStatus,
                message = message
            )
        } else if (hasDisplayedStatus) {
            hasDisplayedStatus = false
            statusController.dismiss()
        }
    }

    BackHandler(enabled = true) {
        when {
            customSchedulingStage != SchedulingStage.Hidden -> {
                customSchedulingStage = SchedulingStage.Hidden
            }
            state.showLinkDialog -> viewModel.dismissLinkDialog()
            state.showReminderDialog -> viewModel.dismissReminderDialog()
            showPriorityDialog -> showPriorityDialog = false
            showAttachSheet -> showAttachSheet = false
            state.showDiscardConfirmation -> viewModel.dismissDiscardConfirmation()
            state.showDeleteConfirmation -> viewModel.dismissDeleteConfirmation()
            else -> viewModel.onNavigateBack(onBack)
        }
    }

    val statusSubtitle = remember(state.saveStatus, state.restoredFromDraft, state.isDirty) {
        when {
            state.saveStatus == NoteSaveStatus.Saving -> "Saving..."
            state.saveStatus == NoteSaveStatus.Error -> "Save failed"
            state.restoredFromDraft -> "Draft restored"
            state.saveStatus == NoteSaveStatus.Saved -> "Autosaved"
            state.isDirty -> "Unsaved changes"
            else -> null
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = { viewModel.onNavigateBack(onBack) }) {
                        Icon(
                            painter = painterResource(R.drawable.round_arrow_back_24),
                            contentDescription = stringResource(R.string.common_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (state.itemId == null) "New Note" else "Edit Note",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (statusSubtitle != null) {
                            Text(
                                text = statusSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.saveStatus == NoteSaveStatus.Error) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::undo,
                        enabled = state.canUndo && !state.isReadingMode
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_reply_24),
                            contentDescription = "Undo"
                        )
                    }
                    IconButton(
                        onClick = viewModel::redo,
                        enabled = state.canRedo && !state.isReadingMode
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_reply_24),
                            contentDescription = "Redo",
                            modifier = Modifier.graphicsLayer { scaleX = -1f }
                        )
                    }
                    IconButton(onClick = viewModel::toggleReadingMode) {
                        Icon(
                            painter = painterResource(
                                if (state.isReadingMode) R.drawable.round_edit_24
                                else R.drawable.round_visibility_24
                            ),
                            contentDescription = if (state.isReadingMode) "Edit mode" else "Reading mode"
                        )
                    }
                    IconButton(onClick = ::openReminderWithPermissionCheck) {
                        Icon(
                            painter = painterResource(R.drawable.round_access_alarm_24),
                            contentDescription = "Set reminder",
                            tint = if (state.reminderTriggerAt != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = { viewModel.saveNote { onBack() } },
                        enabled = state.hasContent && state.saveStatus != NoteSaveStatus.Saving
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_check_24),
                            contentDescription = "Save note"
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                painter = painterResource(R.drawable.round_more_vert_24),
                                contentDescription = "More options"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Attach photo or video") },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_add_photo_alternate_24),
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                        )
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Take photo") },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_image_24),
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    launchCameraWithPermission()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Attach file, PDF, or audio") },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_folder_24),
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    documentLauncher.launch(arrayOf("*/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share / WhatsApp / SMS") },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_share_24),
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showShareSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Print / Export as PDF") },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_description_24),
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    com.iremindme.app.util.NotePrintExporter.printNote(
                                        context = context,
                                        title = state.title,
                                        markdown = state.bodyValue.text
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Priority: ${formatPriorityLabel(state.priority)}") },
                                onClick = {
                                    showOverflowMenu = false
                                    showPriorityDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Discard draft") },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_close_24),
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.requestDiscardDraft()
                                }
                            )
                            if (state.itemId != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Delete note",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.round_delete_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.requestDeleteNote()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (state.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                AnimatedVisibility(
                    visible = state.reminderTriggerAt != null || state.priority != ItemPriority.NORMAL
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        state.reminderTriggerAt?.let { triggerAt ->
                            AssistChip(
                                onClick = ::openReminderWithPermissionCheck,
                                label = {
                                    Text(
                                        text = dateFormatter.formatDateTime(triggerAt),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.round_access_alarm_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                        if (state.priority != ItemPriority.NORMAL) {
                            AssistChip(
                                onClick = { showPriorityDialog = true },
                                label = { Text("Priority: ${formatPriorityLabel(state.priority)}") }
                            )
                        }
                    }
                }

                val importState = state.importState
                if (importState is AttachmentImportState.InProgress) {
                    AttachmentImportProgressBanner(
                        importState = importState,
                        onCancel = viewModel::cancelAttachmentImport
                    )
                }

                if (state.isReadingMode) {
                    MarkdownReaderView(
                        title = state.title,
                        bodyMarkdown = state.bodyValue.text,
                        attachments = state.attachments,
                        playingAudioPath = state.playingAudioPath,
                        audioPlaybackProgress = state.audioPlaybackProgress,
                        onToggleChecklist = viewModel::toggleChecklistInReadingMode,
                        onOpenImagePreview = onOpenImagePreview,
                        onToggleAudio = viewModel::toggleAudioPlayback,
                        onOpenAttachment = { attachment ->
                            AttachmentViewerLauncher.openAttachment(context, attachment)
                                .onFailure { error ->
                                    statusController.error(
                                        error.message ?: "Unable to open attachment"
                                    )
                                }
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        BasicTextField(
                            value = state.title,
                            onValueChange = viewModel::onTitleChange,
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences
                            ),
                            decorationBox = { innerTextField ->
                                if (state.title.isEmpty()) {
                                    Text(
                                        text = "Title (optional)",
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                                innerTextField()
                            }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )

                        BasicTextField(
                            value = state.bodyValue,
                            onValueChange = viewModel::onBodyValueChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 280.dp),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences
                            ),
                            decorationBox = { innerTextField ->
                                if (state.bodyValue.text.isEmpty()) {
                                    Text(
                                        text = "Write your note in Markdown…",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                                innerTextField()
                            }
                        )

                        if (state.attachments.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Attachments (${state.attachments.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            EditorAttachmentStrip(
                                attachments = state.attachments,
                                playingAudioPath = state.playingAudioPath,
                                onPreview = { attachment ->
                                    when (attachment.kind) {
                                        AttachmentKind.IMAGE -> onOpenImagePreview(attachment.localPath)
                                        AttachmentKind.VOICE, AttachmentKind.AUDIO -> {
                                            viewModel.toggleAudioPlayback(attachment.localPath)
                                        }
                                        else -> {
                                            AttachmentViewerLauncher.openAttachment(context, attachment)
                                                .onFailure { error ->
                                                    statusController.error(
                                                        error.message ?: "Unable to open attachment"
                                                    )
                                                }
                                        }
                                    }
                                },
                                onInsertInline = viewModel::insertAttachmentInline,
                                onRemove = viewModel::removeAttachment
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    MarkdownFormattingBar(
                        onHeadingClick = viewModel::applyHeading,
                        onBoldClick = viewModel::toggleBold,
                        onItalicClick = viewModel::toggleItalic,
                        onUnderlineClick = viewModel::toggleUnderline,
                        onStrikethroughClick = viewModel::toggleStrikethrough,
                        onBulletListClick = viewModel::toggleBulletList,
                        onNumberedListClick = viewModel::toggleNumberedList,
                        onChecklistClick = viewModel::toggleChecklist,
                        onLinkClick = viewModel::openLinkDialog,
                        onCodeBlockClick = { viewModel.insertCodeBlock() },
                        onAttachClick = { showAttachSheet = true }
                    )
                }
            }
        }
    }

    if (state.showLinkDialog) {
        val selection = state.bodyValue.selection
        val selectedLabel = if (!selection.collapsed) {
            val start = selection.min.coerceIn(0, state.bodyValue.text.length)
            val end = selection.max.coerceIn(start, state.bodyValue.text.length)
            state.bodyValue.text.substring(start, end).takeIf { '\n' !in it }.orEmpty()
        } else {
            ""
        }
        LinkInsertDialog(
            initialLabel = selectedLabel,
            onInsert = { url, label -> viewModel.insertLink(url, label) },
            onDismiss = viewModel::dismissLinkDialog
        )
    }

    if (state.showReminderDialog) {
        NoteReminderPickerDialog(
            currentReminderMillis = state.reminderTriggerAt,
            onSelectReminder = { triggerAt -> viewModel.setReminder(triggerAt) },
            onOpenCustomPicker = {
                viewModel.dismissReminderDialog()
                customSchedulingStage = SchedulingStage.SelectingDate
            },
            onDismiss = viewModel::dismissReminderDialog
        )
    }

    if (customSchedulingStage != SchedulingStage.Hidden) {
        val initialUtcMillis = remember(customSchedulingStage) {
            val localDate = LocalDate.now()
            localDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        val nowTime = remember(customSchedulingStage) { LocalTime.now().plusHours(1) }
        val timePickerState = rememberTimePickerState(
            initialHour = nowTime.hour,
            initialMinute = nowTime.minute
        )
        MessageSchedulingDialogs(
            stage = customSchedulingStage,
            datePickerState = datePickerState,
            timePickerState = timePickerState,
            onStageChange = { customSchedulingStage = it },
            onSchedule = { timestamp ->
                viewModel.setReminder(timestamp)
                customSchedulingStage = SchedulingStage.Hidden
            }
        )
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Attach to note",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                AttachOptionRow(
                    iconRes = R.drawable.round_add_photo_alternate_24,
                    title = "Photo or video",
                    subtitle = "Choose from gallery",
                    onClick = {
                        showAttachSheet = false
                        galleryLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageAndVideo
                            )
                        )
                    }
                )
                AttachOptionRow(
                    iconRes = R.drawable.round_image_24,
                    title = "Take photo",
                    subtitle = "Capture using camera",
                    onClick = {
                        showAttachSheet = false
                        launchCameraWithPermission()
                    }
                )
                AttachOptionRow(
                    iconRes = R.drawable.round_folder_24,
                    title = "File, PDF, or audio",
                    subtitle = "Browse device documents",
                    onClick = {
                        showAttachSheet = false
                        documentLauncher.launch(arrayOf("*/*"))
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showShareSheet) {
        ShareActionsSheet(
            payload = SharePayload(
                title = state.title.takeIf { it.isNotBlank() },
                body = state.bodyValue.text,
                markdownBody = state.bodyValue.text,
                attachments = state.attachments
            ),
            onDismiss = { showShareSheet = false }
        )
    }

    if (showPriorityDialog) {
        val priorities = listOf(
            ItemPriority.LOW,
            ItemPriority.NORMAL,
            ItemPriority.HIGH,
            ItemPriority.CRITICAL
        )
        AlertDialog(
            onDismissRequest = { showPriorityDialog = false },
            title = { Text("Note priority") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    priorities.forEach { priority ->
                        val isSelected = state.priority == priority
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.updatePriority(priority)
                                    showPriorityDialog = false
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatPriorityLabel(priority),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (isSelected) {
                                    Icon(
                                        painter = painterResource(R.drawable.round_check_24),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPriorityDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (state.showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDiscardConfirmation,
            title = { Text("Discard draft?") },
            text = {
                Text(
                    "Unsaved changes in this draft will be discarded without updating the saved note."
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.discardDraft(onBack) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDiscardConfirmation) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (state.showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteConfirmation,
            title = { Text("Delete note?") },
            text = {
                Text("This note and its unreferenced attachments will be permanently removed.")
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteNote(onBack) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteConfirmation) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun AttachmentImportProgressBanner(
    importState: AttachmentImportState.InProgress,
    onCancel: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = buildString {
                        append("Importing ${importState.currentIndex}/${importState.totalCount}")
                        importState.currentFileName?.takeIf { it.isNotBlank() }?.let {
                            append(": $it")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
            val totalBytes = importState.totalBytes
            if (totalBytes != null && totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { (importState.bytesCopied.toFloat() / totalBytes).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun EditorAttachmentStrip(
    attachments: List<AttachmentModel>,
    playingAudioPath: String?,
    onPreview: (AttachmentModel) -> Unit,
    onInsertInline: (AttachmentModel) -> Unit,
    onRemove: (String) -> Unit
) {
    val context = LocalContext.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(attachments, key = { it.id }) { attachment ->
            val isPlaying = playingAudioPath == attachment.localPath
            Surface(
                modifier = Modifier
                    .width(210.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPreview(attachment) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (attachment.kind == AttachmentKind.IMAGE) {
                        AsyncImage(
                            model = runCatching {
                                ImageRequest.Builder(context)
                                    .data(
                                        com.iremindme.app.util.AttachmentContentUris.forPath(
                                            context,
                                            attachment.localPath
                                        )
                                    )
                                    .diskCachePolicy(CachePolicy.DISABLED)
                                    .build()
                            }.getOrNull(),
                            contentDescription = attachment.displayName ?: "Image",
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        val iconRes = when (attachment.kind) {
                            AttachmentKind.VOICE, AttachmentKind.AUDIO -> {
                                if (isPlaying) R.drawable.round_pause_24
                                else R.drawable.round_keyboard_voice_24
                            }
                            AttachmentKind.VIDEO -> R.drawable.round_videocam_24
                            AttachmentKind.PDF, AttachmentKind.DOCUMENT -> R.drawable.round_description_24
                            else -> R.drawable.round_folder_24
                        }
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attachment.displayName ?: "Attachment",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = attachment.kind.lowercase(Locale.US)
                                .replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { onInsertInline(attachment) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_add_24),
                            contentDescription = "Insert inline",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { onRemove(attachment.id) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_close_24),
                            contentDescription = "Remove attachment",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachOptionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NoteReminderPickerDialog(
    currentReminderMillis: Long?,
    onSelectReminder: (Long?) -> Unit,
    onOpenCustomPicker: () -> Unit,
    onDismiss: () -> Unit
) {
    val presets = remember {
        val now = System.currentTimeMillis()
        val inOneHour = now + 60L * 60L * 1000L

        val laterTodayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) {
                timeInMillis = now + 3L * 60L * 60L * 1000L
            }
        }

        val tomorrowCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val nextWeekCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 7)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        listOf(
            "In 1 hour" to inOneHour,
            "Later today" to laterTodayCal.timeInMillis,
            "Tomorrow 9:00 AM" to tomorrowCal.timeInMillis,
            "Next week" to nextWeekCal.timeInMillis
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.round_access_alarm_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Note reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { (label, timestamp) ->
                    OutlinedButton(
                        onClick = { onSelectReminder(timestamp) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = label)
                    }
                }
                Button(
                    onClick = onOpenCustomPicker,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "Custom date & time")
                }
                if (currentReminderMillis != null) {
                    TextButton(
                        onClick = { onSelectReminder(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Clear reminder",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

private fun formatPriorityLabel(priority: String): String =
    priority.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
