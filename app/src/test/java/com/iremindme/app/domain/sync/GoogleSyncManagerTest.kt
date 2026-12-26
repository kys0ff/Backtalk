package com.iremindme.app.domain.sync

import com.iremindme.app.data.local.dao.GoogleSyncDao
import com.iremindme.app.data.local.entity.GoogleSyncLinkEntity
import com.iremindme.app.data.local.entity.GoogleSyncOutboxEntity
import com.iremindme.app.data.local.entity.GoogleSyncState
import com.iremindme.app.data.local.entity.GoogleSyncTarget
import com.iremindme.app.data.remote.DriveHttpTransport
import com.iremindme.app.data.remote.GoogleCalendarClient
import com.iremindme.app.data.remote.GoogleTasksClient
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSyncManagerTest {

    private class FakeGoogleSyncDao : GoogleSyncDao {
        val links = linkedMapOf<Pair<String, String>, GoogleSyncLinkEntity>()
        val outbox = linkedMapOf<String, GoogleSyncOutboxEntity>()
        private val outboxFlow = MutableStateFlow<List<GoogleSyncOutboxEntity>>(emptyList())
        private val linksFlow = MutableStateFlow<List<GoogleSyncLinkEntity>>(emptyList())

        override fun observeAllLinks(): Flow<List<GoogleSyncLinkEntity>> = linksFlow

        override suspend fun getLink(targetType: String, targetId: String): GoogleSyncLinkEntity? =
            links[targetType to targetId]

        override suspend fun getSpaceLinksSync(): List<GoogleSyncLinkEntity> =
            links.values.filter { it.targetType == "SPACE" }

        override suspend fun upsertLink(link: GoogleSyncLinkEntity) {
            links[link.targetType to link.targetId] = link
            linksFlow.value = links.values.toList()
        }

        override suspend fun deleteLink(targetType: String, targetId: String) {
            links.remove(targetType to targetId)
            linksFlow.value = links.values.toList()
        }

        override fun observePendingOutbox(): Flow<List<GoogleSyncOutboxEntity>> =
            outboxFlow.map { list ->
                list.filter { it.status in setOf("QUEUED", "NEEDS_ATTENTION", "RECONNECT") }
            }

        override suspend fun getQueuedOutbox(limit: Int): List<GoogleSyncOutboxEntity> =
            outbox.values
                .filter { it.status == GoogleSyncState.QUEUED }
                .sortedBy { it.createdAt }
                .take(limit)

        override suspend fun enqueueOutbox(entry: GoogleSyncOutboxEntity): Long {
            if (outbox.values.any { it.idempotencyKey == entry.idempotencyKey }) {
                return -1L
            }
            outbox[entry.id] = entry
            outboxFlow.value = outbox.values.toList()
            return outbox.size.toLong()
        }

        override suspend fun updateOutboxStatus(
            id: String,
            status: String,
            attemptCount: Int,
            lastError: String?,
            updatedAt: Long
        ) {
            val current = outbox[id] ?: return
            outbox[id] = current.copy(
                status = status,
                attemptCount = attemptCount,
                lastError = lastError,
                updatedAt = updatedAt
            )
            outboxFlow.value = outbox.values.toList()
        }

        override suspend fun pruneCompletedOutbox() {
            outbox.entries.removeAll { it.value.status == "DONE" }
            outboxFlow.value = outbox.values.toList()
        }

        override suspend fun deleteAllLinks() {
            links.clear()
            linksFlow.value = emptyList()
        }

        override suspend fun deleteAllOutbox() {
            outbox.clear()
            outboxFlow.value = emptyList()
        }
    }

    private class FakeTransport(
        var handler: (method: String, url: String, body: String?) -> Pair<Int, String>
    ) : DriveHttpTransport {
        val requests = mutableListOf<Triple<String, String, String?>>()
        override suspend fun execute(
            method: String,
            url: String,
            bearerToken: String,
            contentType: String?,
            body: ByteArray?
        ): Pair<Int, ByteArray> {
            val bodyStr = body?.decodeToString()
            requests.add(Triple(method, url, bodyStr))
            val (code, resp) = handler(method, url, bodyStr)
            return code to resp.toByteArray(Charsets.UTF_8)
        }
    }

    private fun sampleItem() = GoogleSyncItemSnapshot(
        itemId = "item-1",
        spaceId = "space-bills",
        title = "Pay electricity bill",
        notes = "Due before 6pm",
        dueAtIso = "2026-12-30T18:00:00Z",
        startAtIso = "2026-12-30T17:00:00Z",
        endAtIso = "2026-12-30T18:00:00Z",
        paymentAmount = "$142.50",
        paymentMethodLabel = "Visa •••• 4242",
        receiptText = "RCPT-987654",
        sourceMessageBody = "Original SMS body with OTP 123456"
    )

    private fun createManager(
        dao: FakeGoogleSyncDao,
        transport: DriveHttpTransport,
        token: String? = "oauth-test-token"
    ): GoogleSyncManager {
        return GoogleSyncManager(
            dao = dao,
            tasksClient = GoogleTasksClient(tokenProvider = { token }, transport = transport),
            calendarClient = GoogleCalendarClient(tokenProvider = { token }, transport = transport),
            clock = { 1_700_000_000_000L }
        )
    }

    @Test
    fun `privacy payload excludes payment and source message fields by default`() {
        val dao = FakeGoogleSyncDao()
        val transport = FakeTransport { _, _, _ -> 200 to "{}" }
        val manager = createManager(dao, transport)

        val redacted = manager.buildOutboundPayload(sampleItem())
        assertFalse(redacted.includePaymentDetails)
        assertNull(redacted.paymentAmount)
        assertNull(redacted.paymentMethodLabel)
        assertNull(redacted.receiptText)
        assertNull(redacted.sourceMessageBody)
        assertEquals("Pay electricity bill", redacted.title)
        assertEquals("Due before 6pm", redacted.notes)

        val included = manager.buildOutboundPayload(sampleItem(), includePaymentDetails = true)
        assertTrue(included.includePaymentDetails)
        assertEquals("$142.50", included.paymentAmount)
        assertEquals("Visa •••• 4242", included.paymentMethodLabel)
        assertEquals("RCPT-987654", included.receiptText)
        assertEquals("Original SMS body with OTP 123456", included.sourceMessageBody)
    }

    @Test
    fun `per-item override takes precedence over space default`() = runBlocking {
        val dao = FakeGoogleSyncDao()
        val transport = FakeTransport { _, _, _ -> 200 to "{}" }
        val manager = createManager(dao, transport)

        // Neither configured -> NONE
        assertEquals(GoogleSyncTarget.NONE, manager.resolveEffectiveTarget("item-1", "space-bills"))

        // Space default configured -> TASKS
        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "space:space-bills",
                targetType = "SPACE",
                targetId = "space-bills",
                providerTarget = GoogleSyncTarget.TASKS
            )
        )
        assertEquals(GoogleSyncTarget.TASKS, manager.resolveEffectiveTarget("item-1", "space-bills"))

        // Per-item override -> CALENDAR
        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "item:item-1",
                targetType = "ITEM",
                targetId = "item-1",
                providerTarget = GoogleSyncTarget.CALENDAR
            )
        )
        assertEquals(GoogleSyncTarget.CALENDAR, manager.resolveEffectiveTarget("item-1", "space-bills"))

        // Per-item NONE explicitly disables sync even if space defaults to TASKS
        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "item:item-1",
                targetType = "ITEM",
                targetId = "item-1",
                providerTarget = GoogleSyncTarget.NONE
            )
        )
        assertEquals(GoogleSyncTarget.NONE, manager.resolveEffectiveTarget("item-1", "space-bills"))
    }

    @Test
    fun `enqueueOutbox is idempotent for identical item operation target and payload`() = runBlocking {
        val dao = FakeGoogleSyncDao()
        val transport = FakeTransport { _, _, _ -> 200 to "{}" }
        val manager = createManager(dao, transport)

        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "space:space-bills",
                targetType = "SPACE",
                targetId = "space-bills",
                providerTarget = GoogleSyncTarget.TASKS
            )
        )

        val first = manager.enqueueItemSync(sampleItem())
        val second = manager.enqueueItemSync(sampleItem())

        assertTrue(first)
        assertFalse(second)
        assertEquals(1, dao.outbox.size)
        val rawPayload = dao.outbox.values.single().payloadJson
        assertFalse(rawPayload.contains("$142.50"))
        assertFalse(rawPayload.contains("RCPT-987654"))
        assertFalse(rawPayload.contains("OTP 123456"))
    }

    @Test
    fun `flushOutbox marks 200 success as DONE and link as SYNCED`() = runBlocking {
        val dao = FakeGoogleSyncDao()
        val transport = FakeTransport { _, url, _ ->
            if (url.contains("tasks.googleapis.com")) {
                200 to """{"id":"task_123","title":"Pay electricity bill","status":"needsAction"}"""
            } else {
                200 to """{"id":"evt_456","summary":"Pay electricity bill"}"""
            }
        }
        val manager = createManager(dao, transport)

        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "item:item-1",
                targetType = "ITEM",
                targetId = "item-1",
                providerTarget = GoogleSyncTarget.BOTH
            )
        )
        assertTrue(manager.enqueueItemSync(sampleItem()))

        val summary = manager.flushOutbox()
        assertEquals(1, summary.processed)
        assertEquals(1, summary.synced)

        val entry = dao.outbox.values.single()
        assertEquals(GoogleSyncManager.OUTBOX_STATUS_DONE, entry.status)

        val link = dao.getLink("ITEM", "item-1")
        assertNotNull(link)
        assertEquals(GoogleSyncState.SYNCED, link?.syncState)
        assertEquals("task_123", link?.remoteTaskId)
        assertEquals("evt_456", link?.remoteEventId)
        assertNotNull(link?.lastSyncedHash)
    }

    @Test
    fun `flushOutbox marks 401 as RECONNECT`() = runBlocking {
        val dao = FakeGoogleSyncDao()
        val transport = FakeTransport { _, _, _ -> 401 to """{"error":"invalid_token"}""" }
        val manager = createManager(dao, transport)

        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "item:item-1",
                targetType = "ITEM",
                targetId = "item-1",
                providerTarget = GoogleSyncTarget.TASKS
            )
        )
        manager.enqueueItemSync(sampleItem())

        val summary = manager.flushOutbox()
        assertEquals(1, summary.reconnectRequired)
        assertEquals(GoogleSyncState.RECONNECT, dao.outbox.values.single().status)
        assertEquals(GoogleSyncState.RECONNECT, dao.getLink("ITEM", "item-1")?.syncState)
    }

    @Test
    fun `flushOutbox marks 404 as REMOTE_MISSING while preserving local link`() = runBlocking {
        val dao = FakeGoogleSyncDao()
        val transport = FakeTransport { _, _, _ -> 404 to """{"error":"not_found"}""" }
        val manager = createManager(dao, transport)

        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "item:item-1",
                targetType = "ITEM",
                targetId = "item-1",
                providerTarget = GoogleSyncTarget.TASKS,
                remoteTaskId = "deleted_remote_task"
            )
        )
        manager.enqueueItemSync(sampleItem())

        val summary = manager.flushOutbox()
        assertEquals(1, summary.remoteMissing)
        assertEquals(GoogleSyncState.REMOTE_MISSING, dao.outbox.values.single().status)

        val preservedLink = dao.getLink("ITEM", "item-1")
        assertNotNull(preservedLink)
        assertEquals(GoogleSyncState.REMOTE_MISSING, preservedLink?.syncState)
        assertEquals("deleted_remote_task", preservedLink?.remoteTaskId)
    }

    @Test
    fun `flushOutbox leaves offline IOException entries as QUEUED for retry`() = runBlocking {
        val dao = FakeGoogleSyncDao()
        val offlineTransport = object : DriveHttpTransport {
            override suspend fun execute(
                method: String,
                url: String,
                bearerToken: String,
                contentType: String?,
                body: ByteArray?
            ): Pair<Int, ByteArray> {
                throw IOException("Network unreachable")
            }
        }
        val manager = createManager(dao, offlineTransport)

        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "item:item-1",
                targetType = "ITEM",
                targetId = "item-1",
                providerTarget = GoogleSyncTarget.CALENDAR
            )
        )
        manager.enqueueItemSync(sampleItem())

        val summary = manager.flushOutbox()
        assertEquals(1, summary.queuedForRetry)
        val entry = dao.outbox.values.single()
        assertEquals(GoogleSyncState.QUEUED, entry.status)
        assertEquals(1, entry.attemptCount)
    }

    @Test
    fun `detectRemoteMismatch flags NEEDS_ATTENTION instead of overwriting local edits`() = runBlocking {
        val dao = FakeGoogleSyncDao()
        val transport = FakeTransport { _, _, _ -> 200 to "{}" }
        val manager = createManager(dao, transport)

        dao.upsertLink(
            GoogleSyncLinkEntity(
                id = "item:item-1",
                targetType = "ITEM",
                targetId = "item-1",
                providerTarget = GoogleSyncTarget.TASKS,
                lastSyncedHash = "hash-local-v1",
                syncState = GoogleSyncState.SYNCED
            )
        )

        assertFalse(manager.detectRemoteMismatch("hash-local-v1", "hash-local-v1"))
        assertTrue(manager.detectRemoteMismatch("hash-local-v1", "hash-remote-v2"))

        val flagged = manager.flagMismatchIfDetected("item-1", "hash-local-v1", "hash-remote-v2")
        assertTrue(flagged)
        assertEquals(GoogleSyncState.NEEDS_ATTENTION, dao.getLink("ITEM", "item-1")?.syncState)
    }
}
