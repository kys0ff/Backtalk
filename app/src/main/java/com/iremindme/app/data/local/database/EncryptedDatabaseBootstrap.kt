package com.iremindme.app.data.local.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.iremindme.app.data.local.migrations.MessagesDatabaseMigrations
import java.io.File
import net.zetetic.database.sqlcipher.SQLiteDatabase as CipherDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

internal class EncryptedDatabaseBootstrap(
    private val context: Context,
    databaseName: String = MessagesDatabase.DATABASE_NAME,
    private val keyStore: DatabaseKeyStore = DatabaseKeyStore(context)
) {
    private val databaseFile = context.getDatabasePath(databaseName)
    private val stagingFile = File(databaseFile.parentFile, "${databaseFile.name}.encrypted-migration")

    fun prepare(): ByteArray {
        System.loadLibrary("sqlcipher")
        databaseFile.parentFile?.let { parent ->
            if (!parent.exists() && !parent.mkdirs()) {
                throw DatabaseEncryptionException("Unable to create the local database directory.")
            }
        }

        restoreInterruptedSwap()
        if (databaseFile.exists() && databaseFile.length() == 0L && !keyStore.exists()) {
            if (!databaseFile.delete()) {
                throw DatabaseEncryptionException("Unable to replace an empty local database file.")
            }
        }

        val isPlaintext = databaseFile.exists() && hasSqliteHeader(databaseFile)
        val key = when {
            keyStore.exists() -> keyStore.load()
            !databaseFile.exists() || isPlaintext -> keyStore.create()
            else -> throw DatabaseEncryptionException(
                "The local database key is unavailable. The existing database was preserved."
            )
        }

        if (isPlaintext) {
            migratePlaintextDatabase(key)
            removePlaintextBackups()
        } else if (databaseFile.exists()) {
            val hasMigrationBackup = plaintextBackupFiles().isNotEmpty()
            verifyEncryptedDatabase(databaseFile, key, verifyIntegrity = hasMigrationBackup)
            if (hasMigrationBackup) {
                verifyRoomDatabase(databaseFile, key)
            }
            removePlaintextBackups()
        }
        if (stagingFile.exists() && !stagingFile.delete()) {
            throw DatabaseEncryptionException("Unable to remove the temporary encrypted database.")
        }
        return key
    }

    private fun migratePlaintextDatabase(key: ByteArray) {
        if (stagingFile.exists() && !stagingFile.delete()) {
            throw DatabaseEncryptionException("Unable to clear an incomplete encrypted database copy.")
        }
        val usableBytes = databaseFile.parentFile?.usableSpace ?: 0L
        if (usableBytes < databaseFile.length() + MINIMUM_MIGRATION_SPACE_BYTES) {
            throw DatabaseEncryptionException("There is not enough free storage to encrypt the local database.")
        }

        val passphrase = String(keyStore.sqlCipherPassphrase(key), Charsets.UTF_8)
        val source = CipherDatabase.openOrCreateDatabase(
            databaseFile,
            null as ByteArray?,
            null,
            null,
            null
        )
        var sourceTables: Map<String, Long>
        var sourceUserVersion: Int
        try {
            sourceTables = tableCounts(source)
            sourceUserVersion = pragmaInt(source, "user_version")
            source.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
            source.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
            source.execSQL(
                "ATTACH DATABASE ? AS encrypted KEY ?",
                arrayOf<Any?>(stagingFile.absolutePath, passphrase)
            )
            source.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { cursor ->
                if (!cursor.moveToFirst() || cursor.getInt(0) != 0) {
                    throw DatabaseEncryptionException("Unable to export the local database.")
                }
            }
            source.execSQL("PRAGMA encrypted.user_version = $sourceUserVersion")
            source.execSQL("DETACH DATABASE encrypted")
        } catch (exception: Exception) {
            if (stagingFile.exists() && !stagingFile.delete()) {
                throw DatabaseEncryptionException(
                    "Database encryption failed and its temporary copy could not be removed.",
                    exception
                )
            }
            throw DatabaseEncryptionException("Unable to encrypt the existing local database.", exception)
        } finally {
            source.close()
        }

        verifyEncryptedDatabase(stagingFile, key, sourceTables, sourceUserVersion)
        verifyRoomDatabase(stagingFile, key)
        replacePlaintextWithEncryptedCopy(key, sourceTables, sourceUserVersion)
    }

    private fun replacePlaintextWithEncryptedCopy(
        key: ByteArray,
        expectedTables: Map<String, Long>,
        expectedUserVersion: Int
    ) {
        val backupFile = File(
            databaseFile.parentFile,
            "${databaseFile.name}.plaintext.${System.currentTimeMillis()}.bak"
        )
        if (!databaseFile.renameTo(backupFile)) {
            throw DatabaseEncryptionException("Unable to preserve the original database during encryption.")
        }

        val movedSidecars = mutableListOf<Pair<File, File>>()
        try {
            DATABASE_SIDECARS.forEach { suffix ->
                val source = File(databaseFile.path + suffix)
                if (source.exists()) {
                    val backup = File(backupFile.path + suffix)
                    if (!source.renameTo(backup)) {
                        throw DatabaseEncryptionException("Unable to preserve a local database journal.")
                    }
                    movedSidecars += source to backup
                }
            }
            if (!stagingFile.renameTo(databaseFile)) {
                throw DatabaseEncryptionException("Unable to activate the encrypted local database.")
            }
        } catch (exception: Exception) {
            if (databaseFile.exists() && !databaseFile.delete()) {
                throw DatabaseEncryptionException(
                    "The encrypted database could not be activated; the original database remains preserved.",
                    exception
                )
            }
            if (!backupFile.renameTo(databaseFile)) {
                throw DatabaseEncryptionException(
                    "The original database is preserved in its migration backup but could not be restored.",
                    exception
                )
            }
            movedSidecars.forEach { (original, backup) ->
                if (backup.exists() && !backup.renameTo(original)) {
                    throw DatabaseEncryptionException(
                        "A database journal could not be restored with the original database.",
                        exception
                    )
                }
            }
            throw exception
        }

        try {
            verifyEncryptedDatabase(databaseFile, key, expectedTables, expectedUserVersion)
            verifyRoomDatabase(databaseFile, key)
        } catch (exception: Exception) {
            removeDatabaseSidecars()
            if (databaseFile.exists() && !databaseFile.delete()) {
                throw DatabaseEncryptionException(
                    "The encrypted database failed verification and the original remains preserved.",
                    exception
                )
            }
            if (!backupFile.renameTo(databaseFile)) {
                throw DatabaseEncryptionException(
                    "The original database is preserved in its migration backup but could not be restored.",
                    exception
                )
            }
            movedSidecars.forEach { (original, backup) ->
                if (backup.exists() && !backup.renameTo(original)) {
                    throw DatabaseEncryptionException(
                        "A database journal could not be restored with the original database.",
                        exception
                    )
                }
            }
            throw DatabaseEncryptionException(
                "The encrypted database failed verification. The original database was restored.",
                exception
            )
        }
    }

    private fun restoreInterruptedSwap() {
        if (databaseFile.exists()) return

        val parent = databaseFile.parentFile ?: return
        val backups = parent.listFiles { file ->
            file.name.startsWith("${databaseFile.name}.plaintext.") && file.name.endsWith(".bak")
        }.orEmpty().sortedByDescending { it.lastModified() }
        val latestBackup = backups.firstOrNull()
        if (latestBackup != null) {
            if (!latestBackup.renameTo(databaseFile)) {
                throw DatabaseEncryptionException("Unable to restore the original local database.")
            }
            DATABASE_SIDECARS.forEach { suffix ->
                val backupSidecar = File(latestBackup.path + suffix)
                val databaseSidecar = File(databaseFile.path + suffix)
                if (backupSidecar.exists() && !backupSidecar.renameTo(databaseSidecar)) {
                    throw DatabaseEncryptionException("Unable to restore a local database journal.")
                }
            }
            return
        }

        if (stagingFile.exists()) {
            if (!keyStore.exists()) {
                throw DatabaseEncryptionException(
                    "The interrupted encrypted database copy cannot be opened because its key is unavailable."
                )
            }
            val key = keyStore.load()
            verifyEncryptedDatabase(stagingFile, key)
            if (!stagingFile.renameTo(databaseFile)) {
                throw DatabaseEncryptionException("Unable to recover the encrypted local database copy.")
            }
        }
    }

    private fun verifyEncryptedDatabase(
        file: File,
        key: ByteArray,
        expectedTables: Map<String, Long>? = null,
        expectedUserVersion: Int? = null,
        verifyIntegrity: Boolean = true
    ) {
        if (!file.exists()) {
            throw DatabaseEncryptionException("The encrypted local database is missing.")
        }

        val passphrase = keyStore.sqlCipherPassphrase(key)
        val database = try {
            CipherDatabase.openOrCreateDatabase(file, passphrase, null, null, null)
        } catch (exception: Exception) {
            passphrase.fill(0)
            throw DatabaseEncryptionException("The encrypted local database could not be opened.", exception)
        }
        try {
            database.rawQuery("SELECT count(*) FROM sqlite_master", null).use { cursor ->
                if (!cursor.moveToFirst()) {
                    throw DatabaseEncryptionException("The encrypted local database schema is unreadable.")
                }
            }
            if (expectedUserVersion != null && pragmaInt(database, "user_version") != expectedUserVersion) {
                throw DatabaseEncryptionException("The encrypted database copy has an unexpected schema version.")
            }
            if (expectedTables != null && tableCounts(database) != expectedTables) {
                throw DatabaseEncryptionException("The encrypted database copy does not contain all original records.")
            }
            if (verifyIntegrity) {
                verifyCipherIntegrity(database)
            }
        } finally {
            database.close()
            passphrase.fill(0)
        }
    }

    private fun verifyRoomDatabase(file: File, key: ByteArray) {
        val passphrase = keyStore.sqlCipherPassphrase(key)
        val roomDatabase = Room.databaseBuilder(
            context,
            MessagesDatabase::class.java,
            file.absolutePath
        )
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(*MessagesDatabaseMigrations.all)
            .addCallback(MessagesDatabase.seedCallback())
            .build()
        try {
            verifyCipherIntegrity(roomDatabase.openHelper.writableDatabase)
        } catch (exception: Exception) {
            throw DatabaseEncryptionException("Room could not verify the encrypted local database.", exception)
        } finally {
            roomDatabase.close()
            passphrase.fill(0)
        }
    }

    private fun verifyCipherIntegrity(database: SupportSQLiteDatabase) {
        database.query("PRAGMA integrity_check").use { cursor ->
            if (!cursor.moveToFirst() || !cursor.getString(0).equals("ok", ignoreCase = true)) {
                throw DatabaseEncryptionException("The local database integrity check failed.")
            }
        }
        database.query("PRAGMA cipher_integrity_check").use { cursor ->
            if (cursor.moveToFirst()) {
                throw DatabaseEncryptionException("The encrypted database integrity check failed.")
            }
        }
    }

    private fun tableCounts(database: SupportSQLiteDatabase): Map<String, Long> {
        val tableNames = mutableListOf<String>()
        database.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tableNames += cursor.getString(0)
            }
        }
        return tableNames.associateWith { name ->
            val quotedName = "`${name.replace("`", "``")}`"
            database.query("SELECT COUNT(*) FROM $quotedName").use { cursor ->
                if (!cursor.moveToFirst()) {
                    throw DatabaseEncryptionException("Unable to verify an original database table.")
                }
                cursor.getLong(0)
            }
        }
    }

    private fun pragmaInt(database: SupportSQLiteDatabase, pragma: String): Int =
        database.query("PRAGMA $pragma").use { cursor ->
            if (!cursor.moveToFirst()) {
                throw DatabaseEncryptionException("Unable to read local database metadata.")
            }
            cursor.getInt(0)
        }

    private fun hasSqliteHeader(file: File): Boolean {
        if (file.length() < SQLITE_HEADER.size) return false
        return file.inputStream().use { input ->
            val header = ByteArray(SQLITE_HEADER.size)
            input.read(header) == header.size && header.contentEquals(SQLITE_HEADER)
        }
    }

    private fun removePlaintextBackups() {
        plaintextBackupFiles().forEach { backup ->
            if (backup.exists() && !backup.delete()) {
                throw DatabaseEncryptionException("Unable to remove a plaintext database migration backup.")
            }
        }
    }

    private fun removeDatabaseSidecars() {
        DATABASE_SIDECARS.forEach { suffix ->
            val sidecar = File(databaseFile.path + suffix)
            if (sidecar.exists() && !sidecar.delete()) {
                throw DatabaseEncryptionException("Unable to remove a failed encrypted database journal.")
            }
        }
    }

    private fun plaintextBackupFiles(): List<File> {
        val parent = databaseFile.parentFile ?: return emptyList()
        return parent.listFiles { file ->
            file.name.startsWith("${databaseFile.name}.plaintext.") &&
                (file.name.endsWith(".bak") || DATABASE_SIDECARS.any { file.name.endsWith(".bak$it") })
        }.orEmpty().toList()
    }

    private companion object {
        const val MINIMUM_MIGRATION_SPACE_BYTES = 1_048_576L
        val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val DATABASE_SIDECARS = listOf("-wal", "-shm", "-journal")
    }
}
