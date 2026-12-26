package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.ReviewEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReviewEventDao {
    @Query("SELECT * FROM review_events WHERE itemId = :itemId ORDER BY occurredAt DESC")
    fun observeEventsForItem(itemId: String): Flow<List<ReviewEventEntity>>

    @Query("SELECT * FROM review_events WHERE itemId = :itemId ORDER BY occurredAt DESC")
    suspend fun getEventsForItemSync(itemId: String): List<ReviewEventEntity>

    @Query("SELECT * FROM review_events ORDER BY occurredAt DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int = 100): Flow<List<ReviewEventEntity>>

    @Query("SELECT * FROM review_events ORDER BY occurredAt DESC")
    suspend fun getAllEventsSync(): List<ReviewEventEntity>

    @Upsert
    suspend fun insertEvent(event: ReviewEventEntity)

    @Upsert
    suspend fun insertEvents(events: List<ReviewEventEntity>)

    @Query("DELETE FROM review_events WHERE itemId = :itemId")
    suspend fun deleteEventsForItem(itemId: String)
}
