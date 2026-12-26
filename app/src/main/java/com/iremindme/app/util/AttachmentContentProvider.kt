package com.iremindme.app.util

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import android.webkit.MimeTypeMap
import com.iremindme.app.data.local.attachments.AttachmentFileStore
import java.io.File
import java.io.FileNotFoundException
import java.net.URLConnection
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class AttachmentContentProvider : ContentProvider() {
    private val fileStore by lazy { AttachmentFileStore(requireNotNull(context)) }
    private val callbackThread by lazy {
        HandlerThread("AttachmentContentProvider").apply { start() }
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? =
        resolveFile(uri)?.let { file ->
            val extension = MimeTypeMap.getFileExtensionFromUrl(file.name)
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                ?: URLConnection.guessContentTypeFromName(file.name)
        }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Attachments are read-only.")
        val file = resolveFile(uri) ?: throw FileNotFoundException("The attachment is unavailable.")
        if (!fileStore.isEncrypted(file)) {
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return openRandomAccessEncryptedFile(file)
        }

        val cacheDirectory = File(requireNotNull(context).cacheDir, LEGACY_CACHE_DIRECTORY).apply { mkdirs() }
        clearExpiredLegacyCopies(cacheDirectory)
        val temporaryFile = File(cacheDirectory, "${uri.lastPathSegment}.cache")
        if (temporaryFile.exists() && !temporaryFile.delete()) {
            throw FileNotFoundException("Unable to replace a temporary attachment access copy.")
        }
        fileStore.decryptToFile(file, temporaryFile)
        return ParcelFileDescriptor.open(temporaryFile, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    private fun openRandomAccessEncryptedFile(file: File): ParcelFileDescriptor {
        val reader = try {
            fileStore.openReader(file)
        } catch (exception: Exception) {
            throw FileNotFoundException("Unable to open the encrypted attachment.").apply {
                initCause(exception)
            }
        }
        val callback = object : ProxyFileDescriptorCallback() {
            override fun onGetSize(): Long = reader.plaintextSize

            override fun onRead(offset: Long, size: Int, data: ByteArray): Int =
                try {
                    reader.read(offset, size, data)
                } catch (exception: Exception) {
                    throw ErrnoException("read", OsConstants.EIO).apply { initCause(exception) }
                }

            override fun onRelease() {
                reader.close()
            }
        }

        return try {
            requireNotNull(context).getSystemService(StorageManager::class.java)
                .openProxyFileDescriptor(
                    ParcelFileDescriptor.MODE_READ_ONLY,
                    callback,
                    Handler(callbackThread.looper)
                )
        } catch (exception: Exception) {
            reader.close()
            throw FileNotFoundException("Unable to provide the encrypted attachment.").apply {
                initCause(exception)
            }
        }
    }

    private fun resolveFile(uri: Uri): File? {
        val token = uri.lastPathSegment ?: return null
        val cached = AttachmentContentUris.cachedFile(token)
        if (cached?.isFile == true && isManagedFile(requireNotNull(context), cached)) return cached

        val appContext = requireNotNull(context)
        return managedRoots(appContext)
            .asSequence()
            .filter { it.exists() }
            .flatMap { root -> root.walkTopDown().filter(File::isFile) }
            .firstOrNull { file ->
                isManagedFile(appContext, file) && AttachmentContentUris.pathToken(file) == token
            }
            ?.also { AttachmentContentUris.cacheFile(token, it) }
    }

    private fun clearExpiredLegacyCopies(directory: File) {
        val cutoff = System.currentTimeMillis() - LEGACY_CACHE_TTL_MILLIS
        directory.listFiles().orEmpty().filter { it.isFile && it.lastModified() < cutoff }.forEach { file ->
            if (!file.delete()) throw FileNotFoundException("Unable to clear an expired attachment access copy.")
        }
    }

    private fun managedRoots(context: Context): List<File> =
        listOf("attachments", "media", "voice").map { File(context.filesDir, it) } +
            File(context.cacheDir, "thumbnails")

    private fun isManagedFile(context: Context, file: File): Boolean {
        val canonicalPath = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return managedRoots(context).any { root ->
            val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return@any false
            canonicalPath.startsWith(rootPath.trimEnd(File.separatorChar) + File.separatorChar)
        }
    }

    private companion object {
        const val LEGACY_CACHE_DIRECTORY = "attachment_compat"
        const val LEGACY_CACHE_TTL_MILLIS = 24 * 60 * 60 * 1000L
    }
}

object AttachmentContentUris {
    private val fileCache = ConcurrentHashMap<String, File>()

    fun forPath(context: Context, path: String): Uri {
        val parsed = Uri.parse(path)
        if (parsed.scheme in setOf("content", "http", "https")) return parsed
        val file = when (parsed.scheme) {
            "file" -> parsed.path?.let(::File)
            else -> File(path)
        } ?: throw FileNotFoundException("The attachment path is invalid.")
        return forFile(context, file)
    }

    fun forFile(context: Context, file: File): Uri {
        if (!file.isFile) throw FileNotFoundException("The attachment file is unavailable.")
        val appContext = context.applicationContext
        if (!isManagedFile(appContext, file)) {
            return androidx.core.content.FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.provider",
                file
            )
        }

        val canonicalFile = file.canonicalFile
        val token = pathToken(canonicalFile)
        cacheFile(token, canonicalFile)
        return Uri.Builder()
            .scheme("content")
            .authority("${appContext.packageName}.attachments")
            .appendPath("file")
            .appendPath(token)
            .build()
    }

    internal fun pathToken(file: File): String =
        MessageDigest.getInstance("SHA-256")
            .digest(file.canonicalPath.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

    internal fun cachedFile(token: String): File? = fileCache[token]

    internal fun cacheFile(token: String, file: File) {
        fileCache[token] = file
    }

    private fun isManagedFile(context: Context, file: File): Boolean {
        val canonicalPath = file.canonicalPath
        val roots = listOf("attachments", "media", "voice").map { File(context.filesDir, it) } +
            File(context.cacheDir, "thumbnails")
        return roots.any { root ->
            val rootPath = root.canonicalPath
            canonicalPath.startsWith(rootPath.trimEnd(File.separatorChar) + File.separatorChar)
        }
    }
}
