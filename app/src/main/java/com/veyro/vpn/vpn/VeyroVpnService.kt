package com.veyro.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.glance.appwidget.updateAll
import com.veyro.vpn.BuildConfig
import com.veyro.vpn.MainActivity
import com.veyro.vpn.R
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.domain.model.PerAppMode
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.native.VeyroCore
import com.veyro.vpn.ui.i18n.stringsFor
import com.veyro.vpn.util.TrafficFormatter
import com.veyro.vpn.widget.VeyroWidget
import com.veyro.vpn.xray.HttpPingEngine
import com.veyro.vpn.xray.LibXrayManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket

class VeyroVpnService : VpnService() {

    companion object {
        private const val TAG = "VeyroVpnService"
        const val ACTION_CONNECT = "com.veyro.vpn.action.CONNECT"
        const val ACTION_DISCONNECT = "com.veyro.vpn.action.DISCONNECT"
        const val EXTRA_SERVER_ID = "extra_server_id"

        private const val CHANNEL_ID = "veyro_vpn_channel"
        private const val NOTIFICATION_ID = 1001
        private const val TUN_ADDRESS = "10.0.0.2"
        private const val TUN_IPV6_ADDRESS = "fd00:1::2"
        private const val TUN_MTU = 1500

        fun startVpn(context: Context, serverId: String? = null) {
            val intent = Intent(context, VeyroVpnService::class.java).apply {
                action = ACTION_CONNECT
                if (serverId != null) putExtra(EXTRA_SERVER_ID, serverId)
            }
            context.startForegroundService(intent)
        }

        fun stopVpn(context: Context) {
            val intent = Intent(context, VeyroVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { encodeDefaults = true }
    private val tunnelMutex = Mutex()
    private var statsJob: Job? = null
    private var connectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                AppLogBuffer.log("VPN", "Disconnect requested")
                stopVpnInternal()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_CONNECT, null -> {
                val requestedServerId = intent?.getStringExtra(EXTRA_SERVER_ID)
                AppLogBuffer.log("VPN", "Connect requested")
                startForegroundCompat(buildNotification("Rele", "...", "Отключить"))
                val previousJob = connectJob
                connectJob = serviceScope.launch {
                    previousJob?.cancelAndJoin()
                    connectInternal(requestedServerId)
                }
            }
        }
        return START_STICKY
    }

    override fun onRevoke() {
        AppLogBuffer.log("VPN", "VPN permission revoked by system")
        stopVpnInternal()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpnInternal()
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun connectInternal(requestedServerId: String?) = tunnelMutex.withLock {
        val app = application as VeyroApplication
        if (!app.protectedStorageReady.await()) {
            VpnStateHolder.setDisconnected(
                if (java.util.Locale.getDefault().language == "ru") "Не удалось открыть защищённое хранилище"
                else "Secure storage could not be opened"
            )
            updateWidgetSafe()
            stopSelf()
            return
        }
        app.copyAssetsIfNeeded()

        val settings = app.repository.getSettings()
        val strings = stringsFor(settings.language)

        val server = if (requestedServerId != null) {
            app.repository.getServerById(requestedServerId)
        } else {
            app.repository.getSelectedServer()
        }

        if (server == null) {
            VpnStateHolder.setDisconnected(strings.addServerFirst)
            updateWidgetSafe()
            stopSelf()
            return
        }

        val isLocationSwitch = VpnStateHolder.status.value != VpnStatus.DISCONNECTED
        if (isLocationSwitch || LibXrayManager.isRunning()) {
            stopTunnelOnly()
            delay(120L)
        }

        VpnStateHolder.setConnecting(server)
        updateNotification(server.name, strings.connectingDesc, strings.disconnectAction)
        updateWidgetSafe()

        try {
            if (!server.nativeConfigFormat.isNullOrBlank()) {
                stopTunnelOnly()
                val message = if (settings.language == com.veyro.vpn.domain.model.AppLanguage.RU) {
                    "Этот профиль нужно заново импортировать в формате Xray"
                } else {
                    "Reimport this profile in an Xray compatible format"
                }
                VpnStateHolder.setDisconnected(message)
                updateWidgetSafe()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }
            HttpPingEngine.stopProbeIfActive()
            if (LibXrayManager.isRunning()) {
                LibXrayManager.stopXray()
            }
            Os.setenv("XRAY_LOCATION_ASSET", filesDir.absolutePath, true)
            val dialerController = LibXrayManager.registerDialer { fd -> protect(fd) }
            val rawCustomDns = settings.customDns.trim()
                .filter { !it.isISOControl() && !it.isWhitespace() }
                .take(256)
            val isIpCustomDns = rawCustomDns.isNotEmpty() && runCatching {
                !rawCustomDns.contains("://") && (rawCustomDns.count { it == '.' } == 3 && rawCustomDns.split('.').all { it.toIntOrNull() in 0..255 })
            }.getOrDefault(false)
            val effectiveBootstrapDns = if (isIpCustomDns) "$rawCustomDns:53" else settings.dnsProvider.xrayDns
            LibXrayManager.setDns(dialerController, effectiveBootstrapDns)

            val socksPort = pickAvailablePort(10808)
            val httpPort = pickAvailablePort(10809, exclude = setOf(socksPort))
            val apiPort = pickAvailablePort(10085, exclude = setOf(socksPort, httpPort))

            val xrayConfigJson = if (server.isBalancer && server.rawXrayJson.isNullOrBlank()) {
                val resolved = app.repository.resolveBalancerForVpn(server)
                if (resolved.members.isEmpty()) {
                    throw IllegalStateException("Balancer has no available servers")
                }
                val membersJson = json.encodeToString(resolved.members)
                VeyroCore.buildXrayBalancerConfigWithRouting(
                    membersJson = membersJson,
                    strategy = resolved.strategy,
                    probeUrl = settings.pingTestUrl,
                    enableTun = false,
                    socksPort = socksPort,
                    httpPort = httpPort,
                    apiPort = apiPort,
                    bypassRu = settings.bypassRuTraffic,
                    bypassCn = settings.bypassCnTraffic,
                    blockAds = settings.blockAds
                )
            } else {
                val serverJson = json.encodeToString(server)
                VeyroCore.buildXrayConfigWithRouting(
                    serverJson = serverJson,
                    enableTun = false,
                    socksPort = socksPort,
                    httpPort = httpPort,
                    apiPort = apiPort,
                    bypassRu = settings.bypassRuTraffic,
                    bypassCn = settings.bypassCnTraffic,
                    blockAds = settings.blockAds
                )
            }
            if (xrayConfigJson.isBlank()) {
                throw IllegalStateException("Failed to build Xray config")
            }
            val finalXrayJson = if (rawCustomDns.isNotEmpty()) {
                runCatching {
                    val root = org.json.JSONObject(xrayConfigJson)
                    val dnsObj = root.optJSONObject("dns") ?: org.json.JSONObject()
                    val servers = org.json.JSONArray().apply {
                        put(rawCustomDns)
                        put(settings.dnsProvider.primaryIp)
                    }
                    dnsObj.put("servers", servers)
                    root.put("dns", dnsObj)
                    root.toString()
                }.getOrDefault(xrayConfigJson)
            } else {
                xrayConfigJson
            }
            // Remove any legacy plaintext config from previous versions; pass config only in memory
            File(filesDir, "config.json").delete()
            LibXrayManager.runXray(finalXrayJson)

            if (settings.tunEnabled) {
                val builder = Builder()
                    .setSession("Rele")
                    .setMtu(TUN_MTU)
                    .addAddress(TUN_ADDRESS, 32)
                    .addRoute("0.0.0.0", 0)
                    .addAddress(TUN_IPV6_ADDRESS, 128)
                    .addRoute("::", 0)
                    .addDnsServer(if (isIpCustomDns) rawCustomDns else settings.dnsProvider.primaryIp)
                    .addDnsServer(settings.dnsProvider.secondaryIp)

                when (settings.perAppMode) {
                    PerAppMode.BYPASS_SELECTED -> {
                        builder.addDisallowedApplication(packageName)
                        settings.selectedAppPackages.forEach { pkg ->
                            if (pkg != packageName) {
                                runCatching { builder.addDisallowedApplication(pkg) }
                            }
                        }
                    }

                    PerAppMode.PROXY_SELECTED -> {
                        val targets = settings.selectedAppPackages.filter { it != packageName }
                        if (targets.isEmpty()) {
                            builder.addDisallowedApplication(packageName)
                        } else {
                            targets.forEach { pkg ->
                                runCatching { builder.addAllowedApplication(pkg) }
                            }
                        }
                    }
                }

                val pfd = builder.establish()
                    ?: throw IllegalStateException("Failed to establish TUN interface")

                var detached = false
                var rawFd = -1
                try {
                    rawFd = pfd.detachFd()
                    detached = true
                    val bridgeStarted = VeyroCore.startTunBridge(rawFd, socksPort)
                    if (!bridgeStarted) {
                        runCatching { ParcelFileDescriptor.adoptFd(rawFd).close() }
                        throw IllegalStateException("Failed to start TUN bridge")
                    }
                } catch (t: Throwable) {
                    if (!detached) {
                        runCatching { pfd.close() }
                    } else if (rawFd >= 0) {
                        runCatching { ParcelFileDescriptor.adoptFd(rawFd).close() }
                    }
                    throw t
                }
            }

            val (savedRx, savedTx) = app.repository.totalTrafficBytes.first()
            VpnStateHolder.setConnected(server, savedRx, savedTx, socksPort)
            if (!isLocationSwitch) {
                app.repository.recordVpnConnect()
            }
            val initialMsg = if (settings.tunEnabled) {
                "${strings.connected} • ↓ 0 Б/с ↑ 0 Б/с"
            } else {
                "SOCKS5 127.0.0.1:$socksPort • HTTP :$httpPort"
            }
            updateNotification(server.name, initialMsg, strings.disconnectAction)
            updateWidgetSafe()

            startStatsPolling(server, settings.tunEnabled, strings.disconnectAction)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Xray VPN: ${e.javaClass.simpleName}")
            stopTunnelOnly()
            VpnStateHolder.setDisconnected("Xray start error (${e.javaClass.simpleName})")
            updateWidgetSafe()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startStatsPolling(server: ServerConfig, tunEnabled: Boolean, disconnectLabel: String) {
        statsJob?.cancel()
        val app = application as VeyroApplication

        statsJob = serviceScope.launch {
            val sessionId = java.util.UUID.randomUUID().toString()
            val startedAt = System.currentTimeMillis()
            val startedElapsed = android.os.SystemClock.elapsedRealtime()
            var sessionRx = 0L
            var sessionTx = 0L
            suspend fun checkpoint(finished: Boolean, create: Boolean = false) {
                app.preferencesManager.saveSession(com.veyro.vpn.domain.model.VpnSession(
                    id = sessionId, serverName = server.name.take(160), startedAtMs = startedAt,
                    durationSeconds = (android.os.SystemClock.elapsedRealtime() - startedElapsed).coerceAtLeast(0) / 1000,
                    downloadBytes = sessionRx, uploadBytes = sessionTx,
                    finished = finished, tunEnabled = tunEnabled
                ), create)
            }
            var lastRx = 0L
            var lastTx = 0L
            var pendingRx = 0L
            var pendingTx = 0L
            var pendingSec = 0L
            var widgetTick = 0
            val (baseRx, baseTx) = app.repository.totalTrafficBytes.first()
            var runningTotalRx = baseRx
            var runningTotalTx = baseTx

            try {
                checkpoint(false, create = true)
                while (isActive && VpnStateHolder.status.value == VpnStatus.CONNECTED) {
                    delay(1000L)
                    pendingSec += 1L
                    var deltaRx = 0L
                    var deltaTx = 0L
                    var currentRx = 0L
                    var currentTx = 0L

                    if (tunEnabled) {
                        val raw = runCatching { VeyroCore.getTrafficStats() }.getOrNull()
                        if (raw != null && raw.size >= 2) {
                            currentRx = raw[0].coerceAtLeast(0L)
                            currentTx = raw[1].coerceAtLeast(0L)
                            sessionRx = currentRx
                            sessionTx = currentTx
                            deltaRx = (currentRx - lastRx).coerceAtLeast(0L)
                            deltaTx = (currentTx - lastTx).coerceAtLeast(0L)
                            lastRx = currentRx
                            lastTx = currentTx
                            pendingRx += deltaRx
                            pendingTx += deltaTx
                            runningTotalRx += deltaRx
                            runningTotalTx += deltaTx

                            VpnStateHolder.updateTraffic(
                                downloadSpeed = deltaRx,
                                uploadSpeed = deltaTx,
                                sessionDownload = currentRx,
                                sessionUpload = currentTx,
                                totalDownload = runningTotalRx,
                                totalUpload = runningTotalTx
                            )

                            val sessionTotal = TrafficFormatter.formatBytes(currentRx + currentTx)
                            val dlSpeed = TrafficFormatter.formatSpeed(deltaRx)
                            val ulSpeed = TrafficFormatter.formatSpeed(deltaTx)
                            updateNotification(
                                server.name,
                                "↓ $dlSpeed  ↑ $ulSpeed • $sessionTotal",
                                disconnectLabel
                            )
                        }
                    }

                    widgetTick++
                    if (widgetTick % 5 == 0) {
                        checkpoint(false)
                        if (pendingRx > 0L || pendingTx > 0L || pendingSec > 0L) {
                            app.repository.addTrafficBytes(pendingRx, pendingTx, pendingSec)
                            pendingRx = 0L
                            pendingTx = 0L
                            pendingSec = 0L
                        }
                        if (tunEnabled) updateWidgetSafe()
                    }
                }
            } finally {
                withContext(NonCancellable) { checkpoint(true) }
                if (pendingRx > 0L || pendingTx > 0L || pendingSec > 0L) {
                    withContext(NonCancellable) {
                        app.repository.addTrafficBytes(pendingRx, pendingTx, pendingSec)
                    }
                }
            }
        }
    }

    private fun stopVpnInternal() {
        val wasActive = VpnStateHolder.status.value != VpnStatus.DISCONNECTED
        connectJob?.cancel()
        stopTunnelOnly()
        if (wasActive) VpnStateHolder.setDisconnected()
        serviceScope.launch {
            if (wasActive) {
                (application as VeyroApplication).repository.recordVpnDisconnect()
            }
            updateWidgetSafe()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun stopTunnelOnly() {
        VpnStateHolder.activeSocksPort = null
        statsJob?.cancel()
        statsJob = null

        runCatching { VeyroCore.stopTunBridge() }
        runCatching { LibXrayManager.stopXray() }
        runCatching { LibXrayManager.resetDns() }
        runCatching { LibXrayManager.unregisterDialer() }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(title: String, text: String, disconnectLabel: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(title, text, disconnectLabel))
    }

    private fun buildNotification(title: String, text: String, disconnectLabel: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VeyroVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_key)
            .setContentTitle("Rele • $title")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, disconnectLabel, disconnectIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.vpn_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.vpn_notification_channel_desc)
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun pickAvailablePort(preferred: Int, exclude: Set<Int> = emptySet()): Int {
        val localhost = InetAddress.getByName("127.0.0.1")
        if (preferred !in exclude) {
            try {
                ServerSocket(preferred, 1, localhost).use {
                    return preferred
                }
            } catch (_: Exception) {
                // Preferred port is occupied on device, allocate free ephemeral port
            }
        }
        ServerSocket(0, 1, localhost).use { sock ->
            return sock.localPort
        }
    }

    private suspend fun updateWidgetSafe() {
        runCatching {
            VeyroWidget().updateAll(applicationContext)
        }
    }
}
