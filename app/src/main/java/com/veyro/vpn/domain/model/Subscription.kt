package com.veyro.vpn.domain.model

data class Subscription(
    val id: String,
    val name: String,
    val description: String? = null,
    val usedTrafficBytes: Long? = null,
    val totalTrafficBytes: Long? = null,
    val expireTimestamp: Long? = null,
    val url: String,
    val lastUpdated: Long,
    val isLocal: Boolean = false,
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
    val effectiveUpdateIntervalHours: Int
        get() = (updateIntervalHours ?: 6).coerceAtLeast(1)
}
