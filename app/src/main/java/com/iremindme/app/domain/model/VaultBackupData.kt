package com.iremindme.app.domain.model

import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.ItemTagEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ReviewEventEntity
import com.iremindme.app.data.local.entity.SpaceEntity
import com.iremindme.app.data.local.entity.TagEntity
import kotlinx.serialization.Serializable

/**
 * Vault backup payload (format version 4) covering all Room vault tables
 * and exportable user preferences.
 */
@Serializable
data class VaultBackupData(
    val version: Int = CURRENT_VERSION,
    val spaces: List<SpaceEntity> = emptyList(),
    val items: List<InformationItemEntity> = emptyList(),
    val noteContents: List<NoteContentEntity> = emptyList(),
    val attachments: List<AttachmentEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val itemTags: List<ItemTagEntity> = emptyList(),
    val reminderPolicies: List<ReminderPolicyEntity> = emptyList(),
    val reviewEvents: List<ReviewEventEntity> = emptyList(),
    val capturedMessages: List<CapturedMessageEntity> = emptyList(),
    val preferences: Map<String, String> = emptyMap()
) {
    companion object {
        const val CURRENT_VERSION = 4
    }
}
