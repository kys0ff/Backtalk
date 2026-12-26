package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.SpacePolicyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SpacePolicyDao {
    @Query("SELECT * FROM space_policies WHERE spaceId = :spaceId LIMIT 1")
    suspend fun getPolicyBySpaceId(spaceId: String): SpacePolicyEntity?

    @Query("SELECT * FROM space_policies WHERE spaceId = :spaceId LIMIT 1")
    fun observePolicyBySpaceId(spaceId: String): Flow<SpacePolicyEntity?>

    @Query("SELECT * FROM space_policies")
    fun observeAllPolicies(): Flow<List<SpacePolicyEntity>>

    @Query("SELECT * FROM space_policies")
    suspend fun getAllPoliciesSync(): List<SpacePolicyEntity>

    @Upsert
    suspend fun upsertPolicy(policy: SpacePolicyEntity)

    @Query("DELETE FROM space_policies WHERE spaceId = :spaceId")
    suspend fun deletePolicyBySpaceId(spaceId: String)
}
