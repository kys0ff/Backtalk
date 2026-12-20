package com.iremindme.app.presentation.screen.library

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.iremindme.app.R
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.event.SharedMediaUiEvent
import com.iremindme.app.presentation.screen.messages.LocalAudioPlayer
import com.iremindme.app.presentation.screen.messages.components.LinkPreviewCard
import com.iremindme.app.presentation.screen.messages.components.VoiceMessageBubbleContent
import com.iremindme.app.presentation.state.messages.LinkItemUiModel
import com.iremindme.app.presentation.state.messages.MediaItemUiModel
import com.iremindme.app.presentation.state.messages.VoiceItemUiModel
import com.iremindme.app.presentation.viewmodel.SharedMediaViewModel
import com.iremindme.app.presentation.viewmodel.StatisticsViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Phase 1 unified Library entry surface providing a vault/media/stats overview
 * and entrypoint to detailed Statistics. Full search/archive/trash workflows arrive in Phase 3.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenStatistics: () -> Unit,
    onOpenImagePreview: (String) -> Unit,
    modifier: Modifier = Modifier,
    statisticsViewModel: StatisticsViewModel = koinViewModel(),
    sharedMediaViewModel: SharedMediaViewModel = koinViewModel(),
) {
    val statsState by statisticsViewModel.state.collectAsStateWithLifecycle()
    val mediaState by sharedMediaViewModel.uiState.collectAsStateWithLifecycle()
    val audioPlayer = LocalAudioPlayer.current
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose { audioPlayer.stop() }
    }

    val tabs = listOf(
        R.string.shared_media_tab_media,
        R.string.shared_media_tab_voice,
        R.string.shared_media_tab_links,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.nav_library)) },
                actions = {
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
            VaultOverviewCard(
                totalItems = statsState.totalMessages,
                voiceCount = statsState.voiceMessagesCount,
                imageCount = statsState.imageCount,
                scheduledCount = statsState.scheduledMessagesCount,
                onOpenStatistics = onOpenStatistics,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            SecondaryTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = Color.Transparent,
            ) {
                tabs.forEachIndexed { index, titleRes ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = stringResource(titleRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            when (selectedTabIndex) {
                0 -> LibraryMediaGrid(
                    mediaItems = mediaState.media,
                    onImageClick = onOpenImagePreview
                )
                1 -> LibraryVoiceList(
                    voiceItems = mediaState.voices,
                    onTogglePlay = { item ->
                        sharedMediaViewModel.onEvent(SharedMediaUiEvent.ToggleVoicePlay(item))
                    }
                )
                else -> LibraryLinksList(linkItems = mediaState.links)
            }
        }
    }
}

@Composable
private fun VaultOverviewCard(
    totalItems: Int,
    voiceCount: Int,
    imageCount: Int,
    scheduledCount: Int,
    onOpenStatistics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onOpenStatistics,
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.library_overview),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.library_statistics_cta),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryMetric(
                    label = stringResource(R.string.library_total_items),
                    value = totalItems.toString(),
                    modifier = Modifier.weight(1f)
                )
                SummaryMetric(
                    label = stringResource(R.string.library_images),
                    value = imageCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                SummaryMetric(
                    label = stringResource(R.string.library_voice_notes),
                    value = voiceCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                SummaryMetric(
                    label = stringResource(R.string.library_scheduled_reminders),
                    value = scheduledCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryMediaGrid(
    mediaItems: List<MediaItemUiModel>,
    onImageClick: (String) -> Unit,
) {
    if (mediaItems.isEmpty()) {
        LibraryEmptyState(
            iconRes = R.drawable.round_image_24,
            message = stringResource(R.string.shared_media_empty_media)
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(
            items = mediaItems,
            key = { index, item -> "${item.id.value}_${index}_${item.path.hashCode()}" }
        ) { _, item ->
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.small)
                    .clickable { onImageClick(item.path) }
            ) {
                AsyncImage(
                    model = item.path,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun LibraryVoiceList(
    voiceItems: List<VoiceItemUiModel>,
    onTogglePlay: (VoiceItemUiModel) -> Unit,
) {
    if (voiceItems.isEmpty()) {
        LibraryEmptyState(
            iconRes = R.drawable.round_keyboard_voice_24,
            message = stringResource(R.string.shared_media_empty_voice)
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = voiceItems,
            key = { index, item -> "${item.id.value}_$index" }
        ) { _, item ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                VoiceMessageBubbleContent(
                    modifier = Modifier.padding(8.dp),
                    duration = item.duration,
                    waveformData = item.waveformData,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    isPlaying = item.isPlaying,
                    progress = item.progress,
                    onTogglePlay = { onTogglePlay(item) }
                )
            }
        }
    }
}

@Composable
private fun LibraryLinksList(
    linkItems: List<LinkItemUiModel>,
) {
    if (linkItems.isEmpty()) {
        LibraryEmptyState(
            iconRes = R.drawable.round_add_link_24,
            message = stringResource(R.string.shared_media_empty_links)
        )
        return
    }

    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = linkItems,
            key = { index, item -> "${item.id.value}_${index}_${item.url.hashCode()}" }
        ) { _, item ->
            LinkPreviewCard(
                url = item.url,
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, item.url.toUri()))
                    }
                }
            )
        }
    }
}

@Composable
private fun LibraryEmptyState(
    iconRes: Int,
    message: String,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}
