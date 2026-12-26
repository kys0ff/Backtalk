package com.iremindme.app.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Additive Room migration from schema v12 to v13:
 * - Extends `reminder_policies` with typed tier, override, window/repeat,
 *   idempotent demotion tracking, and Keep-in-Library columns (all nullable or defaulted).
 * - Extends `review_events` with an indexed nullable `idempotencyKey` column.
 * - Creates `space_policies` for typed Space reminder defaults and on-device learning.
 *
 * Existing rows and scheduled instants are preserved verbatim; legacy items are
 * never silently rescheduled or reinterpreted.
 */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `tier` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `isUserOverride` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `windowStartMinute` INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `windowEndMinute` INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `repeatCountInWindow` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `repeatSpacingMinutes` INTEGER NOT NULL DEFAULT 120")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `windowEndAt` INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `lastDemotedWindowKey` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `reminder_policies` ADD COLUMN `keepInLibrary` INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE `review_events` ADD COLUMN `idempotencyKey` TEXT DEFAULT NULL")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_review_events_idempotencyKey` ON `review_events` (`idempotencyKey`)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `space_policies` (
                `spaceId` TEXT NOT NULL,
                `defaultTier` TEXT,
                `preferredHour` INTEGER NOT NULL DEFAULT 9,
                `preferredMinute` INTEGER NOT NULL DEFAULT 0,
                `windowStartMinute` INTEGER,
                `windowEndMinute` INTEGER,
                `repeatCount` INTEGER NOT NULL DEFAULT 1,
                `repeatSpacingMinutes` INTEGER NOT NULL DEFAULT 120,
                `learningEnabled` INTEGER NOT NULL DEFAULT 1,
                `candidateHour` INTEGER,
                `candidateMinute` INTEGER,
                `candidatePatternCount` INTEGER NOT NULL DEFAULT 0,
                `learnedHour` INTEGER,
                `learnedMinute` INTEGER,
                `learnedPatternCount` INTEGER NOT NULL DEFAULT 0,
                `updatedAt` INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(`spaceId`),
                FOREIGN KEY(`spaceId`) REFERENCES `spaces`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_space_policies_spaceId` ON `space_policies` (`spaceId`)"
        )
    }
}
