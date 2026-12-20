package com.iremindme.app.domain.use_case

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.MessagesDao
import com.iremindme.app.data.local.dao.ScheduledMessagesDao

/**
 * Use case to wipe all application data, including database, preferences, and files.
 */
class WipeAppData(
    private val context: Context,
    private val messagesDao: MessagesDao,
    private val scheduledMessagesDao: ScheduledMessagesDao,
    private val alarmScheduler: AlarmScheduler,
    private val preferences: AppPreferences
) {
    /**
     * Executes the wipe operation.
     */
    suspend operator fun invoke() = withContext(Dispatchers.IO) {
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
