package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.iremindme.app.data.local.entity.CommandRouteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CommandRouteDao {
    @Query("SELECT * FROM command_routes ORDER BY source ASC, conversationKey ASC")
    fun observeAll(): Flow<List<CommandRouteEntity>>

    @Query("SELECT * FROM command_routes WHERE isEnabled = 1")
    suspend fun getEnabledSync(): List<CommandRouteEntity>

    @Query(
        "SELECT * FROM command_routes WHERE source = :source AND conversationKey = :conversationKey AND isEnabled = 1 LIMIT 1"
    )
    suspend fun findRoute(source: String, conversationKey: String): CommandRouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(route: CommandRouteEntity)

    @Query("UPDATE command_routes SET isEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM command_routes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM command_routes")
    suspend fun deleteAll()
}
