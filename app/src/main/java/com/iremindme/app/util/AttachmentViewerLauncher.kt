package com.iremindme.app.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.iremindme.app.domain.model.AttachmentModel
import java.io.File
import java.net.URLConnection

object AttachmentViewerLauncher {

    fun openAttachment(context: Context, attachment: AttachmentModel): Result<Unit> {
        val file = File(attachment.localPath)
        if (!file.exists()) {
            return Result.failure(IllegalStateException("Attachment file no longer exists"))
        }
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
            val mimeType = attachment.mimeType?.takeIf { it.isNotBlank() }
                ?: URLConnection.guessContentTypeFromName(file.name)
                ?: "*/*"

            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(viewIntent)
        }.recoverCatching { throwable ->
            if (throwable is ActivityNotFoundException) {
                throw IllegalStateException("No installed app can open this file type", throwable)
            }
            throw throwable
        }
    }
}
