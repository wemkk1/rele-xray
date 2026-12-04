package com.veyro.vpn.xray
import com.veyro.vpn.util.readImportText

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.telephony.TelephonyManager
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.vpn.VpnStateHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory
import kotlin.math.abs

enum class SpeedTestPhase {
    IDLE,
    FINDING_SERVER,
    PING,
    DOWNLOAD,
    UPLOAD,
    COMPLETED,
    FAILED
}

data class SpeedTestServer(
    val id: String,
    val name: String,
    val country: String,
    val cc: String,
    val sponsor: String,
    val host: String
)

data class ProviderInfo(
    val name: String,
    val ip: String? = null,
    val isMobile: Boolean = false
)

data class SpeedTestState(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val server: SpeedTestServer? = null,
    val provider: ProviderInfo? = null,
    val progress: Float = 0f,
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val liveSpeedMbps: Double = 0.0,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val ratingScore: Double? = null,
    val dataUsedBytes: Long = 0L,
    val viaVpn: Boolean = false,
    val errorMessage: String? = null
) {
    val isRunning: Boolean
        get() = phase == SpeedTestPhase.FINDING_SERVER ||
            phase == SpeedTestPhase.PING ||
            phase == SpeedTestPhase.DOWNLOAD ||
            phase == SpeedTestPhase.UPLOAD
}

@Serializable
private data class SpeedTestServerDto(
    val id: String = "",
    val name: String = "",
    val country: String = "",
    val cc: String = "",
    val sponsor: String = "",
    val host: String = "",
    val url: String = "",
    val https_functional: Int = 1
)

@Serializable
private data class CloudflareMetaDto(
    val clientIp: String? = null,
    val asOrganization: String? = null
)

@Serializable
private data class IpWhoIsConnectionDto(
    val org: String? = null,
    val isp: String? = null
)

@Serializable
private data class IpWhoIsDto(
    val ip: String? = null,
    val connection: IpWhoIsConnectionDto? = null
)

object SpeedTestEngine {

    private const val SERVERS_API_URL =
        "https://www.speedtest.net/api/js/servers?engine=js&limit=8&https_functional=true"
    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Pixel 7 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val DOWNLOAD_SIZE_BYTES = 25_000_000L
    private const val PHASE_DURATION_MS = 5_500L
    private const val WARMUP_MS = 450L

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    suspend fun resolveProvider(context: Context): ProviderInfo? = withContext(Dispatchers.IO) {
        val mobile = detectLocalMobileProvider(context)
        val socksPort = if (VpnStateHolder.status.value == VpnStatus.CONNECTED) {
            VpnStateHolder.activeSocksPort
        } else {
            null
        }
        val client = buildClient(socksPort)
        try {
            val remote = fetchRemoteIsp(client)
            when {
                mobile != null -> mobile.copy(ip = remote?.ip)
                remote != null -> remote
                else -> null
            }
        } finally {
            shutdownClient(client)
        }
    }

