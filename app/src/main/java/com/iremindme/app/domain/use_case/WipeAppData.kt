package com.iremindme.app.domain.use_case

import android.content.Context
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.database.MessagesDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Use case to wipe all application data, including database, preferences, and files.
 */
class WipeAppData(
    private val context: Context,
    private val alarmScheduler: AlarmScheduler,
    private val preferences: AppPreferences,
    private val database: MessagesDatabase,
    private val reminderPolicyDao: ReminderPolicyDao
) {
    /**
     * Executes the wipe operation.
     */
    suspend operator fun invoke() = withContext(Dispatchers.IO) {
        // Cancel pending reminder alarms before their rows disappear
        reminderPolicyDao.getEnabledPoliciesSync().forEach {
            alarmScheduler.cancelItemReminder(it.itemId)
        }

        // Clear all Room tables and re-seed default spaces
        database.runInTransaction {
            database.clearAllTables()
            MessagesDatabase.seedDefaultSpaces(database.openHelper.writableDatabase)
        }

        // Clear Preferences
        preferences.clearAll()

        // Clear Files (media, attachments, and voice notes live under filesDir)
        context.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        context.cacheDir.deleteRecursively()
    }
}
