package com.iremindme.app.domain.model

import android.net.Uri
import kotlinx.serialization.Serializable

object ItemType {
    const val TEXT = "TEXT"
    const val NOTE = "NOTE"
    const val VOICE = "VOICE"
    const val IMAGE = "IMAGE"
    const val VIDEO = "VIDEO"
    const val PDF = "PDF"
    const val DOCUMENT = "DOCUMENT"
    const val FILE = "FILE"
    const val LINK = "LINK"
    const val CHECKLIST = "CHECKLIST"
}

object AttachmentKind {
    const val IMAGE = "IMAGE"
    const val VOICE = "VOICE"
    const val AUDIO = "AUDIO"
    const val VIDEO = "VIDEO"
    const val PDF = "PDF"
    const val DOCUMENT = "DOCUMENT"
    const val FILE = "FILE"
}

object ItemPriority {
    const val LOW = "LOW"
    const val NORMAL = "NORMAL"
    const val HIGH = "HIGH"
    const val CRITICAL = "CRITICAL"
    const val DORMANT = "DORMANT"
}

enum class LibraryFilter {
    ALL,
    NOTES,
    DOCUMENTS,
    IMAGES,
    VIDEOS,
    AUDIO,
    LINKS,
    FAVORITES,
    ARCHIVED,
    TRASH
}

data class TagWithCount(
    val id: String,
    val name: String,
    val colorToken: String? = null,
    val itemCount: Int = 0
)

object ItemStatus {
    const val ACTIVE = "ACTIVE"
    const val ARCHIVED = "ARCHIVED"
    const val PAST = "PAST"
    const val TRASHED = "TRASHED"
}

object ReminderScheduleType {
    const val ONE_SHOT = "ONE_SHOT"
    const val RECURRING = "RECURRING"
}

@Serializable
enum class SpaceReminderFrequency {
    NONE,
    DAILY,
    WEEKLY,
    CUSTOM_DAYS
}

@Serializable
data class SpaceReminderDefault(
    val frequency: SpaceReminderFrequency = SpaceReminderFrequency.NONE,
    val intervalDays: Int = 1,
    val hourOfDay: Int = 9,
    val minute: Int = 0
)

@Serializable
data class SpaceSettingsEntry(
    val isPinned: Boolean = false,
    val isBiometricLocked: Boolean = false,
    val reminderDefault: SpaceReminderDefault? = null
)

@Serializable
data class ChecklistEntry(
    val lineIndex: Int,
    val text: String,
    val isChecked: Boolean
)

@Serializable
data class DraftAttachment(
    val id: String,
    val kind: String,
    val localPath: String,
    val mimeType: String? = null,
    val displayName: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
    val waveform: List<Float>? = null,
    val sha256: String? = null
)

data class SpaceModel(
    val id: String,
    val name: String,
    val description: String?,
    val icon: String,
    val colorToken: String,
    val sortOrder: Int,
    val isDefault: Boolean,
    val isArchived: Boolean,
    val isPinned: Boolean,
    val isBiometricLocked: Boolean = false,
    val reminderDefault: SpaceReminderDefault?,
    val itemCount: Int,
    val pendingReviewCount: Int,
    val latestPreviewText: String?,
    val latestItemAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

data class TagModel(
    val id: String,
    val name: String,
    val colorToken: String? = null
)

data class AttachmentModel(
    val id: String,
    val itemId: String = "",
    val kind: String,
    val localPath: String,
    val mimeType: String? = null,
    val displayName: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
    val waveform: List<Float> = emptyList(),
    val sha256: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L
)

data class ReminderPolicyModel(
    val id: String,
    val itemId: String,
    val scheduleType: String,
    val nextTriggerAt: Long? = null,
    val recurrenceRule: String? = null,
    val priority: String = ItemPriority.NORMAL,
    val deferralCount: Int = 0,
    val reviewCount: Int = 0,
    val dismissalCount: Int = 0,
    val isDormant: Boolean = false,
    val isEnabled: Boolean = true,
    val lastTriggeredAt: Long? = null,
    val lastReviewedAt: Long? = null
)

data class InformationItemModel(
    val id: String,
    val spaceId: String,
    val legacyMessageId: Long? = null,
    val itemType: String,
    val title: String? = null,
    val previewText: String,
    val bodyMarkdown: String = "",
    val plainText: String = "",
    val checklist: List<ChecklistEntry> = emptyList(),
    val wordCount: Int = 0,
    val replyToItemId: String? = null,
    val priority: String = ItemPriority.NORMAL,
    val status: String = ItemStatus.ACTIVE,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val attachments: List<AttachmentModel> = emptyList(),
    val tags: List<TagModel> = emptyList(),
    val reminderPolicy: ReminderPolicyModel? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val editedAt: Long? = null,
    val trashedAt: Long? = null
)

data class DraftModel(
    val id: String,
    val spaceId: String,
    val targetItemId: String? = null,
    val title: String? = null,
    val bodyText: String = "",
    val attachments: List<AttachmentModel> = emptyList(),
    val updatedAt: Long
)

sealed interface AttachmentImportState {
    data object Idle : AttachmentImportState

    data class InProgress(
        val currentIndex: Int,
        val totalCount: Int,
        val currentFileName: String?,
        val bytesCopied: Long,
        val totalBytes: Long?
    ) : AttachmentImportState

    data class Completed(val result: AttachmentImportResult) : AttachmentImportState

    data class Error(val message: String) : AttachmentImportState

    data object Cancelled : AttachmentImportState
}

data class AttachmentImportResult(
    val attachments: List<AttachmentModel>,
    val reusedDuplicateCount: Int,
    val failedCount: Int = 0,
    val errors: List<String> = emptyList()
)

enum class SharedContentKind {
    TEXT,
    LINK,
    IMAGE,
    AUDIO,
    VIDEO,
    PDF,
    DOCUMENT,
    FILE,
    MIXED
}

data class SharedUriItem(
    val uri: Uri,
    val mimeType: String?,
    val displayName: String?,
    val kind: SharedContentKind
)

data class PendingSharePayload(
    val kind: SharedContentKind,
    val title: String?,
    val text: String?,
    val extractedUrl: String?,
    val uris: List<SharedUriItem>,
    val rawMimeType: String?
)
