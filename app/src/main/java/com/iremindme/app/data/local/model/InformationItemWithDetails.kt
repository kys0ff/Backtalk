package com.iremindme.app.data.local.model

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.ItemTagEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.TagEntity

/**
 * Room composite relation loading an [InformationItemEntity] together with its
 * [NoteContentEntity], [AttachmentEntity] list, [TagEntity] list, and [ReminderPolicyEntity].
 */
data class InformationItemWithDetails(
    @Embedded
    val item: InformationItemEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "itemId"
    )
    val noteContent: NoteContentEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "itemId"
    )
    val attachments: List<AttachmentEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ItemTagEntity::class,
            parentColumn = "itemId",
            entityColumn = "tagId"
        )
    )
    val tags: List<TagEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "itemId"
    )
    val reminderPolicy: ReminderPolicyEntity?
)
