package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.iremindme.app.data.local.entity.RecurringPaymentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringPaymentDao {
    @Query("SELECT * FROM recurring_payments ORDER BY isActive DESC, CASE WHEN nextRenewalAt IS NULL THEN 1 ELSE 0 END ASC, nextRenewalAt ASC")
    fun observeAll(): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments WHERE isActive = 1 ORDER BY CASE WHEN nextRenewalAt IS NULL THEN 1 ELSE 0 END ASC, nextRenewalAt ASC")
    fun observeActive(): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments WHERE isActive = 1 AND nextRenewalAt IS NOT NULL AND nextRenewalAt <= :beforeMs ORDER BY nextRenewalAt ASC")
    fun observeDueBefore(beforeMs: Long): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecurringPaymentEntity?

    @Query("SELECT * FROM recurring_payments ORDER BY createdAt ASC")
    suspend fun getAllSync(): List<RecurringPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(payment: RecurringPaymentEntity)

    @Query("UPDATE recurring_payments SET isActive = :isActive, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setActive(id: String, isActive: Boolean, updatedAt: Long)

    @Query("DELETE FROM recurring_payments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM recurring_payments")
    suspend fun deleteAll()
}
