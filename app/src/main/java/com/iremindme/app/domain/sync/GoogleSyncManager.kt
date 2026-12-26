package com.iremindme.app.domain.sync

import com.iremindme.app.data.local.dao.GoogleSyncDao
import com.iremindme.app.data.local.entity.GoogleSyncLinkEntity
import com.iremindme.app.data.local.entity.GoogleSyncOutboxEntity
import com.iremindme.app.data.local.entity.GoogleSyncState
import com.iremindme.app.data.local.entity.GoogleSyncTarget
import com.iremindme.app.data.remote.GoogleApiResult
import com.iremindme.app.data.remote.GoogleCalendarClient
import com.iremindme.app.data.remote.GoogleCalendarEventDto
import com.iremindme.app.data.remote.GoogleEventDateTime
import com.iremindme.app.data.remote.GoogleTaskDto
import com.iremindme.app.data.remote.GoogleTasksClient
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object GoogleSyncOperation {
    const val UPSERT = "UPSERT"
    const val COMPLETE = "COMPLETE"
    const val DELETE = "DELETE"
}

/**
 * Local snapshot of a vault item prepared for optional Google Tasks / Calendar sync.
 * Sensitive payment and source-message fields are stripped by default unless the user
 * explicitly opts in via `includePaymentDetails = true`.
 */
data class GoogleSyncItemSnapshot(
    val itemId: String,
    val spaceId: String? = null,
    val title: String,
    val notes: String? = null,
    val dueAtIso: String? = null,
    val startAtIso: String? = null,
    val endAtIso: String? = null,
    val completed: Boolean = false,
    val paymentAmount: String? = null,
    val paymentMethodLabel: String? = null,
    val receiptText: String? = null,
    val sourceMessageBody: String? = null,
    val updatedAt: Long = 0L
)

@Serializable
data class GoogleSyncOutboundPayload(
    val itemId: String,
    val title: String,
    val notes: String? = null,
    val dueAtIso: String? = null,
    val startAtIso: String? = null,
    val endAtIso: String? = null,
    val completed: Boolean = false,
    val paymentAmount: String? = null,
    val paymentMethodLabel: String? = null,
    val receiptText: String? = null,
    val sourceMessageBody: String? = null,
    val includePaymentDetails: Boolean = false
)

data class FlushOutboxSummary(
    val processed: Int = 0,
    val synced: Int = 0,
    val queuedForRetry: Int = 0,
    val reconnectRequired: Int = 0,
    val remoteMissing: Int = 0,
    val needsAttention: Int = 0
)

/**
 * Coordinates optional, privacy-first outbound synchronization from the local vault to
 * Google Tasks and Google Calendar via a durable idempotent Room outbox.
 */
