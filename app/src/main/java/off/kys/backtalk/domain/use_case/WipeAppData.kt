package off.kys.backtalk.domain.use_case

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.manager.AlarmScheduler
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.dao.MessagesDao
import off.kys.backtalk.data.local.dao.ScheduledMessagesDao
import off.kys.backtalk.domain.repository.SyncRepository

/**
 * Use case to wipe all application data, including database, preferences, and files.
 */
class WipeAppData(
    private val context: Context,
    private val messagesDao: MessagesDao,
    private val scheduledMessagesDao: ScheduledMessagesDao,
    private val alarmScheduler: AlarmScheduler,
    private val preferences: BacktalkPreferences,
    private val syncRepository: SyncRepository
) {
    /**
     * Executes the wipe operation.
     */
    suspend operator fun invoke() = withContext(Dispatchers.IO) {
        // Notify and disconnect all paired devices
        syncRepository.disconnectAll()

        // Cancel pending reminder alarms before their rows disappear
        scheduledMessagesDao.getAllScheduledMessagesSync().forEach { alarmScheduler.cancel(it.id) }

        // Clear Database
        messagesDao.deleteAllMessages()
        scheduledMessagesDao.deleteAllScheduledMessages()

        // Clear Preferences
        preferences.clearAll()

        // Clear Files (media and voice notes live under filesDir, Room and SharedPreferences do not)
        context.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        context.cacheDir.deleteRecursively()
    }
}
