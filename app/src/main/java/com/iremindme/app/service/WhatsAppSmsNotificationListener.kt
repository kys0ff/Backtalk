package com.iremindme.app.service

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.util.ExternalShareLauncher
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Consent-based NotificationListenerService capturing ONLY allowlisted messaging notifications
 * (WhatsApp, WhatsApp Business, and default SMS app) when the user explicitly enables
 * Notification Access in Android Settings.
 */
class WhatsAppSmsNotificationListener : NotificationListenerService(), KoinComponent {

    private val capturedMessageDao: CapturedMessageDao by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        val defaultSmsPkg = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()

        val source = when (pkg) {
            ExternalShareLauncher.PACKAGE_WHATSAPP -> CapturedMessageSource.WHATSAPP
            ExternalShareLauncher.PACKAGE_WHATSAPP_BUSINESS -> CapturedMessageSource.WHATSAPP_BUSINESS
            defaultSmsPkg -> CapturedMessageSource.SMS
            else -> return
        }

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: title.ifBlank { "Unknown" }
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()?.trim().orEmpty()

        if (text.isBlank()) return

        val timestamp = sbn.postTime
        val bucket = timestamp / 30_000L
        val id = sha256Short("$source|$conversationTitle|$title|$text|$bucket")

        scope.launch {
            runCatching {
                capturedMessageDao.insert(
                    CapturedMessageEntity(
                        id = id,
                        source = source,
                        sender = title.ifBlank { conversationTitle },
                        conversationTitle = conversationTitle,
                        body = text,
                        receivedAt = timestamp,
                        rawPackage = pkg
                    )
                )
            }
        }
    }

    private fun sha256Short(seed: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
}
