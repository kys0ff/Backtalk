package com.iremindme.app.data.repository

import androidx.room.withTransaction
import com.iremindme.app.common.manager.AlarmScheduler
import com.iremindme.app.data.local.dao.AttachmentDao
import com.iremindme.app.data.local.dao.DraftDao
import com.iremindme.app.data.local.dao.InformationItemDao
import com.iremindme.app.data.local.dao.NoteContentDao
import com.iremindme.app.data.local.dao.ReminderPolicyDao
import com.iremindme.app.data.local.dao.TagDao
import com.iremindme.app.data.local.database.MessagesDatabase
import com.iremindme.app.data.local.entity.AttachmentEntity
import com.iremindme.app.data.local.entity.InformationItemEntity
import com.iremindme.app.data.local.entity.NoteContentEntity
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.TagEntity
import com.iremindme.app.data.local.model.InformationItemWithDetails
import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.ChecklistEntry
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.ReminderPolicyModel
import com.iremindme.app.domain.model.ReminderScheduleType
import com.iremindme.app.domain.model.SpaceReminderDefault
import com.iremindme.app.domain.model.SpaceReminderFrequency
import com.iremindme.app.domain.model.TagModel
import com.iremindme.app.domain.repository.AttachmentStorageRepository
import com.iremindme.app.domain.repository.InformationItemRepository
import com.iremindme.app.domain.repository.SpaceRepository
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class InformationItemRepositoryImpl(
    private val informationItemDao: InformationItemDao,
    private val noteContentDao: NoteContentDao,
    private val attachmentDao: AttachmentDao,
    private val tagDao: TagDao,
    private val reminderPolicyDao: ReminderPolicyDao,
    private val draftDao: DraftDao,
    private val spaceRepository: SpaceRepository,
    private val attachmentStorageRepository: AttachmentStorageRepository,
    private val alarmScheduler: AlarmScheduler,
    private val database: MessagesDatabase? = null
) : InformationItemRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeTimelineItems(spaceId: String): Flow<List<InformationItemModel>> {
        return informationItemDao.observeSpaceItemsWithDetails(spaceId, ItemStatus.ACTIVE)
            .map { list -> list.map { it.toDomainModel() } }
    }

    override fun observeItem(itemId: String): Flow<InformationItemModel?> {
        return informationItemDao.observeItemWithDetails(itemId).map { it?.toDomainModel() }
    }

    override suspend fun getItemSync(itemId: String): InformationItemModel? {
        return informationItemDao.getItemWithDetailsSync(itemId)?.toDomainModel()
    }

    override suspend fun captureQuickItem(
        spaceId: String,
        text: String,
        title: String?,
        priority: String,
        explicitTags: List<String>,
        attachments: List<AttachmentModel>,
        replyToItemId: String?,
        reminderTriggerAt: Long?,
        recurrenceRule: String?
    ): Result<InformationItemModel> {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        if (text.isBlank() && cleanTitle == null && attachments.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cannot capture an empty item"))
        }

        val now = System.currentTimeMillis()
        val itemId = "item_${UUID.randomUUID()}"
        val checklist = parseChecklist(text)
        val itemType = resolveQuickItemType(text = text, title = cleanTitle, attachments = attachments, checklist = checklist)
        val plainText = buildPlainText(text)
        val previewText = buildPreviewText(cleanTitle, plainText, attachments, itemType)
        val checklistJson = checklist.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) }
        val wordCount = countWords(plainText)

        val effectiveReminder = resolveReminderPolicyForCapture(
            itemId = itemId,
            spaceId = spaceId,
            priority = priority,
            explicitTriggerAt = reminderTriggerAt,
            explicitRecurrenceRule = recurrenceRule,
            now = now
        )

        val itemEntity = InformationItemEntity(
            id = itemId,
            spaceId = spaceId,
            legacyMessageId = null,
            itemType = itemType,
            title = cleanTitle,
            previewText = previewText,
            replyToItemId = replyToItemId,
            priority = priority,
            status = ItemStatus.ACTIVE,
            isPinned = false,
            isFavorite = false,
            createdAt = now,
            updatedAt = now,
            editedAt = null,
            trashedAt = null
        )
        val noteEntity = NoteContentEntity(
            itemId = itemId,
            bodyMarkdown = text,
            plainText = plainText,
            checklistJson = checklistJson,
            wordCount = wordCount,
            updatedAt = now
        )
        val attachmentEntities = attachments.mapIndexed { index, att ->
            att.toEntity(itemId = itemId, sortOrder = index, defaultCreatedAt = now)
        }
        val tagEntities = extractTagEntities(
            text = listOfNotNull(cleanTitle, text).joinToString(" "),
            explicitTags = explicitTags,
            createdAt = now
        )

        val persist: suspend () -> Unit = {
            informationItemDao.upsertItemWithDetails(
                item = itemEntity,
                noteContent = noteEntity,
                attachments = attachmentEntities,
                reminderPolicy = effectiveReminder
            )
            tagDao.replaceItemTags(itemId = itemId, tags = tagEntities, createdAt = now)
        }
        if (database != null) {
            database.withTransaction { persist() }
        } else {
            persist()
        }

        if (effectiveReminder != null && effectiveReminder.isEnabled && effectiveReminder.nextTriggerAt != null) {
            alarmScheduler.scheduleItemReminder(itemId, effectiveReminder.nextTriggerAt)
        }

        val saved = informationItemDao.getItemWithDetailsSync(itemId)?.toDomainModel()
            ?: itemEntity.toFallbackModel(noteEntity, attachmentEntities, tagEntities, effectiveReminder)
        return Result.success(saved)
    }

    override suspend fun saveNote(
        itemId: String?,
        spaceId: String,
        title: String?,
        bodyMarkdown: String,
        priority: String,
        attachments: List<AttachmentModel>,
        reminderTriggerAt: Long?
    ): Result<InformationItemModel> {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle == null && bodyMarkdown.isBlank() && attachments.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cannot save an empty note"))
        }

        val now = System.currentTimeMillis()
        val existingDetails = itemId?.let { informationItemDao.getItemWithDetailsSync(it) }
        val resolvedId = existingDetails?.item?.id ?: itemId ?: "item_${UUID.randomUUID()}"
        val oldAttachmentPaths = existingDetails?.attachments?.map { it.localPath }.orEmpty()

        val checklist = parseChecklist(bodyMarkdown)
        val itemType = resolveNoteItemType(bodyMarkdown = bodyMarkdown, checklist = checklist, attachments = attachments)
        val plainText = buildPlainText(bodyMarkdown)
        val previewText = buildPreviewText(cleanTitle, plainText, attachments, itemType)
        val checklistJson = checklist.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) }
        val wordCount = countWords(plainText)

        val existingPolicy = existingDetails?.reminderPolicy
        val policyToSave = if (reminderTriggerAt != null) {
            ReminderPolicyEntity(
                id = existingPolicy?.id ?: "pol_${UUID.randomUUID()}",
                itemId = resolvedId,
                scheduleType = existingPolicy?.scheduleType ?: ReminderScheduleType.ONE_SHOT,
                nextTriggerAt = reminderTriggerAt,
                recurrenceRule = existingPolicy?.recurrenceRule,
                priority = priority,
                deferralCount = existingPolicy?.deferralCount ?: 0,
                reviewCount = existingPolicy?.reviewCount ?: 0,
                dismissalCount = existingPolicy?.dismissalCount ?: 0,
                isDormant = false,
                isEnabled = true,
                lastTriggeredAt = existingPolicy?.lastTriggeredAt,
                lastReviewedAt = existingPolicy?.lastReviewedAt,
                createdAt = existingPolicy?.createdAt ?: now,
                updatedAt = now
            )
        } else {
            null
        }

        val itemEntity = InformationItemEntity(
            id = resolvedId,
            spaceId = existingDetails?.item?.spaceId ?: spaceId,
            legacyMessageId = existingDetails?.item?.legacyMessageId,
            itemType = itemType,
            title = cleanTitle,
            previewText = previewText,
            replyToItemId = existingDetails?.item?.replyToItemId,
            priority = priority,
            status = existingDetails?.item?.status ?: ItemStatus.ACTIVE,
            isPinned = existingDetails?.item?.isPinned ?: false,
            isFavorite = existingDetails?.item?.isFavorite ?: false,
            createdAt = existingDetails?.item?.createdAt ?: now,
            updatedAt = now,
            editedAt = if (existingDetails != null) now else null,
            trashedAt = existingDetails?.item?.trashedAt
        )
        val noteEntity = NoteContentEntity(
            itemId = resolvedId,
            bodyMarkdown = bodyMarkdown,
            plainText = plainText,
            checklistJson = checklistJson,
            wordCount = wordCount,
            updatedAt = now
        )
        val attachmentEntities = attachments.mapIndexed { index, att ->
            att.toEntity(itemId = resolvedId, sortOrder = index, defaultCreatedAt = now)
        }
        val tagEntities = extractTagEntities(
            text = listOfNotNull(cleanTitle, bodyMarkdown).joinToString(" "),
            explicitTags = emptyList(),
            createdAt = now
        )

        val persist: suspend () -> Unit = {
            informationItemDao.upsertItemWithDetails(
                item = itemEntity,
                noteContent = noteEntity,
                attachments = attachmentEntities,
                reminderPolicy = policyToSave
            )
            if (reminderTriggerAt == null && existingPolicy != null) {
                reminderPolicyDao.deletePolicyByItemId(resolvedId)
            }
            tagDao.replaceItemTags(itemId = resolvedId, tags = tagEntities, createdAt = now)
            draftDao.deleteDraftById(DraftRepositoryImpl.noteDraftId(spaceId, itemId))
            if (itemId != null) {
                draftDao.getDraftForTargetItem(itemId)?.let { draftDao.deleteDraftById(it.id) }
            }
        }
        if (database != null) {
            database.withTransaction { persist() }
        } else {
            persist()
        }

        if (policyToSave != null && policyToSave.isEnabled && policyToSave.nextTriggerAt != null) {
            alarmScheduler.scheduleItemReminder(resolvedId, policyToSave.nextTriggerAt)
        } else if (reminderTriggerAt == null && existingPolicy != null) {
            alarmScheduler.cancelItemReminder(resolvedId)
        }

        val currentPaths = attachmentEntities.map { it.localPath }.toHashSet()
        oldAttachmentPaths
            .filter { it !in currentPaths }
            .forEach { removedPath ->
                attachmentStorageRepository.deleteManagedFileIfOrphaned(removedPath)
            }

        val saved = informationItemDao.getItemWithDetailsSync(resolvedId)?.toDomainModel()
            ?: itemEntity.toFallbackModel(noteEntity, attachmentEntities, tagEntities, policyToSave)
        return Result.success(saved)
    }

    override suspend fun toggleChecklistItem(itemId: String, lineIndex: Int): Result<Unit> {
        val details = informationItemDao.getItemWithDetailsSync(itemId)
            ?: return Result.failure(IllegalArgumentException("Item not found"))
        val note = details.noteContent
            ?: return Result.failure(IllegalStateException("Note content missing"))
        val lines = note.bodyMarkdown.split("\n").toMutableList()
        if (lineIndex !in lines.indices) {
            return Result.failure(IndexOutOfBoundsException("Checklist line index out of bounds"))
        }
        val line = lines[lineIndex]
        val match = CHECKLIST_LINE_REGEX.matchEntire(line)
        val toggledLine = if (match != null) {
            val prefix = match.groupValues[1]
            val isChecked = match.groupValues[2].equals("x", ignoreCase = true)
            val newMarker = if (isChecked) " " else "x"
            "$prefix[$newMarker] ${match.groupValues[3]}"
        } else {
            line
        }
        if (toggledLine == line) {
            return Result.success(Unit)
        }
        lines[lineIndex] = toggledLine
        val updatedBody = lines.joinToString("\n")
        val updatedChecklist = parseChecklist(updatedBody)
        val updatedPlain = buildPlainText(updatedBody)
        val now = System.currentTimeMillis()
        val updatedPreview = buildPreviewText(
            title = details.item.title,
            plainText = updatedPlain,
            attachments = details.attachments.map { it.toDomainModel() },
            itemType = details.item.itemType
        )

        noteContentDao.upsertNoteContent(
            note.copy(
                bodyMarkdown = updatedBody,
                plainText = updatedPlain,
                checklistJson = updatedChecklist.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) },
                wordCount = countWords(updatedPlain),
                updatedAt = now
            )
        )
        informationItemDao.updateItemSummary(
            id = itemId,
            title = details.item.title,
            previewText = updatedPreview,
            priority = details.item.priority,
            itemType = details.item.itemType,
            updatedAt = now,
            editedAt = now
        )
        return Result.success(Unit)
    }

    override suspend fun moveItemsToSpace(itemIds: List<String>, targetSpaceId: String): Result<Unit> {
        if (itemIds.isEmpty()) return Result.success(Unit)
        spaceRepository.getSpaceById(targetSpaceId)
            ?: return Result.failure(IllegalArgumentException("Target space not found"))
        informationItemDao.moveItemsToSpace(
            itemIds = itemIds,
            targetSpaceId = targetSpaceId,
            updatedAt = System.currentTimeMillis()
        )
        return Result.success(Unit)
    }

    override suspend fun togglePinItem(itemId: String, isPinned: Boolean) {
        informationItemDao.updatePinned(
            id = itemId,
            isPinned = isPinned,
            updatedAt = System.currentTimeMillis()
        )
    }

    override suspend fun toggleFavoriteItem(itemId: String, isFavorite: Boolean) {
        informationItemDao.updateFavorite(
            id = itemId,
            isFavorite = isFavorite,
            updatedAt = System.currentTimeMillis()
        )
    }

    override suspend fun setQuickReminder(
        itemId: String,
        triggerAtMillis: Long?,
        priority: String?
    ): Result<Unit> {
        val item = informationItemDao.getItemById(itemId)
            ?: return Result.failure(IllegalArgumentException("Item not found"))
        val now = System.currentTimeMillis()
        if (triggerAtMillis == null) {
            reminderPolicyDao.deletePolicyByItemId(itemId)
            alarmScheduler.cancelItemReminder(itemId)
            return Result.success(Unit)
        }
        val existing = reminderPolicyDao.getPolicyByItemId(itemId)
        val policy = ReminderPolicyEntity(
            id = existing?.id ?: "pol_${UUID.randomUUID()}",
            itemId = itemId,
            scheduleType = existing?.scheduleType ?: ReminderScheduleType.ONE_SHOT,
            nextTriggerAt = triggerAtMillis,
            recurrenceRule = existing?.recurrenceRule,
            priority = priority ?: existing?.priority ?: item.priority,
            deferralCount = existing?.deferralCount ?: 0,
            reviewCount = existing?.reviewCount ?: 0,
            dismissalCount = existing?.dismissalCount ?: 0,
            isDormant = false,
            isEnabled = true,
            lastTriggeredAt = existing?.lastTriggeredAt,
            lastReviewedAt = existing?.lastReviewedAt,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        reminderPolicyDao.upsertPolicy(policy)
        alarmScheduler.scheduleItemReminder(itemId, triggerAtMillis)
        return Result.success(Unit)
    }

    override suspend fun deleteItems(
        itemIds: List<String>,
        deleteOrphanFiles: Boolean
    ): Result<List<InformationItemModel>> {
        if (itemIds.isEmpty()) return Result.success(emptyList())
        val snapshots = itemIds.mapNotNull { getItemSync(it) }
        snapshots.forEach { alarmScheduler.cancelItemReminder(it.id) }
        val attachmentPaths = snapshots
            .flatMap { it.attachments }
            .map { it.localPath }
            .distinct()

        informationItemDao.deleteItemsByIds(itemIds)
        if (deleteOrphanFiles) {
            purgeOrphanedFiles(attachmentPaths)
        }
        return Result.success(snapshots)
    }

    override suspend fun purgeOrphanedFiles(localPaths: List<String>) {
        localPaths.distinct().forEach { path ->
            attachmentStorageRepository.deleteManagedFileIfOrphaned(path)
        }
    }

    override suspend fun restoreItems(items: List<InformationItemModel>): Result<Unit> {
        if (items.isEmpty()) return Result.success(Unit)
        val restoreBlock: suspend () -> Unit = {
            items.forEach { model ->
                val itemEntity = InformationItemEntity(
                    id = model.id,
                    spaceId = model.spaceId,
                    legacyMessageId = model.legacyMessageId,
                    itemType = model.itemType,
                    title = model.title,
                    previewText = model.previewText,
                    replyToItemId = model.replyToItemId,
                    priority = model.priority,
                    status = model.status,
                    isPinned = model.isPinned,
                    isFavorite = model.isFavorite,
                    createdAt = model.createdAt,
                    updatedAt = model.updatedAt,
                    editedAt = model.editedAt,
                    trashedAt = model.trashedAt
                )
                val noteEntity = NoteContentEntity(
                    itemId = model.id,
                    bodyMarkdown = model.bodyMarkdown,
                    plainText = model.plainText,
                    checklistJson = model.checklist.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) },
                    wordCount = model.wordCount,
                    updatedAt = model.updatedAt
                )
                val attachmentEntities = model.attachments.mapIndexed { idx, att ->
                    att.toEntity(itemId = model.id, sortOrder = idx, defaultCreatedAt = model.createdAt)
                }
                val policyEntity = model.reminderPolicy?.let { policy ->
                    ReminderPolicyEntity(
                        id = policy.id,
                        itemId = model.id,
                        scheduleType = policy.scheduleType,
                        nextTriggerAt = policy.nextTriggerAt,
                        recurrenceRule = policy.recurrenceRule,
                        priority = policy.priority,
                        deferralCount = policy.deferralCount,
                        reviewCount = policy.reviewCount,
                        dismissalCount = policy.dismissalCount,
                        isDormant = policy.isDormant,
                        isEnabled = policy.isEnabled,
                        lastTriggeredAt = policy.lastTriggeredAt,
                        lastReviewedAt = policy.lastReviewedAt,
                        createdAt = model.createdAt,
                        updatedAt = model.updatedAt
                    )
                }
                informationItemDao.upsertItemWithDetails(
                    item = itemEntity,
                    noteContent = noteEntity,
                    attachments = attachmentEntities,
                    reminderPolicy = policyEntity
                )
                val tagEntities = model.tags.map {
                    TagEntity(
                        id = it.id,
                        name = it.name.lowercase(Locale.ROOT),
                        colorToken = it.colorToken,
                        createdAt = model.createdAt
                    )
                }
                tagDao.replaceItemTags(itemId = model.id, tags = tagEntities, createdAt = model.createdAt)
            }
        }
        if (database != null) {
            database.withTransaction { restoreBlock() }
        } else {
            restoreBlock()
        }
        items.forEach { model ->
            val triggerAt = model.reminderPolicy?.takeIf { it.isEnabled }?.nextTriggerAt
            if (triggerAt != null) {
                alarmScheduler.scheduleItemReminder(model.id, triggerAt)
            }
        }
        return Result.success(Unit)
    }

    private suspend fun resolveReminderPolicyForCapture(
        itemId: String,
        spaceId: String,
        priority: String,
        explicitTriggerAt: Long?,
        explicitRecurrenceRule: String?,
        now: Long
    ): ReminderPolicyEntity? {
        if (explicitTriggerAt != null) {
            return ReminderPolicyEntity(
                id = "pol_${UUID.randomUUID()}",
                itemId = itemId,
                scheduleType = if (explicitRecurrenceRule != null) {
                    ReminderScheduleType.RECURRING
                } else {
                    ReminderScheduleType.ONE_SHOT
                },
                nextTriggerAt = explicitTriggerAt,
                recurrenceRule = explicitRecurrenceRule,
                priority = priority,
                isEnabled = true,
                createdAt = now,
                updatedAt = now
            )
        }
        val spaceDefault = spaceRepository.getSpaceById(spaceId)?.reminderDefault ?: return null
        if (spaceDefault.frequency == SpaceReminderFrequency.NONE) return null
        val nextTrigger = computeNextTriggerFromDefault(spaceDefault, now)
        return ReminderPolicyEntity(
            id = "pol_${UUID.randomUUID()}",
            itemId = itemId,
            scheduleType = ReminderScheduleType.RECURRING,
            nextTriggerAt = nextTrigger,
            recurrenceRule = spaceDefault.frequency.name,
            priority = priority,
            isEnabled = true,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun computeNextTriggerFromDefault(default: SpaceReminderDefault, nowMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, default.hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, default.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val stepDays = when (default.frequency) {
            SpaceReminderFrequency.DAILY -> 1
            SpaceReminderFrequency.WEEKLY -> 7
            SpaceReminderFrequency.CUSTOM_DAYS -> default.intervalDays.coerceAtLeast(1)
            SpaceReminderFrequency.NONE -> 1
        }
        if (cal.timeInMillis <= nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, stepDays)
        }
        return cal.timeInMillis
    }

    private fun resolveQuickItemType(
        text: String,
        title: String?,
        attachments: List<AttachmentModel>,
        checklist: List<ChecklistEntry>
    ): String {
        if (attachments.isNotEmpty()) {
            return attachmentItemType(attachments)
        }
        if (checklist.isNotEmpty()) {
            return ItemType.CHECKLIST
        }
        val trimmed = text.trim()
        if (trimmed.isNotEmpty() && URL_ONLY_REGEX.matches(trimmed)) {
            return ItemType.LINK
        }
        if (!title.isNullOrBlank() || trimmed.length > LONG_NOTE_THRESHOLD || trimmed.contains("\n#")) {
            return ItemType.NOTE
        }
        return ItemType.TEXT
    }

    private fun resolveNoteItemType(
        bodyMarkdown: String,
        checklist: List<ChecklistEntry>,
        attachments: List<AttachmentModel>
    ): String {
        val nonEmptyLines = bodyMarkdown.lines().filter { it.isNotBlank() }
        if (checklist.isNotEmpty() && checklist.size == nonEmptyLines.size) {
            return ItemType.CHECKLIST
        }
        if (bodyMarkdown.isBlank() && attachments.isNotEmpty()) {
            return attachmentItemType(attachments)
        }
        return ItemType.NOTE
    }

    private fun attachmentItemType(attachments: List<AttachmentModel>): String {
        val kinds = attachments.map { it.kind }.toSet()
        return when {
            AttachmentKind.VOICE in kinds || AttachmentKind.AUDIO in kinds -> ItemType.VOICE
            AttachmentKind.IMAGE in kinds -> ItemType.IMAGE
            AttachmentKind.VIDEO in kinds -> ItemType.VIDEO
            AttachmentKind.PDF in kinds -> ItemType.PDF
            AttachmentKind.DOCUMENT in kinds -> ItemType.DOCUMENT
            else -> ItemType.FILE
        }
    }

    private fun parseChecklist(markdown: String): List<ChecklistEntry> {
        if (markdown.isBlank()) return emptyList()
        val entries = mutableListOf<ChecklistEntry>()
        markdown.split("\n").forEachIndexed { index, line ->
            val match = CHECKLIST_LINE_REGEX.matchEntire(line)
            if (match != null) {
                entries += ChecklistEntry(
                    lineIndex = index,
                    text = match.groupValues[3].trim(),
                    isChecked = match.groupValues[2].equals("x", ignoreCase = true)
                )
            }
        }
        return entries
    }

    private fun buildPlainText(markdown: String): String {
        if (markdown.isBlank()) return ""
        return markdown
            .replace(INLINE_ATTACHMENT_REGEX, "$1")
            .replace(MARKDOWN_LINK_REGEX, "$1")
            .replace(HEADING_PREFIX_REGEX, "")
            .replace(CODE_FENCE_REGEX, "")
            .trim()
    }

    private fun buildPreviewText(
        title: String?,
        plainText: String,
        attachments: List<AttachmentModel>,
        itemType: String
    ): String {
        if (plainText.isNotBlank()) return plainText.take(PREVIEW_MAX_CHARS)
        if (!title.isNullOrBlank()) return title.take(PREVIEW_MAX_CHARS)
        val firstAttachmentName = attachments.firstOrNull()?.displayName
        if (!firstAttachmentName.isNullOrBlank()) return firstAttachmentName.take(PREVIEW_MAX_CHARS)
        return when (itemType) {
            ItemType.VOICE -> "Voice message"
            ItemType.IMAGE -> "Image"
            ItemType.VIDEO -> "Video"
            ItemType.PDF -> "PDF document"
            ItemType.DOCUMENT -> "Document"
            ItemType.FILE -> "File"
            else -> ""
        }
    }

    private fun countWords(text: String): Int {
        if (text.isBlank()) return 0
        return text.trim().split(WHITESPACE_REGEX).count { it.isNotEmpty() }
    }

    private fun extractTagEntities(
        text: String,
        explicitTags: List<String>,
        createdAt: Long
    ): List<TagEntity> {
        val extracted = HASHTAG_REGEX.findAll(text)
            .map { it.groupValues[1].lowercase(Locale.ROOT) }
        val explicit = explicitTags
            .asSequence()
            .map { it.trim().removePrefix("#").lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }

        return (extracted + explicit)
            .distinct()
            .map { tagName ->
                TagEntity(
                    id = "tag_$tagName",
                    name = tagName,
                    colorToken = null,
                    createdAt = createdAt
                )
            }
            .toList()
    }

    private fun InformationItemWithDetails.toDomainModel(): InformationItemModel {
        val body = noteContent?.bodyMarkdown.orEmpty()
        val checklist = noteContent?.checklistJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<List<ChecklistEntry>>(raw) }.getOrNull()
        } ?: parseChecklist(body)
        return InformationItemModel(
            id = item.id,
            spaceId = item.spaceId,
            legacyMessageId = item.legacyMessageId,
            itemType = item.itemType,
            title = item.title,
            previewText = item.previewText,
            bodyMarkdown = body,
            plainText = noteContent?.plainText ?: body,
            checklist = checklist,
            wordCount = noteContent?.wordCount ?: countWords(body),
            replyToItemId = item.replyToItemId,
            priority = item.priority,
            status = item.status,
            isPinned = item.isPinned,
            isFavorite = item.isFavorite,
            attachments = attachments
                .sortedWith(compareBy<AttachmentEntity> { it.sortOrder }.thenBy { it.createdAt })
                .map { it.toDomainModel() },
            tags = tags.sortedBy { it.name }.map { TagModel(id = it.id, name = it.name, colorToken = it.colorToken) },
            reminderPolicy = reminderPolicy?.toDomainModel(),
            createdAt = item.createdAt,
            updatedAt = item.updatedAt,
            editedAt = item.editedAt,
            trashedAt = item.trashedAt
        )
    }

    private fun InformationItemEntity.toFallbackModel(
        noteContent: NoteContentEntity,
        attachments: List<AttachmentEntity>,
        tags: List<TagEntity>,
        reminderPolicy: ReminderPolicyEntity?
    ): InformationItemModel = InformationItemModel(
        id = id,
        spaceId = spaceId,
        legacyMessageId = legacyMessageId,
        itemType = itemType,
        title = title,
        previewText = previewText,
        bodyMarkdown = noteContent.bodyMarkdown,
        plainText = noteContent.plainText,
        checklist = parseChecklist(noteContent.bodyMarkdown),
        wordCount = noteContent.wordCount,
        replyToItemId = replyToItemId,
        priority = priority,
        status = status,
        isPinned = isPinned,
        isFavorite = isFavorite,
        attachments = attachments.map { it.toDomainModel() },
        tags = tags.map { TagModel(id = it.id, name = it.name, colorToken = it.colorToken) },
        reminderPolicy = reminderPolicy?.toDomainModel(),
        createdAt = createdAt,
        updatedAt = updatedAt,
        editedAt = editedAt,
        trashedAt = trashedAt
    )

    private fun AttachmentEntity.toDomainModel(): AttachmentModel = AttachmentModel(
        id = id,
        itemId = itemId,
        kind = kind,
        localPath = localPath,
        mimeType = mimeType,
        displayName = displayName,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        waveform = waveformJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<List<Float>>(raw) }.getOrDefault(emptyList())
        }.orEmpty(),
        sha256 = sha256,
        sortOrder = sortOrder,
        createdAt = createdAt
    )

    private fun AttachmentModel.toEntity(
        itemId: String,
        sortOrder: Int,
        defaultCreatedAt: Long
    ): AttachmentEntity = AttachmentEntity(
        id = id.ifBlank { "att_${UUID.randomUUID()}" },
        itemId = itemId,
        kind = kind,
        localPath = localPath,
        mimeType = mimeType,
        displayName = displayName,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        waveformJson = waveform.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) },
        sha256 = sha256,
        sortOrder = sortOrder,
        createdAt = if (createdAt > 0L) createdAt else defaultCreatedAt
    )

    private fun ReminderPolicyEntity.toDomainModel(): ReminderPolicyModel = ReminderPolicyModel(
        id = id,
        itemId = itemId,
        scheduleType = scheduleType,
        nextTriggerAt = nextTriggerAt,
        recurrenceRule = recurrenceRule,
        priority = priority,
        deferralCount = deferralCount,
        reviewCount = reviewCount,
        dismissalCount = dismissalCount,
        isDormant = isDormant,
        isEnabled = isEnabled,
        lastTriggeredAt = lastTriggeredAt,
        lastReviewedAt = lastReviewedAt
    )

    override fun observeAllItemsWithDetails(): Flow<List<InformationItemModel>> {
        return informationItemDao.observeAllItemsWithDetails()
            .map { list -> list.map { it.toDomainModel() } }
    }

    override suspend fun setItemPriority(itemId: String, priority: String) {
        informationItemDao.updatePriority(itemId, priority, System.currentTimeMillis())
    }

    override suspend fun archiveItems(itemIds: List<String>): Result<Unit> = runCatching {
        if (itemIds.isEmpty()) return@runCatching
        informationItemDao.updateStatusForIds(
            itemIds = itemIds,
            status = ItemStatus.ARCHIVED,
            updatedAt = System.currentTimeMillis(),
            trashedAt = null
        )
    }

    override suspend fun unarchiveItems(itemIds: List<String>): Result<Unit> = runCatching {
        if (itemIds.isEmpty()) return@runCatching
        informationItemDao.updateStatusForIds(
            itemIds = itemIds,
            status = ItemStatus.ACTIVE,
            updatedAt = System.currentTimeMillis(),
            trashedAt = null
        )
    }

    override suspend fun trashItems(itemIds: List<String>): Result<Unit> = runCatching {
        if (itemIds.isEmpty()) return@runCatching
        val now = System.currentTimeMillis()
        informationItemDao.updateStatusForIds(
            itemIds = itemIds,
            status = ItemStatus.TRASHED,
            updatedAt = now,
            trashedAt = now
        )
    }

    override suspend fun restoreFromTrash(itemIds: List<String>): Result<Unit> = runCatching {
        if (itemIds.isEmpty()) return@runCatching
        informationItemDao.updateStatusForIds(
            itemIds = itemIds,
            status = ItemStatus.ACTIVE,
            updatedAt = System.currentTimeMillis(),
            trashedAt = null
        )
    }

    override fun observeAllTags(): Flow<List<TagModel>> {
        return tagDao.getAllTags().map { list ->
            list.map { TagModel(id = it.id, name = it.name, colorToken = it.colorToken) }
        }
    }

    override suspend fun renameTag(tagId: String, newName: String): Result<Unit> = runCatching {
        val cleaned = newName.trim().lowercase(Locale.ROOT).removePrefix("#")
        require(cleaned.isNotEmpty()) { "Tag name cannot be empty" }
        val existing = tagDao.getTagByName(cleaned)
        if (existing != null && existing.id != tagId) {
            throw IllegalArgumentException("A tag named '#$cleaned' already exists")
        }
        tagDao.renameTag(tagId, cleaned)
    }

    override suspend fun deleteTag(tagId: String): Result<Unit> = runCatching {
        tagDao.deleteTagById(tagId)
    }

    companion object {
        private const val PREVIEW_MAX_CHARS = 200
        private const val LONG_NOTE_THRESHOLD = 280
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val HASHTAG_REGEX = Regex("""#(\w+)""")
        private val URL_ONLY_REGEX = Regex("""^https?://\S+$""", RegexOption.IGNORE_CASE)
        private val CHECKLIST_LINE_REGEX = Regex("""^(\s*[-*+]\s+)\[(\s|[xX])]\s*(.*)$""")
        private val INLINE_ATTACHMENT_REGEX = Regex("""!?\[([^]]*)]\(attachment://[^)]+\)""")
        private val MARKDOWN_LINK_REGEX = Regex("""\[([^]]+)]\(([^)]+)\)""")
        private val HEADING_PREFIX_REGEX = Regex("""^#{1,6}\s+""", RegexOption.MULTILINE)
        private val CODE_FENCE_REGEX = Regex("""```[^\n]*\n?""")
    }
}
