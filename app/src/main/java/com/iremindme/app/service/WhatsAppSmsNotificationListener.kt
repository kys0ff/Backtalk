package com.iremindme.app.service

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.dao.CommandRouteDao
import com.iremindme.app.data.local.dao.MessageRuleDao
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import com.iremindme.app.domain.messages.MessageCommandParser
import com.iremindme.app.domain.messages.MessageRuleEngine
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
    private val appPreferences: AppPreferences? by lazy {
        runCatching { getKoin().getOrNull<AppPreferences>() }.getOrNull()
    }
    private val messageRuleDao: MessageRuleDao? by lazy {
        runCatching { getKoin().getOrNull<MessageRuleDao>() }.getOrNull()
    }
    private val commandRouteDao: CommandRouteDao? by lazy {
        runCatching { getKoin().getOrNull<CommandRouteDao>() }.getOrNull()
    }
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

        // Touch preferences reference safely; opt-in per-source capture flags are not yet defined on AppPreferences.
        appPreferences

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val fallbackTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackTitle.ifBlank { "Unknown" }

        val extractedMessages = extractMessagingStyleEntries(
            extras = extras,
            fallbackSender = fallbackTitle.ifBlank { conversationTitle },
            fallbackTimestamp = sbn.postTime
        )

        val entriesToInsert = if (extractedMessages.isNotEmpty()) {
            extractedMessages
        } else {
            val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))
                ?.toString()?.trim().orEmpty()
            if (text.isBlank()) return
            listOf(ExtractedMessage(sender = fallbackTitle.ifBlank { conversationTitle }, body = text, timestamp = sbn.postTime))
        }

        val baseEntities = entriesToInsert.map { entry ->
            val bucket = entry.timestamp / 30_000L
            val id = sha256Short("$source|$conversationTitle|${entry.sender}|${entry.body}|$bucket")
            CapturedMessageEntity(
                id = id,
                source = source,
                sender = entry.sender,
                conversationTitle = conversationTitle,
                body = entry.body,
                receivedAt = entry.timestamp,
                rawPackage = pkg
            )
        }

        scope.launch {
            val enabledRules = runCatching {
                messageRuleDao?.getEnabledSync().orEmpty()
            }.getOrDefault(emptyList())

            val enabledRoutes = runCatching {
                commandRouteDao?.getEnabledSync().orEmpty()
            }.getOrDefault(emptyList())

            val route = if (enabledRoutes.isNotEmpty()) {
                MessageCommandParser.resolveRoute(
                    source = source,
                    conversationTitle = conversationTitle,
                    routes = enabledRoutes
                )
            } else {
                null
            }

            val enrichedEntities = baseEntities.map { entity ->
                val ruleMatch = if (enabledRules.isNotEmpty()) {
                    MessageRuleEngine.evaluate(
                        source = entity.source,
                        sender = entity.sender,
                        conversationTitle = entity.conversationTitle,
                        body = entity.body,
                        rules = enabledRules
                    )
                } else {
                    null
                }

                val commandTier = if (route != null) {
                    MessageCommandParser.parse(entity.body)?.tier?.storageValue
                } else {
                    null
                }

                entity.copy(
                    matchedRuleId = ruleMatch?.rule?.id,
                    matchReason = ruleMatch?.reason,
                    commandTier = commandTier
                )
            }

            runCatching {
                capturedMessageDao.insertAll(enrichedEntities)
            }
        }
    }

    private data class ExtractedMessage(
        val sender: String,
        val body: String,
        val timestamp: Long
    )

    @Suppress("DEPRECATION")
    private fun extractMessagingStyleEntries(
        extras: android.os.Bundle,
        fallbackSender: String,
        fallbackTimestamp: Long
    ): List<ExtractedMessage> {
        val rawMessages = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        return rawMessages.mapNotNull { item ->
            val bundle = item as? android.os.Bundle ?: return@mapNotNull null
            val body = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (body.isBlank()) return@mapNotNull null
            val sender = bundle.getCharSequence("sender")?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: fallbackSender
            val time = bundle.getLong("time", fallbackTimestamp).takeIf { it > 0L } ?: fallbackTimestamp
            ExtractedMessage(sender = sender, body = body, timestamp = time)
        }
    }

    private fun sha256Short(seed: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
}
