package com.iremindme.app

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.migrations.MIGRATION_8_9
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TEST_DB = "migration-test"

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MessagesDatabase::class.java
    )

    @Test
    fun migrate8To9() {
        helper.createDatabase(TEST_DB, 8).apply {
            execSQL(
                """
                INSERT INTO `messages` (
                    `id`, `text`, `timestamp`, `editedText`, `editedAt`,
                    `voicePath`, `voiceDuration`, `waveformData`,
                    `isReminder`, `originalCreationTimestamp`, `scheduledTimestamp`,
                    `isPinned`, `mediaPath`, `mediaPaths`, `mediaType`, `value`
                ) VALUES (
                    1, 'Remember #Groceries', 1000, NULL, NULL,
                    NULL, NULL, NULL,
                    0, 1000, NULL,
                    1, NULL, NULL, NULL, NULL
                )
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO `scheduled_messages` (
                    `id`, `text`, `creationTimestamp`, `scheduledTimestamp`,
                    `mediaPath`, `mediaPaths`, `mediaType`, `value`
                ) VALUES (
                    2, 'Follow up #groceries', 1100, 2000,
                    NULL, NULL, NULL, 1
                )
                """.trimIndent()
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 9, true, MIGRATION_8_9)

        db.query("PRAGMA foreign_key_check").use { fkCursor ->
            assertFalse("Expected zero foreign key violations", fkCursor.moveToNext())
        }

        db.query("SELECT COUNT(*) FROM `spaces`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(6, cursor.getInt(0))
        }

        db.query("SELECT `text`, `isPinned` FROM `messages` WHERE `id` = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Remember #Groceries", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
        }

        db.query("SELECT `replyToItemId`, `previewText` FROM `information_items` WHERE `id` = 'sched_2'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("msg_1", cursor.getString(0))
            assertEquals("Follow up #groceries", cursor.getString(1))
        }

        db.query("SELECT `isEnabled` FROM `reminder_policies` WHERE `id` = 'pol_sched_2'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }

        db.close()
    }
}
