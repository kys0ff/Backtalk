package com.iremindme.app.presentation.screen.preferences.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iremindme.app.BuildConfig
import com.iremindme.app.R
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.presentation.state.preferences.SettingsUiState
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.presentation.theme.expressiveGroupShape

enum class SettingsCategoryKey(val title: String, val subtitle: String, val iconRes: Int) {
    APPEARANCE(
        title = "Appearance",
        subtitle = "Theme, dynamic color, AMOLED, language & formats",
        iconRes = R.drawable.round_palette_24
    ),
    CAPTURE_REMINDERS(
        title = "Capture & Reminders",
        subtitle = "Chat defaults, reminders, compression & link safety",
        iconRes = R.drawable.round_access_alarm_24
    ),
    MESSAGES_HUB(
        title = "Messages Hub",
        subtitle = "Opt-in WhatsApp notifications, .txt import & SMS",
        iconRes = R.drawable.round_chat_bubble_outline_24
    ),
    SECURITY_BACKUP(
        title = "Security & Backup",
        subtitle = "App lock, .irmb backups, recovery phrase & Drive",
        iconRes = R.drawable.round_security_24
    ),
    STORAGE_RELIABILITY(
        title = "Storage & Reliability",
        subtitle = "Battery optimization, background tips & cache",
        iconRes = R.drawable.round_cleaning_services_24
    ),
    ABOUT_LEGAL(
        title = "About & Legal",
        subtitle = "Version, updates, Privacy, Terms, Licenses & author",
        iconRes = R.drawable.round_info_24
    ),
    DEVELOPER(
        title = "Developer Options",
        subtitle = "Crash history, stay awake & advanced vault controls",
        iconRes = R.drawable.round_code_xml_24
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHubContent(
    state: SettingsUiState,
    onOpenCategory: (SettingsCategoryKey) -> Unit,
    onNavigateBack: () -> Unit = {},
    showBackButton: Boolean = false,
    modifier: Modifier = Modifier,
    onOpenPastItems: (() -> Unit)? = null,
    onOpenUpcomingApps: (() -> Unit)? = null,
    onOpenGoogleSync: (() -> Unit)? = null,
    preferences: AppPreferences? = null
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptics = LocalAppHaptics.current

    val categories = buildList {
        add(SettingsCategoryKey.APPEARANCE)
        add(SettingsCategoryKey.CAPTURE_REMINDERS)
        add(SettingsCategoryKey.MESSAGES_HUB)
        add(SettingsCategoryKey.SECURITY_BACKUP)
        add(SettingsCategoryKey.STORAGE_RELIABILITY)
        add(SettingsCategoryKey.ABOUT_LEGAL)
        if (state.devModeEnabled) add(SettingsCategoryKey.DEVELOPER)
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SettingsTopAppBar(
                onNavigateBack = onNavigateBack,
                scrollBehavior = scrollBehavior,
                showBackButton = showBackButton
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.md,
                end = Spacing.md,
                top = padding.calculateTopPadding() + Spacing.xs,
                bottom = padding.calculateBottomPadding() + Spacing.xl
            ),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            item(key = "vault_summary_header") {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.md)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_background),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = Spacing.md)
                        ) {
                            Text(
                                text = "iRemindMe ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Offline-first vault · by Dheeraz",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            itemsIndexed(categories, key = { _, item -> item.name }) { index, category ->
                val shape = expressiveGroupShape(index, categories.size)
                val (badgeBg, badgeFg) = when (index % 3) {
                    0 -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                    1 -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                }
                Surface(
                    onClick = {
                        haptics.performSelection()
                        onOpenCategory(category)
                    },
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        Surface(
                            color = badgeBg,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(category.iconRes),
                                    contentDescription = null,
                                    tint = badgeFg,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = category.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.round_arrow_back_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(180f)
                        )
                    }
                }
            }

            val dataAndHistoryLinks = buildList {
                if (onOpenPastItems != null) {
                    add(
                        Triple(
                            "Past & Completed",
                            "Review finished reminders and past items",
                            R.drawable.round_update_24 to onOpenPastItems
                        )
                    )
                }
                if (onOpenUpcomingApps != null) {
                    add(
                        Triple(
                            "App Compatibility",
                            "Supported sources, import options & roadmap",
                            R.drawable.round_phone_android_24 to onOpenUpcomingApps
                        )
                    )
                }
                if (onOpenGoogleSync != null) {
                    add(
                        Triple(
                            "Google Tasks & Calendar Sync",
                            "Optional per-space sync & offline outbox",
                            R.drawable.round_sync_24 to onOpenGoogleSync
                        )
                    )
                }
            }

            if (dataAndHistoryLinks.isNotEmpty()) {
                item(key = "data_and_history_header") {
                    Text(
                        text = "Data & History",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            start = Spacing.sm,
                            top = Spacing.md,
                            bottom = Spacing.xs
                        )
                    )
                }
                itemsIndexed(
                    dataAndHistoryLinks,
                    key = { _, item -> "data_history_${item.first}" }
                ) { index, (title, subtitle, iconAndAction) ->
                    val (iconRes, action) = iconAndAction
                    val shape = expressiveGroupShape(index, dataAndHistoryLinks.size)
                    val (badgeBg, badgeFg) = when (index % 3) {
                        0 -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                        1 -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Surface(
                        onClick = {
                            haptics.performSelection()
                            action()
                        },
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.md, vertical = Spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                        ) {
                            Surface(
                                color = badgeBg,
                                shape = CircleShape,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(iconRes),
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.round_arrow_back_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(180f)
                            )
                        }
                    }
                }
            }

            if (preferences != null) {
                item(key = "notifications_quiet_hours_card") {
                    Spacer(Modifier.height(Spacing.md))
                    NotificationsAndQuietHoursCard(preferences = preferences)
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(Spacing.md))
            }
        }
    }
}