    suspend fun runSpeedTest(
        context: Context,
        onProgress: (SpeedTestState) -> Unit
    ) = withContext(Dispatchers.IO) {
        val socksPort = if (VpnStateHolder.status.value == VpnStatus.CONNECTED) {
            VpnStateHolder.activeSocksPort
        } else {
            null
        }
        val viaVpn = socksPort != null
        val client = buildClient(socksPort)
        var resolvedProvider = detectLocalMobileProvider(context)

        try {
            onProgress(
                SpeedTestState(
                    phase = SpeedTestPhase.FINDING_SERVER,
                    provider = resolvedProvider,
                    progress = 0.06f,
                    viaVpn = viaVpn
                )
            )

            val remote = fetchRemoteIsp(client)
            resolvedProvider = when {
                resolvedProvider != null -> resolvedProvider.copy(ip = remote?.ip)
                remote != null -> remote
                else -> null
            }

            val candidates = fetchServers(client)
            if (candidates.isEmpty()) {
                throw IOException("No Speedtest.net servers available")
            }

            // Probe top candidates quickly to pick lowest latency server
            val topCandidates = candidates.take(4)
            var bestServer: SpeedTestServer? = null
            var bestRtt = Long.MAX_VALUE
            for (srv in topCandidates) {
                val rtt = probeHello(client, srv.host)
                if (rtt != null && rtt < bestRtt) {
                    bestRtt = rtt
                    bestServer = srv
                }
            }
            val selected = bestServer ?: candidates.first()

            onProgress(
                SpeedTestState(
                    phase = SpeedTestPhase.PING,
                    server = selected,
                    provider = resolvedProvider,
                    progress = 0.15f,
                    viaVpn = viaVpn
                )
            )

            // Ping + Jitter phase (5 samples)
            val pingSamples = ArrayList<Int>(5)
            repeat(5) { idx ->
                val rtt = probeHello(client, selected.host)?.toInt()?.coerceAtLeast(1)
                if (rtt != null) {
                    pingSamples.add(rtt)
                }
                val avgPing = if (pingSamples.isNotEmpty()) pingSamples.average().toInt() else null
                val jitter = computeJitter(pingSamples)
                onProgress(
                    SpeedTestState(
                        phase = SpeedTestPhase.PING,
                        server = selected,
                        provider = resolvedProvider,
                        progress = 0.15f + 0.12f * ((idx + 1) / 5f),
                        pingMs = avgPing,
                        jitterMs = jitter,
                        viaVpn = viaVpn
                    )
                )
                delay(60L)
            }
            val finalPing = if (pingSamples.isNotEmpty()) pingSamples.average().toInt() else null
            val finalJitter = computeJitter(pingSamples)

            // Download phase
            val (dlMbps, dlBytes) = runDownloadPhase(
                client = client,
                host = selected.host,
                onSample = { frac, liveMbps, usedBytes ->
                    onProgress(
                        SpeedTestState(
                            phase = SpeedTestPhase.DOWNLOAD,
                            server = selected,
                            provider = resolvedProvider,
                            progress = 0.27f + 0.36f * frac,
                            pingMs = finalPing,
                            jitterMs = finalJitter,
                            liveSpeedMbps = liveMbps,
                            dataUsedBytes = usedBytes,
                            viaVpn = viaVpn
                        )
                    )
                }
            )

            // Upload phase
            val (ulMbps, ulBytes) = runUploadPhase(
                client = client,
                host = selected.host,
                onSample = { frac, liveMbps, usedBytes ->
                    onProgress(
                        SpeedTestState(
                            phase = SpeedTestPhase.UPLOAD,
                            server = selected,
                            provider = resolvedProvider,
                            progress = 0.63f + 0.37f * frac,
                            pingMs = finalPing,
                            jitterMs = finalJitter,
                            liveSpeedMbps = liveMbps,
                            downloadMbps = dlMbps,
                            dataUsedBytes = dlBytes + usedBytes,
                            viaVpn = viaVpn
                        )
                    )
                }
            )

            val totalUsed = dlBytes + ulBytes
            val rating = computeRating(dlMbps, ulMbps, finalPing, finalJitter)
            onProgress(
                SpeedTestState(
                    phase = SpeedTestPhase.COMPLETED,
                    server = selected,
                    provider = resolvedProvider,
                    progress = 1f,
                    pingMs = finalPing,
                    jitterMs = finalJitter,
                    liveSpeedMbps = dlMbps,
                    downloadMbps = dlMbps,
                    uploadMbps = ulMbps,
                    ratingScore = rating,
                    dataUsedBytes = totalUsed,
                    viaVpn = viaVpn
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onProgress(
                SpeedTestState(
                    phase = SpeedTestPhase.FAILED,
                    provider = resolvedProvider,
                    progress = 0f,
                    viaVpn = viaVpn,
                    errorMessage = e.message ?: "SpeedTest error"
                )
            )
        } finally {
            shutdownClient(client)
        }
    }

    private fun detectLocalMobileProvider(context: Context): ProviderInfo? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val activeCaps = cm.getNetworkCapabilities(cm.activeNetwork)
        val hasWifiUnderlying = cm.allNetworks.any { net ->
            val caps = cm.getNetworkCapabilities(net) ?: return@any false
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
        val hasCellularUnderlying = cm.allNetworks.any { net ->
            val caps = cm.getNetworkCapabilities(net) ?: return@any false
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        }
        val isMobileActive = when {
            activeCaps != null && !activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ->
                activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            else -> hasCellularUnderlying && !hasWifiUnderlying
        }
        if (!isMobileActive) return null

        val tm = context.getSystemService(TelephonyManager::class.java) ?: return null
        val simName = runCatching { tm.simOperatorName?.trim() }.getOrNull().orEmpty()
        val netName = runCatching { tm.networkOperatorName?.trim() }.getOrNull().orEmpty()
        val carrier = simName.ifEmpty { netName }
        if (carrier.isEmpty()) return null
        return ProviderInfo(name = carrier, isMobile = true)
    }

    private fun fetchRemoteIsp(client: OkHttpClient): ProviderInfo? {
        runCatching {
            val req = Request.Builder()
                .url("https://speed.cloudflare.com/meta")
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Referer", "https://speed.cloudflare.com/")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val str = resp.body?.byteStream()?.use { it.readImportText(64 * 1024) } ?: return@use
                    val dto = json.decodeFromString<CloudflareMetaDto>(str)
                    val org = dto.asOrganization?.trim().orEmpty()
                    val ip = dto.clientIp?.trim()?.takeIf { it.isNotEmpty() }
                    if (org.isNotEmpty()) {
                        return ProviderInfo(name = org, ip = ip, isMobile = false)
                    }
                }
            }
        }
        return runCatching {
            val req = Request.Builder()
                .url("https://ipwho.is/?fields=ip,connection")
                .header("User-Agent", BROWSER_USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val str = resp.body?.byteStream()?.use { it.readImportText(64 * 1024) } ?: return@use null
                val dto = json.decodeFromString<IpWhoIsDto>(str)
                val name = dto.connection?.isp?.trim()?.ifEmpty { null }
                    ?: dto.connection?.org?.trim()?.ifEmpty { null }
                    ?: return@use null
                ProviderInfo(
                    name = name,
                    ip = dto.ip?.trim()?.takeIf { it.isNotEmpty() },
                    isMobile = false
                )
            }
        }.getOrNull()
    }

