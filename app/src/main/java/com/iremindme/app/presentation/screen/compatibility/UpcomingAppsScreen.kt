package com.iremindme.app.presentation.screen.compatibility

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing

/**
 * Explicit, honest integration availability status for apps and capture sources.
 */
enum class CompatibilityStatus(
    val label: String,
    val sectionTitle: String,
    val summary: String,
) {
    SUPPORTED_NOW(
        label = "Supported now",
        sectionTitle = "Supported now",
        summary = "Available directly in iRemindMe offline with no external setup.",
    ),
    SHARE_IMPORT_ONLY(
        label = "Share / import available",
        sectionTitle = "Share / import available",
        summary = "Works via explicit user export, Android Share Sheet, or consented import.",
    ),
    PLANNED(
        label = "Planned (not available yet)",
        sectionTitle = "Planned (not available yet)",
        summary = "On our long-term roadmap; no direct integration or ETA is promised.",
    ),
    PLATFORM_LIMITED(
        label = "Platform-limited",
        sectionTitle = "Platform-limited",
        summary = "No background scanning; restricted to manual entry or share actions.",
    ),
}

@Immutable
private data class CompatibilityAppEntry(
    val name: String,
    val detail: String,
    val status: CompatibilityStatus,
    @DrawableRes val iconRes: Int,
)

private val CompatibilityCatalogue: List<CompatibilityAppEntry> = listOf(
    // Supported now
    CompatibilityAppEntry(
        name = "Local Notes & Vault",
        detail = "Create, organize, search, and remind yourself offline inside your device vault.",
        status = CompatibilityStatus.SUPPORTED_NOW,
        iconRes = R.drawable.round_description_24,
    ),
    CompatibilityAppEntry(
        name = "Android Share Sheet",
        detail = "Share text, links, images, and files from any app directly into iRemindMe.",
        status = CompatibilityStatus.SUPPORTED_NOW,
        iconRes = R.drawable.round_share_24,
    ),
    CompatibilityAppEntry(
        name = "File & Document Import",
        detail = "Import PDFs, documents, voice memos, and attachments from local storage.",
        status = CompatibilityStatus.SUPPORTED_NOW,
        iconRes = R.drawable.round_file_upload_24,
    ),
    // Share / import available
    CompatibilityAppEntry(
        name = "WhatsApp (Export/Share)",
        detail = "Import exported chat .txt files or share individual messages into your vault.",
        status = CompatibilityStatus.SHARE_IMPORT_ONLY,
        iconRes = R.drawable.round_chat_bubble_outline_24,
    ),
    CompatibilityAppEntry(
        name = "WhatsApp Business (Export/Share)",
        detail = "Same manual chat export and Android Share Sheet flow as standard WhatsApp.",
        status = CompatibilityStatus.SHARE_IMPORT_ONLY,
        iconRes = R.drawable.round_chat_bubble_outline_24,
    ),
    CompatibilityAppEntry(
        name = "SMS (Manual/Consent Import)",
        detail = "Opt-in inbox import only after explicit permission; never syncs in the background.",
        status = CompatibilityStatus.SHARE_IMPORT_ONLY,
        iconRes = R.drawable.round_docs_24,
    ),
    // Planned (not available yet)
    CompatibilityAppEntry(
        name = "Telegram",
        detail = "Planned for future export/import helpers. Not available yet.",
        status = CompatibilityStatus.PLANNED,
        iconRes = R.drawable.round_update_24,
    ),
    CompatibilityAppEntry(
        name = "Signal",
        detail = "Planned exploration of privacy-preserving manual workflows. Not available yet.",
        status = CompatibilityStatus.PLANNED,
        iconRes = R.drawable.round_update_24,
    ),
    CompatibilityAppEntry(
        name = "Discord",
        detail = "Planned for future share/export parsing. Not available yet.",
        status = CompatibilityStatus.PLANNED,
        iconRes = R.drawable.round_update_24,
    ),
    // Platform-limited
    CompatibilityAppEntry(
        name = "Instagram DM",
        detail = "No background scanning. Platform restrictions allow manual entry or share only.",
        status = CompatibilityStatus.PLATFORM_LIMITED,
        iconRes = R.drawable.round_lock_24,
    ),
    CompatibilityAppEntry(
        name = "Facebook Messenger",
        detail = "No background scanning. Platform restrictions allow manual entry or share only.",
        status = CompatibilityStatus.PLATFORM_LIMITED,
        iconRes = R.drawable.round_lock_24,
    ),
    CompatibilityAppEntry(
        name = "Banking & UPI apps",
        detail = "No background scanning. For security and privacy, manual entry or share only.",
        status = CompatibilityStatus.PLATFORM_LIMITED,
        iconRes = R.drawable.round_security_24,
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingAppsScreen(
    onNavigateBack: () -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var selectedStatus by remember { mutableStateOf<CompatibilityStatus?>(null) }

    val visibleStatuses = remember(selectedStatus) {
        if (selectedStatus != null) listOf(selectedStatus!!) else CompatibilityStatus.entries
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "App Compatibility",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptics.performSelection()
                            onNavigateBack()
                        },
                        modifier = Modifier.size(Spacing.minTouchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_arrow_back_24),
                            contentDescription = "Back",
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.sm,
                bottom = Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "intro_notice") {
                CompatibilityNoticeCard()
            }

            item(key = "status_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    item(key = "filter_all") {
                        FilterChip(
                            selected = selectedStatus == null,
                            onClick = {
                                haptics.performSelection()
                                selectedStatus = null
                            },
                            label = { Text("All") },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                        )
                    }
                    items(
                        items = CompatibilityStatus.entries,
                        key = { it.name },
                    ) { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = {
                                haptics.performSelection()
                                selectedStatus = if (selectedStatus == status) null else status
                            },
                            label = { Text(status.label) },
                            modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                        )
                    }
                }
            }

            visibleStatuses.forEach { status ->
                val entries = CompatibilityCatalogue.filter { it.status == status }
                if (entries.isNotEmpty()) {
                    item(key = "header_${status.name}") {
                        Column(
                            modifier = Modifier.padding(top = Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                        ) {
                            Text(
                                text = status.sectionTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = status.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item(key = "group_${status.name}") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                        ) {
                            entries.forEachIndexed { index, entry ->
                                ExpressiveGroupedCard(
                                    index = index,
                                    count = entries.size,
                                ) {
                                    CompatibilityAppRow(entry = entry)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "google_optional_sync") {
                Spacer(Modifier.height(Spacing.xs))
                OptionalSyncCard()
            }
        }
    }
}

@Composable
private fun CompatibilityNoticeCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(R.drawable.round_info_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = "Honest, non-binding catalogue",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "iRemindMe is offline-first and never silently scrapes third-party apps. " +
                        "Planned items are informational only and may change based on platform policies.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CompatibilityAppRow(
    entry: CompatibilityAppEntry,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = statusContainerColor(entry.status),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(entry.iconRes),
                    contentDescription = null,
                    tint = statusContentColor(entry.status),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = entry.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.xxs))
            CompatibilityStatusPill(status = entry.status)
        }
    }
}

