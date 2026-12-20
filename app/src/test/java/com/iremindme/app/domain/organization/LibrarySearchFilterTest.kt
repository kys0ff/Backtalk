package com.iremindme.app.domain.organization

import com.iremindme.app.domain.model.AttachmentKind
import com.iremindme.app.domain.model.AttachmentModel
import com.iremindme.app.domain.model.InformationItemModel
import com.iremindme.app.domain.model.ItemPriority
import com.iremindme.app.domain.model.ItemStatus
import com.iremindme.app.domain.model.ItemType
import com.iremindme.app.domain.model.LibraryFilter
import com.iremindme.app.domain.model.TagModel
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySearchFilterTest {

    private fun item(
        id: String,
        spaceId: String = "inbox",
        itemType: String = ItemType.NOTE,
        title: String? = null,
        previewText: String = "preview $id",
        plainText: String = "",
        priority: String = ItemPriority.NORMAL,
        status: String = ItemStatus.ACTIVE,
        isPinned: Boolean = false,
        isFavorite: Boolean = false,
        tags: List<String> = emptyList(),
        attachments: List<AttachmentModel> = emptyList(),
        updatedAt: Long = 100L
    ) = InformationItemModel(
        id = id,
        spaceId = spaceId,
        itemType = itemType,
        title = title,
        previewText = previewText,
        plainText = plainText,
        priority = priority,
        status = status,
        isPinned = isPinned,
        isFavorite = isFavorite,
        tags = tags.map { TagModel(id = "tag_$it", name = it) },
        attachments = attachments,
        createdAt = updatedAt,
        updatedAt = updatedAt
    )

    private val dataset = listOf(
        item(id = "note1", itemType = ItemType.NOTE, title = "Architecture", tags = listOf("work", "design"), isFavorite = true, priority = ItemPriority.HIGH, updatedAt = 10),
        item(id = "doc1", itemType = ItemType.PDF, previewText = "Tax PDF", attachments = listOf(AttachmentModel(id = "a1", kind = AttachmentKind.PDF, localPath = "/tmp/tax.pdf", displayName = "tax-2026.pdf")), updatedAt = 20),
        item(id = "img1", itemType = ItemType.IMAGE, previewText = "Whiteboard", updatedAt = 30),
        item(id = "vid1", itemType = ItemType.VIDEO, previewText = "Demo clip", updatedAt = 40),
        item(id = "aud1", itemType = ItemType.VOICE, previewText = "Voice memo", updatedAt = 50),
        item(id = "lnk1", itemType = ItemType.LINK, previewText = "https://developer.android.com", updatedAt = 60),
        item(id = "arch1", status = ItemStatus.ARCHIVED, previewText = "Old draft", updatedAt = 70),
        item(id = "trsh1", status = ItemStatus.TRASHED, previewText = "Deleted note", priority = ItemPriority.DORMANT, updatedAt = 80),
        item(id = "pin1", spaceId = "personal", itemType = ItemType.TEXT, previewText = "Pinned item", isPinned = true, updatedAt = 5)
    )

    @Test
    fun `ALL returns only active items ordered with pinned first`() {
        val result = LibrarySearchFilter.filter(dataset, LibraryQuery(filter = LibraryFilter.ALL))
        assertEquals(7, result.size)
        assertEquals("pin1", result.first().id)
    }

    @Test
    fun `type filters isolate notes documents images videos audio and links`() {
        assertEquals(listOf("pin1", "note1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.NOTES)).map { it.id })
        assertEquals(listOf("doc1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.DOCUMENTS)).map { it.id })
        assertEquals(listOf("img1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.IMAGES)).map { it.id })
        assertEquals(listOf("vid1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.VIDEOS)).map { it.id })
        assertEquals(listOf("aud1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.AUDIO)).map { it.id })
        assertEquals(listOf("lnk1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.LINKS)).map { it.id })
    }

    @Test
    fun `status filters separate favorites archived and trash`() {
        assertEquals(listOf("note1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.FAVORITES)).map { it.id })
        assertEquals(listOf("arch1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.ARCHIVED)).map { it.id })
        assertEquals(listOf("trsh1"), LibrarySearchFilter.filter(dataset, LibraryQuery(LibraryFilter.TRASH)).map { it.id })
    }

    @Test
    fun `search matches title tags and attachment names case-insensitively`() {
        assertEquals(listOf("note1"), LibrarySearchFilter.filter(dataset, LibraryQuery(searchText = "ARCHITECT")).map { it.id })
        assertEquals(listOf("note1"), LibrarySearchFilter.filter(dataset, LibraryQuery(searchText = "design")).map { it.id })
        assertEquals(listOf("doc1"), LibrarySearchFilter.filter(dataset, LibraryQuery(searchText = "tax-2026")).map { it.id })
    }

    @Test
    fun `tag priority and space scoping work together`() {
        val result = LibrarySearchFilter.filter(
            dataset,
            LibraryQuery(
                filter = LibraryFilter.ALL,
                spaceId = "inbox",
                tagName = "WORK",
                priority = ItemPriority.HIGH
            )
        )
        assertEquals(listOf("note1"), result.map { it.id })
    }
}
