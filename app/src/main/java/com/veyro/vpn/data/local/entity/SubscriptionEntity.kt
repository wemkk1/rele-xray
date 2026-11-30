package com.veyro.vpn.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.veyro.vpn.domain.model.Subscription

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    val usedTrafficBytes: Long?,
    val totalTrafficBytes: Long?,
    val expireTimestamp: Long?,
    val url: String,
    val lastUpdated: Long,
    val isLocal: Boolean,
    val isPinned: Boolean = false,
    val updateIntervalHours: Int? = null,
    val backgroundUpdateEnabled: Boolean = true,
    val autoUpdateOnOpen: Boolean = false,
    val pingOnOpen: Boolean = false,
    val connectOnOpen: Boolean = false,
    val timeoutSec: Int = 10,
    val profileWebPageUrl: String? = null,
    val supportUrl: String? = null
) {
    fun toDomain() = Subscription(
        id = id,
        name = name,
        description = description,
        usedTrafficBytes = usedTrafficBytes,
        totalTrafficBytes = totalTrafficBytes,
        expireTimestamp = expireTimestamp,
        url = url,
        lastUpdated = lastUpdated,
        isLocal = isLocal,
        isPinned = isPinned,
        updateIntervalHours = updateIntervalHours,
        backgroundUpdateEnabled = backgroundUpdateEnabled,
        autoUpdateOnOpen = autoUpdateOnOpen,
        pingOnOpen = pingOnOpen,
        connectOnOpen = connectOnOpen,
        timeoutSec = timeoutSec.coerceIn(5, 20),
        profileWebPageUrl = profileWebPageUrl,
        supportUrl = supportUrl
    )

    companion object {
        fun fromDomain(sub: Subscription) = SubscriptionEntity(
            id = sub.id,
            name = sub.name,
            description = sub.description,
            usedTrafficBytes = sub.usedTrafficBytes,
            totalTrafficBytes = sub.totalTrafficBytes,
            expireTimestamp = sub.expireTimestamp,
            url = sub.url,
            lastUpdated = sub.lastUpdated,
            isLocal = sub.isLocal,
            isPinned = sub.isPinned,
            updateIntervalHours = sub.updateIntervalHours,
            backgroundUpdateEnabled = sub.backgroundUpdateEnabled,
            autoUpdateOnOpen = sub.autoUpdateOnOpen,
            pingOnOpen = sub.pingOnOpen,
            connectOnOpen = sub.connectOnOpen,
            timeoutSec = sub.timeoutSec.coerceIn(5, 20),
            profileWebPageUrl = sub.profileWebPageUrl,
            supportUrl = sub.supportUrl
        )
    }
}