    private fun computeRating(
        downloadMbps: Double,
        uploadMbps: Double,
        pingMs: Int?,
        jitterMs: Int?
    ): Double {
        val dl = downloadMbps.coerceAtLeast(0.0)
        val ul = uploadMbps.coerceAtLeast(0.0)

        val dlScore = when {
            dl >= 150.0 -> 4.5
            dl >= 50.0 -> 3.6 + (dl - 50.0) / 100.0 * 0.9
            dl >= 15.0 -> 2.4 + (dl - 15.0) / 35.0 * 1.2
            dl >= 3.0 -> 1.0 + (dl - 3.0) / 12.0 * 1.4
            else -> (dl / 3.0) * 1.0
        }
        val ulScore = when {
            ul >= 80.0 -> 2.5
            ul >= 25.0 -> 1.9 + (ul - 25.0) / 55.0 * 0.6
            ul >= 5.0 -> 1.0 + (ul - 5.0) / 20.0 * 0.9
            else -> (ul / 5.0) * 1.0
        }
        val pingScore = when {
            pingMs == null -> 1.0
            pingMs <= 25 -> 2.0
            pingMs <= 70 -> 1.5 + (70 - pingMs) / 45.0 * 0.5
            pingMs <= 160 -> 0.8 + (160 - pingMs) / 90.0 * 0.7
            pingMs <= 350 -> 0.2 + (350 - pingMs) / 190.0 * 0.6
            else -> 0.1
        }
        val jitterScore = when {
            jitterMs == null -> 0.6
            jitterMs <= 5 -> 1.0
            jitterMs <= 15 -> 0.7 + (15 - jitterMs) / 10.0 * 0.3
            jitterMs <= 40 -> 0.3 + (40 - jitterMs) / 25.0 * 0.4
            else -> 0.1
        }
        val total = (dlScore + ulScore + pingScore + jitterScore).coerceIn(0.0, 10.0)
        return kotlin.math.round(total * 10.0) / 10.0
    }

