package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.iremindme.app.data.local.entity.MessageRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageRuleDao {
    @Query("SELECT * FROM message_rules ORDER BY priorityOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<MessageRuleEntity>>

    @Query("SELECT * FROM message_rules WHERE isEnabled = 1 ORDER BY priorityOrder ASC, createdAt ASC")
    suspend fun getEnabledSync(): List<MessageRuleEntity>

    @Query("SELECT * FROM message_rules ORDER BY priorityOrder ASC, createdAt ASC")
    suspend fun getAllSync(): List<MessageRuleEntity>

    @Query("SELECT * FROM message_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MessageRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: MessageRuleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(rules: List<MessageRuleEntity>)

    @Update
    suspend fun update(rule: MessageRuleEntity)

    @Query("UPDATE message_rules SET isEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long)

    @Query("UPDATE message_rules SET priorityOrder = :order, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setPriorityOrder(id: String, order: Int, updatedAt: Long)

    @Transaction
    suspend fun reorder(orderedIds: List<String>, updatedAt: Long) {
        orderedIds.forEachIndexed { index, id ->
            setPriorityOrder(id, index, updatedAt)
        }
    }

    @Query("DELETE FROM message_rules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM message_rules")
    suspend fun deleteAll()
}
