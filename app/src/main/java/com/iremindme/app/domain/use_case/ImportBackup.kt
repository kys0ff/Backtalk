package com.iremindme.app.domain.use_case

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.iremindme.app.R
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.AttachmentDao
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ItemTagDao
import com.iremindme.app.data.local.dao.NoteContentDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.ReviewEventDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.dao.TagDao
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.BackupData
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.VaultBackupData
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.util.CryptoUtils
import com.iremindme.app.util.VaultCrypto
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val TAG = "ImportBackup"

/**
 * Restores vault backups ([VaultBackupData] v4+) and legacy v1–v3 message backups
 * (converted safely into `information_items` under `inbox`).
 */
class ImportBackup(
    private val context: Context,
    private val database: MessagesDatabase,
    private val spaceDao: SpaceDao,
    private val informationItemDao: InformationItemDao,
    private val noteContentDao: NoteContentDao,
    private val attachmentDao: AttachmentDao,
    private val tagDao: TagDao,
    private val itemTagDao: ItemTagDao,
    private val reminderPolicyDao: ReminderPolicyDao,
    private val reviewEventDao: ReviewEventDao,
    private val capturedMessageDao: CapturedMessageDao,
    private val preferences: AppPreferences,
    private val backupRepository: BackupRepository,
    private val attachmentStorageRepository: AttachmentStorageRepository
) {
    private val backupJson = Json { ignoreUnknownKeys = true }

    sealed class ImportResult {
        data object Success : ImportResult()
        data object SuccessWithWarning : ImportResult()
    }

    suspend operator fun invoke(
        uri: Uri,
        password: String?,
        clearExisting: Boolean
    ): Result<ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = backupRepository.readBackupBytes(uri).getOrThrow()
            var isOldFormat = false

            val (json, mediaMap) = if (isZip(bytes) || !isJson(bytes.decodeToString())) {
                if (isZip(bytes)) {
                    extractZip(bytes)
                } else {
                    if (password.isNullOrBlank()) {
                        throw IllegalArgumentException(context.getString(R.string.backup_error_password_required))
                    }

                    val decryptedBytes = if (VaultCrypto.isVersionedEncrypted(bytes)) {
                        VaultCrypto.decrypt(bytes, password.toCharArray())
                    } else {
                        try {
                            CryptoUtils.decrypt(bytes, password.toCharArray())
                        } catch (e: Exception) {
                            Log.v(TAG, "Not a binary encrypted backup, trying the legacy format", e)
                            null
                        }
                    }

                    if (decryptedBytes != null && isZip(decryptedBytes)) {
                        extractZip(decryptedBytes)
                    } else {
                        val content = bytes.decodeToString().trim()
                        val decryptedJson = CryptoUtils.decrypt(content, password.toCharArray())
                        isOldFormat = true
                        decryptedJson to emptyMap()
                    }
                }
            } else {
                isOldFormat = true
                bytes.decodeToString() to emptyMap()
            }

            val rootObject = backupJson.parseToJsonElement(json).jsonObject
            val version = rootObject["version"]?.jsonPrimitive?.intOrNull ?: 0
            val isVaultFormat = version >= VaultBackupData.CURRENT_VERSION || rootObject.containsKey("items")

            if (isVaultFormat) {
                val backupData = backupJson.decodeFromString<VaultBackupData>(json)
                preferences.importPreferences(backupData.preferences)

                val restoredAttachments = backupData.attachments.map { attachment ->
                    val fileName = File(attachment.localPath).name
                    val mediaBytes = mediaMap[fileName]
                    if (mediaBytes != null) {
                        val securedPath = attachmentStorageRepository.storeBackupAttachment(
                            fileName = fileName,
                            kind = attachment.kind,
                            content = ByteArrayInputStream(mediaBytes)
                        )
                        attachment.copy(localPath = securedPath)
                    } else {
                        attachment
                    }
                }

                database.withTransaction {
                    if (clearExisting) {
                        database.clearAllTables()
                    }
                    if (backupData.spaces.isNotEmpty()) {
                        spaceDao.upsertSpaces(backupData.spaces)
                    } else {
                        MessagesDatabase.seedDefaultSpaces(database.openHelper.writableDatabase)
                    }
                    if (backupData.items.isNotEmpty()) {
                        informationItemDao.upsertItems(backupData.items)
                    }
                    if (backupData.noteContents.isNotEmpty()) {
                        noteContentDao.upsertNoteContents(backupData.noteContents)
                    }
                    if (restoredAttachments.isNotEmpty()) {
                        attachmentDao.upsertAttachments(restoredAttachments)
                    }
                    if (backupData.tags.isNotEmpty()) {
                        tagDao.insertTagsIgnore(backupData.tags)
                    }
                    if (backupData.itemTags.isNotEmpty()) {
                        itemTagDao.insertItemTags(backupData.itemTags)
                    }
                    if (backupData.reminderPolicies.isNotEmpty()) {
                        reminderPolicyDao.upsertPolicies(backupData.reminderPolicies)
                    }
                    if (backupData.reviewEvents.isNotEmpty()) {
                        reviewEventDao.insertEvents(backupData.reviewEvents)
                    }
                    if (backupData.capturedMessages.isNotEmpty()) {
                        capturedMessageDao.insertAll(backupData.capturedMessages)
                    }
                }

                if (isOldFormat) ImportResult.SuccessWithWarning else ImportResult.Success
            } else {
                // Legacy v1-v3 message backup -> convert into vault information_items under inbox
                val backupData = backupJson.decodeFromString<BackupData>(json)
                preferences.importPreferences(backupData.preferences)

                val convertedItems = mutableListOf<InformationItemEntity>()
                val convertedAttachments = mutableListOf<AttachmentEntity>()

                backupData.messages.forEach { message ->
                    val itemId = "legacy_${message.id.value}"
                    val hasVoice = !message.voicePath.isNullOrBlank()
                    val itemType = when {
                        hasVoice -> ItemType.VOICE
                        !message.mediaPath.isNullOrBlank() || !message.mediaPaths.isNullOrEmpty() -> ItemType.IMAGE
                        else -> ItemType.TEXT
                    }
                    convertedItems += InformationItemEntity(
                        id = itemId,
                        spaceId = "inbox",
                        legacyMessageId = message.id.value,
                        itemType = itemType,
                        previewText = message.text.take(240),
                        priority = ItemPriority.NORMAL,
                        status = ItemStatus.ACTIVE,
                        isPinned = message.isPinned,
                        createdAt = message.timestamp,
                        updatedAt = message.timestamp
                    )

                    message.voicePath?.takeIf { it.isNotBlank() }?.let { oldPath ->
                        val fileName = File(oldPath).name
                        val resolvedPath = mediaMap[fileName]?.let { bytesForFile ->
                            attachmentStorageRepository.storeBackupAttachment(
                                fileName = fileName,
                                kind = AttachmentKind.VOICE,
                                content = ByteArrayInputStream(bytesForFile)
                            )
                        } ?: oldPath
                        convertedAttachments += AttachmentEntity(
                            id = "${itemId}_voice",
                            itemId = itemId,
                            kind = AttachmentKind.VOICE,
                            localPath = resolvedPath,
                            durationMs = message.voiceDuration,
                            createdAt = message.timestamp
                        )
                    }

                    val imagePaths = buildList {
                        message.mediaPath?.takeIf { it.isNotBlank() }?.let(::add)
                        message.mediaPaths?.filter { it.isNotBlank() }?.let(::addAll)
                    }
                    imagePaths.forEachIndexed { idx, oldPath ->
                        val fileName = File(oldPath).name
                        val resolvedPath = mediaMap[fileName]?.let { bytesForFile ->
                            attachmentStorageRepository.storeBackupAttachment(
                                fileName = fileName,
                                kind = AttachmentKind.IMAGE,
                                content = ByteArrayInputStream(bytesForFile)
                            )
                        } ?: oldPath
                        convertedAttachments += AttachmentEntity(
                            id = "${itemId}_media_$idx",
                            itemId = itemId,
                            kind = AttachmentKind.IMAGE,
                            localPath = resolvedPath,
                            mimeType = message.mediaType,
                            sortOrder = idx,
                            createdAt = message.timestamp
                        )
                    }
                }

                database.withTransaction {
                    if (clearExisting) {
                        database.clearAllTables()
                    }
                    MessagesDatabase.seedDefaultSpaces(database.openHelper.writableDatabase)
                    if (convertedItems.isNotEmpty()) {
                        informationItemDao.upsertItems(convertedItems)
                    }
                    if (convertedAttachments.isNotEmpty()) {
                        attachmentDao.upsertAttachments(convertedAttachments)
                    }
                }

                ImportResult.SuccessWithWarning
            }
        }
    }

    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0].toInt() == 0x50 && bytes[1].toInt() == 0x4B

    private fun isJson(content: String): Boolean =
        content.trim().startsWith("{") && content.trim().endsWith("}")

    private fun extractZip(zipBytes: ByteArray): Pair<String, Map<String, ByteArray>> {
        var json = ""
        val mediaMap = mutableMapOf<String, ByteArray>()

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when {
                    entry.name == "backup.json" -> json = zis.readBytes().decodeToString()
                    entry.name.startsWith("media/") -> {
                        val fileName = entry.name.removePrefix("media/")
                        if (fileName.isNotEmpty()) {
                            mediaMap[fileName] = zis.readBytes()
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (json.isEmpty()) {
            throw IllegalArgumentException(context.getString(R.string.backup_error_invalid_missing_json))
        }
        return json to mediaMap
    }
}