    private fun shutdownClient(client: OkHttpClient) {
        runCatching {
            client.dispatcher.cancelAll()
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    private fun fetchServers(client: OkHttpClient): List<SpeedTestServer> {
        val headerSets = listOf(
            mapOf(
                "User-Agent" to BROWSER_USER_AGENT,
                "Accept" to "application/json, text/plain, */*",
                "Referer" to "https://www.speedtest.net/",
                "Origin" to "https://www.speedtest.net"
            ),
            emptyMap() // fallback to clean default OkHttp headers if WAF blocks browser-emulated headers
        )

        var lastCode = 0
        var bodyStr: String? = null
        for (headers in headerSets) {
            val builder = Request.Builder().url(SERVERS_API_URL).get()
            headers.forEach { (k, v) -> builder.header(k, v) }
            client.newCall(builder.build()).execute().use { resp ->
                lastCode = resp.code
                if (resp.isSuccessful) {
                    val str = resp.body?.byteStream()?.use { it.readImportText(512 * 1024) } ?: throw IOException("Empty response")
                    bodyStr = str
                } else if (resp.code != 403) {
                    throw IOException("HTTP ${resp.code}")
                }
            }
            if (bodyStr != null) break
        }
        val payload = bodyStr ?: throw IOException("HTTP $lastCode")
        val raw = json.decodeFromString<List<SpeedTestServerDto>>(payload)
        return raw.mapNotNull { dto ->
            val host = extractSafeHost(dto) ?: return@mapNotNull null
            SpeedTestServer(
                id = dto.id,
                name = dto.name.trim(),
                country = dto.country.trim(),
                cc = dto.cc.trim().uppercase(),
                sponsor = dto.sponsor.trim(),
                host = host
            )
        }
    }

    private fun extractSafeHost(dto: SpeedTestServerDto): String? {
        val candidate = dto.host.trim().ifEmpty {
            runCatching { java.net.URI(dto.url.trim()) }.getOrNull()?.let { u ->
                val h = u.host ?: return@let ""
                if (u.port > 0) "$h:${u.port}" else h
            }.orEmpty()
        }
        if (candidate.isEmpty() || candidate.any { it.isISOControl() || it.isWhitespace() || it == '@' || it == '/' }) {
            return null
        }
        val hostname = candidate.substringBefore(':').lowercase().removePrefix("[").removeSuffix("]")
        val portStr = candidate.substringAfter(':', "")
        if (portStr.isNotEmpty()) {
            val port = portStr.toIntOrNull() ?: return null
            if (port !in 1..65535) return null
        }
        if (hostname.isBlank() ||
            hostname == "localhost" ||
            hostname.endsWith(".localhost") ||
            hostname.startsWith("127.") ||
            hostname.startsWith("10.") ||
            hostname.startsWith("192.168.") ||
            hostname.startsWith("169.254.") ||
            hostname == "::1" ||
            hostname == "0.0.0.0" ||
            hostname.contains("::ffff:")
        ) {
            return null
        }
        return candidate
    }

    private fun probeHello(client: OkHttpClient, host: String): Long? {
        for (path in listOf("/hello", "/speedtest/latency.txt")) {
            val rtt = runCatching {
                val req = Request.Builder()
                    .url("https://$host$path")
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Referer", "https://www.speedtest.net/")
                    .header("Cache-Control", "no-store")
                    .get()
                    .build()
                val start = SystemClock.elapsedRealtime()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
                }
            }.getOrNull()
            if (rtt != null) return rtt
        }
        return null
    }

    private suspend fun runDownloadPhase(
        client: OkHttpClient,
        host: String,
        onSample: (Float, Double, Long) -> Unit
    ): Pair<Double, Long> = coroutineScope {
        val totalBytes = AtomicLong(0L)
        val measuredBytes = AtomicLong(0L)
        val startMs = SystemClock.elapsedRealtime()
        val endMs = startMs + PHASE_DURATION_MS

        val workers = List(3) { workerIdx ->
            async(Dispatchers.IO) {
                val buf = ByteArray(16 * 1024)
                var iter = 0
                while (isActive && SystemClock.elapsedRealtime() < endMs) {
                    val req = Request.Builder()
                        .url("https://$host/download?size=$DOWNLOAD_SIZE_BYTES&r=${startMs}_${workerIdx}_${iter++}")
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .header("Referer", "https://www.speedtest.net/")
                        .header("Cache-Control", "no-store")
                        .get()
                        .build()
                    val call = client.newCall(req)
                    var shouldContinue = true
                    try {
                        shouldContinue = call.execute().use { resp ->
                            val stream = if (resp.isSuccessful) resp.body?.byteStream() else null
                            if (stream == null) {
                                false
                            } else {
                                while (isActive && SystemClock.elapsedRealtime() < endMs) {
                                    val read = stream.read(buf)
                                    if (read <= 0) break
                                    totalBytes.addAndGet(read.toLong())
                                    if (SystemClock.elapsedRealtime() - startMs >= WARMUP_MS) {
                                        measuredBytes.addAndGet(read.toLong())
                                    }
                                }
                                true
                            }
                        }
                    } catch (e: CancellationException) {
                        call.cancel()
                        throw e
                    } catch (_: Exception) {
                        if (!isActive) shouldContinue = false
                    } finally {
                        if (SystemClock.elapsedRealtime() >= endMs) {
                            call.cancel()
                        }
                    }
                    if (!shouldContinue) break
                }
            }
        }

        val sampler = launch {
            while (isActive && SystemClock.elapsedRealtime() < endMs) {
                delay(110L)
                val now = SystemClock.elapsedRealtime()
                val elapsed = (now - startMs).coerceAtLeast(1L)
                val frac = (elapsed.toFloat() / PHASE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                val measElapsed = (now - startMs - WARMUP_MS).coerceAtLeast(0L)
                val mbps = if (measElapsed > 120L) {
                    (measuredBytes.get() * 8.0) / (measElapsed / 1000.0) / 1_000_000.0
                } else {
                    (totalBytes.get() * 8.0) / (elapsed / 1000.0) / 1_000_000.0
                }
                onSample(frac, mbps, totalBytes.get())
            }
        }

        workers.awaitAll()
        sampler.cancel()

        val finalElapsed = (SystemClock.elapsedRealtime() - startMs - WARMUP_MS)
            .coerceAtLeast(500L)
        val bytes = measuredBytes.get().takeIf { it > 0L } ?: totalBytes.get()
        val mbps = (bytes * 8.0) / (finalElapsed / 1000.0) / 1_000_000.0
        mbps to totalBytes.get()
    }

    private suspend fun runUploadPhase(
        client: OkHttpClient,
        host: String,
        onSample: (Float, Double, Long) -> Unit
    ): Pair<Double, Long> = coroutineScope {
        val totalBytes = AtomicLong(0L)
        val measuredBytes = AtomicLong(0L)
        val startMs = SystemClock.elapsedRealtime()
        val endMs = startMs + PHASE_DURATION_MS
        val payloadChunk = ByteArray(16 * 1024) { idx -> (idx * 31 + 7).toByte() }
        val octetMedia = "application/octet-stream".toMediaType()

        val workers = List(2) {
            async(Dispatchers.IO) {
                while (isActive && SystemClock.elapsedRealtime() < endMs) {
                    val body = object : RequestBody() {
                        override fun contentType(): MediaType = octetMedia
                        override fun writeTo(sink: BufferedSink) {
                            var sentInStream = 0L
                            val maxPerRequest = 8L * 1024L * 1024L
                            while (isActive && SystemClock.elapsedRealtime() < endMs && sentInStream < maxPerRequest) {
                                sink.write(payloadChunk)
                                sentInStream += payloadChunk.size
                                if (sentInStream % (64 * 1024) == 0L) {
                                    sink.flush()
                                }
                                totalBytes.addAndGet(payloadChunk.size.toLong())
                                if (SystemClock.elapsedRealtime() - startMs >= WARMUP_MS) {
                                    measuredBytes.addAndGet(payloadChunk.size.toLong())
                                }
                            }
                            sink.flush()
                        }
                    }
                    val req = Request.Builder()
                        .url("https://$host/upload")
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .header("Referer", "https://www.speedtest.net/")
                        .header("Cache-Control", "no-store")
                        .post(body)
                        .build()
                    val call = client.newCall(req)
                    var shouldContinue = true
                    try {
                        shouldContinue = call.execute().use { resp ->
                            resp.isSuccessful
                        }
                    } catch (e: CancellationException) {
                        call.cancel()
                        throw e
                    } catch (_: Exception) {
                        if (!isActive) shouldContinue = false
                    } finally {
                        if (SystemClock.elapsedRealtime() >= endMs) {
                            call.cancel()
                        }
                    }
                    if (!shouldContinue) break
                }
            }
        }

        val sampler = launch {
            while (isActive && SystemClock.elapsedRealtime() < endMs) {
                delay(110L)
                val now = SystemClock.elapsedRealtime()
                val elapsed = (now - startMs).coerceAtLeast(1L)
                val frac = (elapsed.toFloat() / PHASE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                val measElapsed = (now - startMs - WARMUP_MS).coerceAtLeast(0L)
                val mbps = if (measElapsed > 120L) {
                    (measuredBytes.get() * 8.0) / (measElapsed / 1000.0) / 1_000_000.0
                } else {
                    (totalBytes.get() * 8.0) / (elapsed / 1000.0) / 1_000_000.0
                }
                onSample(frac, mbps, totalBytes.get())
            }
        }

        workers.awaitAll()
        sampler.cancel()

        val finalElapsed = (SystemClock.elapsedRealtime() - startMs - WARMUP_MS)
            .coerceAtLeast(500L)
        val bytes = measuredBytes.get().takeIf { it > 0L } ?: totalBytes.get()
        val mbps = (bytes * 8.0) / (finalElapsed / 1000.0) / 1_000_000.0
        mbps to totalBytes.get()
    }

    private fun computeJitter(samples: List<Int>): Int? {
        if (samples.size < 2) return null
        var diffSum = 0
        for (i in 1 until samples.size) {
            diffSum += abs(samples[i] - samples[i - 1])
        }
        return diffSum / (samples.size - 1)
    }

    private fun buildClient(socksPort: Int?): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(6, 30, TimeUnit.SECONDS))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)

        if (socksPort != null) {
            builder
                .socketFactory(Socks5SocketFactory("127.0.0.1", socksPort))
                .dns(RemoteSocksDns)
        } else {
            builder.dns(PublicOnlyDns)
        }
        return builder.build()
    }

