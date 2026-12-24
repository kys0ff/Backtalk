package com.iremindme.app.common.manager

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.domain.reminder.ResurfacingStateMachine
import com.iremindme.app.domain.reminder.ReviewDecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Handles interactive notification actions (Mark Reviewed / Snooze 1h) without launching the UI.
 */
class ReminderActionReceiver : BroadcastReceiver(), KoinComponent {

    private val reminderPolicyDao: ReminderPolicyDao by inject()
    private val alarmScheduler: AlarmScheduler by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getStringExtra(AlarmScheduler.EXTRA_ITEM_ID) ?: return
        val action = intent.action ?: return
        val pendingResult = goAsync()

        scope.launch {
            try {
                val policy = reminderPolicyDao.getPolicyByItemId(itemId) ?: return@launch
                val now = System.currentTimeMillis()
                val transition = when (action) {
                    ACTION_MARK_REVIEWED -> ResurfacingStateMachine.apply(
                        policy = policy,
                        decision = ReviewDecision.MARK_REVIEWED,
                        nowMillis = now,
                        nextTriggerAtMillis = null
                    )
                    ACTION_SNOOZE_1H -> ResurfacingStateMachine.apply(
                        policy = policy,
                        decision = ReviewDecision.REMIND_LATER,
                        nowMillis = now,
                        nextTriggerAtMillis = now + ONE_HOUR_MILLIS
                    )
                    else -> return@launch
                }

                reminderPolicyDao.recordReviewAndUpdatePolicy(
                    event = transition.event,
                    updatedPolicy = transition.updatedPolicy
                )

                val nextTrigger = transition.updatedPolicy.nextTriggerAt
                if (transition.updatedPolicy.isEnabled && nextTrigger != null) {
                    alarmScheduler.scheduleItemReminder(itemId, nextTrigger)
                } else {
                    alarmScheduler.cancelItemReminder(itemId)
                }

                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(AlarmScheduler.itemReminderRequestCode(itemId))
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_REVIEWED = "com.iremindme.app.action.MARK_REVIEWED"
        const val ACTION_SNOOZE_1H = "com.iremindme.app.action.SNOOZE_1H"
        private const val ONE_HOUR_MILLIS = 3_600_000L
    }
}
