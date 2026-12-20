package com.iremindme.app.data.local.migrations

import android.database.Cursor
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.iremindme.app.data.local.database.MessagesDatabase
import java.util.Locale
import kotlinx.serialization.json.Json

private val migrationJson = Json { ignoreUnknownKeys = true }
private val hashtagRegex = Regex("#(\\w+)")
private val whitespaceRegex = Regex("\\s+")

/**
 * Explicit non-destructive Room migration from version 8 (Backtalk baseline)
 * to version 9 (iRemindMe 11-entity conceptual vault schema).
 *
 * Uses Kotlin cursor iteration and parameterized SQL statements so it runs safely
 * on minSdk = 23 SQLite builds without JSON1 (`json_each`) or SQL regex extensions.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        createV9TablesAndIndexes(db)

        val nowMs = System.currentTimeMillis()
        MessagesDatabase.seedDefaultSpaces(db, nowMs)

        val pendingReplies = mutableListOf<Pair<String, Long>>()

        migrateMessages(db, pendingReplies)
        migrateScheduledMessages(db, pendingReplies)
        resolveReplies(db, pendingReplies)
    }
}

private fun createV9TablesAndIndexes(db: SupportSQLiteDatabase) {
    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `spaces` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT,
            `icon` TEXT,
            `colorToken` TEXT,
            `sortOrder` INTEGER NOT NULL,
            `isDefault` INTEGER NOT NULL,
            `isArchived` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_spaces_sortOrder` ON `spaces` (`sortOrder`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_spaces_isArchived` ON `spaces` (`isArchived`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `information_items` (
            `id` TEXT NOT NULL,
            `spaceId` TEXT NOT NULL,
            `legacyMessageId` INTEGER,
            `itemType` TEXT NOT NULL,
            `title` TEXT,
            `previewText` TEXT NOT NULL,
            `replyToItemId` TEXT,
            `priority` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `isPinned` INTEGER NOT NULL,
            `isFavorite` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            `editedAt` INTEGER,
            `trashedAt` INTEGER,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`spaceId`) REFERENCES `spaces`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
            FOREIGN KEY(`replyToItemId`) REFERENCES `information_items`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL 
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_information_items_spaceId` ON `information_items` (`spaceId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_information_items_replyToItemId` ON `information_items` (`replyToItemId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_information_items_legacyMessageId` ON `information_items` (`legacyMessageId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_information_items_spaceId_status_createdAt` ON `information_items` (`spaceId`, `status`, `createdAt`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_information_items_status_priority` ON `information_items` (`status`, `priority`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_information_items_isPinned` ON `information_items` (`isPinned`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `note_contents` (
            `itemId` TEXT NOT NULL,
            `bodyMarkdown` TEXT NOT NULL,
            `plainText` TEXT NOT NULL,
            `checklistJson` TEXT,
            `wordCount` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`itemId`),
            FOREIGN KEY(`itemId`) REFERENCES `information_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE 
        )
        """.trimIndent()
    )

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `attachments` (
            `id` TEXT NOT NULL,
            `itemId` TEXT NOT NULL,
            `kind` TEXT NOT NULL,
            `localPath` TEXT NOT NULL,
            `mimeType` TEXT,
            `displayName` TEXT,
            `sizeBytes` INTEGER,
            `durationMs` INTEGER,
            `waveformJson` TEXT,
            `sha256` TEXT,
            `sortOrder` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`itemId`) REFERENCES `information_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE 
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_itemId` ON `attachments` (`itemId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_sha256` ON `attachments` (`sha256`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_localPath` ON `attachments` (`localPath`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `tags` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `colorToken` TEXT,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent()
    )
    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `item_tags` (
            `itemId` TEXT NOT NULL,
            `tagId` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`itemId`, `tagId`),
            FOREIGN KEY(`itemId`) REFERENCES `information_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
            FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE 
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tags_itemId` ON `item_tags` (`itemId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tags_tagId` ON `item_tags` (`tagId`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `reminder_policies` (
            `id` TEXT NOT NULL,
            `itemId` TEXT NOT NULL,
            `scheduleType` TEXT NOT NULL,
            `nextTriggerAt` INTEGER,
            `recurrenceRule` TEXT,
            `priority` TEXT NOT NULL,
            `deferralCount` INTEGER NOT NULL,
            `reviewCount` INTEGER NOT NULL,
            `dismissalCount` INTEGER NOT NULL,
            `isDormant` INTEGER NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `lastTriggeredAt` INTEGER,
            `lastReviewedAt` INTEGER,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`itemId`) REFERENCES `information_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE 
        )
        """.trimIndent()
    )
    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_policies_itemId` ON `reminder_policies` (`itemId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminder_policies_isEnabled_nextTriggerAt` ON `reminder_policies` (`isEnabled`, `nextTriggerAt`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminder_policies_isDormant` ON `reminder_policies` (`isDormant`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `review_events` (
            `id` TEXT NOT NULL,
            `itemId` TEXT NOT NULL,
            `policyId` TEXT,
            `action` TEXT NOT NULL,
            `previousPriority` TEXT,
            `newPriority` TEXT,
            `scheduledForAt` INTEGER,
            `occurredAt` INTEGER NOT NULL,
            `note` TEXT,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`itemId`) REFERENCES `information_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
            FOREIGN KEY(`policyId`) REFERENCES `reminder_policies`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL 
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_events_itemId` ON `review_events` (`itemId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_events_policyId` ON `review_events` (`policyId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_events_occurredAt` ON `review_events` (`occurredAt`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `drafts` (
            `id` TEXT NOT NULL,
            `spaceId` TEXT NOT NULL,
            `targetItemId` TEXT,
            `title` TEXT,
            `bodyText` TEXT NOT NULL,
            `attachmentsJson` TEXT,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`spaceId`) REFERENCES `spaces`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
            FOREIGN KEY(`targetItemId`) REFERENCES `information_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE 
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_spaceId` ON `drafts` (`spaceId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_targetItemId` ON `drafts` (`targetItemId`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_updatedAt` ON `drafts` (`updatedAt`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `backup_manifests` (
            `id` TEXT NOT NULL,
            `destinationType` TEXT NOT NULL,
            `formatVersion` INTEGER NOT NULL,
            `encryptionScheme` TEXT NOT NULL,
            `checksumSha256` TEXT NOT NULL,
            `itemCount` INTEGER NOT NULL,
            `attachmentCount` INTEGER NOT NULL,
            `totalBytes` INTEGER NOT NULL,
            `remoteFileId` TEXT,
            `localUri` TEXT,
            `status` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_manifests_createdAt` ON `backup_manifests` (`createdAt`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_manifests_destinationType` ON `backup_manifests` (`destinationType`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_manifests_status` ON `backup_manifests` (`status`)")

    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `sync_state` (
            `provider` TEXT NOT NULL,
            `accountIdentifier` TEXT,
            `lastBackupManifestId` TEXT,
            `lastSyncedAt` INTEGER,
            `status` TEXT NOT NULL,
            `lastError` TEXT,
            `cursorToken` TEXT,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`provider`),
            FOREIGN KEY(`lastBackupManifestId`) REFERENCES `backup_manifests`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL 
        )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_state_lastBackupManifestId` ON `sync_state` (`lastBackupManifestId`)")
}

private fun migrateMessages(
    db: SupportSQLiteDatabase,
    pendingReplies: MutableList<Pair<String, Long>>
) {
    db.query(
        """
        SELECT `id`, `text`, `timestamp`, `editedText`, `editedAt`,
               `voicePath`, `voiceDuration`, `waveformData`,
               `isReminder`, `originalCreationTimestamp`, `scheduledTimestamp`,
               `isPinned`, `mediaPath`, `mediaPaths`, `mediaType`, `value`
        FROM `messages`
        """.trimIndent()
    ).use { cursor ->
        val idIdx = cursor.getColumnIndexOrThrow("id")
        val textIdx = cursor.getColumnIndexOrThrow("text")
        val timestampIdx = cursor.getColumnIndexOrThrow("timestamp")
        val editedTextIdx = cursor.getColumnIndexOrThrow("editedText")
        val editedAtIdx = cursor.getColumnIndexOrThrow("editedAt")
        val voicePathIdx = cursor.getColumnIndexOrThrow("voicePath")
        val voiceDurationIdx = cursor.getColumnIndexOrThrow("voiceDuration")
        val waveformDataIdx = cursor.getColumnIndexOrThrow("waveformData")
        val isReminderIdx = cursor.getColumnIndexOrThrow("isReminder")
        val origCreationIdx = cursor.getColumnIndexOrThrow("originalCreationTimestamp")
        val scheduledTsIdx = cursor.getColumnIndexOrThrow("scheduledTimestamp")
        val isPinnedIdx = cursor.getColumnIndexOrThrow("isPinned")
        val mediaPathIdx = cursor.getColumnIndexOrThrow("mediaPath")
        val mediaPathsIdx = cursor.getColumnIndexOrThrow("mediaPaths")
        val mediaTypeIdx = cursor.getColumnIndexOrThrow("mediaType")
        val valueIdx = cursor.getColumnIndexOrThrow("value")

        while (cursor.moveToNext()) {
            val msgId = cursor.getLong(idIdx)
            val itemId = "msg_$msgId"
            val text = cursor.getString(textIdx) ?: ""
            val timestamp = cursor.getLong(timestampIdx)
            val editedText = cursor.getStringOrNull(editedTextIdx)
            val editedAt = cursor.getLongOrNull(editedAtIdx)
            val voicePath = cursor.getStringOrNull(voicePathIdx)
            val voiceDuration = cursor.getLongOrNull(voiceDurationIdx)
            val waveformData = cursor.getStringOrNull(waveformDataIdx)
            val isReminder = cursor.getInt(isReminderIdx) != 0
            val originalCreationTimestamp = cursor.getLongOrNull(origCreationIdx)
            val scheduledTimestamp = cursor.getLongOrNull(scheduledTsIdx)
            val isPinned = if (cursor.getInt(isPinnedIdx) != 0) 1 else 0
            val mediaPath = cursor.getStringOrNull(mediaPathIdx)
            val mediaPathsRaw = cursor.getStringOrNull(mediaPathsIdx)
            val mediaType = cursor.getStringOrNull(mediaTypeIdx)
            val repliedToId = cursor.getLongOrNull(valueIdx)

            val createdAt = originalCreationTimestamp ?: timestamp
            val updatedAt = editedAt ?: timestamp
            val effectiveText = editedText?.takeIf { it.isNotBlank() } ?: text
            val deduplicatedMedia = deduplicateMediaPaths(mediaPath, mediaPathsRaw)
            val itemType = resolveItemType(voicePath, deduplicatedMedia)
            val previewText = resolvePreviewText(effectiveText, itemType)

            db.execSQL(
                """
                INSERT INTO `information_items` (
                    `id`, `spaceId`, `legacyMessageId`, `itemType`, `title`,
                    `previewText`, `replyToItemId`, `priority`, `status`,
                    `isPinned`, `isFavorite`, `createdAt`, `updatedAt`, `editedAt`, `trashedAt`
                ) VALUES (?, 'inbox', ?, ?, NULL, ?, NULL, 'NORMAL', 'ACTIVE', ?, 0, ?, ?, ?, NULL)
                """.trimIndent(),
                arrayOf<Any?>(
                    itemId,
                    msgId,
                    itemType,
                    previewText,
                    isPinned,
                    createdAt,
                    updatedAt,
                    editedAt
                )
            )

            insertNoteContent(db, itemId, effectiveText, updatedAt)

            if (!voicePath.isNullOrBlank()) {
                db.execSQL(
                    """
                    INSERT INTO `attachments` (
                        `id`, `itemId`, `kind`, `localPath`, `mimeType`, `displayName`,
                        `sizeBytes`, `durationMs`, `waveformJson`, `sha256`, `sortOrder`, `createdAt`
                    ) VALUES (?, ?, 'VOICE', ?, NULL, NULL, NULL, ?, ?, NULL, 0, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        "att_voice_$itemId",
                        itemId,
                        voicePath,
                        voiceDuration,
                        waveformData,
                        createdAt
                    )
                )
            }

            insertMediaAttachments(db, itemId, deduplicatedMedia, mediaType, createdAt)
            insertTagsForText(db, itemId, effectiveText, createdAt)

            if (isReminder) {
                db.execSQL(
                    """
                    INSERT INTO `reminder_policies` (
                        `id`, `itemId`, `scheduleType`, `nextTriggerAt`, `recurrenceRule`,
                        `priority`, `deferralCount`, `reviewCount`, `dismissalCount`,
                        `isDormant`, `isEnabled`, `lastTriggeredAt`, `lastReviewedAt`,
                        `createdAt`, `updatedAt`
                    ) VALUES (?, ?, 'ONE_SHOT', ?, NULL, 'NORMAL', 0, 0, 0, 0, 0, ?, NULL, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        "pol_msg_$msgId",
                        itemId,
                        scheduledTimestamp,
                        timestamp,
                        createdAt,
                        updatedAt
                    )
                )
            }

            if (repliedToId != null) {
                pendingReplies.add(itemId to repliedToId)
            }
        }
    }
}

private fun migrateScheduledMessages(
    db: SupportSQLiteDatabase,
    pendingReplies: MutableList<Pair<String, Long>>
) {
    db.query(
        """
        SELECT `id`, `text`, `creationTimestamp`, `scheduledTimestamp`,
               `mediaPath`, `mediaPaths`, `mediaType`, `value`
        FROM `scheduled_messages`
        """.trimIndent()
    ).use { cursor ->
        val idIdx = cursor.getColumnIndexOrThrow("id")
        val textIdx = cursor.getColumnIndexOrThrow("text")
        val creationTsIdx = cursor.getColumnIndexOrThrow("creationTimestamp")
        val scheduledTsIdx = cursor.getColumnIndexOrThrow("scheduledTimestamp")
        val mediaPathIdx = cursor.getColumnIndexOrThrow("mediaPath")
        val mediaPathsIdx = cursor.getColumnIndexOrThrow("mediaPaths")
        val mediaTypeIdx = cursor.getColumnIndexOrThrow("mediaType")
        val valueIdx = cursor.getColumnIndexOrThrow("value")

        while (cursor.moveToNext()) {
            val schedId = cursor.getLong(idIdx)
            val itemId = "sched_$schedId"
            val effectiveText = cursor.getString(textIdx) ?: ""
            val creationTimestamp = cursor.getLong(creationTsIdx)
            val scheduledTimestamp = cursor.getLong(scheduledTsIdx)
            val mediaPath = cursor.getStringOrNull(mediaPathIdx)
            val mediaPathsRaw = cursor.getStringOrNull(mediaPathsIdx)
            val mediaType = cursor.getStringOrNull(mediaTypeIdx)
            val repliedToId = cursor.getLongOrNull(valueIdx)

            val deduplicatedMedia = deduplicateMediaPaths(mediaPath, mediaPathsRaw)
            val itemType = resolveItemType(voicePath = null, deduplicatedMedia = deduplicatedMedia)
            val previewText = resolvePreviewText(effectiveText, itemType)

            db.execSQL(
                """
                INSERT INTO `information_items` (
                    `id`, `spaceId`, `legacyMessageId`, `itemType`, `title`,
                    `previewText`, `replyToItemId`, `priority`, `status`,
                    `isPinned`, `isFavorite`, `createdAt`, `updatedAt`, `editedAt`, `trashedAt`
                ) VALUES (?, 'inbox', NULL, ?, NULL, ?, NULL, 'NORMAL', 'ACTIVE', 0, 0, ?, ?, NULL, NULL)
                """.trimIndent(),
                arrayOf<Any?>(
                    itemId,
                    itemType,
                    previewText,
                    creationTimestamp,
                    creationTimestamp
                )
            )

            insertNoteContent(db, itemId, effectiveText, creationTimestamp)
            insertMediaAttachments(db, itemId, deduplicatedMedia, mediaType, creationTimestamp)
            insertTagsForText(db, itemId, effectiveText, creationTimestamp)

            db.execSQL(
                """
                INSERT INTO `reminder_policies` (
                    `id`, `itemId`, `scheduleType`, `nextTriggerAt`, `recurrenceRule`,
                    `priority`, `deferralCount`, `reviewCount`, `dismissalCount`,
                    `isDormant`, `isEnabled`, `lastTriggeredAt`, `lastReviewedAt`,
                    `createdAt`, `updatedAt`
                ) VALUES (?, ?, 'ONE_SHOT', ?, NULL, 'NORMAL', 0, 0, 0, 0, 1, NULL, NULL, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "pol_sched_$schedId",
                    itemId,
                    scheduledTimestamp,
                    creationTimestamp,
                    creationTimestamp
                )
            )

            if (repliedToId != null) {
                pendingReplies.add(itemId to repliedToId)
            }
        }
    }
}

private fun resolveReplies(
    db: SupportSQLiteDatabase,
    pendingReplies: List<Pair<String, Long>>
) {
    for ((itemId, replyMsgId) in pendingReplies) {
        val parentItemId = "msg_$replyMsgId"
        db.execSQL(
            """
            UPDATE `information_items`
            SET `replyToItemId` = ?
            WHERE `id` = ?
              AND EXISTS (SELECT 1 FROM `information_items` parent WHERE parent.`id` = ?)
            """.trimIndent(),
            arrayOf<Any?>(parentItemId, itemId, parentItemId)
        )
    }
}

private fun insertNoteContent(
    db: SupportSQLiteDatabase,
    itemId: String,
    effectiveText: String,
    updatedAt: Long
) {
    val wordCount = effectiveText.trim()
        .split(whitespaceRegex)
        .count { it.isNotEmpty() }

    db.execSQL(
        """
        INSERT INTO `note_contents` (
            `itemId`, `bodyMarkdown`, `plainText`, `checklistJson`, `wordCount`, `updatedAt`
        ) VALUES (?, ?, ?, NULL, ?, ?)
        """.trimIndent(),
        arrayOf<Any?>(
            itemId,
            effectiveText,
            effectiveText,
            wordCount,
            updatedAt
        )
    )
}

private fun insertMediaAttachments(
    db: SupportSQLiteDatabase,
    itemId: String,
    deduplicatedMedia: List<String>,
    mediaType: String?,
    createdAt: Long
) {
    deduplicatedMedia.forEachIndexed { idx, path ->
        db.execSQL(
            """
            INSERT INTO `attachments` (
                `id`, `itemId`, `kind`, `localPath`, `mimeType`, `displayName`,
                `sizeBytes`, `durationMs`, `waveformJson`, `sha256`, `sortOrder`, `createdAt`
            ) VALUES (?, ?, 'IMAGE', ?, ?, NULL, NULL, NULL, NULL, NULL, ?, ?)
            """.trimIndent(),
            arrayOf<Any?>(
                "att_${itemId}_$idx",
                itemId,
                path,
                mediaType,
                idx,
                createdAt
            )
        )
    }
}

private fun insertTagsForText(
    db: SupportSQLiteDatabase,
    itemId: String,
    effectiveText: String,
    createdAt: Long
) {
    val tagNames = hashtagRegex.findAll(effectiveText)
        .map { it.groupValues[1].lowercase(Locale.ROOT) }
        .distinct()
        .toList()

    for (tagName in tagNames) {
        val tagId = "tag_$tagName"
        db.execSQL(
            "INSERT OR IGNORE INTO `tags` (`id`, `name`, `colorToken`, `createdAt`) VALUES (?, ?, NULL, ?)",
            arrayOf<Any?>(tagId, tagName, createdAt)
        )
        db.execSQL(
            "INSERT OR IGNORE INTO `item_tags` (`itemId`, `tagId`, `createdAt`) VALUES (?, ?, ?)",
            arrayOf<Any?>(itemId, tagId, createdAt)
        )
    }
}

private fun deduplicateMediaPaths(mediaPath: String?, mediaPathsRaw: String?): List<String> {
    val parsed = if (mediaPathsRaw.isNullOrBlank()) {
        emptyList()
    } else {
        runCatching {
            migrationJson.decodeFromString<List<String>>(mediaPathsRaw)
        }.getOrDefault(emptyList())
    }
    return (listOfNotNull(mediaPath?.takeIf { it.isNotBlank() }) + parsed.filter { it.isNotBlank() })
        .distinct()
}

private fun resolveItemType(voicePath: String?, deduplicatedMedia: List<String>): String {
    return when {
        !voicePath.isNullOrBlank() -> "VOICE"
        deduplicatedMedia.isNotEmpty() -> "IMAGE"
        else -> "TEXT"
    }
}

private fun resolvePreviewText(effectiveText: String, itemType: String): String {
    return if (effectiveText.isNotBlank()) {
        effectiveText.take(200)
    } else {
        when (itemType) {
            "VOICE" -> "Voice message"
            "IMAGE" -> "Image"
            else -> ""
        }
    }
}

private fun Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)

private fun Cursor.getLongOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)
