package com.iremindme.app.domain.organization

import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.LibraryFilter
import java.util.Locale

data class LibraryQuery(
    val filter: LibraryFilter = LibraryFilter.ALL,
    val searchText: String = "",
    val spaceId: String? = null,
    val tagName: String? = null,
    val priority: String? = null
)

object LibrarySearchFilter {
    fun filter(
        items: List<InformationItemModel>,
        query: LibraryQuery
    ): List<InformationItemModel> {
        val needle = query.searchText.trim().lowercase(Locale.ROOT)
        val normalizedTag = query.tagName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

        return items.filter { item ->
            matchesFilter(item, query.filter) &&
                (query.spaceId == null || item.spaceId == query.spaceId) &&
                (query.priority == null || item.priority == query.priority) &&
                (normalizedTag == null || item.tags.any { it.name.lowercase(Locale.ROOT) == normalizedTag }) &&
                (needle.isEmpty() || matchesSearchText(item, needle))
        }.sortedWith(
            compareByDescending<InformationItemModel> { it.isPinned }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.createdAt }
        )
    }

    private fun matchesFilter(item: InformationItemModel, filter: LibraryFilter): Boolean {
        return when (filter) {
            LibraryFilter.ALL -> item.status == ItemStatus.ACTIVE
            LibraryFilter.NOTES -> item.status == ItemStatus.ACTIVE &&
                (item.itemType == ItemType.NOTE || item.itemType == ItemType.CHECKLIST || item.itemType == ItemType.TEXT)
            LibraryFilter.DOCUMENTS -> item.status == ItemStatus.ACTIVE && (
                item.itemType == ItemType.PDF ||
                    item.itemType == ItemType.DOCUMENT ||
                    item.itemType == ItemType.FILE ||
                    item.attachments.any {
                        it.kind == AttachmentKind.PDF ||
                            it.kind == AttachmentKind.DOCUMENT ||
                            it.kind == AttachmentKind.FILE
                    }
                )
            LibraryFilter.IMAGES -> item.status == ItemStatus.ACTIVE && (
                item.itemType == ItemType.IMAGE ||
                    item.attachments.any { it.kind == AttachmentKind.IMAGE }
                )
            LibraryFilter.VIDEOS -> item.status == ItemStatus.ACTIVE && (
                item.itemType == ItemType.VIDEO ||
                    item.attachments.any { it.kind == AttachmentKind.VIDEO }
                )
            LibraryFilter.AUDIO -> item.status == ItemStatus.ACTIVE && (
                item.itemType == ItemType.VOICE ||
                    item.attachments.any { it.kind == AttachmentKind.VOICE || it.kind == AttachmentKind.AUDIO }
                )
            LibraryFilter.LINKS -> item.status == ItemStatus.ACTIVE && (
                item.itemType == ItemType.LINK ||
                    item.previewText.contains("http://", ignoreCase = true) ||
                    item.previewText.contains("https://", ignoreCase = true) ||
                    item.plainText.contains("http://", ignoreCase = true) ||
                    item.plainText.contains("https://", ignoreCase = true)
                )
            LibraryFilter.FAVORITES -> item.status == ItemStatus.ACTIVE && item.isFavorite
            LibraryFilter.ARCHIVED -> item.status == ItemStatus.ARCHIVED
            LibraryFilter.TRASH -> item.status == ItemStatus.TRASHED
        }
    }

    private fun matchesSearchText(item: InformationItemModel, needle: String): Boolean {
        if (item.title?.lowercase(Locale.ROOT)?.contains(needle) == true) return true
        if (item.previewText.lowercase(Locale.ROOT).contains(needle)) return true
        if (item.plainText.lowercase(Locale.ROOT).contains(needle)) return true
        if (item.bodyMarkdown.lowercase(Locale.ROOT).contains(needle)) return true
        if (item.tags.any { it.name.lowercase(Locale.ROOT).contains(needle) }) return true
        if (item.attachments.any { it.displayName?.lowercase(Locale.ROOT)?.contains(needle) == true }) return true
        return false
    }
}
