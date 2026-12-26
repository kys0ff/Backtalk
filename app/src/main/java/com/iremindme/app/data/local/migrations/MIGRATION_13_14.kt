package com.iremindme.app.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Additive Room migration from schema v13 to v14:
 * - Extends `captured_messages` with `isStarred`, `matchedRuleId`, `matchReason`, and `commandTier`.
 * - Creates `message_rules` for deterministic local message routing rules.
 * - Creates `command_routes` for opt-in P1/P2/P3 live message command routing.
 * - Creates `recurring_payments` for local subscription and renewal tracking (no credentials).
 * - Creates `google_sync_links` and `google_sync_outbox` for optional Google Tasks/Calendar sync.
 *
 * Existing rows and user data are preserved verbatim.
 */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `captured_messages` ADD COLUMN `isStarred` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `captured_messages` ADD COLUMN `matchedRuleId` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `captured_messages` ADD COLUMN `matchReason` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `captured_messages` ADD COLUMN `commandTier` TEXT DEFAULT NULL")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `message_rules` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `sourceApp` TEXT,
                `senderFilter` TEXT,
                `conversationFilter` TEXT,
                `includePhrases` TEXT NOT NULL,
                `excludePhrases` TEXT NOT NULL,
                `destinationSpaceId` TEXT NOT NULL,
                `tier` TEXT NOT NULL,
                `priorityOrder` INTEGER NOT NULL,
                `isEnabled` INTEGER NOT NULL,
                `isExample` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_message_rules_isEnabled_priorityOrder` ON `message_rules` (`isEnabled`, `priorityOrder`)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `command_routes` (
                `id` TEXT NOT NULL,
                `source` TEXT NOT NULL,
                `conversationKey` TEXT NOT NULL,
                `destinationSpaceId` TEXT NOT NULL,
                `isEnabled` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_command_routes_source_conversationKey` ON `command_routes` (`source`, `conversationKey`)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `recurring_payments` (
                `id` TEXT NOT NULL,
                `serviceName` TEXT NOT NULL,
                `amountMinor` INTEGER,
                `currencyCode` TEXT,
                `cadence` TEXT NOT NULL,
                `customIntervalDays` INTEGER,
                `nextRenewalAt` INTEGER,
                `trialEndsAt` INTEGER,
                `sourceApp` TEXT,
                `paymentMethodLabel` TEXT,
                `linkedItemId` TEXT,
                `reminderDaysBefore` TEXT NOT NULL,
                `isActive` INTEGER NOT NULL,
                `notes` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_recurring_payments_isActive_nextRenewalAt` ON `recurring_payments` (`isActive`, `nextRenewalAt`)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `google_sync_links` (
                `id` TEXT NOT NULL,
                `targetType` TEXT NOT NULL,
                `targetId` TEXT NOT NULL,
                `providerTarget` TEXT NOT NULL,
                `remoteTaskListId` TEXT,
                `remoteTaskId` TEXT,
                `remoteCalendarId` TEXT,
                `remoteEventId` TEXT,
                `includePaymentDetails` INTEGER NOT NULL,
                `lastSyncedAt` INTEGER,
                `lastSyncedHash` TEXT,
                `syncState` TEXT NOT NULL,
                `lastError` TEXT,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_google_sync_links_targetType_targetId` ON `google_sync_links` (`targetType`, `targetId`)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `google_sync_outbox` (
                `id` TEXT NOT NULL,
                `idempotencyKey` TEXT NOT NULL,
                `itemId` TEXT NOT NULL,
                `operation` TEXT NOT NULL,
                `providerTarget` TEXT NOT NULL,
                `payloadJson` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `attemptCount` INTEGER NOT NULL,
                `lastError` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_google_sync_outbox_idempotencyKey` ON `google_sync_outbox` (`idempotencyKey`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_google_sync_outbox_status_createdAt` ON `google_sync_outbox` (`status`, `createdAt`)"
        )
    }
}
