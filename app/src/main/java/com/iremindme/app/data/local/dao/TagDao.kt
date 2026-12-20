package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.iremindme.app.data.local.entity.ItemTagEntity
import com.iremindme.app.data.local.entity.TagEntity
import java.util.Locale
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun getAllTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    suspend fun getAllTagsSync(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getTagByName(name: String): TagEntity?

    @Query("SELECT * FROM tags WHERE name IN (:names)")
    suspend fun getTagsByNamesSync(names: List<String>): List<TagEntity>

    @Query(
        "SELECT t.* FROM tags t " +
            "INNER JOIN item_tags it ON t.id = it.tagId " +
            "WHERE it.itemId = :itemId ORDER BY t.name ASC"
    )
    suspend fun getTagsForItemSync(itemId: String): List<TagEntity>

    @Query(
        "SELECT t.* FROM tags t " +
            "INNER JOIN item_tags it ON t.id = it.tagId " +
            "WHERE it.itemId = :itemId ORDER BY t.name ASC"
    )
    fun observeTagsForItem(itemId: String): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagIgnore(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagsIgnore(tags: List<TagEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItemTags(itemTags: List<ItemTagEntity>)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId")
    suspend fun deleteItemTagsForItem(itemId: String)

    @Transaction
    suspend fun replaceItemTags(
        itemId: String,
        tags: List<TagEntity>,
        createdAt: Long
    ) {
        deleteItemTagsForItem(itemId)
        if (tags.isEmpty()) return
        val normalizedTags = tags
            .map { it.copy(name = it.name.lowercase(Locale.ROOT)) }
            .distinctBy { it.name }
        insertTagsIgnore(normalizedTags)
        val persistedTags = getTagsByNamesSync(normalizedTags.map { it.name })
        val links = persistedTags.map { tag ->
            ItemTagEntity(
                itemId = itemId,
                tagId = tag.id,
                createdAt = createdAt
            )
        }
        if (links.isNotEmpty()) {
            insertItemTags(links)
        }
    }

    @Query("UPDATE tags SET name = :newName WHERE id = :id")
    suspend fun renameTag(id: String, newName: String)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTagById(id: String)
}
