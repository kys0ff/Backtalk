package com.iremindme.app.util

import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CapturedMessageSource
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Parses standard Android & iOS WhatsApp "Export Chat" (.txt) transcripts into
 * [CapturedMessageEntity] entries suitable for timeline viewing and reminders.
 */
object WhatsAppChatExportParser {

    // Android format: 24/12/2026, 10:30 am - Alice: Hello world
    private val ANDROID_LINE = Regex(
        """^(\d{1,2}/\d{1,2}/\d{2,4}),\s+(\d{1,2}:\d{2}(?:\s*[apAP][mM])?)\s*-\s*([^:]+):\s*(.*)$"""
    )

    // iOS format: [24/12/26, 10:30:15 AM] Alice: Hello world
    private val IOS_LINE = Regex(
        """^\[(\d{1,2}/\d{1,2}/\d{2,4}),\s+(\d{1,2}:\d{2}(?::\d{2})?(?:\s*[apAP][mM])?)]\s*([^:]+):\s*(.*)$"""
    )

    private val DATE_FORMATS = listOf(
        "dd/MM/yyyy HH:mm:ss",
        "dd/MM/yyyy HH:mm",
        "dd/MM/yyyy h:mm a",
        "dd/MM/yyyy h:mm:ss a",
        "dd/MM/yy HH:mm:ss",
        "dd/MM/yy HH:mm",
        "dd/MM/yy h:mm a",
        "dd/MM/yy h:mm:ss a",
        "MM/dd/yy h:mm a",
        "MM/dd/yyyy h:mm a"
    )

    fun parse(
        transcript: String,
        conversationTitle: String,
        mySenderName: String? = null,
        fallbackBaseTime: Long = System.currentTimeMillis()
    ): List<CapturedMessageEntity> {
        val cleanTitle = conversationTitle.ifBlank { "Imported WhatsApp Chat" }
        val results = mutableListOf<CapturedMessageEntity>()
        val normalizedLines = transcript.replace("\r\n", "\n").replace("\r", "\n").split("\n")

        var currentSender: String? = null
        var currentTime: Long = fallbackBaseTime
        var currentBody = StringBuilder()

        fun flush() {
            val sender = currentSender ?: return
            val body = currentBody.toString().trim()
            if (body.isEmpty()) return
            val id = stableId("$cleanTitle|$sender|$currentTime|$body")
            results += CapturedMessageEntity(
                id = id,
                source = CapturedMessageSource.IMPORTED_WHATSAPP,
                sender = sender,
                conversationTitle = cleanTitle,
                body = body,
                receivedAt = currentTime,
                isFromMe = !mySenderName.isNullOrBlank() && sender.equals(mySenderName, ignoreCase = true)
            )
            currentSender = null
            currentBody = StringBuilder()
        }

        for ((index, rawLine) in normalizedLines.withIndex()) {
            val line = rawLine.trimStart('\uFEFF', '\u200E')
            val match = ANDROID_LINE.matchEntire(line) ?: IOS_LINE.matchEntire(line)
            if (match != null) {
                flush()
                val datePart = match.groupValues[1].trim()
                val timePart = match.groupValues[2].replace('\u202F', ' ').trim()
                currentSender = match.groupValues[3].trim()
                currentBody.append(match.groupValues[4])
                currentTime = parseTimestamp("$datePart $timePart")
                    ?: (fallbackBaseTime + index * 1000L)
            } else if (currentSender != null) {
                if (currentBody.isNotEmpty()) currentBody.append('\n')
                currentBody.append(line)
            }
        }
        flush()
        return results
    }

    private fun parseTimestamp(combined: String): Long? {
        for (pattern in DATE_FORMATS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(combined)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun stableId(seed: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
}
