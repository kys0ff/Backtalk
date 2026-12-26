package com.iremindme.app.data.local.migrations

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class Migration9To10Test {

    private companion object {
        const val TEST_DB = "migration-9-to-10-test.db"
    }

    private val windowsSafeOpenHelperFactory = SupportSQLiteOpenHelper.Factory { config ->
        val delegate = FrameworkSQLiteOpenHelperFactory().create(config)
        val resolvedPath = config.name?.let { name ->
            config.context.getDatabasePath(name).path
        }
        object : SupportSQLiteOpenHelper by delegate {
            override val databaseName: String?
                get() = resolvedPath ?: delegate.databaseName
        }
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MessagesDatabase::class.java,
        emptyList(),
        windowsSafeOpenHelperFactory
    )

    private var openDb: MessagesDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        openDb = null
    }

    @Test
    fun `migrates v9 database to v10 with FTS4 search preserving existing items`() = runBlocking {
        helper.createDatabase(TEST_DB, 9).apply {
            MessagesDatabase.seedDefaultSpaces(this, 1000L)
            insert(
                "information_items",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("id", "item_fts_1")
                    put("spaceId", "inbox")
                    put("itemType", ItemType.NOTE)
                    put("title", "Quarterly Architecture")
                    put("previewText", "Design offline FTS search index")
                    put("priority", ItemPriority.HIGH)
                    put("status", ItemStatus.ACTIVE)
                    put("isPinned", 0)
                    put("isFavorite", 0)
                    put("createdAt", 1000L)
                    put("updatedAt", 1000L)
                }
            )
            close()
        }

        helper.runMigrationsAndValidate(
            TEST_DB,
            14,
            true,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14
        ).close()

        val context = ApplicationProvider.getApplicationContext<Application>()
        val roomDb = Room.databaseBuilder(context, MessagesDatabase::class.java, TEST_DB)
            .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)
            .allowMainThreadQueries()
            .build()
        openDb = roomDb

        val hits = roomDb.informationItemDao().searchItemIdsFts("Architecture")
        assertEquals(listOf("item_fts_1"), hits)

        roomDb.informationItemDao().upsertItem(
            InformationItemEntity(
                id = "item_fts_2",
                spaceId = "work",
                itemType = ItemType.TEXT,
                title = "Release Checklist",
                previewText = "Verify keystore signing pipeline",
                priority = ItemPriority.NORMAL,
                status = ItemStatus.ACTIVE,
                createdAt = 2000L,
                updatedAt = 2000L
            )
        )
        val newHits = roomDb.informationItemDao().searchItemIdsFts("keystore")
        assertTrue(newHits.contains("item_fts_2"))
    }
}
