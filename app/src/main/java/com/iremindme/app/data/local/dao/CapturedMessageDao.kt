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

    @Query("UPDATE captured_messages SET isStarred = :isStarred WHERE id = :id")
    suspend fun setStarred(id: String, isStarred: Boolean)

    @Query("UPDATE captured_messages SET matchedRuleId = :ruleId, matchReason = :reason WHERE id = :id")
    suspend fun setRuleMatch(id: String, ruleId: String?, reason: String?)

    @Query("UPDATE captured_messages SET commandTier = :tier WHERE id = :id")
    suspend fun setCommandTier(id: String, tier: String?)

    @Query("SELECT * FROM captured_messages WHERE isStarred = 1 ORDER BY receivedAt DESC LIMIT :limit OFFSET :offset")
    fun observeStarred(limit: Int = 200, offset: Int = 0): Flow<List<CapturedMessageEntity>>

    @Query("SELECT * FROM captured_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CapturedMessageEntity?

    @Query("SELECT * FROM captured_messages WHERE source IN (:sources) ORDER BY receivedAt DESC")
    suspend fun getBySourcesSync(sources: List<String>): List<CapturedMessageEntity>

    @Query("DELETE FROM captured_messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM captured_messages WHERE source IN (:sources)")
    suspend fun deleteBySources(sources: List<String>)

    @Query("SELECT * FROM captured_messages ORDER BY receivedAt DESC")
    suspend fun getAllSync(): List<CapturedMessageEntity>

    @Query("DELETE FROM captured_messages")
    suspend fun deleteAll()
}
