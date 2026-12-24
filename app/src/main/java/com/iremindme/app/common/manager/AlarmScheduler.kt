package com.iremindme.app.common.manager

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.iremindme.app.data.local.entity.ScheduledMessageEntity
import com.iremindme.app.domain.model.MessageId
import java.security.MessageDigest

private const val TAG = "AlarmScheduler"

/**
 * Manages scheduling and canceling alarms for scheduled messages.
 */
class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Schedules an alarm for the given [scheduledMessage].
     */
    fun schedule(scheduledMessage: ScheduledMessageEntity) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("EXTRA_MESSAGE_ID", scheduledMessage.id.value)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            scheduledMessageRequestCode(scheduledMessage.id.value.toString()),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val time = scheduledMessage.scheduledTimestamp

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    time,
                    pendingIntent
                )
            } else {
                Log.w(TAG, "Cannot schedule exact alarm: permission not granted")
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    time,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                time,
                pendingIntent
            )
        }
    }

    /**
     * Cancels the alarm for the given [id].
     */
    fun cancel(id: MessageId) {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            scheduledMessageRequestCode(id.value.toString()),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    /**
     * Schedules a reminder alarm for a v9 vault [itemId] at [triggerAtMillis].
     */
    fun scheduleItemReminder(itemId: String, triggerAtMillis: Long) {
        val intent = buildItemReminderIntent(itemId)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            itemReminderRequestCode(itemId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                Log.w(TAG, "Cannot schedule exact item alarm: permission not granted")
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    /**
     * Cancels the scheduled reminder alarm for a v9 vault [itemId].
     */
    fun cancelItemReminder(itemId: String) {
        val intent = buildItemReminderIntent(itemId)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            itemReminderRequestCode(itemId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    private fun buildItemReminderIntent(itemId: String): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            data = Uri.parse("iremindme://reminder/item/$itemId")
            putExtra(EXTRA_ITEM_ID, itemId)
        }

    /**
     * Checks if the app can schedule exact alarms.
     */
    fun canScheduleExactAlarms(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    companion object {
        const val EXTRA_ITEM_ID = "EXTRA_ITEM_ID"
        const val EXTRA_NAV_SPACE_ID = "EXTRA_NAV_SPACE_ID"
        const val EXTRA_NAV_ITEM_ID = "EXTRA_NAV_ITEM_ID"

        fun itemReminderRequestCode(itemId: String): Int =
            stableRequestCode("item", itemId)

        fun scheduledMessageRequestCode(messageId: String): Int =
            stableRequestCode("msg", messageId)

        /**
         * Collision-resistant positive 31-bit request code derived from SHA-256.
         */
        fun stableRequestCode(namespace: String, id: String): Int {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$namespace:$id".toByteArray(Charsets.UTF_8))
            val raw = ((digest[0].toInt() and 0x7F) shl 24) or
                ((digest[1].toInt() and 0xFF) shl 16) or
                ((digest[2].toInt() and 0xFF) shl 8) or
                (digest[3].toInt() and 0xFF)
            return if (raw == 0) 1 else raw
        }
    }
}
