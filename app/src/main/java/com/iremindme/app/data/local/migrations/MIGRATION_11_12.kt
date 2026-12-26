package com.iremindme.app.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit Room migration from schema v11 to v12:
 * Retires the legacy `messages` and `scheduled_messages` tables after
 * idempotently copying any unmigrated rows into `information_items` (`inbox`).
 */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Ensure default inbox space exists before backfilling any legacy messages.
        db.execSQL(
            """
            INSERT OR IGNORE INTO `spaces` (
                `id`, `name`, `description`, `icon`, `colorToken`,
                `sortOrder`, `isDefault`, `isArchived`, `createdAt`, `updatedAt`
            ) VALUES (
                'inbox', 'Inbox', 'Default capture space for quick notes and reminders',
                'inbox', 'primary', 0, 1, 0, 0, 0
            )
            """.trimIndent()
        )

        // Backfill any legacy messages that were not already copied to information_items.
        db.execSQL(
            """
            INSERT OR IGNORE INTO `information_items` (
                `id`, `spaceId`, `legacyMessageId`, `itemType`, `title`, `previewText`,
                `replyToItemId`, `priority`, `status`, `isPinned`, `isFavorite`,
                `createdAt`, `updatedAt`, `editedAt`, `trashedAt`
            )
            SELECT
                'legacy_' || m.`id`,
                'inbox',
                m.`id`,
                CASE
                    WHEN m.`voicePath` IS NOT NULL AND m.`voicePath` != '' THEN 'VOICE'
                    WHEN (m.`mediaPath` IS NOT NULL AND m.`mediaPath` != '') OR (m.`mediaPaths` IS NOT NULL AND m.`mediaPaths` != '') THEN 'IMAGE'
                    ELSE 'TEXT'
                END,
                NULL,
                substr(COALESCE(m.`text`, ''), 1, 240),
                NULL,
                'NORMAL',
                'ACTIVE',
                COALESCE(m.`isPinned`, 0),
                0,
                m.`timestamp`,
                m.`timestamp`,
                m.`editedAt`,
                NULL
            FROM `messages` m
            WHERE NOT EXISTS (
                SELECT 1 FROM `information_items` i WHERE i.`legacyMessageId` = m.`id`
            )
            """.trimIndent()
        )

        db.execSQL("DROP TABLE IF EXISTS `scheduled_messages`")
        db.execSQL("DROP TABLE IF EXISTS `messages`")
    }
}
