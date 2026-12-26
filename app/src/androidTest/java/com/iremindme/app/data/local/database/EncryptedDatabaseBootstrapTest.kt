package com.iremindme.app.data.local.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase as PlatformDatabase
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import java.io.File
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseBootstrapTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseFile: File
        get() = context.getDatabasePath(TEST_DATABASE_NAME)
    private val keyFile: File
        get() = File(context.noBackupFilesDir, TEST_KEY_FILE_NAME)
    private val keyStore: DatabaseKeyStore
        get() = DatabaseKeyStore(context, TEST_KEY_FILE_NAME)

    @After
    fun tearDown() {
        context.deleteDatabase(TEST_DATABASE_NAME)
        keyFile.delete()
        databaseFile.parentFile?.listFiles { file ->
            file.name.startsWith("$TEST_DATABASE_NAME.")
        }?.forEach { it.delete() }
    }

    @Test
    fun encryptsExistingRoomDataAndCanBeOpenedAgain() = runBlocking {
        val plainDatabase = Room.databaseBuilder(
            context,
            MessagesDatabase::class.java,
            TEST_DATABASE_NAME
        )
            .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
            .addCallback(MessagesDatabase.seedCallback())
            .allowMainThreadQueries()
            .build()
        plainDatabase.informationItemDao().upsertItem(
            InformationItemEntity(
                id = TEST_ITEM_ID,
                spaceId = "inbox",
                itemType = ItemType.TEXT,
                title = "Keep this data",
                previewText = "Preserve the existing Room record",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )
        plainDatabase.close()
        assertTrue(databaseFile.readBytes().copyOfRange(0, SQLITE_HEADER.size).contentEquals(SQLITE_HEADER))

        val bootstrap = EncryptedDatabaseBootstrap(context, TEST_DATABASE_NAME, keyStore)
        val key = bootstrap.prepare()
        assertTrue(keyFile.exists())
        assertFalse(databaseFile.readBytes().copyOfRange(0, SQLITE_HEADER.size).contentEquals(SQLITE_HEADER))

        val passphrase = keyStore.sqlCipherPassphrase(key)
        val encryptedDatabase = Room.databaseBuilder(
            context,
            MessagesDatabase::class.java,
            TEST_DATABASE_NAME
        )
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(*com.iremindme.app.data.local.migrations.MessagesDatabaseMigrations.all)
            .allowMainThreadQueries()
            .build()
        val storedItem = encryptedDatabase.informationItemDao().getItemById(TEST_ITEM_ID)
        assertEquals("Keep this data", storedItem?.title)
        encryptedDatabase.close()
        passphrase.fill(0)

        val reopenedKey = bootstrap.prepare()
        assertArrayEquals(key, reopenedKey)
        key.fill(0)
        reopenedKey.fill(0)
    }

    @Test
    fun preservesPlaintextSourceWhenRoomCannotValidateTheEncryptedCopy() {
        val plainDatabase = PlatformDatabase.openOrCreateDatabase(databaseFile, null)
        plainDatabase.execSQL("CREATE TABLE `preserved_record` (`value` TEXT NOT NULL)")
        plainDatabase.execSQL("INSERT INTO `preserved_record` (`value`) VALUES ('still here')")
        plainDatabase.close()

        val result = runCatching {
            EncryptedDatabaseBootstrap(context, TEST_DATABASE_NAME, keyStore).prepare()
        }

        assertTrue(result.isFailure)
        assertTrue(databaseFile.readBytes().copyOfRange(0, SQLITE_HEADER.size).contentEquals(SQLITE_HEADER))
        val original = PlatformDatabase.openDatabase(
            databaseFile.path,
            null,
            PlatformDatabase.OPEN_READONLY
        )
        original.rawQuery("SELECT `value` FROM `preserved_record`", null).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("still here", cursor.getString(0))
        }
        original.close()
    }

    @Test
    fun refusesToOpenEncryptedDatabaseWhenItsWrappedKeyIsMissing() = runBlocking {
        val bootstrap = EncryptedDatabaseBootstrap(context, TEST_DATABASE_NAME, keyStore)
        val key = bootstrap.prepare()
        val passphrase = keyStore.sqlCipherPassphrase(key)
        val encryptedDatabase = Room.databaseBuilder(
            context,
            MessagesDatabase::class.java,
            TEST_DATABASE_NAME
        )
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .allowMainThreadQueries()
            .build()
        encryptedDatabase.openHelper.writableDatabase
        encryptedDatabase.close()
        passphrase.fill(0)
        key.fill(0)

        val originalEncryptedBytes = databaseFile.readBytes()
        assertFalse(originalEncryptedBytes.copyOfRange(0, SQLITE_HEADER.size).contentEquals(SQLITE_HEADER))
        assertTrue(keyFile.delete())

        val failure = runCatching { bootstrap.prepare() }.exceptionOrNull()

        assertTrue(failure is DatabaseEncryptionException)
        assertArrayEquals(originalEncryptedBytes, databaseFile.readBytes())
    }

    private companion object {
        const val TEST_DATABASE_NAME = "msgs_db_encryption_test"
        const val TEST_KEY_FILE_NAME = "iremindme_test_database_key"
        const val TEST_ITEM_ID = "preserved_encryption_test_item"
        val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    }
}
