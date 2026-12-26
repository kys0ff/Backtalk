package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.ReminderPolicyEntity
import com.iremindme.app.data.local.entity.ReviewEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderPolicyDao {
    @Query("SELECT * FROM reminder_policies WHERE itemId = :itemId LIMIT 1")
    suspend fun getPolicyByItemId(itemId: String): ReminderPolicyEntity?

    @Query("SELECT * FROM reminder_policies WHERE id = :id")
    suspend fun getPolicyById(id: String): ReminderPolicyEntity?

    @Query("SELECT * FROM reminder_policies WHERE isEnabled = 1 ORDER BY nextTriggerAt ASC")
    fun observeEnabledPolicies(): Flow<List<ReminderPolicyEntity>>

    @Query("SELECT * FROM reminder_policies WHERE isDormant = 1 ORDER BY updatedAt DESC")
    fun observeDormantPolicies(): Flow<List<ReminderPolicyEntity>>

    @Query("SELECT * FROM reminder_policies WHERE isEnabled = 1 AND nextTriggerAt <= :untilTimestamp ORDER BY nextTriggerAt ASC")
    suspend fun getDuePoliciesSync(untilTimestamp: Long): List<ReminderPolicyEntity>

    @Query("SELECT * FROM reminder_policies WHERE isEnabled = 1")
    suspend fun getEnabledPoliciesSync(): List<ReminderPolicyEntity>

    @Query("SELECT * FROM reminder_policies")
    suspend fun getAllPoliciesSync(): List<ReminderPolicyEntity>

    @Upsert
    suspend fun upsertPolicy(policy: ReminderPolicyEntity)

    @Upsert
    suspend fun upsertPolicies(policies: List<ReminderPolicyEntity>)

    @Upsert
    suspend fun insertReviewEvent(event: ReviewEventEntity)

    @Query("SELECT COUNT(*) FROM review_events WHERE idempotencyKey = :idempotencyKey")
    suspend fun countEventsWithIdempotencyKey(idempotencyKey: String): Int

    @Transaction
    suspend fun recordReviewAndUpdatePolicy(
        event: ReviewEventEntity,
        updatedPolicy: ReminderPolicyEntity
    ) {
        val key = event.idempotencyKey
        if (key != null && countEventsWithIdempotencyKey(key) > 0) {
            return
        }
        upsertPolicy(updatedPolicy)
        insertReviewEvent(event)
    }

    @Query("DELETE FROM reminder_policies WHERE id = :id")
    suspend fun deletePolicyById(id: String)

    @Query("DELETE FROM reminder_policies WHERE itemId = :itemId")
    suspend fun deletePolicyByItemId(itemId: String)

    @Query("UPDATE reminder_policies SET lastTriggeredAt = :triggeredAt, updatedAt = :updatedAt WHERE itemId = :itemId")
    suspend fun markTriggered(itemId: String, triggeredAt: Long, updatedAt: Long)
}
