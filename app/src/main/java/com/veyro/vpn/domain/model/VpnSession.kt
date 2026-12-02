package com.veyro.vpn.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class VpnSession(
    val id: String,
    val serverName: String,
    val startedAtMs: Long,
    val durationSeconds: Long = 0,
    val downloadBytes: Long = 0,
    val uploadBytes: Long = 0,
    val finished: Boolean = false,
    val tunEnabled: Boolean = true
)
