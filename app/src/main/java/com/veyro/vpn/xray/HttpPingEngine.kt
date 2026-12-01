package com.veyro.vpn.xray

import android.content.Context
import android.os.SystemClock
import android.system.Os
import android.util.Log
import com.veyro.vpn.BuildConfig
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.domain.model.HttpPingMode
import com.veyro.vpn.domain.model.PingMethod
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.native.VeyroCore
import com.veyro.vpn.vpn.VpnStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

object HttpPingEngine {

    private const val TAG = "HttpPingEngine"
    private const val BATCH_SIZE = 16
    private const val MAX_CONCURRENT_REQUESTS = 8

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val probeMutex = Mutex()

    @Serializable
    private data class TcpPingTarget(
        val id: String,
        val host: String,
        val port: Int
    )

    @Serializable
    private data class TcpPingResult(
        val id: String,
        @SerialName("ping_ms") val pingMs: Long
    )

    @Volatile
    private var isProbeRunning = false

    @Volatile
    private var activeSignature: String? = null

    @Volatile
    private var activePorts: Map<String, Int> = emptyMap()

    private val keepAliveClients = ConcurrentHashMap<String, OkHttpClient>()

    fun stopProbeIfActive() {
        val clients = keepAliveClients.values.toList()
        keepAliveClients.clear()
        clients.forEach { client ->
            runCatching {
                client.dispatcher.executorService.shutdown()
                client.connectionPool.evictAll()
            }
        }
        activeSignature = null
        activePorts = emptyMap()
        if (isProbeRunning) {
            isProbeRunning = false
            if (VpnStateHolder.status.value == VpnStatus.DISCONNECTED) {
                LibXrayManager.stopXray()
            }
        }
    }

    suspend fun pingServers(
        context: Context,
        servers: List<ServerConfig>,
        method: PingMethod,
        httpPingMode: HttpPingMode,
        timeoutMs: Int,
        testUrl: String,
        onServerResult: (suspend (String, Long?) -> Unit)? = null
    ): Map<String, Long?> = withContext(Dispatchers.IO) {
        if (servers.isEmpty()) return@withContext emptyMap()

        val cleanUrl = sanitizeTestUrl(testUrl)
        val clampedTimeout = timeoutMs.coerceIn(1000, 15000)

        val balancerServers = servers.filter { it.isBalancer || it.port <= 0 || it.address.equals("balancer", ignoreCase = true) }
        val pingableServers = servers.filterNot { it.isBalancer || it.port <= 0 || it.address.equals("balancer", ignoreCase = true) }

        val combined = LinkedHashMap<String, Long?>(servers.size)
        for (bal in balancerServers) {
            combined[bal.id] = -2L
            onServerResult?.invoke(bal.id, -2L)
        }
        if (pingableServers.isEmpty()) return@withContext combined

        probeMutex.withLock {
            // libXray forbids pingBatch and secondary runXray while the VPN tunnel's coreInstance is running;
            // fall back cleanly to direct TCP ping (Veyro app bypasses TUN) so batch ping never fails.
            if (VpnStateHolder.status.value != VpnStatus.DISCONNECTED) {
                val tcpTargets = json.encodeToString(
                    pingableServers.map { TcpPingTarget(id = it.id, host = it.address, port = it.port) }
                )
                val raw = VeyroCore.measurePingsBatchSocket(tcpTargets, "TCP", clampedTimeout)
                val parsed = runCatching { json.decodeFromString<List<TcpPingResult>>(raw) }
                    .getOrDefault(emptyList())
                    .associate { it.id to if (it.pingMs == -2L) -2L else if (it.pingMs >= 0L) it.pingMs else null }
                for (srv in pingableServers) {
                    val lat = parsed[srv.id]
                    combined[srv.id] = lat
                    onServerResult?.invoke(srv.id, lat)
                }
                return@withLock combined
            }

            (context.applicationContext as? VeyroApplication)?.copyAssetsIfNeeded()
            Os.setenv("XRAY_LOCATION_ASSET", context.filesDir.absolutePath, true)

            if (httpPingMode == HttpPingMode.KEEPALIVE && pingableServers.size <= BATCH_SIZE) {
                combined.putAll(
                    pingChunkWithBisect(
                        servers = pingableServers,
                        method = method,
                        httpPingMode = httpPingMode,
                        timeoutMs = clampedTimeout,
                        testUrl = cleanUrl,
                        keepAliveSession = true,
                        onServerResult = onServerResult
                    )
                )
                return@withLock combined
            }

            if (httpPingMode != HttpPingMode.KEEPALIVE) {
                stopProbeIfActive()
            }

            for (chunk in pingableServers.chunked(BATCH_SIZE)) {
                val chunkRes = pingChunkWithBisect(
                    servers = chunk,
                    method = method,
                    httpPingMode = httpPingMode,
                    timeoutMs = clampedTimeout,
                    testUrl = cleanUrl,
                    keepAliveSession = false,
                    onServerResult = onServerResult
                )
                combined.putAll(chunkRes)
            }
            if (httpPingMode != HttpPingMode.KEEPALIVE) {
                stopProbeIfActive()
            }
            combined
        }
    }

