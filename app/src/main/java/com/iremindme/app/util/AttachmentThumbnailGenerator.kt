package com.iremindme.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import java.io.File
import java.io.FileOutputStream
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

        val dir = File(context.cacheDir, THUMB_DIR).apply { mkdirs() }
        val key = attachment.sha256?.takeIf { it.isNotBlank() } ?: attachment.id
        val outFile = File(dir, "$key.png")
        if (outFile.exists() && outFile.length() > 0L) return@withContext outFile

        val bitmap = runCatching {
            when (attachment.kind) {
                AttachmentKind.PDF -> renderPdfFirstPage(source)
                AttachmentKind.VIDEO -> extractVideoFrame(source)
                else -> null
            }
        }.getOrNull() ?: return@withContext null

        return@withContext runCatching {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, fos)
            }
            bitmap.recycle()
            outFile
        }.getOrNull()
    }

    private fun renderPdfFirstPage(file: File): Bitmap? {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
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

    private fun extractVideoFrame(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