@Composable
private fun CompatibilityStatusPill(
    status: CompatibilityStatus,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = statusContainerColor(status),
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = statusContentColor(status),
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OptionalSyncCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.12f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.round_sync_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = "Google Tasks & Calendar (Optional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "Optional least-privilege sync lets you mirror selected reminders or events " +
                        "when you explicitly choose to connect. It is never required for core vault, " +
                        "notes, capture, or local reminder features.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(Spacing.xxs))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_check_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Least-privilege • Opt-in only • Core works fully offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun statusContainerColor(status: CompatibilityStatus) = when (status) {
    CompatibilityStatus.SUPPORTED_NOW -> MaterialTheme.colorScheme.primaryContainer
    CompatibilityStatus.SHARE_IMPORT_ONLY -> MaterialTheme.colorScheme.secondaryContainer
    CompatibilityStatus.PLANNED -> MaterialTheme.colorScheme.tertiaryContainer
    CompatibilityStatus.PLATFORM_LIMITED -> MaterialTheme.colorScheme.surfaceContainerHighest
}

@Composable
private fun statusContentColor(status: CompatibilityStatus) = when (status) {
    CompatibilityStatus.SUPPORTED_NOW -> MaterialTheme.colorScheme.onPrimaryContainer
    CompatibilityStatus.SHARE_IMPORT_ONLY -> MaterialTheme.colorScheme.onSecondaryContainer
    CompatibilityStatus.PLANNED -> MaterialTheme.colorScheme.onTertiaryContainer
    CompatibilityStatus.PLATFORM_LIMITED -> MaterialTheme.colorScheme.onSurfaceVariant
}
