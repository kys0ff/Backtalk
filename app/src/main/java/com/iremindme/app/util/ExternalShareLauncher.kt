package com.iremindme.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.iremindme.app.domain.model.AttachmentModel
import java.io.File
import java.net.URLEncoder

enum class ShareTargetResult {
    LAUNCHED,
    APP_NOT_INSTALLED,
    NO_CONTENT,
    FAILED
}

data class SharePayload(
    val title: String? = null,
    val body: String = "",
    val markdownBody: String? = null,
    val attachments: List<AttachmentModel> = emptyList()
) {
    fun toPlainShareText(): String = buildString {
        if (!title.isNullOrBlank()) {
            append(title.trim())
            if (body.isNotBlank()) append("\n\n")
        }
        if (body.isNotBlank()) append(body.trim())
    }.trim()

    fun toMarkdownShareText(): String = buildString {
        if (!title.isNullOrBlank()) {
            append("# ").append(title.trim())
            val md = markdownBody?.takeIf { it.isNotBlank() } ?: body
            if (md.isNotBlank()) append("\n\n")
        }
        val md = markdownBody?.takeIf { it.isNotBlank() } ?: body
        if (md.isNotBlank()) append(md.trim())
    }.trim()
}

object ExternalShareLauncher {

    const val PACKAGE_WHATSAPP = "com.whatsapp"
    const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    fun sanitizePhoneDigits(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        return if (hasLeadingPlus && digits.isNotEmpty()) "+$digits" else digits
    }

    fun buildWhatsAppUrl(phoneDigits: String, text: String): String {
        val digitsOnly = phoneDigits.filter { it.isDigit() }
        val encodedText = URLEncoder.encode(text, Charsets.UTF_8.name()).replace("+", "%20")
        return if (digitsOnly.isNotEmpty()) {
            "https://wa.me/$digitsOnly?text=$encodedText"
        } else {
            "https://wa.me/?text=$encodedText"
        }
    }

    fun buildSmsUri(phoneNumber: String): Uri {
        val sanitized = sanitizePhoneDigits(phoneNumber)
        return if (sanitized.isNotEmpty()) {
            Uri.parse("smsto:${Uri.encode(sanitized)}")
        } else {
            Uri.parse("smsto:")
        }
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        true
    }.getOrDefault(false)

    fun resolveCommonMimeType(mimeTypes: List<String>): String {
        if (mimeTypes.isEmpty()) return "text/plain"
        if (mimeTypes.size == 1) return mimeTypes.first()
        val firstTop = mimeTypes.first().substringBefore('/')
        return if (mimeTypes.all { it.substringBefore('/') == firstTop }) {
            "$firstTop/*"
        } else {
            "*/*"
        }
    }

    fun shareViaAndroidSheet(
        context: Context,
        text: String,
        title: String? = null,
        attachments: List<AttachmentModel> = emptyList(),
        chooserTitle: String = "Share via"
    ): ShareTargetResult {
        val uris = resolveFileUris(context, attachments)
        if (text.isBlank() && uris.isEmpty()) return ShareTargetResult.NO_CONTENT

        val sendIntent = buildSendIntent(
            text = text,
            title = title,
            uris = uris,
            mimeTypes = attachments.mapNotNull { it.mimeType?.takeIf(String::isNotBlank) }
        )

        return runCatching {
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            ShareTargetResult.LAUNCHED
        }.getOrDefault(ShareTargetResult.FAILED)
    }

    fun sendViaSms(
        context: Context,
        phoneNumber: String,
        text: String
    ): ShareTargetResult {
        if (text.isBlank()) return ShareTargetResult.NO_CONTENT
        val smsIntent = Intent(Intent.ACTION_SENDTO, buildSmsUri(phoneNumber)).apply {
            putExtra("sms_body", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (smsIntent.resolveActivity(context.packageManager) == null) {
                return ShareTargetResult.APP_NOT_INSTALLED
            }
            context.startActivity(smsIntent)
            ShareTargetResult.LAUNCHED
        }.getOrDefault(ShareTargetResult.FAILED)
    }

    fun sendViaWhatsApp(
        context: Context,
        phoneNumber: String,
        text: String,
        attachments: List<AttachmentModel> = emptyList(),
        preferBusiness: Boolean = false
    ): ShareTargetResult {
        val uris = resolveFileUris(context, attachments)
        if (text.isBlank() && uris.isEmpty()) return ShareTargetResult.NO_CONTENT

        val targetPackage = when {
            preferBusiness && isPackageInstalled(context, PACKAGE_WHATSAPP_BUSINESS) -> PACKAGE_WHATSAPP_BUSINESS
            isPackageInstalled(context, PACKAGE_WHATSAPP) -> PACKAGE_WHATSAPP
            isPackageInstalled(context, PACKAGE_WHATSAPP_BUSINESS) -> PACKAGE_WHATSAPP_BUSINESS
            else -> null
        }

        val cleanedPhone = sanitizePhoneDigits(phoneNumber)

        // When sending text to a specific phone number (even unsaved), wa.me deep link works directly.
        if (cleanedPhone.isNotEmpty() && uris.isEmpty()) {
            val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(buildWhatsAppUrl(cleanedPhone, text))).apply {
                targetPackage?.let { setPackage(it) }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                context.startActivity(waIntent)
                true
            }.getOrDefault(false)
            if (started) return ShareTargetResult.LAUNCHED
        }

        if (targetPackage == null) return ShareTargetResult.APP_NOT_INSTALLED

        val sendIntent = buildSendIntent(
            text = text,
            title = null,
            uris = uris,
            mimeTypes = attachments.mapNotNull { it.mimeType?.takeIf(String::isNotBlank) }
        ).apply {
            setPackage(targetPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            context.startActivity(sendIntent)
            ShareTargetResult.LAUNCHED
        }.getOrDefault(ShareTargetResult.FAILED)
    }

    private fun resolveFileUris(
        context: Context,
        attachments: List<AttachmentModel>
    ): List<Uri> = attachments.mapNotNull { attachment ->
        val file = File(attachment.localPath)
        if (!file.exists()) return@mapNotNull null
        runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
        }.getOrNull()
    }

    private fun buildSendIntent(
        text: String,
        title: String?,
        uris: List<Uri>,
        mimeTypes: List<String>
    ): Intent {
        return when {
            uris.isEmpty() -> Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
            }

            uris.size == 1 -> Intent(Intent.ACTION_SEND).apply {
                val uri = uris.first()
                type = mimeTypes.firstOrNull() ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
                if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                clipData = ClipData.newRawUri("attachment", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            else -> Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = resolveCommonMimeType(mimeTypes)
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
                if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                val clip = ClipData.newRawUri("attachments", uris.first())
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
