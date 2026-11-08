package off.kys.backtalk.domain.use_case

import kotlinx.coroutines.flow.first
import off.kys.backtalk.data.local.dao.MessagesDao
import off.kys.backtalk.domain.model.BackupData

class SyncData(
    private val messagesDao: MessagesDao
) {
    /**
     * Syncs remote data with local data using "latest-wins" strategy.
     * @param remoteData The data received from another device.
     */
    suspend operator fun invoke(remoteData: BackupData) {
        val remoteMessages = remoteData.messages
        if (remoteMessages.isEmpty()) return

        val localById = messagesDao.getMessagesByIds(remoteMessages.map { it.id }.toSet())
            .first()
            .associateBy { it.id }

        val toWrite = remoteMessages.filter { remote ->
            val local = localById[remote.id]
            if (local == null) {
                true
            } else {
                val remoteTime = remote.editedAt ?: remote.timestamp
                val localTime = local.editedAt ?: local.timestamp
                remoteTime > localTime
            }
        }

        if (toWrite.isNotEmpty()) {
            messagesDao.insertMessages(toWrite)
        }
    }
}