class GoogleSyncManager(
    private val dao: GoogleSyncDao,
    private val tasksClient: GoogleTasksClient,
    private val calendarClient: GoogleCalendarClient,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val maxRetryAttempts: Int = DEFAULT_MAX_RETRY_ATTEMPTS
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    /**
     * Resolves the effective sync target for an item:
     * 1. Per-item link override (`targetType = "ITEM"`)
     * 2. Per-Space default (`targetType = "SPACE"`)
     * 3. [GoogleSyncTarget.NONE] if neither is configured
     */
    suspend fun resolveEffectiveTarget(itemId: String, spaceId: String?): String {
        val itemLink = dao.getLink(TARGET_TYPE_ITEM, itemId)
        if (itemLink != null) {
            return itemLink.providerTarget
        }
        if (!spaceId.isNullOrBlank()) {
            val spaceLink = dao.getLink(TARGET_TYPE_SPACE, spaceId)
            if (spaceLink != null) {
                return spaceLink.providerTarget
            }
        }
        return GoogleSyncTarget.NONE
    }

    /**
     * Builds the outbound payload for Google Tasks / Calendar.
     * By default, excludes `paymentAmount`, `paymentMethodLabel`, `receiptText`, and
     * `sourceMessageBody` unless [includePaymentDetails] is explicitly `true`.
     */
    fun buildOutboundPayload(
        item: GoogleSyncItemSnapshot,
        includePaymentDetails: Boolean = false
    ): GoogleSyncOutboundPayload {
        return GoogleSyncOutboundPayload(
            itemId = item.itemId,
            title = item.title,
            notes = item.notes,
            dueAtIso = item.dueAtIso,
            startAtIso = item.startAtIso,
            endAtIso = item.endAtIso,
            completed = item.completed,
            paymentAmount = if (includePaymentDetails) item.paymentAmount else null,
            paymentMethodLabel = if (includePaymentDetails) item.paymentMethodLabel else null,
            receiptText = if (includePaymentDetails) item.receiptText else null,
            sourceMessageBody = if (includePaymentDetails) item.sourceMessageBody else null,
            includePaymentDetails = includePaymentDetails
        )
    }

    /**
     * Deterministic SHA-256 hash of the outbound payload for idempotency and drift detection.
     */
    fun computePayloadHash(payload: GoogleSyncOutboundPayload): String {
        val canonical = json.encodeToString(payload)
        return sha256Hex(canonical)
    }

    fun computeIdempotencyKey(
        itemId: String,
        operation: String,
        providerTarget: String,
        payloadHash: String
    ): String {
        return sha256Hex("$itemId|$operation|$providerTarget|$payloadHash")
    }

    /**
     * Enqueues a durable idempotent outbox entry if the effective target is not [GoogleSyncTarget.NONE].
     * Returns `true` if a new entry was inserted, or `false` if skipped (target NONE or duplicate key).
     */
    suspend fun enqueueItemSync(
        item: GoogleSyncItemSnapshot,
        operation: String = GoogleSyncOperation.UPSERT,
        explicitTarget: String? = null,
        includePaymentDetails: Boolean? = null
    ): Boolean {
        val target = explicitTarget ?: resolveEffectiveTarget(item.itemId, item.spaceId)
        if (target == GoogleSyncTarget.NONE) return false

        val existingItemLink = dao.getLink(TARGET_TYPE_ITEM, item.itemId)
        val allowPaymentDetails = includePaymentDetails ?: existingItemLink?.includePaymentDetails ?: false
        val payload = buildOutboundPayload(item, includePaymentDetails = allowPaymentDetails)
        val payloadJson = json.encodeToString(payload)
        val payloadHash = sha256Hex(payloadJson)
        val idempotencyKey = computeIdempotencyKey(item.itemId, operation, target, payloadHash)
        val now = clock()

        val entry = GoogleSyncOutboxEntity(
            id = UUID.randomUUID().toString(),
            idempotencyKey = idempotencyKey,
            itemId = item.itemId,
            operation = operation,
            providerTarget = target,
            payloadJson = payloadJson,
            status = GoogleSyncState.QUEUED,
            attemptCount = 0,
            lastError = null,
            createdAt = now,
            updatedAt = now
        )
        val rowId = dao.enqueueOutbox(entry)
        return rowId != -1L
    }

    /**
     * Detects drift between the last synced local hash and a remote hash.
     * Returns `true` when both hashes are present and differ.
     */
    fun detectRemoteMismatch(localHash: String?, remoteHash: String?): Boolean {
        if (localHash.isNullOrBlank() || remoteHash.isNullOrBlank()) return false
        return localHash != remoteHash
    }

    /**
     * Flags an item link as [GoogleSyncState.NEEDS_ATTENTION] when a remote mismatch is detected,
     * preserving local edits rather than silently overwriting them.
     */
    suspend fun flagMismatchIfDetected(
        itemId: String,
        localHash: String?,
        remoteHash: String?
    ): Boolean {
        if (!detectRemoteMismatch(localHash, remoteHash)) return false
        val existing = dao.getLink(TARGET_TYPE_ITEM, itemId)
        val now = clock()
        dao.upsertLink(
            (existing ?: GoogleSyncLinkEntity(
                id = "item:$itemId",
                targetType = TARGET_TYPE_ITEM,
                targetId = itemId
            )).copy(
                syncState = GoogleSyncState.NEEDS_ATTENTION,
                lastError = "Remote changes detected; review before overwriting",
                updatedAt = now
            )
        )
        return true
    }

    /**
     * Processes queued outbox entries in FIFO order.
     * - 2xx success -> outbox marked `DONE`, link marked `SYNCED`
     * - 404 -> `REMOTE_MISSING` (preserves local record and link; never silently deletes)
     * - 401/403 -> `RECONNECT`
     * - Network/5xx -> stays `QUEUED` for retry until [maxRetryAttempts] is reached
     * - Other 4xx / max retries / parse error -> `NEEDS_ATTENTION`
     */
    suspend fun flushOutbox(limit: Int = 50): FlushOutboxSummary {
        val queued = dao.getQueuedOutbox(limit)
        var synced = 0
        var queuedForRetry = 0
        var reconnectRequired = 0
        var remoteMissing = 0
        var needsAttention = 0

        for (entry in queued) {
            val now = clock()
            val nextAttempt = entry.attemptCount + 1
            val payload = runCatching {
                json.decodeFromString<GoogleSyncOutboundPayload>(entry.payloadJson)
            }.getOrNull()

            if (payload == null) {
                dao.updateOutboxStatus(
                    id = entry.id,
                    status = GoogleSyncState.NEEDS_ATTENTION,
                    attemptCount = nextAttempt,
                    lastError = "Invalid outbox payload",
                    updatedAt = now
                )
                updateLinkState(entry.itemId, entry.providerTarget, GoogleSyncState.NEEDS_ATTENTION, "Invalid outbox payload", now)
                needsAttention++
                continue
            }

            val payloadHash = sha256Hex(entry.payloadJson)
            val existingLink = dao.getLink(TARGET_TYPE_ITEM, entry.itemId)

            val dispatchOutcome = dispatchEntry(entry, payload, existingLink)
            when (dispatchOutcome) {
                is DispatchOutcome.Synced -> {
                    dao.updateOutboxStatus(
                        id = entry.id,
                        status = OUTBOX_STATUS_DONE,
                        attemptCount = nextAttempt,
                        lastError = null,
                        updatedAt = now
                    )
                    dao.upsertLink(
                        (existingLink ?: GoogleSyncLinkEntity(
                            id = "item:${entry.itemId}",
                            targetType = TARGET_TYPE_ITEM,
                            targetId = entry.itemId,
                            providerTarget = entry.providerTarget,
                            includePaymentDetails = payload.includePaymentDetails
                        )).copy(
                            providerTarget = entry.providerTarget,
                            remoteTaskListId = dispatchOutcome.remoteTaskListId ?: existingLink?.remoteTaskListId,
                            remoteTaskId = dispatchOutcome.remoteTaskId ?: existingLink?.remoteTaskId,
                            remoteCalendarId = dispatchOutcome.remoteCalendarId ?: existingLink?.remoteCalendarId,
                            remoteEventId = dispatchOutcome.remoteEventId ?: existingLink?.remoteEventId,
                            includePaymentDetails = payload.includePaymentDetails,
                            lastSyncedAt = now,
                            lastSyncedHash = payloadHash,
                            syncState = GoogleSyncState.SYNCED,
                            lastError = null,
                            updatedAt = now
                        )
                    )
                    synced++
                }
                is DispatchOutcome.RemoteMissing -> {
                    dao.updateOutboxStatus(
                        id = entry.id,
                        status = GoogleSyncState.REMOTE_MISSING,
                        attemptCount = nextAttempt,
                        lastError = dispatchOutcome.message,
                        updatedAt = now
                    )
                    updateLinkState(
                        entry.itemId,
                        entry.providerTarget,
                        GoogleSyncState.REMOTE_MISSING,
                        dispatchOutcome.message,
                        now
                    )
                    remoteMissing++
                }
                is DispatchOutcome.Reconnect -> {
                    dao.updateOutboxStatus(
                        id = entry.id,
                        status = GoogleSyncState.RECONNECT,
                        attemptCount = nextAttempt,
                        lastError = dispatchOutcome.message,
                        updatedAt = now
                    )
                    updateLinkState(
                        entry.itemId,
                        entry.providerTarget,
                        GoogleSyncState.RECONNECT,
                        dispatchOutcome.message,
                        now
                    )
                    reconnectRequired++
                }
                is DispatchOutcome.RetryableFailure -> {
                    val targetState = if (nextAttempt >= maxRetryAttempts) {
                        GoogleSyncState.NEEDS_ATTENTION
                    } else {
                        GoogleSyncState.QUEUED
                    }
                    dao.updateOutboxStatus(
                        id = entry.id,
                        status = targetState,
                        attemptCount = nextAttempt,
                        lastError = dispatchOutcome.message,
                        updatedAt = now
                    )
                    if (targetState == GoogleSyncState.NEEDS_ATTENTION) {
                        updateLinkState(entry.itemId, entry.providerTarget, targetState, dispatchOutcome.message, now)
                        needsAttention++
                    } else {
                        queuedForRetry++
                    }
                }
                is DispatchOutcome.NeedsAttention -> {
                    dao.updateOutboxStatus(
                        id = entry.id,
                        status = GoogleSyncState.NEEDS_ATTENTION,
                        attemptCount = nextAttempt,
                        lastError = dispatchOutcome.message,
                        updatedAt = now
                    )
                    updateLinkState(
                        entry.itemId,
                        entry.providerTarget,
                        GoogleSyncState.NEEDS_ATTENTION,
                        dispatchOutcome.message,
                        now
                    )
                    needsAttention++
                }
            }
        }

        return FlushOutboxSummary(
            processed = queued.size,
            synced = synced,
            queuedForRetry = queuedForRetry,
            reconnectRequired = reconnectRequired,
            remoteMissing = remoteMissing,
            needsAttention = needsAttention
        )
    }

    private suspend fun dispatchEntry(
        entry: GoogleSyncOutboxEntity,
        payload: GoogleSyncOutboundPayload,
        existingLink: GoogleSyncLinkEntity?
    ): DispatchOutcome {
        val syncTasks = entry.providerTarget == GoogleSyncTarget.TASKS || entry.providerTarget == GoogleSyncTarget.BOTH
        val syncCalendar = entry.providerTarget == GoogleSyncTarget.CALENDAR || entry.providerTarget == GoogleSyncTarget.BOTH

        if (!syncTasks && !syncCalendar) {
            return DispatchOutcome.NeedsAttention("Unsupported sync target: ${entry.providerTarget}")
        }

        var remoteTaskListId: String? = existingLink?.remoteTaskListId
        var remoteTaskId: String? = existingLink?.remoteTaskId
        var remoteCalendarId: String? = existingLink?.remoteCalendarId
        var remoteEventId: String? = existingLink?.remoteEventId

        if (syncTasks) {
            val taskListId = existingLink?.remoteTaskListId ?: GoogleTasksClient.DEFAULT_TASK_LIST_ID
            val result: GoogleApiResult<*> = when (entry.operation) {
                GoogleSyncOperation.COMPLETE -> {
                    val id = existingLink?.remoteTaskId
                    if (id.isNullOrBlank()) {
                        GoogleApiResult.NotFound("No linked remote task to complete")
                    } else {
                        tasksClient.completeTask(id, taskListId)
                    }
                }
                GoogleSyncOperation.DELETE -> {
                    val id = existingLink?.remoteTaskId
                    if (id.isNullOrBlank()) {
                        GoogleApiResult.NotFound("No linked remote task to delete")
                    } else {
                        tasksClient.deleteTask(id, taskListId)
                    }
                }
                else -> {
                    val dto = GoogleTaskDto(
                        id = existingLink?.remoteTaskId,
                        title = payload.title,
                        notes = formatDescription(payload),
                        due = payload.dueAtIso,
                        status = if (payload.completed) {
                            GoogleTasksClient.STATUS_COMPLETED
                        } else {
                            GoogleTasksClient.STATUS_NEEDS_ACTION
                        }
                    )
                    tasksClient.upsertTask(dto, taskListId, existingLink?.remoteTaskId)
                }
            }
            when (result) {
                is GoogleApiResult.Success -> {
                    remoteTaskListId = taskListId
                    val dto = result.data as? GoogleTaskDto
                    if (!dto?.id.isNullOrBlank()) {
                        remoteTaskId = dto?.id
                    }
                }
                else -> return mapApiFailure(result)
            }
        }

        if (syncCalendar) {
            val calendarId = existingLink?.remoteCalendarId ?: GoogleCalendarClient.DEFAULT_CALENDAR_ID
            val result: GoogleApiResult<*> = when (entry.operation) {
                GoogleSyncOperation.DELETE -> {
                    val id = existingLink?.remoteEventId
                    if (id.isNullOrBlank()) {
                        GoogleApiResult.NotFound("No linked remote event to delete")
                    } else {
                        calendarClient.deleteEvent(id, calendarId)
                    }
                }
                else -> {
                    val startIso = payload.startAtIso ?: payload.dueAtIso
                    val endIso = payload.endAtIso ?: startIso
                    val dto = GoogleCalendarEventDto(
                        id = existingLink?.remoteEventId,
                        summary = payload.title,
                        description = formatDescription(payload),
                        start = startIso?.let { GoogleEventDateTime(dateTime = it) },
                        end = endIso?.let { GoogleEventDateTime(dateTime = it) }
                    )
                    calendarClient.upsertEvent(dto, calendarId, existingLink?.remoteEventId)
                }
            }
            when (result) {
                is GoogleApiResult.Success -> {
                    remoteCalendarId = calendarId
                    val dto = result.data as? GoogleCalendarEventDto
                    if (!dto?.id.isNullOrBlank()) {
                        remoteEventId = dto?.id
                    }
                }
                else -> return mapApiFailure(result)
            }
        }

        return DispatchOutcome.Synced(
            remoteTaskListId = remoteTaskListId,
            remoteTaskId = remoteTaskId,
            remoteCalendarId = remoteCalendarId,
            remoteEventId = remoteEventId
        )
    }

    private fun mapApiFailure(result: GoogleApiResult<*>): DispatchOutcome = when (result) {
        is GoogleApiResult.NotFound -> DispatchOutcome.RemoteMissing(result.message)
        is GoogleApiResult.AuthExpired -> DispatchOutcome.Reconnect(result.message)
        is GoogleApiResult.NetworkError -> DispatchOutcome.RetryableFailure(result.message)
        is GoogleApiResult.ApiError -> {
            if (result.code in 500..599) {
                DispatchOutcome.RetryableFailure(result.message)
            } else {
                DispatchOutcome.NeedsAttention(result.message)
            }
        }
        is GoogleApiResult.Success -> error("Unexpected success in mapApiFailure")
    }

    private fun formatDescription(payload: GoogleSyncOutboundPayload): String? {
        val parts = mutableListOf<String>()
        payload.notes?.takeIf { it.isNotBlank() }?.let(parts::add)
        if (payload.includePaymentDetails) {
            payload.paymentAmount?.takeIf { it.isNotBlank() }?.let { parts.add("Amount: $it") }
            payload.paymentMethodLabel?.takeIf { it.isNotBlank() }?.let { parts.add("Method: $it") }
            payload.receiptText?.takeIf { it.isNotBlank() }?.let { parts.add("Receipt: $it") }
            payload.sourceMessageBody?.takeIf { it.isNotBlank() }?.let { parts.add("Source: $it") }
        }
        return parts.joinToString("\n").ifBlank { null }
    }

    private suspend fun updateLinkState(
        itemId: String,
        providerTarget: String,
        state: String,
        error: String?,
        now: Long
    ) {
        val existing = dao.getLink(TARGET_TYPE_ITEM, itemId)
        dao.upsertLink(
            (existing ?: GoogleSyncLinkEntity(
                id = "item:$itemId",
                targetType = TARGET_TYPE_ITEM,
                targetId = itemId,
                providerTarget = providerTarget
            )).copy(
                syncState = state,
                lastError = error,
                updatedAt = now
            )
        )
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private sealed class DispatchOutcome {
        data class Synced(
            val remoteTaskListId: String? = null,
            val remoteTaskId: String? = null,
            val remoteCalendarId: String? = null,
            val remoteEventId: String? = null
        ) : DispatchOutcome()
        data class RemoteMissing(val message: String) : DispatchOutcome()
        data class Reconnect(val message: String) : DispatchOutcome()
        data class RetryableFailure(val message: String) : DispatchOutcome()
        data class NeedsAttention(val message: String) : DispatchOutcome()
    }

    companion object {
        const val TARGET_TYPE_ITEM = "ITEM"
        const val TARGET_TYPE_SPACE = "SPACE"
        const val OUTBOX_STATUS_DONE = "DONE"
        const val DEFAULT_MAX_RETRY_ATTEMPTS = 5
    }
}
