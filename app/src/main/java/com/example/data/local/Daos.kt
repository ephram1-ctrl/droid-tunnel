package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY isFavorite DESC, groupName ASC, name ASC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(server: ServerEntity): Long

    @Update
    suspend fun update(server: ServerEntity)

    @Delete
    suspend fun delete(server: ServerEntity)

    @Query("UPDATE servers SET lastLatencyMs = :latencyMs, lastTestedAt = :testedAt WHERE id = :id")
    suspend fun updateLatency(id: Long, latencyMs: Long, testedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM servers WHERE subscriptionId = :subscriptionId")
    suspend fun deleteBySubscription(subscriptionId: Long)
}

@Dao
interface ConfigDao {
    @Query("SELECT * FROM configs ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ConfigEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(config: ConfigEntity): Long

    @Update
    suspend fun update(config: ConfigEntity)

    @Delete
    suspend fun delete(config: ConfigEntity)
}

@Dao
interface PayloadTemplateDao {
    @Query("SELECT * FROM payload_templates ORDER BY isPreset ASC, updatedAt DESC")
    fun observeAll(): Flow<List<PayloadTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(template: PayloadTemplateEntity): Long

    @Update
    suspend fun update(template: PayloadTemplateEntity)

    @Delete
    suspend fun delete(template: PayloadTemplateEntity)

    @Query("SELECT COUNT(*) FROM payload_templates WHERE isPreset = 1")
    suspend fun countPresets(): Int
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY lastUpdatedAt DESC, name ASC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(sub: SubscriptionEntity): Long

    @Update
    suspend fun update(sub: SubscriptionEntity)

    @Delete
    suspend fun delete(sub: SubscriptionEntity)
}

@Dao
interface RequestHistoryDao {
    @Query("SELECT * FROM request_history ORDER BY createdAt DESC LIMIT 50")
    fun observeRecent(): Flow<List<RequestHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: RequestHistoryEntity)

    @Query("DELETE FROM request_history")
    suspend fun clearAll()
}

@Dao
interface SplitTunnelAppDao {
    @Query("SELECT * FROM split_tunnel_apps ORDER BY appName ASC")
    fun observeAll(): Flow<List<SplitTunnelAppEntity>>

    @Query("SELECT packageName FROM split_tunnel_apps WHERE enabled = 1")
    suspend fun getSelectedPackages(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<SplitTunnelAppEntity>)

    @Query("DELETE FROM split_tunnel_apps")
    suspend fun clearAll()
}
