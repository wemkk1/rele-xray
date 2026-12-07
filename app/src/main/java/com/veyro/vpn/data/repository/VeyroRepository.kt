package com.veyro.vpn.data.repository

import android.content.Context
import android.os.Build
import com.veyro.vpn.BuildConfig
import com.veyro.vpn.data.local.PreferencesManager
import com.veyro.vpn.data.local.dao.VeyroDao
import com.veyro.vpn.data.local.entity.ServerEntity
import com.veyro.vpn.data.local.entity.SubscriptionEntity
import com.veyro.vpn.data.local.subscriptionDisplayHost
import com.veyro.vpn.domain.model.AppAccentColor
import com.veyro.vpn.domain.model.AppBlurMode
import com.veyro.vpn.domain.model.AppFontStyle
import com.veyro.vpn.domain.model.AppLanguage
import com.veyro.vpn.domain.model.AppSettings
import com.veyro.vpn.domain.model.AppThemeMode
import com.veyro.vpn.domain.model.BalancerStrategy
import com.veyro.vpn.domain.model.HttpPingMode
import com.veyro.vpn.domain.model.PerAppMode
import com.veyro.vpn.domain.model.PingMethod
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.SpeedTestHistoryEntry
import com.veyro.vpn.domain.model.Subscription
import com.veyro.vpn.domain.model.UsageAnalytics
import com.veyro.vpn.native.VeyroCore
import com.veyro.vpn.xray.HttpPingEngine
import com.veyro.vpn.xray.LibXrayManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

