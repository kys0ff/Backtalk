package com.iremindme.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iremindme.app.data.local.dao.GoogleSyncDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.entity.GoogleSyncLinkEntity
import com.iremindme.app.data.local.entity.GoogleSyncOutboxEntity
import com.iremindme.app.data.local.entity.GoogleSyncState
import com.iremindme.app.data.local.entity.GoogleSyncTarget
import com.iremindme.app.domain.sync.GoogleSyncManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GoogleSyncSpaceRowUiModel(
    val spaceId: String,
    val spaceName: String,
    val isDefault: Boolean,
    val providerTarget: String = GoogleSyncTarget.NONE,
    val includePaymentDetails: Boolean = false,
    val syncState: String = GoogleSyncState.SYNCED,
    val lastError: String? = null,
)

data class GoogleSyncUiState(
    val isLoading: Boolean = true,
    val oauthClientConfigured: Boolean = false,
    val isFlushing: Boolean = false,
    val spaces: List<GoogleSyncSpaceRowUiModel> = emptyList(),
    val pendingOutbox: List<GoogleSyncOutboxEntity> = emptyList(),
    val statusMessage: String? = null,
)

/**
 * ViewModel for optional Google Tasks & Calendar sync configuration and offline outbox health.
 * Core vault functionality remains fully offline without any Google account.
 */
class GoogleSyncViewModel(
    private val googleSyncDao: GoogleSyncDao,
    private val spaceDao: SpaceDao,
    private val syncManager: GoogleSyncManager? = null,
    private val oauthClientConfigured: Boolean = false,
) : ViewModel() {

    private val isFlushing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<GoogleSyncUiState> = combine(
        spaceDao.getActiveSpaces(),
        googleSyncDao.observeAllLinks(),
        googleSyncDao.observePendingOutbox(),
        isFlushing,
        statusMessage,
    ) { spaces, links, outbox, flushing, status ->
        val spaceLinks = links
            .filter { it.targetType == GoogleSyncManager.TARGET_TYPE_SPACE }
            .associateBy { it.targetId }

        val rows = spaces.map { space ->
            val link = spaceLinks[space.id]
            GoogleSyncSpaceRowUiModel(
                spaceId = space.id,
                spaceName = space.name,
                isDefault = space.isDefault,
                providerTarget = link?.providerTarget ?: GoogleSyncTarget.NONE,
                includePaymentDetails = link?.includePaymentDetails ?: false,
                syncState = link?.syncState ?: GoogleSyncState.SYNCED,
                lastError = link?.lastError,
            )
        }

        GoogleSyncUiState(
            isLoading = false,
            oauthClientConfigured = oauthClientConfigured,
            isFlushing = flushing,
            spaces = rows,
            pendingOutbox = outbox,
            statusMessage = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GoogleSyncUiState(oauthClientConfigured = oauthClientConfigured),
    )

    fun setSpaceTarget(spaceId: String, target: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = googleSyncDao.getLink(GoogleSyncManager.TARGET_TYPE_SPACE, spaceId)
            googleSyncDao.upsertLink(
                (existing ?: GoogleSyncLinkEntity(
                    id = "space:$spaceId",
                    targetType = GoogleSyncManager.TARGET_TYPE_SPACE,
                    targetId = spaceId,
                )).copy(
                    providerTarget = target,
                    syncState = GoogleSyncState.SYNCED,
                    lastError = null,
                    updatedAt = now,
                ),
            )
            statusMessage.value = if (target == GoogleSyncTarget.NONE) {
                "Google sync disabled for this Space"
            } else {
                "Space destination set to ${target.lowercase().replaceFirstChar { it.uppercase() }}"
            }
        }
    }

    fun setSpaceIncludePaymentDetails(spaceId: String, include: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = googleSyncDao.getLink(GoogleSyncManager.TARGET_TYPE_SPACE, spaceId)
            googleSyncDao.upsertLink(
                (existing ?: GoogleSyncLinkEntity(
                    id = "space:$spaceId",
                    targetType = GoogleSyncManager.TARGET_TYPE_SPACE,
                    targetId = spaceId,
                )).copy(
                    includePaymentDetails = include,
                    updatedAt = now,
                ),
            )
            statusMessage.value = if (include) {
                "Payment details enabled for outbound sync in this Space"
            } else {
                "Payment details excluded from outbound sync"
            }
        }
    }

    fun retryQueued() {
        val manager = syncManager
        if (!oauthClientConfigured || manager == null) {
            statusMessage.value = "Reconnect required: live Google OAuth client ID is not configured in this build"
            return
        }
        if (isFlushing.value) return
        viewModelScope.launch {
            isFlushing.value = true
            try {
                val summary = manager.flushOutbox()
                statusMessage.value = if (summary.processed == 0) {
                    "No queued items waiting to sync"
                } else {
                    buildString {
                        append("Processed ${summary.processed}: ${summary.synced} synced")
                        if (summary.queuedForRetry > 0) append(", ${summary.queuedForRetry} retrying")
                        if (summary.reconnectRequired > 0) append(", ${summary.reconnectRequired} need reconnect")
                        if (summary.remoteMissing > 0) append(", ${summary.remoteMissing} missing remotely")
                        if (summary.needsAttention > 0) append(", ${summary.needsAttention} need attention")
                    }
                }
            } catch (e: Exception) {
                statusMessage.value = "Sync deferred (offline or reconnect required)"
            } finally {
                isFlushing.value = false
            }
        }
    }

    fun disconnectAndReset() {
        viewModelScope.launch {
            googleSyncDao.deleteAllLinks()
            googleSyncDao.deleteAllOutbox()
            statusMessage.value = "Google sync links and queue reset. All local vault data is preserved."
        }
    }

    fun clearStatus() {
        statusMessage.value = null
    }
}
