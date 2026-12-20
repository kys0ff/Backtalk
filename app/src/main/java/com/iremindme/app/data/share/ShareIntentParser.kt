package com.iremindme.app.data.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.IntentCompat
import com.iremindme.app.domain.model.PendingSharePayload
import com.iremindme.app.domain.model.SharedContentKind
import com.iremindme.app.domain.model.SharedUriItem
import com.iremindme.app.util.getFirstLinkOrNull
import java.io.File
import java.net.URLConnection
import java.util.Locale

class ShareIntentParser(private val context: Context) {

    fun parse(intent: Intent?): PendingSharePayload? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) {
            return null
        }

        val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra(Intent.EXTRA_TITLE)?.takeIf { it.isNotBlank() }

        var text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
        val extractedUris = extractUris(intent, action)

        if (text == null && extractedUris.isEmpty()) {
            val clipData = intent.clipData
            if (clipData != null) {
                val clipTexts = mutableListOf<String>()
                for (i in 0 until clipData.itemCount) {
                    val item = clipData.getItemAt(i)
                    item.text?.toString()?.takeIf { it.isNotBlank() }?.let { clipTexts += it }
                }
                if (clipTexts.isNotEmpty()) {
                    text = clipTexts.joinToString("\n")
                }
            }
        }

        if (text.isNullOrBlank() && extractedUris.isEmpty()) {
            return null
        }

        val uriItems = extractedUris.map { uri ->
            val displayName = resolveDisplayName(uri)
            val mime = resolveMimeType(uri, displayName, intent.type)
            SharedUriItem(
                uri = uri,
                mimeType = mime,
                displayName = displayName,
                kind = classifyMimeOrName(mime, displayName)
            )
        }

        val extractedUrl = text?.getFirstLinkOrNull()
        val topKind = when {
            uriItems.isEmpty() -> {
                if (extractedUrl != null) SharedContentKind.LINK else SharedContentKind.TEXT
            }
            else -> {
                val distinctKinds = uriItems.map { it.kind }.distinct()
                if (distinctKinds.size == 1) distinctKinds.first() else SharedContentKind.MIXED
            }
        }

        return PendingSharePayload(
            kind = topKind,
            title = title,
            text = text,
            extractedUrl = extractedUrl,
            uris = uriItems,
            rawMimeType = intent.type
        )
    }

    private fun extractUris(intent: Intent, action: String): List<Uri> {
        val result = linkedSetOf<Uri>()
        when (action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let { result += it }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let { result.addAll(it) }
            }
        }
        if (result.isEmpty()) {
            val clipData = intent.clipData
            if (clipData != null) {
                for (i in 0 until clipData.itemCount) {
                    clipData.getItemAt(i).uri?.let { result += it }
                }
            }
        }
        return result.toList()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") {
            return uri.path?.let(::File)?.name
        }
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    private fun resolveMimeType(
        uri: Uri,
        displayName: String?,
        fallbackIntentType: String?
    ): String? {
        val resolverType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolverType.isNullOrBlank() && resolverType != "*/*") {
            return resolverType
        }
        val ext = displayName?.substringAfterLast('.', "")
            ?.takeIf { it.isNotBlank() && it != displayName }
            ?.lowercase(Locale.ROOT)
            ?: MimeTypeMap.getFileExtensionFromUrl(uri.toString())
                ?.takeIf { it.isNotBlank() }
                ?.lowercase(Locale.ROOT)
        if (!ext.isNullOrBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
            URLConnection.guessContentTypeFromName("file.$ext")?.let { return it }
        }
        return fallbackIntentType?.takeIf { it.isNotBlank() && it != "*/*" }
    }

    private fun classifyMimeOrName(mimeType: String?, displayName: String?): SharedContentKind {
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        val ext = displayName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
        return when {
            mime.startsWith("image/") || ext in IMAGE_EXTENSIONS -> SharedContentKind.IMAGE
            mime.startsWith("audio/") || ext in AUDIO_EXTENSIONS -> SharedContentKind.AUDIO
            mime.startsWith("video/") || ext in VIDEO_EXTENSIONS -> SharedContentKind.VIDEO
            mime == "application/pdf" || ext == "pdf" -> SharedContentKind.PDF
            mime.startsWith("text/") ||
                mime in DOCUMENT_MIMES ||
                ext in DOCUMENT_EXTENSIONS -> SharedContentKind.DOCUMENT
            else -> SharedContentKind.FILE
        }
    }

    companion object {
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "svg")
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "ogg", "aac", "flac", "opus")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "webm", "avi", "3gp")
        private val DOCUMENT_EXTENSIONS = setOf(
            "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "md", "csv", "rtf", "json"
        )
        private val DOCUMENT_MIMES = setOf(
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.text",
            "application/rtf",
            "application/json"
        )
    }
}
