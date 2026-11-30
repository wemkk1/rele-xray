package com.veyro.vpn.vpn

import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.TrafficStats
import com.veyro.vpn.domain.model.VpnStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object VpnStateHolder {

    private val _status = MutableStateFlow(VpnStatus.DISCONNECTED)
    val status: StateFlow<VpnStatus> = _status.asStateFlow()

    private val _activeServer = MutableStateFlow<ServerConfig?>(null)
    val activeServer: StateFlow<ServerConfig?> = _activeServer.asStateFlow()

    private val _trafficStats = MutableStateFlow(TrafficStats())
    val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    var activeSocksPort: Int? = null

    fun setConnecting(server: ServerConfig) {
        _lastError.value = null
        _activeServer.value = server
        _status.value = VpnStatus.CONNECTING
    }

    fun setConnected(server: ServerConfig, totalDownload: Long, totalUpload: Long, socksPort: Int? = null) {
        activeSocksPort = socksPort
        _activeServer.value = server
        _status.value = VpnStatus.CONNECTED
        _trafficStats.update {
            TrafficStats(
                totalDownloadBytes = totalDownload,
                totalUploadBytes = totalUpload,
                connectedSinceMs = System.currentTimeMillis()
            )
        }
    }

    fun updateTraffic(
        downloadSpeed: Long,
        uploadSpeed: Long,
        sessionDownload: Long,
        sessionUpload: Long,
        totalDownload: Long,
        totalUpload: Long
    ) {
        _trafficStats.update { current ->
            current.copy(
                downloadSpeedBytesPerSec = downloadSpeed,
                uploadSpeedBytesPerSec = uploadSpeed,
                sessionDownloadBytes = sessionDownload,
                sessionUploadBytes = sessionUpload,
                totalDownloadBytes = totalDownload,
                totalUploadBytes = totalUpload
            )
        }
    }

    fun syncTotals(totalDownload: Long, totalUpload: Long) {
        _trafficStats.update { current ->
            current.copy(
                totalDownloadBytes = totalDownload,
                totalUploadBytes = totalUpload
            )
        }
    }

    fun setDisconnected(error: String? = null) {
        activeSocksPort = null
        _status.value = VpnStatus.DISCONNECTED
        _lastError.value = error
        _trafficStats.update { current ->
            current.copy(
                downloadSpeedBytesPerSec = 0L,
                uploadSpeedBytesPerSec = 0L,
                sessionDownloadBytes = 0L,
                sessionUploadBytes = 0L,
                connectedSinceMs = 0L
            )
        }
    }

    fun clearError() {
        _lastError.value = null
    }
}
