package com.iremindme.app.domain.use_case

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.MessagesDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.ScheduledMessagesDao
import com.iremindme.app.data.local.database.MessagesDatabase

/**
 * Use case to wipe all application data, including database, preferences, and files.
 */
class WipeAppData(
    private val context: Context,
    private val messagesDao: MessagesDao,
    private val scheduledMessagesDao: ScheduledMessagesDao,
    private val alarmScheduler: AlarmScheduler,
    private val preferences: AppPreferences,
    private val database: MessagesDatabase? = null,
    private val reminderPolicyDao: ReminderPolicyDao? = null
) {
    /**
     * Executes the wipe operation.
     */
    suspend operator fun invoke() = withContext(Dispatchers.IO) {
        // Cancel pending reminder alarms before their rows disappear
        scheduledMessagesDao.getAllScheduledMessagesSync().forEach { alarmScheduler.cancel(it.id) }
        reminderPolicyDao?.getEnabledPoliciesSync()?.forEach {
            alarmScheduler.cancelItemReminder(it.itemId)
        }

        // Clear Database (v9 tables + legacy tables) and re-seed default spaces
        if (database != null) {
            database.runInTransaction {
                database.clearAllTables()
                MessagesDatabase.seedDefaultSpaces(database.openHelper.writableDatabase)
            }
        } else {
            messagesDao.deleteAllMessages()
            scheduledMessagesDao.deleteAllScheduledMessages()
        }

        // Clear Preferences
        preferences.clearAll()

        // Clear Files (media, attachments, and voice notes live under filesDir; Room and SharedPreferences do not)
        context.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        context.cacheDir.deleteRecursively()
    }
}
