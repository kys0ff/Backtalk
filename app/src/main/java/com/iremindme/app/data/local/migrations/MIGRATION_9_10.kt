package com.iremindme.app.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit non-destructive Room migration from schema v9 to v10:
 * Adds the FTS4 virtual index (`information_items_fts`) synced to `information_items`
 * and populates it from existing rows without disturbing user data.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS `information_items_fts`
            USING FTS4(`title` TEXT, `previewText` TEXT NOT NULL, content=`information_items`)
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_information_items_fts_BEFORE_UPDATE`
            BEFORE UPDATE ON `information_items` BEGIN
                DELETE FROM `information_items_fts` WHERE `docid`=OLD.`rowid`;
            END
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_information_items_fts_BEFORE_DELETE`
            BEFORE DELETE ON `information_items` BEGIN
                DELETE FROM `information_items_fts` WHERE `docid`=OLD.`rowid`;
            END
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_information_items_fts_AFTER_UPDATE`
            AFTER UPDATE ON `information_items` BEGIN
                INSERT INTO `information_items_fts`(`docid`, `title`, `previewText`)
                VALUES (NEW.`rowid`, NEW.`title`, NEW.`previewText`);
            END
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_information_items_fts_AFTER_INSERT`
            AFTER INSERT ON `information_items` BEGIN
                INSERT INTO `information_items_fts`(`docid`, `title`, `previewText`)
                VALUES (NEW.`rowid`, NEW.`title`, NEW.`previewText`);
            END
            """.trimIndent()
        )
        db.execSQL("INSERT INTO `information_items_fts`(`information_items_fts`) VALUES('rebuild')")
    }
}
