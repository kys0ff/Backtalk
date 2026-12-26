package com.iremindme.app.util

import android.content.ClipboardManager
import android.content.Context
import java.security.MessageDigest

data class ClipboardSnippet(
    val text: String,
    val isUrl: Boolean,
    val hash: String
)

object ClipboardPreviewHelper {

    fun readCandidate(context: Context, dismissedHashes: Set<String>): ClipboardSnippet? {
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return null
            if (!clipboard.hasPrimaryClip()) return null
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount <= 0) return null
            val raw = clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
            if (raw.length < 10 || raw.length > 2000) return null
            val hash = sha256Short(raw)
            if (hash in dismissedHashes) return null
            val url = raw.getFirstLinkOrNull()
            ClipboardSnippet(
                text = raw,
                isUrl = url != null,
                hash = hash
            )
        }.getOrNull()
    }

    private fun sha256Short(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
}
