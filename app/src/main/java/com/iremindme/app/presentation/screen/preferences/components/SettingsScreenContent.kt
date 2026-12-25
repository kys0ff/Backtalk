package com.iremindme.app.presentation.screen.preferences.components

import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iremindme.app.BuildConfig
import com.iremindme.app.R
import com.iremindme.app.common.lock.AppLockManager
import com.iremindme.app.common.lock.BiometricResult
import com.iremindme.app.common.lock.LocalAppLockManager
import com.iremindme.app.common.lock.rememberBiometricLauncher
import com.iremindme.app.presentation.components.status_scaffold.LocalStatusController
import com.iremindme.app.presentation.components.status_scaffold.StatusMessage
import com.iremindme.app.presentation.components.status_scaffold.error
import com.iremindme.app.presentation.components.status_scaffold.info
import com.iremindme.app.presentation.event.SettingsUiEvent
import com.iremindme.app.presentation.screen.components.changelog.ChangelogDialog
import com.iremindme.app.presentation.state.preferences.SettingsUiState
import com.iremindme.app.util.isSecurityEnabled
import com.iremindme.app.util.toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenContent(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    onNavigateBack: () -> Unit,
    onChangelogClick: () -> Unit,
    onSeeOnboarding: () -> Unit,
    onLicenseClicked: () -> Unit,
    onPrivacyPolicyClicked: () -> Unit = {},
    onTermsOfUseClicked: () -> Unit = {},
    onSecurityRecoveryClicked: () -> Unit = {},
    onMessagesHubClicked: () -> Unit = {},
    onCrashLogHistoryClicked: () -> Unit = {},
    onSimulateCrashClicked: () -> Unit,
    onCheckUpdates: () -> Unit,
    showBackButton: Boolean = true,
    categoryKey: SettingsCategoryKey? = null
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    val appLockManager = LocalAppLockManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val statusController = LocalStatusController.current

    var activeDialog by remember { mutableStateOf<SettingsDialog?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onEvent(SettingsUiEvent.OnRefreshBatteryStatus)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val biometricLauncher = rememberBiometricLauncher { result ->
        if (result is BiometricResult.Success) {
            appLockManager.setUnlocked(
                AppLockManager.Keys.SENSITIVE,
                30_000L
            )
        }
    }

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var devClickCount by remember { mutableIntStateOf(0) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let {
            selectedUri = it
            activeDialog = SettingsDialog.Export
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            onEvent(SettingsUiEvent.OnAutoExportFolderChange(it))
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            onEvent(SettingsUiEvent.CheckBackupEncryption(it))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            onEvent(SettingsUiEvent.OnRemindersToggle(true))
        } else {
            statusController.warning(StatusMessage.Res(R.string.onboarding_permission_notifications_desc))
        }
    }

    LaunchedEffect(state.isBackupEncrypted) {
        if (state.isBackupEncrypted != null) {
            activeDialog = SettingsDialog.ImportStrategy
        }
    }

    LaunchedEffect(state.showOldBackupWarning) {
        if (state.showOldBackupWarning) {
            activeDialog = SettingsDialog.OldBackupWarning
        }
    }

    LaunchedEffect(state.wrongPasswordError) {
        if (state.wrongPasswordError) {
            activeDialog = SettingsDialog.Password
        }
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            statusController.error(it)
            onEvent(SettingsUiEvent.ClearError)
        }
    }

    LaunchedEffect(state.successMessage) {
        state.successMessage?.let {
            statusController.info(it)
            onEvent(SettingsUiEvent.ClearSuccess)
        }
    }

    LaunchedEffect(state.backupLoading) {
        if (state.backupLoading) {
            statusController.loading(StatusMessage.Res(R.string.common_please_wait))
        } else {
            statusController.dismiss()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SettingsTopAppBar(
                onNavigateBack = onNavigateBack,
                scrollBehavior = scrollBehavior,
                showBackButton = showBackButton,
                title = categoryKey?.title
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Appearance Section
            if (categoryKey == null || categoryKey == SettingsCategoryKey.APPEARANCE) {
                SettingsSection(title = stringResource(R.string.settings_appearance)) {
                SettingsItem(
                    label = stringResource(R.string.settings_theme),
                    value = stringResource(state.themeMode.titleResId),
                    icon = painterResource(R.drawable.round_brightness_6_24),
                    onClick = { activeDialog = SettingsDialog.Theme }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_language),
                    value = stringResource(state.appLanguage.displayNameRes),
                    icon = painterResource(R.drawable.round_language_24),
                    onClick = { activeDialog = SettingsDialog.Language }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_dynamic_color),
                    supportingText = stringResource(R.string.settings_dynamic_color_desc),
                    icon = painterResource(R.drawable.round_palette_24),
                    checked = state.dynamicColorEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnDynamicColorToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_amoled_mode),
                    supportingText = stringResource(R.string.settings_amoled_mode_desc),
                    icon = painterResource(R.drawable.round_brightness_6_24),
                    checked = state.amoledMode,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnAmoledModeToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_date_format),
                    value = stringResource(state.dateFormat.titleResId),
                    icon = painterResource(R.drawable.round_calendar_today_24),
                    onClick = { activeDialog = SettingsDialog.DateFormat }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_time_format),
                    value = stringResource(state.timeFormat.titleResId),
                    icon = painterResource(R.drawable.round_calendar_clock_24),
                    onClick = { activeDialog = SettingsDialog.TimeFormat }
                )
            }

            }

            // Chat Section
            if (categoryKey == null || categoryKey == SettingsCategoryKey.CAPTURE_REMINDERS) {
                SettingsSection(title = stringResource(R.string.settings_chat)) {
                SettingsToggle(
                    label = stringResource(R.string.settings_trim_messages),
                    supportingText = stringResource(R.string.settings_trim_messages_desc),
                    icon = painterResource(R.drawable.round_content_cut_24px),
                    checked = state.trimMessagesEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnTrimMessagesToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_link_preview),
                    supportingText = stringResource(R.string.settings_link_preview_desc),
                    icon = painterResource(R.drawable.round_preview_24),
                    checked = state.linkPreviewEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnLinkPreviewToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_send_with_enter),
                    supportingText = stringResource(R.string.settings_send_with_enter_desc),
                    icon = painterResource(R.drawable.round_send_24),
                    checked = state.sendWithEnter,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnSendWithEnterToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_remove_image_metadata),
                    supportingText = stringResource(R.string.settings_remove_image_metadata_desc),
                    icon = painterResource(R.drawable.round_description_24),
                    checked = state.removeImageMetadataEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnRemoveImageMetadataToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_image_compression),
                    supportingText = stringResource(R.string.settings_image_compression_desc),
                    value = stringResource(state.imageCompressionLevel.titleResId),
                    icon = painterResource(R.drawable.round_image_24),
                    onClick = { activeDialog = SettingsDialog.ImageCompression }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_smart_pointing_images),
                    supportingText = stringResource(R.string.settings_smart_pointing_images_desc),
                    icon = painterResource(R.drawable.round_arrow_or_edge_24),
                    checked = state.smartImagePointingEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnSmartImagePointingToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_show_tags_bar),
                    supportingText = stringResource(R.string.settings_show_tags_bar_desc),
                    icon = painterResource(R.drawable.round_tag_24),
                    checked = state.showTagsBar,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnShowTagsBarToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_disable_context_menu),
                    supportingText = stringResource(R.string.settings_disable_context_menu_desc),
                    icon = painterResource(R.drawable.round_visibility_off_24),
                    checked = state.disableContextMenuOnLongClick,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnDisableContextMenuToggle(it)) }
                )
            }

            // Reminders Section
            SettingsSection(title = stringResource(R.string.settings_reminders)) {
                SettingsToggle(
                    label = stringResource(R.string.settings_reminders),
                    supportingText = stringResource(R.string.settings_reminders_desc),
                    icon = painterResource(R.drawable.round_notifications_24),
                    checked = state.remindersEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onEvent(SettingsUiEvent.OnRemindersToggle(enabled))
                        }
                    }
                )
                AnimatedVisibility(visible = state.remindersEnabled) {
                    Column {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SettingsItem(
                            label = stringResource(R.string.settings_reminder_interval),
                            value = stringResource(state.reminderInterval.titleResId),
                            icon = painterResource(R.drawable.round_refresh_24),
                            onClick = { activeDialog = SettingsDialog.ReminderInterval }
                        )
                    }
                }
            }

            }

            // Security Section
            if (categoryKey == null || categoryKey == SettingsCategoryKey.SECURITY_BACKUP) {
                SettingsSection(title = stringResource(R.string.settings_privacy_security)) {
                if (context.isSecurityEnabled()) {
                    SettingsToggle(
                        label = stringResource(R.string.settings_enable_app_lock),
                        supportingText = stringResource(R.string.settings_app_lock_desc),
                        icon = painterResource(R.drawable.round_lock_24),
                        checked = state.lockEnabled,
                        onCheckedChange = { enabled ->
                            if (state.lockEnabled && !appLockManager.isUnlocked(AppLockManager.Keys.SENSITIVE)) {
                                biometricLauncher()
                                // We don't toggle yet, we wait for user to authenticate and click again, 
                                // or we could handle it better. 
                                // To keep it simple: if unlocked, toggle. If not, prompt.
                            } else {
                                onEvent(SettingsUiEvent.OnLockToggle(enabled))
                            }
                        }
                    )
                    AnimatedVisibility(visible = state.lockEnabled) {
                        Column {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            val timeoutLabel = when (state.lockTimeoutMillis) {
                                0L -> stringResource(R.string.lock_timeout_immediately)
                                15_000L -> stringResource(R.string.lock_timeout_15s)
                                30_000L -> stringResource(R.string.lock_timeout_30s)
                                60_000L -> stringResource(R.string.lock_timeout_1m)
                                300_000L -> stringResource(R.string.lock_timeout_5m)
                                600_000L -> stringResource(R.string.lock_timeout_10m)
                                1_800_000L -> stringResource(R.string.lock_timeout_30m)
                                else -> state.lockTimeoutMillis.toString()
                            }
                            SettingsItem(
                                label = stringResource(R.string.settings_lock_timeout),
                                value = timeoutLabel,
                                icon = painterResource(R.drawable.round_access_alarm_24),
                                onClick = { activeDialog = SettingsDialog.LockTimeout }
                            )
                            AnimatedVisibility(visible = state.lockTimeoutMillis != 0L) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                SettingsToggle(
                                    label = stringResource(R.string.settings_lock_on_screen_off),
                                    supportingText = stringResource(R.string.settings_lock_on_screen_off_desc),
                                    icon = painterResource(R.drawable.round_screen_lock_portrait_24),
                                    checked = state.lockOnScreenOff,
                                    onCheckedChange = {
                                        onEvent(
                                            SettingsUiEvent.OnLockOnScreenOffToggle(
                                                it
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                SettingsToggle(
                    label = stringResource(R.string.settings_secure_screen),
                    supportingText = stringResource(R.string.settings_secure_screen_summary),
                    icon = painterResource(R.drawable.round_screen_lock_portrait_24),
                    checked = state.secureScreenEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnSecureScreenToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_external_link_warning),
                    supportingText = stringResource(R.string.settings_external_link_warning_desc),
                    icon = painterResource(R.drawable.round_warning_24),
                    checked = state.externalLinkWarningEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnExternalLinkWarningToggle(it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_haptic_feedback),
                    supportingText = stringResource(R.string.settings_haptic_feedback_desc),
                    icon = painterResource(R.drawable.round_vibration_24),
                    checked = state.hapticFeedbackEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.OnHapticFeedbackToggle(it)) }
                )
            }

            // Backup Section
            SettingsSection(title = stringResource(R.string.backup_title)) {
                SettingsItem(
                    label = stringResource(R.string.backup_export_title),
                    supportingText = stringResource(R.string.backup_export_desc),
                    icon = painterResource(R.drawable.round_send_24),
                    onClick = { exportLauncher.launch("iremindme_backup_${System.currentTimeMillis()}.irmb") }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.backup_import_title),
                    supportingText = stringResource(R.string.backup_import_desc),
                    icon = painterResource(R.drawable.round_reply_24),
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/json", "application/octet-stream", "*/*")
                        )
                    }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = "Encryption, Recovery & Drive",
                    supportingText = "12-word recovery phrase, Keystore key & optional Drive setup",
                    icon = painterResource(R.drawable.round_security_24),
                    onClick = onSecurityRecoveryClicked
                )
            }

            // Auto Export Section
            SettingsSection(title = stringResource(R.string.auto_export_title)) {
                SettingsToggle(
                    label = stringResource(R.string.auto_export_title),
                    supportingText = stringResource(R.string.auto_export_summary),
                    icon = painterResource(R.drawable.round_update_24),
                    checked = state.autoExportEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && state.autoExportUri == null) folderLauncher.launch(null)
                        else onEvent(SettingsUiEvent.OnAutoExportToggle(enabled))
                    }
                )

                AnimatedVisibility(visible = state.autoExportEnabled) {
                    Column {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        val folderName = state.autoExportUri?.let {
                            DocumentFile.fromTreeUri(context, it.toUri())?.name
                        } ?: stringResource(R.string.auto_export_no_folder)
                        SettingsItem(
                            label = stringResource(R.string.auto_export_folder),
                            value = folderName,
                            icon = painterResource(R.drawable.round_folder_24),
                            onClick = { folderLauncher.launch(null) }
                        )
                        SettingsItem(
                            label = stringResource(R.string.auto_export_interval),
                            value = stringResource(state.autoRepeatFrequency.titleResId),
                            icon = painterResource(R.drawable.round_refresh_24),
                            onClick = { activeDialog = SettingsDialog.AutoExportInterval }
                        )
                        SettingsItem(
                            label = stringResource(R.string.auto_export_max_count),
                            supportingText = stringResource(R.string.auto_export_max_count_desc),
                            value = if (state.autoExportMaxCount == 0) stringResource(R.string.auto_export_max_count_unlimited)
                            else state.autoExportMaxCount.toString(),
                            icon = painterResource(R.drawable.round_folder_24),
                            onClick = { activeDialog = SettingsDialog.MaxBackups }
                        )
                        SettingsToggle(
                            label = stringResource(R.string.auto_export_encrypt),
                            icon = painterResource(R.drawable.round_lock_24),
                            checked = state.autoExportEncrypted,
                            onCheckedChange = {
                                onEvent(SettingsUiEvent.OnAutoExportEncryptionToggle(it))
                                if (it && state.autoExportPassword.isNullOrBlank()) {
                                    activeDialog = SettingsDialog.AutoExportPassword
                                }
                            }
                        )
                        AnimatedVisibility(visible = state.autoExportEncrypted) {
                            SettingsItem(
                                label = stringResource(R.string.auto_export_password),
                                value = if (state.autoExportPassword.isNullOrBlank())
                                    stringResource(R.string.common_not_set)
                                else stringResource(R.string.common_password_set),
                                icon = painterResource(R.drawable.round_security_24),
                                onClick = { activeDialog = SettingsDialog.AutoExportPassword }
                            )
                        }
                    }
                }
            }

            }

            // Troubleshooting Section
            if (categoryKey == null || categoryKey == SettingsCategoryKey.STORAGE_RELIABILITY) {
                SettingsSection(title = stringResource(R.string.settings_troubleshooting)) {
                val batteryStatus = if (state.isIgnoringBatteryOptimizations) {
                    stringResource(R.string.settings_battery_optimization_ignored)
                } else {
                    stringResource(R.string.settings_battery_optimization_not_ignored)
                }
                SettingsItem(
                    label = stringResource(R.string.settings_disable_battery_optimization),
                    supportingText = stringResource(R.string.settings_disable_battery_optimization_desc),
                    value = batteryStatus,
                    icon = painterResource(R.drawable.round_phone_android_24),
                    onClick = { onEvent(SettingsUiEvent.OnDisableBatteryOptimization) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_dont_kill_my_app),
                    supportingText = stringResource(R.string.settings_dont_kill_my_app_desc),
                    icon = painterResource(R.drawable.round_warning_24),
                    onClick = { onEvent(SettingsUiEvent.OnOpenDontKillMyApp) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_clear_cache),
                    supportingText = stringResource(R.string.settings_clear_cache_desc),
                    value = state.cacheSize,
                    icon = painterResource(R.drawable.round_cleaning_services_24),
                    onClick = { onEvent(SettingsUiEvent.OnClearCache) }
                )
            }

            }

            // Updates & About
            if (categoryKey == null || categoryKey == SettingsCategoryKey.ABOUT_LEGAL) {
                SettingsSection(title = stringResource(R.string.settings_information)) {
                if (!BuildConfig.IS_FDROID) {
                    SettingsToggle(
                        label = stringResource(R.string.settings_auto_check_updates),
                        supportingText = stringResource(R.string.settings_auto_check_updates_desc),
                        icon = painterResource(R.drawable.round_update_24),
                        checked = state.autoUpdateEnabled,
                        onCheckedChange = { onEvent(SettingsUiEvent.OnAutoUpdateToggle(it)) }
                    )
                    SettingsItem(
                        label = stringResource(R.string.settings_check_updates_now),
                        supportingText = stringResource(R.string.settings_check_updates_desc),
                        icon = painterResource(R.drawable.round_refresh_24),
                        onClick = {
                            context.toast(R.string.settings_checking_updates)
                            onCheckUpdates()
                        }
                    )
                }
                SettingsItem(
                    label = stringResource(R.string.settings_version),
                    value = stringResource(
                        R.string.settings_version_current,
                        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                    ),
                    icon = painterResource(R.drawable.round_info_24)
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_changelog),
                    supportingText = stringResource(R.string.settings_changelog_desc),
                    icon = painterResource(R.drawable.round_update_24),
                    onClick = onChangelogClick,
                    onLongClick = { activeDialog = SettingsDialog.Changelog }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_license),
                    supportingText = stringResource(R.string.settings_license_desc),
                    icon = painterResource(R.drawable.round_code_xml_24),
                    onClick = onLicenseClicked
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = "Privacy Policy",
                    supportingText = "Offline-first privacy, encryption & permissions",
                    icon = painterResource(R.drawable.round_security_24),
                    onClick = onPrivacyPolicyClicked
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = "Terms of Use",
                    supportingText = "MIT license, backups & third-party handoff terms",
                    icon = painterResource(R.drawable.round_description_24),
                    onClick = onTermsOfUseClicked
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_changelog_see_onboarding),
                    icon = painterResource(R.drawable.round_info_24),
                    onClick = onSeeOnboarding
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingsItem(
                    label = stringResource(R.string.settings_developer),
                    value = stringResource(R.string.settings_dev_name),
                    icon = painterResource(R.drawable.round_person_24),
                    onClick = {
                        if (!state.devModeEnabled) {
                            devClickCount++
                            when {
                                devClickCount >= 4 -> {
                                    context.toast(R.string.settings_dev_click_fine)
                                    onEvent(SettingsUiEvent.OnDevModeToggle(true))
                                    devClickCount = 0
                                }
                                devClickCount >= 2 -> {
                                    context.toast("Curious mind! Unlocking...")
                                }
                                else -> {
                                    context.toast(R.string.settings_dev_click)
                                }
                            }
                        } else {
                            context.toast(R.string.settings_dev_click)
                        }
                    }
                )
            }
            }

            // Developer Options
            if ((categoryKey == null || categoryKey == SettingsCategoryKey.DEVELOPER) && state.devModeEnabled) {
                SettingsSection(title = stringResource(R.string.settings_secret_category)) {
                    SettingsToggle(
                        label = stringResource(R.string.settings_show_secret_category),
                        supportingText = stringResource(R.string.settings_show_secret_category_desc),
                        icon = painterResource(R.drawable.round_visibility_off_24),
                        checked = true,
                        onCheckedChange = { onEvent(SettingsUiEvent.OnDevModeToggle(it)) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SettingsToggle(
                        label = stringResource(R.string.settings_stay_awake),
                        supportingText = stringResource(R.string.settings_stay_awake_desc),
                        icon = painterResource(R.drawable.round_visibility_24),
                        checked = state.keepScreenOn,
                        onCheckedChange = { onEvent(SettingsUiEvent.OnKeepScreenOnToggle(it)) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SettingsItem(
                        label = stringResource(R.string.settings_wipe_data),
                        supportingText = stringResource(R.string.settings_wipe_data_desc),
                        icon = painterResource(R.drawable.round_delete_sweep_24),
                        onClick = {
                            if (state.lockEnabled && !appLockManager.isUnlocked(AppLockManager.Keys.SENSITIVE)) {
                                biometricLauncher()
                            } else {
                                activeDialog = SettingsDialog.WipeData
                            }
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SettingsItem(
                        label = "Crash Log History",
                        supportingText = "View local device crash logs (never uploaded)",
                        icon = painterResource(R.drawable.round_description_24),
                        onClick = onCrashLogHistoryClicked
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SettingsItem(
                        label = stringResource(R.string.settings_simulate_crash),
                        supportingText = stringResource(R.string.settings_simulate_crash_desc),
                        icon = painterResource(R.drawable.round_warning_24),
                        onClick = onSimulateCrashClicked
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Extracted & External Custom Dialog Handlers
    when (activeDialog) {
        SettingsDialog.Theme -> {
            ThemeSelectionDialog(
                selected = state.themeMode,
                onDismiss = { activeDialog = null },
                onSelected = {
                    onEvent(SettingsUiEvent.OnThemeModeChange(it))
                    activeDialog = null
                }
            )
        }

        SettingsDialog.Language -> {
            LanguageSelectionDialog(
                selected = state.appLanguage,
                onDismiss = { activeDialog = null },
                onSelected = {
                    onEvent(SettingsUiEvent.OnLanguageChange(it))
                    activeDialog = null
                }
            )
        }

        SettingsDialog.Export -> {
            ExportDialog(
                onDismiss = {
                    activeDialog = null
                    selectedUri?.let { uri ->
                        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                    }
                    selectedUri = null
                },
                onConfirm = { exportPassword ->
                    activeDialog = null
                    selectedUri?.let { uri ->
                        onEvent(SettingsUiEvent.ExportBackup(uri, exportPassword))
                    }
                    selectedUri = null
                }
            )
        }

        SettingsDialog.ImportStrategy -> {
            ImportStrategyDialog(
                onDismiss = {
                    activeDialog = null
                    onEvent(SettingsUiEvent.ResetBackupState)
                },
                onConfirm = { clearAndImport ->
                    activeDialog = null
                    isImporting = clearAndImport
                    if (state.isBackupEncrypted == true) {
                        activeDialog = SettingsDialog.Password
                    } else {
                        state.selectedBackupUri?.let { uri ->
                            onEvent(SettingsUiEvent.ImportBackup(uri, null, clearAndImport))
                        }
                    }
                }
            )
        }

        SettingsDialog.Password -> {
            PasswordDialog(
                wrongPasswordError = state.wrongPasswordError,
                onDismiss = {
                    activeDialog = null
                    onEvent(SettingsUiEvent.ResetBackupState)
                },
                onConfirm = { enteredPassword ->
                    activeDialog = null
                    state.selectedBackupUri?.let { uri ->
                        onEvent(
                            SettingsUiEvent.ImportBackup(
                                uri,
                                enteredPassword.ifBlank { null },
                                isImporting
                            )
                        )
                    }
                }
            )
        }

        SettingsDialog.AutoExportInterval -> {
            IntervalSelectionDialog(
                title = stringResource(R.string.auto_export_interval),
                selected = state.autoRepeatFrequency,
                onDismiss = { activeDialog = null },
                onSelected = {
                    onEvent(SettingsUiEvent.OnAutoExportIntervalChange(it))
                    activeDialog = null
                },
            )
        }

        SettingsDialog.AutoExportPassword -> {
            AutoExportPasswordDialog(
                onDismiss = { activeDialog = null },
                onConfirm = { password ->
                    onEvent(SettingsUiEvent.OnAutoExportPasswordChange(password))
                    activeDialog = null
                }
            )
        }

        SettingsDialog.MaxBackups -> {
            MaxBackupsSelectionDialog(
                selected = state.autoExportMaxCount,
                onDismiss = { activeDialog = null },
                onSelected = {
                    onEvent(SettingsUiEvent.OnAutoExportMaxCountChange(it))
                    activeDialog = null
                }
            )
        }

        SettingsDialog.OldBackupWarning -> {
            OldBackupWarningDialog(
                onDismiss = {
                    activeDialog = null
                    onEvent(SettingsUiEvent.ResetBackupState)
                }
            )
        }

        SettingsDialog.WipeData -> {
            WipeDataDialog(
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onEvent(SettingsUiEvent.WipeAppData)
                }
            )
        }

        SettingsDialog.ReminderInterval -> {
            IntervalSelectionDialog(
                title = stringResource(R.string.settings_reminder_interval),
                selected = state.reminderInterval,
                onDismiss = { activeDialog = null },
                onSelected = {
                    onEvent(SettingsUiEvent.OnReminderIntervalChange(it))
                    activeDialog = null
                },
            )
        }

        SettingsDialog.LockTimeout -> {
            LockTimeoutSelectionDialog(
                selectedTimeout = state.lockTimeoutMillis,
                onDismiss = { activeDialog = null },
                onSelected = {
                    onEvent(SettingsUiEvent.OnLockTimeoutChange(it))
                    activeDialog = null
                }
            )
        }

        SettingsDialog.DateFormat -> {
            DateFormatSelectionDialog(
                selectedFormat = state.dateFormat,
                customPattern = state.customDateFormat,
                onFormatSelected = { onEvent(SettingsUiEvent.OnDateFormatChange(it)) },
                onCustomPatternChanged = { onEvent(SettingsUiEvent.OnCustomDateFormatChange(it)) },
                onDismiss = { activeDialog = null }
            )
        }

        SettingsDialog.TimeFormat -> {
            TimeFormatSelectionDialog(
                selectedFormat = state.timeFormat,
                onFormatSelected = { onEvent(SettingsUiEvent.OnTimeFormatChange(it)) },
                onDismiss = { activeDialog = null }
            )
        }

        SettingsDialog.ImageCompression -> {
            ImageCompressionSelectionDialog(
                selected = state.imageCompressionLevel,
                onDismiss = { activeDialog = null },
                onSelected = {
                    onEvent(SettingsUiEvent.OnImageCompressionLevelChange(it))
                    activeDialog = null
                }
            )
        }

        SettingsDialog.Changelog -> {
            ChangelogDialog(
                onDismiss = { activeDialog = null },
                onSeeOnboarding = null
            )
        }

        null -> { /* No dialog active */ }
    }
}

private sealed interface SettingsDialog {
    data object Theme : SettingsDialog
    data object Language : SettingsDialog
    data object Export : SettingsDialog
    data object ImportStrategy : SettingsDialog
    data object Password : SettingsDialog
    data object AutoExportInterval : SettingsDialog
    data object AutoExportPassword : SettingsDialog
    data object MaxBackups : SettingsDialog
    data object OldBackupWarning : SettingsDialog
    data object WipeData : SettingsDialog
    data object ReminderInterval : SettingsDialog
    data object LockTimeout : SettingsDialog
    data object DateFormat : SettingsDialog
    data object TimeFormat : SettingsDialog
    data object ImageCompression : SettingsDialog
    data object Changelog : SettingsDialog
}
