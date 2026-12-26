package com.iremindme.app.domain.use_case

import android.net.Uri
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ItemTagDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.ReviewEventDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.dao.TagDao
import com.iremindme.app.domain.model.VaultBackupData
import com.iremindme.app.domain.repository.BackupRepository
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.util.VaultCrypto
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Exports all vault Room tables, attachment files, and exportable preferences
 * into an encrypted (IRMB AES-256-GCM) or plain ZIP backup archive.
 */
class ExportBackup(
    private val spaceDao: SpaceDao,
    private val informationItemDao: InformationItemDao,
    private val tagDao: TagDao,
    private val itemTagDao: ItemTagDao,
    private val reminderPolicyDao: ReminderPolicyDao,
    private val reviewEventDao: ReviewEventDao,
    private val capturedMessageDao: CapturedMessageDao,
    private val preferences: AppPreferences,
    private val backupRepository: BackupRepository,
    private val attachmentStorageRepository: AttachmentStorageRepository
) {
    suspend operator fun invoke(uri: Uri, password: String?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val spaces = spaceDao.getAllSpacesSync()
            val itemsWithDetails = informationItemDao.observeAllItemsWithDetails().first()
            val items = itemsWithDetails.map { it.item }
            val noteContents = itemsWithDetails.mapNotNull { it.noteContent }
            val attachments = itemsWithDetails.flatMap { it.attachments }
            val tags = tagDao.getAllTagsSync()
            val itemTags = items.flatMap { itemTagDao.getItemTagsForItemSync(it.id) }
            val reminderPolicies = reminderPolicyDao.getAllPoliciesSync()
            val reviewEvents = reviewEventDao.getAllEventsSync()
            val capturedMessages = capturedMessageDao.getAllSync()
            val prefsMap = preferences.getExportablePreferences()

            val backupData = VaultBackupData(
                spaces = spaces,
                items = items,
                noteContents = noteContents,
                attachments = attachments,
                tags = tags,
                itemTags = itemTags,
                reminderPolicies = reminderPolicies,
                reviewEvents = reviewEvents,
                capturedMessages = capturedMessages,
                preferences = prefsMap
            )
            val json = Json.encodeToString(backupData)

            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry("backup.json"))
                zos.write(json.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                val writtenEntries = mutableSetOf<String>()
                attachments.forEach { attachment ->
                    val path = attachment.localPath
                    if (path.isNotBlank()) {
                        val file = File(path)
                        if (file.exists() && writtenEntries.add(file.name)) {
                            zos.putNextEntry(ZipEntry("media/${file.name}"))
                            attachmentStorageRepository.copyDecryptedAttachmentTo(path, zos)
                            zos.closeEntry()
                        }
                    }
                }
            }

            val zipBytes = out.toByteArray()
            val finalContent = if (!password.isNullOrBlank()) {
                VaultCrypto.encrypt(zipBytes, password.toCharArray())
            } else {
                zipBytes
            }

            backupRepository.writeBackup(uri, finalContent).getOrThrow()
        }
    }
}
