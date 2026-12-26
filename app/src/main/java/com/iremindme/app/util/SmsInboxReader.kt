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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Optional consent-gated reader for Android's public SMS ContentProvider (`READ_SMS`).
 * Never invoked unless the user explicitly taps Sync SMS Inbox and grants the runtime permission.
 */
object SmsInboxReader {

    private const val PROGRESS_INTERVAL = 25

    fun hasReadSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Backward-compatible overload returning the most recent [limit] SMS messages.
     */
    suspend fun readRecentMessages(
        context: Context,
        limit: Int = 200
    ): Result<List<CapturedMessageEntity>> = readMessages(
        context = context,
        fromTimeMs = null,
        toTimeMs = null,
        limit = limit,
        onProgress = null
    )

    /**
     * Reads SMS messages matching the optional date range and optional cap.
     * Supports cooperative coroutine cancellation via [ensureActive].
     */
    suspend fun readMessages(
        context: Context,
        fromTimeMs: Long? = null,
        toTimeMs: Long? = null,
        limit: Int? = null,
        onProgress: ((readCount: Int) -> Unit)? = null
    ): Result<List<CapturedMessageEntity>> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission(context)) {
            return@withContext Result.failure(SecurityException("READ_SMS permission not granted"))
        }
        if (limit != null && limit <= 0) {
            return@withContext Result.success(emptyList())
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

            val selectionClauses = mutableListOf<String>()
            val selectionArgs = mutableListOf<String>()
            if (fromTimeMs != null) {
                selectionClauses += "${Telephony.Sms.DATE} >= ?"
                selectionArgs += fromTimeMs.toString()
            }
            if (toTimeMs != null) {
                selectionClauses += "${Telephony.Sms.DATE} <= ?"
                selectionArgs += toTimeMs.toString()
            }
            val selection = selectionClauses.takeIf { it.isNotEmpty() }?.joinToString(" AND ")
            val args = selectionArgs.takeIf { it.isNotEmpty() }?.toTypedArray()

            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                selection,
                args,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)

                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    if (limit != null && results.size >= limit) break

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
                    if (results.size == 1 || results.size % PROGRESS_INTERVAL == 0) {
                        onProgress?.invoke(results.size)
                    }
                }
            }
            if (results.isNotEmpty() && results.size % PROGRESS_INTERVAL != 0) {
                onProgress?.invoke(results.size)
            }
            results
        }
    }

    private fun stableId(seed: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
}
