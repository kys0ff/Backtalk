package com.iremindme.app.common.manager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.database.DatabaseEncryptionCoordinator
import com.iremindme.app.data.local.database.DatabaseEncryptionException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Receiver that reschedules Room vault reminder policies after reboot,
 * app update, timezone change, or manual clock adjustment.
 */
class BootReceiver : BroadcastReceiver(), KoinComponent {

    private val databaseEncryptionCoordinator: DatabaseEncryptionCoordinator by inject()
    private val reminderPolicyDao: ReminderPolicyDao by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val alarmScheduler = AlarmScheduler(context)
        val pendingResult = goAsync()
        scope.launch {
            try {
                databaseEncryptionCoordinator.awaitReady().fill(0)
                val now = System.currentTimeMillis()
                reminderPolicyDao.getEnabledPoliciesSync().forEach { policy ->
                    val triggerAt = policy.nextTriggerAt ?: return@forEach
                    val effectiveTrigger = if (triggerAt <= now) now + OVERDUE_GRACE_MILLIS else triggerAt
                    alarmScheduler.scheduleItemReminder(policy.itemId, effectiveTrigger)
                }
            } catch (exception: DatabaseEncryptionException) {
                Log.e(TAG, "Reminders were not rescheduled because encrypted storage is unavailable.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
        private const val OVERDUE_GRACE_MILLIS = 60_000L
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED
        )
    }
}
