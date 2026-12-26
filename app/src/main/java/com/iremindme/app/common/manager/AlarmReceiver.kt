package com.iremindme.app.common.manager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.util.Log
import com.iremindme.app.R
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.presentation.activity.MainActivity
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val CHANNEL_ID = "scheduled_messages_channel"

/**
 * Receiver that handles delivered scheduled messages.
 */
class AlarmReceiver : BroadcastReceiver(), KoinComponent {

    private val informationItemDao: InformationItemDao by inject()
    private val reminderPolicyDao: ReminderPolicyDao by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getStringExtra(AlarmScheduler.EXTRA_ITEM_ID)
        if (!itemId.isNullOrBlank()) {
            val pendingResult = goAsync()
            scope.launch {
                try {
                    val item = informationItemDao.getItemById(itemId) ?: return@launch
                    val policy = reminderPolicyDao.getPolicyByItemId(itemId)
                    if (item.status != ItemStatus.ACTIVE || policy?.isEnabled != true) {
                        return@launch
                    }
                    val now = System.currentTimeMillis()
                    reminderPolicyDao.markTriggered(
                        itemId = itemId,
                        triggeredAt = now,
                        updatedAt = now
                    )
                    showItemNotification(
                        context = context,
                        spaceId = item.spaceId,
                        itemId = itemId,
                        title = item.title,
                        previewText = item.previewText
                    )
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        val legacyMessageId = intent.getLongExtra("EXTRA_MESSAGE_ID", -1L)
        if (legacyMessageId != -1L) {
            Log.w("AlarmReceiver", "Ignoring retired legacy scheduled message alarm")
        }
    }

    private fun showItemNotification(
        context: Context,
        spaceId: String,
        itemId: String,
        title: String?,
        previewText: String
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.chat_reminder_notification_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
            notificationManager.createNotificationChannel(channel)
        }

        val requestCode = AlarmScheduler.itemReminderRequestCode(itemId)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            data = Uri.parse("iremindme://reminder/open/$itemId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmScheduler.EXTRA_NAV_SPACE_ID, spaceId)
            putExtra(AlarmScheduler.EXTRA_NAV_ITEM_ID, itemId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentTitle = title?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.chat_reminder_notification_title)
        val contentText = previewText.ifBlank {
            context.getString(R.string.chat_reminder_tag)
        }

        val markReviewedIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_MARK_REVIEWED
            data = Uri.parse("iremindme://reminder/action/reviewed/$itemId")
            putExtra(AlarmScheduler.EXTRA_ITEM_ID, itemId)
        }
        val markReviewedPending = PendingIntent.getBroadcast(
            context,
            AlarmScheduler.stableRequestCode("reviewed", itemId),
            markReviewedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_SNOOZE_1H
            data = Uri.parse("iremindme://reminder/action/snooze/$itemId")
            putExtra(AlarmScheduler.EXTRA_ITEM_ID, itemId)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            AlarmScheduler.stableRequestCode("snooze", itemId),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.round_send_24)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Mark Reviewed", markReviewedPending)
            .addAction(0, "Snooze 1h", snoozePending)
            .build()

        notificationManager.notify(requestCode, notification)
    }
}
