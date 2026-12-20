package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.iremindme.app.data.local.entity.ItemTagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemTagDao {
    @Query("SELECT * FROM item_tags WHERE itemId = :itemId")
    fun observeItemTagsForItem(itemId: String): Flow<List<ItemTagEntity>>

    @Query("SELECT * FROM item_tags WHERE itemId = :itemId")
    suspend fun getItemTagsForItemSync(itemId: String): List<ItemTagEntity>

    @Query("SELECT * FROM item_tags WHERE tagId = :tagId")
    suspend fun getItemTagsForTagSync(tagId: String): List<ItemTagEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItemTag(itemTag: ItemTagEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItemTags(itemTags: List<ItemTagEntity>)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId")
    suspend fun deleteByItemId(itemId: String)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId AND tagId = :tagId")
    suspend fun deleteItemTag(itemId: String, tagId: String)
}
