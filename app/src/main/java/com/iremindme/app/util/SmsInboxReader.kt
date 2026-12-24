package com.iremindme.app.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Optional consent-gated reader for Android's public SMS ContentProvider (`READ_SMS`).
 * Never invoked unless the user explicitly taps Sync SMS Inbox and grants the runtime permission.
 */
object SmsInboxReader {

    fun hasReadSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun readRecentMessages(
        context: Context,
        limit: Int = 200
    ): Result<List<CapturedMessageEntity>> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission(context)) {
            return@withContext Result.failure(SecurityException("READ_SMS permission not granted"))
        }
        runCatching {
            val results = mutableListOf<CapturedMessageEntity>()
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE
            )
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)

                while (cursor.moveToNext() && results.size < limit) {
                    val smsId = cursor.getString(idIdx) ?: continue
                    val address = cursor.getString(addrIdx)?.takeIf { it.isNotBlank() } ?: "Unknown"
                    val body = cursor.getString(bodyIdx)?.takeIf { it.isNotBlank() } ?: continue
                    val date = cursor.getLong(dateIdx)
                    val type = cursor.getInt(typeIdx)
                    val isSent = type == Telephony.Sms.MESSAGE_TYPE_SENT
                    results += CapturedMessageEntity(
                        id = stableId("sms|$smsId|$date"),
                        source = CapturedMessageSource.SMS,
                        sender = if (isSent) "Me" else address,
                        conversationTitle = address,
                        body = body,
                        receivedAt = date,
                        isFromMe = isSent
                    )
                }
            }
            results
        }
    }

    private fun stableId(seed: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
}
