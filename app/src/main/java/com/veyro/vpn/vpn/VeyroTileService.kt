package com.veyro.vpn.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.veyro.vpn.MainActivity
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.domain.model.VpnStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class VeyroTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        observeJob?.cancel()
        observeJob = tileScope.launch {
            val app = application as VeyroApplication
            val hasServer = app.repository.getSelectedServer() != null
            combine(VpnStateHolder.status, VpnStateHolder.activeServer) { status, server ->
                status to server
            }.collect { (status, server) ->
                updateTile(status, server?.name, hasServer)
            }
        }
    }

    override fun onStopListening() {
        observeJob?.cancel()
        observeJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        when (VpnStateHolder.status.value) {
            VpnStatus.CONNECTED, VpnStatus.CONNECTING -> {
                VeyroVpnService.stopVpn(this)
            }

            VpnStatus.DISCONNECTED -> {
                val prepareIntent = VpnService.prepare(this)
                if (prepareIntent != null) {
                    val launchIntent = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val pending = PendingIntent.getActivity(
                            this,
                            0,
                            launchIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        startActivityAndCollapse(pending)
                    } else {
                        @Suppress("DEPRECATION")
                        startActivityAndCollapse(launchIntent)
                    }
                } else {
                    VeyroVpnService.startVpn(this, null)
                }
            }
        }
    }

    private fun updateTile(status: VpnStatus, serverName: String?, hasServer: Boolean) {
        val tile = qsTile ?: return
        tile.label = "Veyro"
        when (status) {
            VpnStatus.CONNECTED -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = serverName ?: "Подключено"
                }
            }

            VpnStatus.CONNECTING -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Подключение…"
                }
            }

            VpnStatus.DISCONNECTED -> {
                tile.state = if (hasServer) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (hasServer) "Отключено" else "Нет серверов"
                }
            }
        }
        tile.updateTile()
    }
}
