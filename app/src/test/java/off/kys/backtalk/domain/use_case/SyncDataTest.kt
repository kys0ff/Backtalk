package off.kys.backtalk.domain.use_case

import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.data.local.dao.MessagesDao
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.BackupData
import off.kys.backtalk.domain.model.MessageId
import org.junit.Before
import org.junit.Test

class SyncDataTest {
    private lateinit var messagesDao: MessagesDao
    private lateinit var syncData: SyncData

    @Before
    fun setUp() {
        messagesDao = mockk(relaxed = true)
        syncData = SyncData(messagesDao)
    }

    private fun stubLocal(vararg messages: MessageEntity) {
        every { messagesDao.getMessagesByIds(any()) } returns flowOf(messages.toList())
    }

    @Test
    fun `sync inserts new message when not present locally`() = runBlocking {
        val id = MessageId(1L)
        val message = MessageEntity(id = id, text = "Hello", timestamp = 1000L, repliedToId = null)
        val backupData = BackupData(messages = listOf(message), preferences = emptyMap())
        stubLocal()

        syncData(backupData)

        coVerify { messagesDao.insertMessages(listOf(message)) }
    }

    @Test
    fun `sync updates message when remote timestamp is newer`() = runBlocking {
        val id = MessageId(1L)
        val localMessage = MessageEntity(id = id, text = "Hello", timestamp = 1000L, repliedToId = null)
        val remoteMessage = MessageEntity(id = id, text = "Hello Updated", timestamp = 1000L, repliedToId = null, editedAt = 2000L)
        val backupData = BackupData(messages = listOf(remoteMessage), preferences = emptyMap())
        stubLocal(localMessage)

        syncData(backupData)

        coVerify { messagesDao.insertMessages(listOf(remoteMessage)) }
    }

    @Test
    fun `sync does not update message when local timestamp is newer`() = runBlocking {
        val id = MessageId(1L)
        val localMessage = MessageEntity(id = id, text = "Hello Local", timestamp = 1000L, repliedToId = null, editedAt = 3000L)
        val remoteMessage = MessageEntity(id = id, text = "Hello Remote", timestamp = 1000L, repliedToId = null, editedAt = 2000L)
        val backupData = BackupData(messages = listOf(remoteMessage), preferences = emptyMap())
        stubLocal(localMessage)

        syncData(backupData)

        coVerify(exactly = 0) { messagesDao.insertMessages(any()) }
    }

    @Test
    fun `sync writes only the messages that need it in one batch`() = runBlocking {
        val newId = MessageId(1L)
        val newerId = MessageId(2L)
        val staleId = MessageId(3L)

        val newMessage = MessageEntity(id = newId, text = "New", timestamp = 1000L, repliedToId = null)
        val remoteWins = MessageEntity(id = newerId, text = "Remote", timestamp = 1000L, repliedToId = null, editedAt = 3000L)
        val localWins = MessageEntity(id = newerId, text = "Local", timestamp = 1000L, repliedToId = null, editedAt = 2000L)
        val remoteStale = MessageEntity(id = staleId, text = "Remote stale", timestamp = 1000L, repliedToId = null, editedAt = 1000L)
        val localFresh = MessageEntity(id = staleId, text = "Local fresh", timestamp = 1000L, repliedToId = null, editedAt = 4000L)

        val backupData = BackupData(messages = listOf(newMessage, remoteWins, remoteStale), preferences = emptyMap())
        stubLocal(localWins, localFresh)

        syncData(backupData)

        coVerify(exactly = 1) { messagesDao.insertMessages(listOf(newMessage, remoteWins)) }
    }

    @Test
    fun `sync reads local state once for the whole batch`() = runBlocking {
        val messages = (1L..50L).map {
            MessageEntity(id = MessageId(it), text = "m$it", timestamp = it, repliedToId = null)
        }
        stubLocal()

        syncData(BackupData(messages = messages, preferences = emptyMap()))

        verify(exactly = 1) { messagesDao.getMessagesByIds(setOf(messages.first().id, *messages.drop(1).map { it.id }.toTypedArray())) }
        coVerify(exactly = 0) { messagesDao.getMessage(any()) }
        coVerify(exactly = 1) { messagesDao.insertMessages(messages) }
    }

    @Test
    fun `sync leaves the database alone when there is nothing to sync`() = runBlocking {
        syncData(BackupData(messages = emptyList(), preferences = emptyMap()))

        verify(exactly = 0) { messagesDao.getMessagesByIds(any()) }
        coVerify(exactly = 0) { messagesDao.insertMessages(any()) }
    }
}