    private suspend fun pingChunkWithBisect(
        servers: List<ServerConfig>,
        method: PingMethod,
        httpPingMode: HttpPingMode,
        timeoutMs: Int,
        testUrl: String,
        keepAliveSession: Boolean,
        onServerResult: (suspend (String, Long?) -> Unit)?
    ): Map<String, Long?> {
        if (servers.isEmpty()) return emptyMap()

        val signature = servers.joinToString("|") {
            "${it.id}:${it.rawUri.hashCode()}:${it.rawXrayJson?.hashCode() ?: 0}"
        }
        val reuseExisting = keepAliveSession &&
            isProbeRunning &&
            LibXrayManager.isRunning() &&
            activeSignature == signature &&
            servers.all { it.id in activePorts }

        val portMap: Map<String, Int>? = if (reuseExisting) {
            activePorts
        } else {
            stopProbeIfActive()
            val ports = allocateLocalPorts(servers.size)
            if (ports.size != servers.size) {
                null
            } else {
                val cfgJson = VeyroCore.buildXrayMultiProbeConfig(
                    serversJson = json.encodeToString(servers),
                    portsJson = json.encodeToString(ports)
                )
                val started = if (cfgJson.isBlank()) {
                    false
                } else {
                    runCatching {
                        LibXrayManager.runXray(cfgJson)
                        true
                    }.onFailure { e ->
                        if (BuildConfig.DEBUG) {
                            Log.w(TAG, "Multi-probe runXray failed for ${servers.size} servers: ${e.message}")
                        }
                    }.getOrDefault(false)
                }

                if (started) {
                    isProbeRunning = true
                    waitUntilPortsReady(ports, maxWaitMs = 2000L)
                    val map = servers.zip(ports).associate { (srv, p) -> srv.id to p }
                    if (keepAliveSession) {
                        activeSignature = signature
                        activePorts = map
                    }
                    map
                } else {
                    null
                }
            }
        }

        // If a multi-server chunk failed to start Xray (e.g. one malformed server in batch),
        // bisect so valid servers still succeed cleanly.
        if (portMap == null) {
            if (servers.size > 1) {
                val mid = servers.size / 2
                val left = pingChunkWithBisect(
                    servers.subList(0, mid),
                    method,
                    httpPingMode,
                    timeoutMs,
                    testUrl,
                    keepAliveSession = false,
                    onServerResult = onServerResult
                )
                val right = pingChunkWithBisect(
                    servers.subList(mid, servers.size),
                    method,
                    httpPingMode,
                    timeoutMs,
                    testUrl,
                    keepAliveSession = false,
                    onServerResult = onServerResult
                )
                return left + right
            }
            val single = servers.first()
            onServerResult?.invoke(single.id, null)
            return mapOf(single.id to null)
        }

        val sem = Semaphore(MAX_CONCURRENT_REQUESTS)
        val pairs = coroutineScope {
            servers.map { srv ->
                async {
                    sem.withPermit {
                        val port = portMap[srv.id] ?: run {
                            onServerResult?.invoke(srv.id, null)
                            return@async srv.id to null
                        }
                        val rtt = measureSingleOkHttp(
                            serverKey = "${srv.id}:$port:$testUrl",
                            socksPort = port,
                            method = method,
                            httpPingMode = httpPingMode,
                            timeoutMs = timeoutMs,
                            testUrl = testUrl
                        )
                        onServerResult?.invoke(srv.id, rtt)
                        srv.id to rtt
                    }
                }
            }.awaitAll()
        }
        return pairs.toMap()
    }