class VeyroRepository(
    private val context: Context,
    private val dao: VeyroDao,
    private val prefs: PreferencesManager
) {
    companion object {
        const val LOCAL_SUBSCRIPTION_ID = "local_imports"
    }

    @Serializable
    data class BalancerSpec(
        val strategy: String = "leastPing",
        val sourceSubscriptionId: String? = null,
        val memberIds: List<String> = emptyList(),
        val inlineMembers: List<ServerConfig> = emptyList()
    )

    data class ResolvedBalancer(
        val strategy: String,
        val members: List<ServerConfig>
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val prettyJson = Json {
        prettyPrint = true
    }

    @Serializable
    private data class SubscriptionPayloadDto(
        val title: String? = null,
        val description: String? = null,
        val usedTrafficBytes: Long? = null,
        val totalTrafficBytes: Long? = null,
        val expireTimestamp: Long? = null,
        val updateIntervalHours: Int? = null,
        val profileWebPageUrl: String? = null,
        val supportUrl: String? = null,
        val servers: List<ServerConfig> = emptyList()
    )

    @Serializable
    private data class PingTarget(
        val id: String,
        val host: String,
        val port: Int,
        @SerialName("is_balancer") val isBalancer: Boolean = false
    )

    @Serializable
    private data class PingResult(
        val id: String,
        @SerialName("ping_ms") val pingMs: Long
    )

    fun observeSubscriptions(): Flow<List<Subscription>> =
        dao.observeSubscriptions().map { list -> list.map { it.toDomain() } }

    fun observeServers(): Flow<List<ServerConfig>> =
        dao.observeServers().map { list -> list.map { it.toDomain() } }

    val selectedServerId: Flow<String?> = prefs.selectedServerId

    val totalTrafficBytes: Flow<Pair<Long, Long>> = prefs.totalTrafficBytes

    val usageAnalytics: Flow<UsageAnalytics> = prefs.usageAnalytics

    val speedTestHistory: Flow<List<SpeedTestHistoryEntry>> = prefs.speedTestHistory

    val settings: Flow<AppSettings> = prefs.settings

    suspend fun getSettings(): AppSettings {
        val hwid = prefs.ensureHwidGenerated()
        val s = prefs.settings.first()
        return if (s.hwid.isBlank()) s.copy(hwid = hwid) else s
    }

    suspend fun getXrayVersion(): String = withContext(Dispatchers.IO) {
        LibXrayManager.getXrayVersion()
    }

    suspend fun getSelectedServer(): ServerConfig? {
        val all = dao.getAllServers()
        if (all.isEmpty()) return null
        val selectedId = prefs.selectedServerId.firstOrNull()
        return all.firstOrNull { it.id == selectedId }?.toDomain() ?: all.first().toDomain()
    }

    suspend fun getServerById(id: String): ServerConfig? =
        dao.getServerById(id)?.toDomain()

    suspend fun buildDisplayXrayJson(server: ServerConfig): String = withContext(Dispatchers.IO) {
        if (!server.nativeConfigFormat.isNullOrBlank()) return@withContext ""
        val candidateJson = server.rawXrayJson?.trim()?.takeIf { it.startsWith("{") }
            ?: server.rawUri.trim().takeIf { it.startsWith("{") }
        if (candidateJson != null) {
            val pretty = runCatching {
                val elem = json.parseToJsonElement(candidateJson)
                prettyJson.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), elem)
            }.getOrNull()
            if (!pretty.isNullOrBlank()) return@withContext pretty
        }
        val settings = getSettings()
        if (server.isBalancer) {
            val resolved = resolveBalancerForVpn(server)
            if (resolved.members.isNotEmpty()) {
                return@withContext VeyroCore.buildXrayBalancerConfigWithRouting(
                    membersJson = json.encodeToString(resolved.members),
                    strategy = resolved.strategy,
                    probeUrl = settings.pingTestUrl,
                    enableTun = false,
                    socksPort = 10808,
                    httpPort = 10809,
                    apiPort = 10085,
                    bypassRu = settings.bypassRuTraffic,
                    bypassCn = settings.bypassCnTraffic
                )
            }
        }
        VeyroCore.buildXrayConfigWithRouting(
            serverJson = json.encodeToString(server),
            enableTun = false,
            socksPort = 10808,
            httpPort = 10809,
            apiPort = 10085,
            bypassRu = settings.bypassRuTraffic,
            bypassCn = settings.bypassCnTraffic
        )
    }

    suspend fun selectServer(serverId: String) {
        prefs.setSelectedServerId(serverId)
    }

    suspend fun addSubscription(name: String, url: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            val subId = UUID.randomUUID().toString()
            val rawJson = fetchSubscriptionWithDeviceHeaders(cleanUrl, timeoutSec = 15)
            val payload = decodePayloadJson(rawJson, subId)
            require(payload.servers.isNotEmpty()) { "No supported server links found" }

            val resolvedTitle = name.trim().ifEmpty {
                payload.title?.trim()?.ifEmpty { null } ?: cleanUrl
            }.let { if (it == cleanUrl) subscriptionDisplayHost(cleanUrl) else it }

            val subEntity = SubscriptionEntity(
                id = subId,
                name = resolvedTitle,
                description = payload.description,
                usedTrafficBytes = payload.usedTrafficBytes,
                totalTrafficBytes = payload.totalTrafficBytes,
                expireTimestamp = payload.expireTimestamp,
                url = cleanUrl,
                lastUpdated = System.currentTimeMillis(),
                isLocal = false,
                isPinned = false,
                updateIntervalHours = payload.updateIntervalHours,
                backgroundUpdateEnabled = true,
                autoUpdateOnOpen = false,
                pingOnOpen = false,
                connectOnOpen = false,
                timeoutSec = 10,
                profileWebPageUrl = payload.profileWebPageUrl,
                supportUrl = payload.supportUrl
            )
            dao.replaceSubscriptionServers(
                subEntity,
                payload.servers.map { ServerEntity.fromDomain(it) }
            )
            ensureSelectedServerExists(payload.servers.first().id)
            payload.servers.size
        }
    }

    suspend fun refreshSubscription(subscriptionId: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val sub = dao.getSubscriptionById(subscriptionId)
                ?: throw IllegalArgumentException("Subscription not found")
            if (sub.isLocal) return@runCatching 0

            val rawJson = fetchSubscriptionWithDeviceHeaders(sub.url, sub.timeoutSec)
            val payload = decodePayloadJson(rawJson, sub.id)
            require(payload.servers.isNotEmpty()) { "No supported server links found" }

            val existingServers = dao.getServersBySubscription(sub.id)
            val prevSelectedId = prefs.selectedServerId.first()
            var reusedSelectedId = false
            val prevByKey = existingServers.associateBy {
                "${it.protocol}|${it.address}|${it.port}|${it.name}|${it.rawUri}"
            }
            val mergedServers = payload.servers.map { incoming ->
                val match = prevByKey["${incoming.protocol}|${incoming.address}|${incoming.port}|${incoming.name}|${incoming.rawUri}"]
                    ?: existingServers.firstOrNull {
                        (incoming.rawUri.isNotBlank() && it.rawUri == incoming.rawUri) ||
                            (it.name == incoming.name && it.address == incoming.address && it.port == incoming.port)
                    }
                if (match != null) {
                    val preservedPing = match.pingMs
                    if (!reusedSelectedId && match.id == prevSelectedId) {
                        reusedSelectedId = true
                        incoming.copy(id = match.id, pingMs = preservedPing)
                    } else {
                        incoming.copy(pingMs = preservedPing)
                    }
                } else {
                    incoming
                }
            }

            val updatedTitle = payload.title?.trim()?.ifEmpty { null } ?: sub.name
            val updatedSub = sub.copy(
                name = updatedTitle,
                description = payload.description ?: sub.description,
                usedTrafficBytes = payload.usedTrafficBytes ?: sub.usedTrafficBytes,
                totalTrafficBytes = payload.totalTrafficBytes ?: sub.totalTrafficBytes,
                expireTimestamp = payload.expireTimestamp ?: sub.expireTimestamp,
                updateIntervalHours = payload.updateIntervalHours ?: sub.updateIntervalHours,
                profileWebPageUrl = payload.profileWebPageUrl ?: sub.profileWebPageUrl,
                supportUrl = payload.supportUrl ?: sub.supportUrl,
                lastUpdated = System.currentTimeMillis()
            )
            dao.replaceSubscriptionServers(
                updatedSub,
                mergedServers.map { ServerEntity.fromDomain(it) }
            )
            ensureSelectedServerExists(mergedServers.first().id)
            mergedServers.size
        }
    }

    suspend fun getAllSubscriptionsOnce(): List<Subscription> = withContext(Dispatchers.IO) {
        dao.getAllSubscriptions().map { it.toDomain() }
    }

    suspend fun getServersForSubscription(subscriptionId: String): List<ServerConfig> = withContext(Dispatchers.IO) {
        dao.getServersBySubscription(subscriptionId).map { it.toDomain() }
    }

    suspend fun toggleSubscriptionPinned(subscriptionId: String) = withContext(Dispatchers.IO) {
        val sub = dao.getSubscriptionById(subscriptionId) ?: return@withContext
        dao.updateSubscription(sub.copy(isPinned = !sub.isPinned))
    }

    suspend fun updateSubscriptionSettings(
        subscriptionId: String,
        backgroundUpdateEnabled: Boolean,
        autoUpdateOnOpen: Boolean,
        pingOnOpen: Boolean,
        connectOnOpen: Boolean,
        timeoutSec: Int
    ) = withContext(Dispatchers.IO) {
        val sub = dao.getSubscriptionById(subscriptionId) ?: return@withContext
        dao.updateSubscription(
            sub.copy(
                backgroundUpdateEnabled = backgroundUpdateEnabled,
                autoUpdateOnOpen = autoUpdateOnOpen,
                pingOnOpen = pingOnOpen,
                connectOnOpen = connectOnOpen,
                timeoutSec = timeoutSec.coerceIn(5, 20)
            )
        )
    }

    suspend fun refreshDueBackgroundSubscriptions(): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val subs = dao.getAllSubscriptions().map { it.toDomain() }
        var updatedCount = 0
        for (sub in subs) {
            if (sub.isLocal || !sub.backgroundUpdateEnabled) continue
            val intervalMs = sub.effectiveUpdateIntervalHours * 3_600_000L
            if (now - sub.lastUpdated >= intervalMs) {
                if (refreshSubscription(sub.id).isSuccess) {
                    updatedCount++
                }
            }
        }
        updatedCount
    }

    suspend fun importFromText(rawText: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = VeyroCore.parseSubscriptionText(rawText)
            val payload = decodePayloadJson(rawJson, LOCAL_SUBSCRIPTION_ID)
            val servers = payload.servers
            require(servers.isNotEmpty()) { "No supported server links in clipboard" }

            val existingLocal = dao.getSubscriptionById(LOCAL_SUBSCRIPTION_ID)
            val existingCount = if (existingLocal != null) {
                dao.getAllServers().count { it.subscriptionId == LOCAL_SUBSCRIPTION_ID }
            } else 0

            if (existingLocal == null) {
                dao.insertSubscription(
                    SubscriptionEntity(
                        id = LOCAL_SUBSCRIPTION_ID,
                        name = payload.title ?: "Imported",
                        description = payload.description,
                        usedTrafficBytes = payload.usedTrafficBytes,
                        totalTrafficBytes = payload.totalTrafficBytes,
                        expireTimestamp = payload.expireTimestamp,
                        url = "",
                        lastUpdated = System.currentTimeMillis(),
                        isLocal = true
                    )
                )
            } else {
                dao.updateSubscription(
                    existingLocal.copy(
                        description = payload.description ?: existingLocal.description,
                        usedTrafficBytes = payload.usedTrafficBytes ?: existingLocal.usedTrafficBytes,
                        totalTrafficBytes = payload.totalTrafficBytes ?: existingLocal.totalTrafficBytes,
                        expireTimestamp = payload.expireTimestamp ?: existingLocal.expireTimestamp,
                        lastUpdated = System.currentTimeMillis()
                    )
                )
            }

            val orderedServers = servers.mapIndexed { idx, s ->
                s.copy(sortOrder = existingCount + idx)
            }
            dao.insertServers(orderedServers.map { ServerEntity.fromDomain(it) })
            ensureSelectedServerExists(orderedServers.first().id)
            orderedServers.size
        }
    }

    suspend fun importBackupServers(servers: List<ServerConfig>): Int = withContext(Dispatchers.IO) {
        val sanitized = servers
            .asSequence()
            .filter { s ->
                s.id.isNotBlank() &&
                    s.id.length <= 128 &&
                    s.address.isNotBlank() &&
                    s.address.length <= 255 &&
                    !s.address.any { it.isISOControl() || it.isWhitespace() } &&
                    s.port in 1..65535 &&
                    s.uuid.isNotBlank() &&
                    s.uuid.length <= 128 &&
                    !s.name.any { it.isISOControl() }
            }
            .take(500)
            .map { it.copy(subscriptionId = LOCAL_SUBSCRIPTION_ID, name = it.name.take(120)) }
            .toList()
        if (sanitized.isEmpty()) return@withContext 0
        if (dao.getSubscriptionById(LOCAL_SUBSCRIPTION_ID) == null) {
            dao.insertSubscription(
                SubscriptionEntity(
                    id = LOCAL_SUBSCRIPTION_ID,
                    name = "Imported",
                    description = null,
                    usedTrafficBytes = null,
                    totalTrafficBytes = null,
                    expireTimestamp = null,
                    url = "",
                    lastUpdated = System.currentTimeMillis(),
                    isLocal = true
                )
            )
        }
        dao.insertServers(sanitized.map { ServerEntity.fromDomain(it) })
        sanitized.size
    }

    suspend fun deleteSubscription(subscriptionId: String) {
        HttpPingEngine.stopProbeIfActive()
        dao.deleteSubscription(subscriptionId)
    }

    suspend fun resolveBalancerForVpn(balancer: ServerConfig): ResolvedBalancer = withContext(Dispatchers.IO) {
        val spec = balancer.balancerJson?.let { raw ->
            runCatching { json.decodeFromString<BalancerSpec>(raw) }.getOrNull()
        } ?: BalancerSpec(strategy = balancer.network.ifBlank { "leastPing" })

        val allNonBalancers = dao.getAllServers().map { it.toDomain() }
            .filter { !it.isBalancer && it.nativeConfigFormat.isNullOrBlank() }
        val members = when {
            !spec.sourceSubscriptionId.isNullOrBlank() ->
                allNonBalancers.filter { it.subscriptionId == spec.sourceSubscriptionId }
            spec.memberIds.isNotEmpty() -> {
                val idSet = spec.memberIds.toSet()
                allNonBalancers.filter { it.id in idSet }
            }
            else -> spec.inlineMembers
        }
        ResolvedBalancer(
            strategy = spec.strategy,
            members = members
        )
    }

    suspend fun pingServer(server: ServerConfig): Long? = withContext(Dispatchers.IO) {
        if (!server.nativeConfigFormat.isNullOrBlank()) {
            dao.updateServerPing(server.id, null)
            return@withContext null
        }
        val currentSettings = getSettings()
        val pingTimeoutMs = currentSettings.pingTimeoutMs.coerceIn(500, 15000)

        if (server.isBalancer) {
            val resolved = resolveBalancerForVpn(server)
            if (resolved.members.isEmpty()) {
                dao.updateServerPing(server.id, null)
                return@withContext null
            }
            val best = pingServersInternal(resolved.members, pingTimeoutMs, persistIndividual = false)
            dao.updateServerPing(server.id, best)
            return@withContext best
        }

        val latency: Long? = when (currentSettings.pingMethod) {
            PingMethod.TCP, PingMethod.ICMP -> {
                val raw = VeyroCore.measurePingSocket(
                    host = server.address,
                    port = server.port,
                    mode = currentSettings.pingMethod.name,
                    timeoutMs = pingTimeoutMs
                )
                when {
                    raw == -2L -> -2L
                    raw >= 0L -> raw
                    else -> null
                }
            }

            PingMethod.GET, PingMethod.HEAD -> {
                HttpPingEngine.pingServers(
                    context = context,
                    servers = listOf(server),
                    method = currentSettings.pingMethod,
                    httpPingMode = currentSettings.httpPingMode,
                    timeoutMs = pingTimeoutMs,
                    testUrl = currentSettings.pingTestUrl
                )[server.id]
            }
        }
        dao.updateServerPing(server.id, latency)
        latency
    }

    suspend fun pingSubscription(subscriptionId: String) = withContext(Dispatchers.IO) {
        val allInSub = dao.getServersBySubscription(subscriptionId).map { it.toDomain() }
            .filter { it.nativeConfigFormat.isNullOrBlank() }
        if (allInSub.isEmpty()) return@withContext
        val timeoutMs = getSettings().pingTimeoutMs.coerceIn(500, 15000)
        val regularServers = allInSub.filter { !it.isBalancer }
        if (regularServers.isNotEmpty()) {
            pingServersInternal(regularServers, timeoutMs, persistIndividual = true)
        }
        val balancers = allInSub.filter { it.isBalancer }
        for (bal in balancers) {
            pingServer(bal)
        }
    }

    private suspend fun pingServersInternal(
        servers: List<ServerConfig>,
        timeoutMs: Int,
        persistIndividual: Boolean
    ): Long? {
        val currentSettings = getSettings()
        var best: Long? = null
        when (currentSettings.pingMethod) {
            PingMethod.TCP, PingMethod.ICMP -> {
                val targetsJson = json.encodeToString(
                    servers.map {
                        PingTarget(
                            id = it.id,
                            host = it.address,
                            port = it.port,
                            isBalancer = it.isBalancer
                        )
                    }
                )
                val resultsJson = VeyroCore.measurePingsBatchSocket(
                    targetsJson = targetsJson,
                    mode = currentSettings.pingMethod.name,
                    timeoutMs = timeoutMs
                )
                val results = runCatching {
                    json.decodeFromString<List<PingResult>>(resultsJson)
                }.getOrDefault(emptyList())

                for (item in results) {
                    val latency = when {
                        item.pingMs == -2L -> -2L
                        item.pingMs >= 0L -> item.pingMs
                        else -> null
                    }
                    if (latency != null && latency >= 0L && (best == null || latency < best)) {
                        best = latency
                    }
                    if (persistIndividual) {
                        dao.updateServerPing(item.id, latency)
                    }
                }
            }

            PingMethod.GET, PingMethod.HEAD -> {
                val resultMap = HttpPingEngine.pingServers(
                    context = context,
                    servers = servers,
                    method = currentSettings.pingMethod,
                    httpPingMode = currentSettings.httpPingMode,
                    timeoutMs = timeoutMs,
                    testUrl = currentSettings.pingTestUrl,
                    onServerResult = if (persistIndividual) {
                        { id, lat -> dao.updateServerPing(id, lat) }
                    } else null
                )
                for (srv in servers) {
                    val latency = resultMap[srv.id]
                    if (latency != null && (best == null || latency < best)) {
                        best = latency
                    }
                }
            }
        }
        return best
    }

    suspend fun addTrafficBytes(
        downloadDelta: Long,
        uploadDelta: Long,
        activeSecondsDelta: Long = 0L
    ) {
        prefs.addTrafficBytes(downloadDelta, uploadDelta, activeSecondsDelta)
    }

    suspend fun recordVpnConnect() {
        prefs.recordVpnConnect()
    }

    suspend fun recordVpnDisconnect() {
        prefs.recordVpnDisconnect()
    }

    suspend fun saveSpeedTestHistory(entry: SpeedTestHistoryEntry) {
        prefs.addSpeedTestHistory(entry)
    }

    suspend fun clearSpeedTestHistory() {
        prefs.clearSpeedTestHistory()
    }

    suspend fun resetTotalTraffic() {
        prefs.resetTotalTraffic()
    }

    suspend fun setPingMethod(method: PingMethod) {
        HttpPingEngine.stopProbeIfActive()
        prefs.setPingMethod(method)
    }

    suspend fun setHttpPingMode(mode: HttpPingMode) {
        HttpPingEngine.stopProbeIfActive()
        prefs.setHttpPingMode(mode)
    }
    suspend fun setPingTimeoutMs(timeoutMs: Int) = prefs.setPingTimeoutMs(timeoutMs)
    suspend fun setPingTestUrl(url: String) {
        val trimmed = url.trim()
        val safeUrl = if ((trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) &&
            !trimmed.any { it.isISOControl() || it.isWhitespace() }
        ) {
            trimmed
        } else {
            "https://www.gstatic.com/generate_204"
        }
        prefs.setPingTestUrl(safeUrl)
    }
    suspend fun setTunEnabled(enabled: Boolean) = prefs.setTunEnabled(enabled)
    suspend fun setDnsProvider(provider: com.veyro.vpn.domain.model.DnsProvider) = prefs.setDnsProvider(provider)
    suspend fun setCustomDns(dns: String) = prefs.setCustomDns(dns)
    suspend fun togglePinnedServer(serverId: String) = prefs.togglePinnedServer(serverId)
    suspend fun deleteServer(serverId: String) = withContext(Dispatchers.IO) {
        dao.deleteServerById(serverId)
        val remaining = dao.getAllServers()
        if (prefs.selectedServerId.first() == serverId) {
            prefs.setSelectedServerId(remaining.firstOrNull()?.id)
        }
    }
    suspend fun setSpooferMode(mode: com.veyro.vpn.domain.model.SpooferMode) = prefs.setSpooferMode(mode)
    suspend fun setSendHwid(enabled: Boolean) = prefs.setSendHwid(enabled)
    suspend fun updateSpoofField(field: String, value: String) = prefs.updateSpoofField(field, value)
    suspend fun regenerateSpoofIdentity() = prefs.regenerateSpoofIdentity()
    suspend fun setBypassRuTraffic(enabled: Boolean) = prefs.setBypassRuTraffic(enabled)
    suspend fun setBlockAds(enabled: Boolean) = prefs.setBlockAds(enabled)
    suspend fun setAutoConnectOnBoot(enabled: Boolean) = prefs.setAutoConnectOnBoot(enabled)
    suspend fun setBypassCnTraffic(enabled: Boolean) = prefs.setBypassCnTraffic(enabled)
    suspend fun setPerAppMode(mode: PerAppMode) = prefs.setPerAppMode(mode)
    suspend fun setSelectedAppPackages(packages: Set<String>) = prefs.setSelectedAppPackages(packages)
    suspend fun setLanguage(language: AppLanguage) = prefs.setLanguage(language)
    suspend fun setThemeMode(mode: AppThemeMode) = prefs.setThemeMode(mode)
    suspend fun setAccentColor(accent: AppAccentColor) = prefs.setAccentColor(accent)
    suspend fun setFontStyle(font: AppFontStyle) = prefs.setFontStyle(font)
    suspend fun setBlurMode(blur: AppBlurMode) = prefs.setBlurMode(blur)
    suspend fun setBlurPercent(percent: Int) = prefs.setBlurPercent(percent)
    suspend fun setUserAgent(userAgent: String) = prefs.setUserAgent(userAgent)

    private fun validateSubscriptionUrl(rawUrl: String) {
        require(rawUrl.length <= 8192 && !rawUrl.any { it.isISOControl() || it.isWhitespace() }) {
            "Invalid characters in subscription URL"
        }
        val parsed = runCatching { java.net.URI(rawUrl) }.getOrNull()
            ?: throw IllegalArgumentException("Invalid subscription URL")
        val scheme = parsed.scheme?.lowercase()
        require(scheme == "https") {
            "Subscription URL must use HTTPS"
        }
        require(parsed.userInfo.isNullOrEmpty()) {
            "Credentials in subscription URL are not allowed"
        }
        val host = parsed.host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]")?.trimEnd('.')
        require(!host.isNullOrBlank()) { "Subscription URL is missing a host" }
        val isDisallowedName = host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.contains("::ffff:")
        require(!isDisallowedName) { "Disallowed subscription host" }

        val resolved = runCatching { java.net.InetAddress.getAllByName(host) }.getOrNull()
        if (resolved != null) {
            for (addr in resolved) {
                require(!isDisallowedInetAddress(addr)) {
                    "Disallowed subscription address"
                }
            }
        }
    }

    private fun isDisallowedInetAddress(addr: java.net.InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val isCgnat = b0 == 100 && (b1 in 64..127)
            val isBenchmark = b0 == 198 && (b1 in 18..19)
            if (isCgnat || isBenchmark || b0 == 0) return true
        } else if (bytes.size == 16) {
            val firstWord = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
            val isUla = (firstWord and 0xFE00) == 0xFC00
            if (isUla) return true
        }
        return false
    }

    private suspend fun fetchSubscriptionWithDeviceHeaders(
        url: String,
        timeoutSec: Int = 15
    ): String {
        validateSubscriptionUrl(url)
        val currentSettings = getSettings()
        fun sanitizeHeader(value: String): String =
            value.replace("\r", "").replace("\n", "").filter { !it.isISOControl() }.trim().take(64)
        val appVer = sanitizeHeader(currentSettings.spoofAppVersion).ifBlank { BuildConfig.VERSION_NAME }
        val osName = sanitizeHeader(currentSettings.spoofOs).ifBlank { "Android" }
        val osVer = sanitizeHeader(currentSettings.spoofOsVersion).ifBlank { Build.VERSION.RELEASE ?: "15" }
        val model = sanitizeHeader(currentSettings.spoofDeviceModel).ifBlank { "${Build.MANUFACTURER} ${Build.MODEL}".trim() }
        val effectiveUa = when (currentSettings.spooferMode) {
            com.veyro.vpn.domain.model.SpooferMode.HAPP -> "Happ/$appVer/$osName"
            com.veyro.vpn.domain.model.SpooferMode.INCY -> "INCY/$appVer/${osName.lowercase()}"
            com.veyro.vpn.domain.model.SpooferMode.DISABLED -> "Veyro/${BuildConfig.VERSION_NAME}/android"
        }
        val effectiveHwid = if (currentSettings.spooferMode != com.veyro.vpn.domain.model.SpooferMode.DISABLED && currentSettings.sendHwid) {
            sanitizeHeader(currentSettings.hwid)
        } else {
            ""
        }
        return VeyroCore.fetchAndParseSubscriptionWithHeaders(
            url = url,
            userAgent = effectiveUa,
            hwid = effectiveHwid,
            deviceOs = osName,
            verOs = osVer,
            deviceModel = model,
            appVersion = appVer,
            timeoutSecs = timeoutSec.coerceIn(5, 20)
        )
    }

    private data class DecodedPayload(
        val title: String?,
        val description: String?,
        val usedTrafficBytes: Long?,
        val totalTrafficBytes: Long?,
        val expireTimestamp: Long?,
        val updateIntervalHours: Int?,
        val profileWebPageUrl: String?,
        val supportUrl: String?,
        val servers: List<ServerConfig>
    )

    private fun decodePayloadJson(rawJson: String, subscriptionId: String): DecodedPayload {
        val trimmed = rawJson.trim()
        val obj = json.decodeFromString<JsonObject>(trimmed)
        obj["error"]?.jsonPrimitive?.content?.let { errMsg ->
            throw IllegalStateException(errMsg)
        }

        val dto = json.decodeFromString<SubscriptionPayloadDto>(trimmed)
        val orderedServers = dto.servers.mapIndexed { index, server ->
            server.copy(
                id = "${subscriptionId}:${server.id}",
                subscriptionId = subscriptionId,
                sortOrder = index
            )
        }
        return DecodedPayload(
            title = dto.title,
            description = dto.description,
            usedTrafficBytes = dto.usedTrafficBytes,
            totalTrafficBytes = dto.totalTrafficBytes,
            expireTimestamp = dto.expireTimestamp,
            updateIntervalHours = dto.updateIntervalHours,
            profileWebPageUrl = dto.profileWebPageUrl,
            supportUrl = dto.supportUrl,
            servers = orderedServers
        )
    }

    private suspend fun ensureSelectedServerExists(fallbackId: String) {
        val current = prefs.selectedServerId.firstOrNull()
        if (current == null || dao.getServerById(current) == null) {
            prefs.setSelectedServerId(fallbackId)
        }
    }
}