    private object PublicOnlyDns : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addrs = Dns.SYSTEM.lookup(hostname).filter { addr ->
                !isRestrictedAddress(addr)
            }
            if (addrs.isEmpty()) throw IOException("Blocked restricted destination host")
            return addrs
        }

        private fun isRestrictedAddress(addr: InetAddress): Boolean {
            if (addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress
            ) return true
            val bytes = addr.address
            if (addr is Inet4Address && bytes.size == 4) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                if (b0 == 100 && (b1 in 64..127)) return true // CGNAT 100.64.0.0/10
                if (b0 == 0) return true
            }
            if (addr is Inet6Address && bytes.size == 16) {
                val first = bytes[0].toInt() and 0xFF
                if ((first and 0xFE) == 0xFC) return true // ULA fc00::/7
            }
            return false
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
                connect(InetSocketAddress.createUnresolved(host, port), 6000)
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
        override fun connect(endpoint: SocketAddress?) = connect(endpoint, 6000)
        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            val target = endpoint as? InetSocketAddress ?: throw IOException("Expected InetSocketAddress")
            val connectTimeout = if (timeout > 0) timeout else 6000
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
            if (hostBytes.isEmpty() || hostBytes.size > 255) throw IOException("Invalid host")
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
                else -> throw IOException("Unsupported ATYP: $atyp")
            }
            if (addrLen > 0) readExact(input, ByteArray(addrLen))
            readExact(input, ByteArray(2))
        }

        private fun readExact(input: InputStream, buf: ByteArray) {
            var offset = 0
            while (offset < buf.size) {
                val read = input.read(buf, offset, buf.size - offset)
                if (read < 0) throw EOFException("Unexpected EOF")
                offset += read
            }
        }
    }
}
