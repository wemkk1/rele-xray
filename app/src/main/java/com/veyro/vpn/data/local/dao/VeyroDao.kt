package com.veyro.vpn.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.veyro.vpn.data.local.entity.ServerEntity
import com.veyro.vpn.data.local.entity.SubscriptionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VeyroDao {
    @Query("SELECT * FROM subscriptions ORDER BY isPinned DESC, isLocal ASC, lastUpdated DESC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY isPinned DESC, isLocal ASC, lastUpdated DESC")
    suspend fun getAllSubscriptions(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id LIMIT 1")
    suspend fun getSubscriptionById(id: String): SubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscription(subscription: SubscriptionEntity)

    @Update
    suspend fun updateSubscription(subscription: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteSubscription(id: String)

    @Query("SELECT * FROM servers ORDER BY sortOrder ASC")
    fun observeServers(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers ORDER BY sortOrder ASC")
    suspend fun getAllServers(): List<ServerEntity>

    @Query("SELECT * FROM servers WHERE subscriptionId = :subscriptionId ORDER BY sortOrder ASC")
    suspend fun getServersBySubscription(subscriptionId: String): List<ServerEntity>

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    suspend fun getServerById(id: String): ServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertServers(servers: List<ServerEntity>)

    @Query("DELETE FROM servers WHERE subscriptionId = :subscriptionId")
    suspend fun deleteServersBySubscription(subscriptionId: String)

    @Query("DELETE FROM servers WHERE id = :serverId")
    suspend fun deleteServerById(serverId: String)

    @Query("UPDATE servers SET pingMs = :pingMs WHERE id = :serverId")
    suspend fun updateServerPing(serverId: String, pingMs: Long?)

    @Transaction
    suspend fun replaceSubscriptionServers(subscription: SubscriptionEntity, servers: List<ServerEntity>) {
        insertSubscription(subscription)
        deleteServersBySubscription(subscription.id)
        insertServers(servers)
    }
}