    private suspend fun waitUntilPortsReady(ports: List<Int>, maxWaitMs: Long) {
        val deadline = SystemClock.elapsedRealtime() + maxWaitMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val allReady = ports.all { port ->
                runCatching {
                    Socket().use { s ->
                        s.connect(InetSocketAddress("127.0.0.1", port), 60)
                    }
                    true
                }.getOrDefault(false)
            }
            if (allReady) return
            delay(30L)
        }
    }

    private fun measureSingleOkHttp(
        serverKey: String,
        socksPort: Int,
        method: PingMethod,
        httpPingMode: HttpPingMode,
        timeoutMs: Int,
        testUrl: String
    ): Long? {
        val requestBuilder = Request.Builder().url(testUrl)
        if (method == PingMethod.HEAD) {
            requestBuilder.head()
        } else {
            requestBuilder.get()
        }
        if (httpPingMode == HttpPingMode.DEFAULT) {
            requestBuilder.header("Connection", "close")
        } else {
            requestBuilder.header("Connection", "keep-alive")
        }
        val request = requestBuilder.build()

        return when (httpPingMode) {
            HttpPingMode.DEFAULT -> {
                val client = buildSocksOkHttpClient(
                    socksPort = socksPort,
                    timeoutMs = timeoutMs,
                    pool = ConnectionPool(0, 1, TimeUnit.MILLISECONDS)
                )
                try {
                    executeTimedCall(client, request)
                } finally {
                    shutdownClient(client)
                }
            }

            HttpPingMode.DOUBLE -> {
                val client = buildSocksOkHttpClient(
                    socksPort = socksPort,
                    timeoutMs = timeoutMs,
                    pool = ConnectionPool(2, 30, TimeUnit.SECONDS)
                )
                try {
                    val first = executeTimedCall(client, request) ?: return null
                    executeTimedCall(client, request) ?: first
                } finally {
                    shutdownClient(client)
                }
            }

            HttpPingMode.KEEPALIVE -> {
                val client = keepAliveClients.getOrPut(serverKey) {
                    buildSocksOkHttpClient(
                        socksPort = socksPort,
                        timeoutMs = timeoutMs,
                        pool = ConnectionPool(4, 2, TimeUnit.MINUTES)
                    )
                }
                executeTimedCall(client, request)
            }
        }
    }

    suspend fun pingActiveTunnel(socksPort: Int, testUrl: String, timeoutMs: Int): Long? =
        withContext(Dispatchers.IO) {
            probeViaSocksGet(socksPort, sanitizeTestUrl(testUrl), timeoutMs.coerceIn(500, 15_000))
        }

    private fun probeViaSocksGet(socksPort: Int, url: String, timeoutMs: Int): Long? {
        val client = buildSocksOkHttpClient(socksPort, timeoutMs, ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
        return try {
            executeTimedCall(client, Request.Builder().url(url).get().header("Connection", "close").build())
        } finally {
            shutdownClient(client)
        }
    }

    private fun executeTimedCall(client: OkHttpClient, request: Request): Long? {
        return runCatching {
            val start = SystemClock.elapsedRealtime()
            client.newCall(request).execute().use { response ->
                val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
                if (response.code in 100..499) elapsed else null
            }
        }.onFailure { e ->
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "OkHttp ping failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }.getOrNull()
    }

    private fun buildSocksOkHttpClient(
        socksPort: Int,
        timeoutMs: Int,
        pool: ConnectionPool
    ): OkHttpClient {
        val timeout = timeoutMs.toLong()
        return OkHttpClient.Builder()
            .proxy(java.net.Proxy.NO_PROXY)
            .socketFactory(Socks5SocketFactory("127.0.0.1", socksPort))
            .dns(RemoteSocksDns)
            .connectionPool(pool)
            .connectTimeout(timeout, TimeUnit.MILLISECONDS)
            .readTimeout(timeout, TimeUnit.MILLISECONDS)
            .writeTimeout(timeout, TimeUnit.MILLISECONDS)
            .callTimeout(timeout + 500L, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun shutdownClient(client: OkHttpClient) {
        runCatching {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    private fun sanitizeTestUrl(raw: String): String {
        val trimmed = raw.trim()
        val parsed = runCatching { java.net.URI(trimmed) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        val host = parsed?.host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]")
        val safeHost = !host.isNullOrBlank() &&
            host != "localhost" &&
            !host.endsWith(".localhost") &&
            !host.startsWith("127.") &&
            !host.startsWith("169.254.") &&
            host != "::1" &&
            host != "0.0.0.0" &&
            !host.contains("::ffff:")
        return if ((scheme == "https" || scheme == "http") &&
            safeHost && parsed?.rawUserInfo == null &&
            !trimmed.any { it.isISOControl() || it.isWhitespace() }
        ) {
            trimmed
        } else {
            "https://www.gstatic.com/generate_204"
        }
    }

    private fun allocateLocalPorts(count: Int): List<Int> {
        val sockets = mutableListOf<ServerSocket>()
        val localhost = InetAddress.getByName("127.0.0.1")
        return try {
            repeat(count) {
                sockets.add(ServerSocket(0, 1, localhost))
            }
            sockets.map { it.localPort }
        } catch (_: Exception) {
            emptyList()
        } finally {
            sockets.forEach { runCatching { it.close() } }
        }
    }

    private object RemoteSocksDns : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return listOf(InetAddress.getByAddress(hostname, byteArrayOf(10, 0, 0, 1)))
        }
    }

    private class Socks5SocketFactory(
        private val proxyHost: String,
        private val proxyPort: Int
    ) : SocketFactory() {

        override fun createSocket(): Socket = Socks5Socket(proxyHost, proxyPort)

        override fun createSocket(host: String, port: Int): Socket =
            Socks5Socket(proxyHost, proxyPort).apply {
                connect(InetSocketAddress.createUnresolved(host, port), 5000)
            }

        override fun createSocket(host: String, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            createSocket(host, port)

        override fun createSocket(host: InetAddress, port: Int): Socket =
            createSocket(host.hostName, port)

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
            createSocket(address.hostName, port)
    }

    private class Socks5Socket(
        private val proxyHost: String,
        private val proxyPort: Int
    ) : Socket() {

        override fun connect(endpoint: SocketAddress?) {
            connect(endpoint, 5000)
        }

        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            val target = endpoint as? InetSocketAddress
                ?: throw IOException("Expected InetSocketAddress")
            val connectTimeout = if (timeout > 0) timeout else 5000
            super.connect(InetSocketAddress(proxyHost, proxyPort), connectTimeout)
            soTimeout = connectTimeout

            val out = getOutputStream()
            val input = getInputStream()

            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val methodResp = ByteArray(2)
            readExact(input, methodResp)
            if (methodResp[0] != 0x05.toByte() || methodResp[1] != 0x00.toByte()) {
                throw IOException("SOCKS5 auth failed")
            }

            val hostBytes = target.hostString.toByteArray(Charsets.UTF_8)
            if (hostBytes.isEmpty() || hostBytes.size > 255) {
                throw IOException("Invalid target host for SOCKS5")
            }
            val port = target.port
            val req = ByteArray(7 + hostBytes.size)
            req[0] = 0x05
            req[1] = 0x01
            req[2] = 0x00
            req[3] = 0x03
            req[4] = hostBytes.size.toByte()
            System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
            req[5 + hostBytes.size] = ((port ushr 8) and 0xFF).toByte()
            req[6 + hostBytes.size] = (port and 0xFF).toByte()
            out.write(req)
            out.flush()

            val hdr = ByteArray(4)
            readExact(input, hdr)
            if (hdr[0] != 0x05.toByte() || hdr[1] != 0x00.toByte()) {
                throw IOException("SOCKS5 connect rejected: ${hdr[1].toInt() and 0xFF}")
            }
            val atyp = hdr[3].toInt() and 0xFF
            val addrLen = when (atyp) {
                0x01 -> 4
                0x04 -> 16
                0x03 -> {
                    val l = input.read()
                    if (l < 0) throw EOFException("Unexpected EOF")
                    l
                }
                else -> throw IOException("Unsupported SOCKS5 ATYP: $atyp")
            }
            if (addrLen > 0) readExact(input, ByteArray(addrLen))
            readExact(input, ByteArray(2))
        }

        private fun readExact(input: InputStream, buf: ByteArray) {
            var offset = 0
            while (offset < buf.size) {
                val read = input.read(buf, offset, buf.size - offset)
                if (read < 0) throw EOFException("Unexpected EOF from SOCKS5 proxy")
                offset += read
            }
        }
    }
}
