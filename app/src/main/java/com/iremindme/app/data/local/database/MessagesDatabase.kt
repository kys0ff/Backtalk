package com.iremindme.app.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.iremindme.app.data.local.dao.AttachmentDao
import com.iremindme.app.data.local.dao.BackupManifestDao
import com.iremindme.app.data.local.dao.CapturedMessageDao
import com.iremindme.app.data.local.dao.CommandRouteDao
import com.iremindme.app.data.local.dao.DraftDao
import com.iremindme.app.data.local.dao.GoogleSyncDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.ItemTagDao
import com.iremindme.app.data.local.dao.MessageRuleDao
import com.iremindme.app.data.local.dao.NoteContentDao
import com.iremindme.app.data.local.dao.RecurringPaymentDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.ReviewEventDao
import com.iremindme.app.data.local.dao.SpaceDao
import com.iremindme.app.data.local.dao.SpacePolicyDao
import com.iremindme.app.data.local.dao.SyncStateDao
import com.iremindme.app.data.local.dao.TagDao
import com.iremindme.app.data.local.database.converter.Converters
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.BackupManifestEntity
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.CommandRouteEntity
import com.iremindme.app.data.local.entity.DraftEntity
import com.iremindme.app.data.local.entity.GoogleSyncLinkEntity
import com.iremindme.app.data.local.entity.GoogleSyncOutboxEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.InformationItemFtsEntity
import com.iremindme.app.data.local.entity.ItemTagEntity
import com.iremindme.app.data.local.entity.MessageRuleEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.RecurringPaymentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ReviewEventEntity
import com.iremindme.app.data.local.entity.SpaceEntity
import com.iremindme.app.data.local.entity.SpacePolicyEntity
import com.iremindme.app.data.local.entity.SyncStateEntity
import com.iremindme.app.data.local.entity.TagEntity

/**
 * The Room database for iRemindMe, persisting vault spaces, items, notes,
 * attachments, tags, reminder policies, review events, and legacy message tables.
 * (`messages`, `scheduled_messages`) and the v9 conceptual vault schema.
 */
@Database(
    entities = [
        SpaceEntity::class,
        SpacePolicyEntity::class,
        InformationItemEntity::class,
        InformationItemFtsEntity::class,
        NoteContentEntity::class,
        AttachmentEntity::class,
        TagEntity::class,
        ItemTagEntity::class,
        ReminderPolicyEntity::class,
        ReviewEventEntity::class,
        DraftEntity::class,
        BackupManifestEntity::class,
        SyncStateEntity::class,
        CapturedMessageEntity::class,
        MessageRuleEntity::class,
        CommandRouteEntity::class,
        RecurringPaymentEntity::class,
        GoogleSyncLinkEntity::class,
        GoogleSyncOutboxEntity::class
    ],
    version = 14,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class MessagesDatabase : RoomDatabase() {
    abstract fun spaceDao(): SpaceDao
    abstract fun spacePolicyDao(): SpacePolicyDao
    abstract fun informationItemDao(): InformationItemDao
    abstract fun noteContentDao(): NoteContentDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun tagDao(): TagDao
    abstract fun itemTagDao(): ItemTagDao
    abstract fun reminderPolicyDao(): ReminderPolicyDao
    abstract fun reviewEventDao(): ReviewEventDao
    abstract fun draftDao(): DraftDao
    abstract fun backupManifestDao(): BackupManifestDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun capturedMessageDao(): CapturedMessageDao
    abstract fun messageRuleDao(): MessageRuleDao
    abstract fun commandRouteDao(): CommandRouteDao
    abstract fun recurringPaymentDao(): RecurringPaymentDao
    abstract fun googleSyncDao(): GoogleSyncDao

    companion object {
        const val DATABASE_NAME = "msgs_db"

        private data class DefaultSpaceSeed(
            val id: String,
            val name: String,
            val description: String,
            val icon: String,
            val colorToken: String,
            val sortOrder: Int,
            val isDefault: Int
        )

        private val DEFAULT_SPACES = listOf(
            DefaultSpaceSeed(
                id = "inbox",
                name = "Inbox",
                description = "Default capture space for quick notes and reminders",
                icon = "inbox",
                colorToken = "primary",
                sortOrder = 0,
                isDefault = 1
            ),
            DefaultSpaceSeed(
                id = "personal",
                name = "Personal",
                description = "Personal thoughts, journal entries, and daily life",
                icon = "person",
                colorToken = "secondary",
                sortOrder = 1,
                isDefault = 0
            ),
            DefaultSpaceSeed(
                id = "work",
                name = "Work",
                description = "Work tasks, meetings, and reference notes",
                icon = "work",
                colorToken = "tertiary",
                sortOrder = 2,
                isDefault = 0
            ),
            DefaultSpaceSeed(
                id = "projects",
                name = "Projects",
                description = "Project plans, ideas, and milestones",
                icon = "folder",
                colorToken = "primary",
                sortOrder = 3,
                isDefault = 0
            ),
            DefaultSpaceSeed(
                id = "learning",
                name = "Learning",
                description = "Study notes, books, and articles",
                icon = "school",
                colorToken = "secondary",
                sortOrder = 4,
                isDefault = 0
            ),
            DefaultSpaceSeed(
                id = "hobbies",
                name = "Hobbies",
                description = "Creative interests and leisure",
                icon = "palette",
                colorToken = "tertiary",
                sortOrder = 5,
                isDefault = 0
            )
        )

        fun seedDefaultSpaces(
            db: SupportSQLiteDatabase,
            nowMs: Long = System.currentTimeMillis()
        ) {
            DEFAULT_SPACES.forEach { space ->
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `spaces` (
                        `id`, `name`, `description`, `icon`, `colorToken`,
                        `sortOrder`, `isDefault`, `isArchived`, `createdAt`, `updatedAt`
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        space.id,
                        space.name,
                        space.description,
                        space.icon,
                        space.colorToken,
                        space.sortOrder,
                        space.isDefault,
                        nowMs,
                        nowMs
                    )
                )
            }
        }

        fun seedCallback(): Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedDefaultSpaces(db)
            }
        }
    }
}
