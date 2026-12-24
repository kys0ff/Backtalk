package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.iremindme.app.data.local.entity.CapturedMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CapturedMessageDao {

    @Query("SELECT * FROM captured_messages WHERE source IN (:sources) ORDER BY receivedAt DESC LIMIT 500")
    fun observeBySources(sources: List<String>): Flow<List<CapturedMessageEntity>>

    @Query(
        """
        SELECT * FROM captured_messages
        WHERE source IN (:sources)
          AND (body LIKE '%' || :query || '%' OR sender LIKE '%' || :query || '%' OR conversationTitle LIKE '%' || :query || '%')
        ORDER BY receivedAt DESC
        LIMIT 500
        """
    )
    fun searchBySources(sources: List<String>, query: String): Flow<List<CapturedMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: CapturedMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(messages: List<CapturedMessageEntity>)

    @Query("UPDATE captured_messages SET isSavedToVault = 1, savedItemId = :itemId WHERE id = :id")
    suspend fun markSaved(id: String, itemId: String)

    @Query("UPDATE captured_messages SET reminderItemId = :itemId WHERE id = :id")
    suspend fun markReminderSet(id: String, itemId: String)

    @Query("DELETE FROM captured_messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM captured_messages WHERE source IN (:sources)")
    suspend fun deleteBySources(sources: List<String>)

    @Query("DELETE FROM captured_messages")
    suspend fun deleteAll()
}
