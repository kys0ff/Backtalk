package com.iremindme.app.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit non-destructive Room migration from schema v10 to v11:
 * Adds the `captured_messages` table for the opt-in WhatsApp & SMS Messages Hub.
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `captured_messages` (
                `id` TEXT NOT NULL,
                `source` TEXT NOT NULL,
                `sender` TEXT NOT NULL,
                `conversationTitle` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `receivedAt` INTEGER NOT NULL,
                `isFromMe` INTEGER NOT NULL DEFAULT 0,
                `isSavedToVault` INTEGER NOT NULL DEFAULT 0,
                `savedItemId` TEXT,
                `reminderItemId` TEXT,
                `rawPackage` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_captured_messages_source_receivedAt` ON `captured_messages` (`source`, `receivedAt`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_captured_messages_conversationTitle` ON `captured_messages` (`conversationTitle`)"
        )
    }
}
