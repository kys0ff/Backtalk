package com.iremindme.app.util

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.data.local.attachments.AttachmentFileStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generates and caches preview thumbnails for PDF (page 1 via [PdfRenderer]) and
 * video attachments (keyframe via [MediaMetadataRetriever]) inside `cacheDir/thumbnails`.
 */
object AttachmentThumbnailGenerator {

    private const val THUMB_DIR = "thumbnails"
    private const val MAX_DIM_PX = 480

    suspend fun getOrCreateThumbnail(
        context: Context,
        attachment: AttachmentModel
    ): File? = withContext(Dispatchers.IO) {
        if (attachment.kind != AttachmentKind.PDF && attachment.kind != AttachmentKind.VIDEO) {
            return@withContext null
        }
        val source = File(attachment.localPath)
        if (!source.exists()) return@withContext null
        val sourceUri = runCatching {
            AttachmentContentUris.forPath(context, attachment.localPath)
        }.getOrNull() ?: return@withContext null

        val dir = File(context.cacheDir, THUMB_DIR).apply { mkdirs() }
        val key = attachment.sha256?.takeIf { it.isNotBlank() } ?: attachment.id
        val outFile = File(dir, "$key.png")
        val fileStore = AttachmentFileStore(context)
        if (outFile.exists() && outFile.length() > 0L) {
            if (!fileStore.isEncrypted(outFile)) fileStore.migrateInPlace(outFile)
            return@withContext outFile
        }

        val bitmap = runCatching {
            when (attachment.kind) {
                AttachmentKind.PDF -> renderPdfFirstPage(context, sourceUri)
                AttachmentKind.VIDEO -> extractVideoFrame(context, sourceUri)
                else -> null
            }
        }.getOrNull() ?: return@withContext null

        val staging = File(dir, ".$key.${UUID.randomUUID()}.thumbnail.part")
        try {
            FileOutputStream(staging).use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 90, output)) {
                    throw IOException("Unable to create the attachment thumbnail.")
                }
            }
            fileStore.encryptFile(staging, outFile)
            outFile
        } finally {
            bitmap.recycle()
            if (staging.exists() && !staging.delete()) {
                throw IOException("Unable to remove a temporary attachment thumbnail.")
            }
        }
    }

    private fun renderPdfFirstPage(context: Context, uri: Uri): Bitmap? {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (renderer.pageCount <= 0) return null
                renderer.openPage(0).use { page ->
                    val scale = minOf(
                        MAX_DIM_PX.toFloat() / page.width.coerceAtLeast(1),
                        MAX_DIM_PX.toFloat() / page.height.coerceAtLeast(1),
                        2f
                    )
                    val w = (page.width * scale).toInt().coerceAtLeast(1)
                    val h = (page.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bmp
                }
            }
        }
    }

    private fun extractVideoFrame(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
