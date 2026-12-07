package com.veyro.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.veyro.vpn.VeyroApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Starts VeyroVpnService on device boot when autoConnectOnBoot is enabled and VPN permission is granted. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? VeyroApplication ?: return@launch
                if (!app.protectedStorageReady.await()) return@launch
                val settings = app.repository.getSettings()
                if (!settings.autoConnectOnBoot) return@launch
                if (VpnService.prepare(context) != null) return@launch
                val server = app.repository.getSelectedServer() ?: return@launch
                val serviceIntent = Intent(context, VeyroVpnService::class.java).apply {
                    action = VeyroVpnService.ACTION_CONNECT
                    putExtra(VeyroVpnService.EXTRA_SERVER_ID, server.id)
                }
                ContextCompat.startForegroundService(context, serviceIntent)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
