package com.iremindme.app.presentation.state.preferences

import android.net.Uri
import com.iremindme.app.common.AppDateFormat
import com.iremindme.app.common.AppLanguage
import com.iremindme.app.common.AppTimeFormat
import com.iremindme.app.common.ImageCompressionLevel
import com.iremindme.app.common.RepeatFrequency
import com.iremindme.app.common.ThemeMode

/**
 * UI state for the Settings screen.
 */
data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val dateFormat: AppDateFormat = AppDateFormat.SYSTEM,
    val timeFormat: AppTimeFormat = AppTimeFormat.SYSTEM,
    val customDateFormat: String = "MMM d, yyyy",
    val dynamicColorEnabled: Boolean = false,
    val amoledMode: Boolean = false,
    val lockEnabled: Boolean = false,
    val lockOnScreenOff: Boolean = false,
    val lockTimeoutMillis: Long = 0L,
    val secureScreenEnabled: Boolean = false,
    val autoUpdateEnabled: Boolean = false,
    val autoExportEnabled: Boolean = false,
    val autoRepeatFrequency: RepeatFrequency = RepeatFrequency.DAILY,
    val autoExportUri: String? = null,
    val autoExportEncrypted: Boolean = false,
    val autoExportMaxCount: Int = 10,
    val autoExportPassword: String? = null,
    val remindersEnabled: Boolean = false,
    val reminderInterval: RepeatFrequency = RepeatFrequency.DAILY,
    val hapticFeedbackEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val devModeEnabled: Boolean = false,
    val externalLinkWarningEnabled: Boolean = true,
    val trimMessagesEnabled: Boolean = false,
    val linkPreviewEnabled: Boolean = false,
    val sendWithEnter: Boolean = false,
    val removeImageMetadataEnabled: Boolean = false,
    val imageCompressionLevel: ImageCompressionLevel = ImageCompressionLevel.ORIGINAL,
    val smartImagePointingEnabled: Boolean = false,
    val showTagsBar: Boolean = true,
    val disableContextMenuOnLongClick: Boolean = false,
    val backupLoading: Boolean = false,
    val isBackupEncrypted: Boolean? = null,
    val wrongPasswordError: Boolean = false,
    val selectedBackupUri: Uri? = null,
    val error: String? = null,
    val successMessage: String? = null,
    val showOldBackupWarning: Boolean = false,
    val lastSeenChangelogVersion: String = "",
    val isIgnoringBatteryOptimizations: Boolean = false,
    val cacheSize: String = "0 B"
)
