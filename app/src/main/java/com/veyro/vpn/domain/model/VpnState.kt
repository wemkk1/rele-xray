package com.veyro.vpn.domain.model

import kotlinx.serialization.Serializable

enum class VpnStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

data class TrafficStats(
    val downloadSpeedBytesPerSec: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val sessionDownloadBytes: Long = 0L,
    val sessionUploadBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val connectedSinceMs: Long = 0L
) {
    val totalTrafficBytes: Long
        get() = totalDownloadBytes + totalUploadBytes

    val sessionTotalBytes: Long
        get() = sessionDownloadBytes + sessionUploadBytes
}

@Serializable
data class DailyUsageStat(
    val dateKey: String,
    val downloadBytes: Long = 0L,
    val uploadBytes: Long = 0L,
    val activeSeconds: Long = 0L,
    val connectCount: Int = 0
) {
    val totalBytes: Long
        get() = downloadBytes + uploadBytes
}

data class UsageAnalytics(
    val totalConnectCount: Int = 0,
    val totalDisconnectCount: Int = 0,
    val totalActiveSeconds: Long = 0L,
    val dailyHistory: List<DailyUsageStat> = emptyList()
)

enum class BannerKind {
    ADDED,
    UPDATED,
    INFO,
    ERROR
}

@Serializable
data class ExpressiveBanner(
    val id: Long,
    val kind: BannerKind,
    val text: String
)

@Serializable
data class SpeedTestHistoryEntry(
    val id: String,
    val timestampMs: Long,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val ratingScore: Double = 0.0,
    val providerName: String = "",
    val isMobile: Boolean = false,
    val serverName: String = "",
    val serverCountry: String = "",
    val serverSponsor: String = "",
    val viaVpn: Boolean = false,
    val dataUsedBytes: Long = 0L
)
