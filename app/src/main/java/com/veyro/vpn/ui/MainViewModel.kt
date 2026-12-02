package com.veyro.vpn.ui

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.VpnService
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.domain.model.AppAccentColor
import com.veyro.vpn.domain.model.AppBlurMode
import com.veyro.vpn.domain.model.AppFontStyle
import com.veyro.vpn.domain.model.AppLanguage
import com.veyro.vpn.domain.model.AppSettings
import com.veyro.vpn.domain.model.AppThemeMode
import com.veyro.vpn.domain.model.BalancerStrategy
import com.veyro.vpn.domain.model.BannerKind
import com.veyro.vpn.domain.model.ExpressiveBanner
import com.veyro.vpn.domain.model.HttpPingMode
import com.veyro.vpn.domain.model.PerAppMode
import com.veyro.vpn.domain.model.PingMethod
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.SpeedTestHistoryEntry
import com.veyro.vpn.domain.model.Subscription
import com.veyro.vpn.domain.model.TrafficStats
import com.veyro.vpn.domain.model.UsageAnalytics
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.ui.i18n.stringsFor
import com.veyro.vpn.vpn.VeyroVpnService
import com.veyro.vpn.vpn.VpnStateHolder
import com.veyro.vpn.xray.SpeedTestEngine
import com.veyro.vpn.xray.SpeedTestPhase
import com.veyro.vpn.xray.SpeedTestState
import com.veyro.vpn.util.readImportText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val icon: ImageBitmap? = null
)

data class AppUpdateInfo(
    val version: String,
    val releaseUrl: String
)

private data class VpnSnapshot(
    val status: VpnStatus,
    val stats: TrafficStats,
    val error: String?,
    val server: ServerConfig?
)

data class MainUiState(
    val vpnStatus: VpnStatus = VpnStatus.DISCONNECTED,
    val trafficStats: TrafficStats = TrafficStats(),
    val usageAnalytics: UsageAnalytics = UsageAnalytics(),
    val subscriptions: List<Subscription> = emptyList(),
    val servers: List<ServerConfig> = emptyList(),
    val selectedServer: ServerConfig? = null,
    val activeServer: ServerConfig? = null,
    val settings: AppSettings = AppSettings(),
    val xrayVersion: String = "Xray-core 26.11.9",
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isRefreshing: Boolean = false,
    val refreshingSubscriptionIds: Set<String> = emptySet(),
    val pingingSubscriptionIds: Set<String> = emptySet(),
    val pingingServerIds: Set<String> = emptySet(),
    val speedTestState: SpeedTestState = SpeedTestState(),
    val speedTestHistory: List<SpeedTestHistoryEntry> = emptyList(),
    val externalIp: String? = null,
    val originCity: String? = null,
    val originLongitude: Float? = null,
    val originLatitude: Float? = null,
    val tunnelPingMs: Long? = null,
    val availableUpdate: AppUpdateInfo? = null,
    val banner: ExpressiveBanner? = null
)

private data class OriginLocation(val city: String, val lon: Float, val lat: Float)
private data class IpSnapshot(val ip: String?, val update: AppUpdateInfo?, val ping: Long?, val origin: OriginLocation?)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as VeyroApplication).repository

    private val isRefreshing = MutableStateFlow(false)
    private val refreshingSubscriptionIds = MutableStateFlow<Set<String>>(emptySet())
    private val pingingSubscriptionIds = MutableStateFlow<Set<String>>(emptySet())
    private val pingingServerIds = MutableStateFlow<Set<String>>(emptySet())
    private val transientBanner = MutableStateFlow<ExpressiveBanner?>(null)
    private var nextBannerId = 1L
    private val xrayVersion = MutableStateFlow("Xray-core 26.11.9")
    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val speedTestState = MutableStateFlow(SpeedTestState())
    private val externalIp = MutableStateFlow<String?>(null)
    private val origin = MutableStateFlow<OriginLocation?>(null)
    private val availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    private var ipFetchJob: Job? = null
    private var tunnelPingJob: Job? = null
    private val tunnelPing = MutableStateFlow<Long?>(null)
    private var speedTestJob: Job? = null
    private val _pendingAutoConnectServerId = MutableStateFlow<String?>(null)
    val pendingAutoConnectServerId: StateFlow<String?> = _pendingAutoConnectServerId

    init {
        viewModelScope.launch {
            repository.getSettings() // ensures HWID is generated once
            xrayVersion.value = repository.getXrayVersion()
            checkForAppUpdate()
            runAppOpenActions()
        }
        viewModelScope.launch {
            combine(VpnStateHolder.status, VpnStateHolder.activeServer) { st, srv ->
                st to srv?.id
            }.collect { (st, _) ->
                tunnelPingJob?.cancel()
                tunnelPing.value = null
                when (st) {
                    VpnStatus.CONNECTING -> {
                        ipFetchJob?.cancel()
                        externalIp.value = "..."
                    }
                    VpnStatus.CONNECTED -> {
                        refreshExternalIp(useVpnSocks = true)
                        checkTunnelPing()
                    }
                    VpnStatus.DISCONNECTED -> refreshExternalIp(useVpnSocks = false)
                }
            }
        }
    }

    fun checkTunnelPing() {
        val port = VpnStateHolder.activeSocksPort ?: return
        if (VpnStateHolder.status.value != VpnStatus.CONNECTED || tunnelPingJob?.isActive == true) return
        tunnelPing.value = 0L
        tunnelPingJob = viewModelScope.launch {
            val settings = repository.getSettings()
            val latency = com.veyro.vpn.xray.HttpPingEngine.pingActiveTunnel(port, settings.pingTestUrl, settings.pingTimeoutMs)
            if (VpnStateHolder.status.value == VpnStatus.CONNECTED && VpnStateHolder.activeSocksPort == port) {
                tunnelPing.value = latency ?: -1L
            }
        }
    }

    private fun refreshExternalIp(useVpnSocks: Boolean) {
        ipFetchJob?.cancel()
        ipFetchJob = viewModelScope.launch(Dispatchers.IO) {
            val attempts = if (useVpnSocks) listOf(350L, 1200L, 2500L) else listOf(300L, 1500L)
            for (waitMs in attempts) {
                kotlinx.coroutines.delay(waitMs)
                val socksPort = if (useVpnSocks) VpnStateHolder.activeSocksPort else null
                if (useVpnSocks && socksPort == null) continue
                val ip = runCatching {
                    val url = java.net.URL("https://ipinfo.io/ip")
                    val proxy = if (socksPort != null) {
                        java.net.Proxy(
                            java.net.Proxy.Type.SOCKS,
                            java.net.InetSocketAddress("127.0.0.1", socksPort)
                        )
                    } else {
                        java.net.Proxy.NO_PROXY
                    }
                    val conn = (url.openConnection(proxy) as javax.net.ssl.HttpsURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        useCaches = false
                        instanceFollowRedirects = false
                        setRequestProperty("Connection", "close")
                        setRequestProperty("User-Agent", "curl/8.0")
                    }
                    try {
                        if (conn.responseCode != 200) null else conn.inputStream.use { it.readImportText(128) }
                            .trim().takeIf { it.isNotEmpty() && it.length <= 45 && it.all { ch -> ch in "0123456789abcdefABCDEF:." } }
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
                if (ip != null) {
                    externalIp.value = ip
                    if (!useVpnSocks) {
                        runCatching {
                            val geo = (java.net.URL("https://ipinfo.io/json").openConnection(java.net.Proxy.NO_PROXY) as javax.net.ssl.HttpsURLConnection).apply {
                                connectTimeout = 5000
                                readTimeout = 5000
                                instanceFollowRedirects = false
                            }
                            try {
                                if (geo.responseCode == 200) {
                                    val body = geo.inputStream.use { it.readImportText(8192) }
                                    val json = org.json.JSONObject(body)
                                    val coords = json.optString("loc").split(',')
                                    if (VpnStateHolder.status.value == VpnStatus.DISCONNECTED &&
                                        json.optString("ip") == ip && coords.size == 2) {
                                        val lat = coords[0].toFloatOrNull()
                                        val lon = coords[1].toFloatOrNull()
                                        if (lat != null && lon != null && lat in -85f..85f && lon in -180f..180f) {
                                            origin.value = OriginLocation(json.optString("city").take(80), lon, lat)
                                        }
                                    }
                                }
                            } finally { geo.disconnect() }
                        }
                    }
                    return@launch
                }
            }
        }
    }

    fun checkForUpdatesManual() {
        viewModelScope.launch(Dispatchers.IO) {
            val info = runCatching {
                val url = java.net.URL("https://api.github.com/repos/wemkk1/veyro-xray/releases/latest")
                val conn = (url.openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Veyro-Android")
                }
                val body = conn.inputStream.use { it.readImportText(2 * 1024 * 1024) }
                val root = org.json.JSONObject(body)
                val tag = root.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
                val htmlUrl = root.optString("html_url", "").trim()
                if (tag.isNotEmpty() &&
                    htmlUrl.startsWith("https://github.com/wemkk1/veyro-xray/releases/") &&
                    compareVersions(tag, com.veyro.vpn.BuildConfig.VERSION_NAME) > 0
                ) {
                    AppUpdateInfo(version = tag, releaseUrl = htmlUrl)
                } else {
                    null
                }
            }.getOrNull()
            if (info != null) {
                availableUpdate.value = info
                transientBanner.value = ExpressiveBanner(
                    id = nextBannerId++,
                    kind = BannerKind.INFO,
                    text = "Доступно обновление v${info.version}"
                )
            } else {
                transientBanner.value = ExpressiveBanner(
                    id = nextBannerId++,
                    kind = BannerKind.INFO,
                    text = "Установлена последняя версия (${com.veyro.vpn.BuildConfig.VERSION_NAME})"
                )
            }
        }
    }

    private fun checkForAppUpdate() {
        viewModelScope.launch(Dispatchers.IO) {
            val info = runCatching {
                val url = java.net.URL("https://api.github.com/repos/wemkk1/veyro-xray/releases/latest")
                val conn = (url.openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Veyro-Android")
                }
                val body = conn.inputStream.use { it.readImportText(2 * 1024 * 1024) }
                val root = org.json.JSONObject(body)
                val tag = root.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
                val htmlUrl = root.optString("html_url", "").trim()
                if (tag.isNotEmpty() &&
                    htmlUrl.startsWith("https://github.com/wemkk1/veyro-xray/releases/") &&
                    compareVersions(tag, com.veyro.vpn.BuildConfig.VERSION_NAME) > 0
                ) {
                    AppUpdateInfo(version = tag, releaseUrl = htmlUrl)
                } else {
                    null
                }
            }.getOrNull()
            if (info != null) {
                availableUpdate.value = info
            }
        }
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private suspend fun runAppOpenActions() {
        val subs = repository.getAllSubscriptionsOnce()
        if (subs.isEmpty()) return

        val now = System.currentTimeMillis()
        for (sub in subs) {
            if (sub.isLocal) continue
            val backgroundDue = sub.backgroundUpdateEnabled &&
                (now - sub.lastUpdated >= sub.effectiveUpdateIntervalHours * 3_600_000L)
            if (sub.autoUpdateOnOpen || backgroundDue) {
                refreshingSubscriptionIds.update { it + sub.id }
                repository.refreshSubscription(sub.id)
                refreshingSubscriptionIds.update { it - sub.id }
            }
        }

        for (sub in subs) {
            if (sub.pingOnOpen) {
                pingingSubscriptionIds.update { it + sub.id }
                repository.pingSubscription(sub.id)
                pingingSubscriptionIds.update { it - sub.id }
            }
        }

        val autoConnectSub = subs.firstOrNull { it.connectOnOpen }
        if (autoConnectSub != null && VpnStateHolder.status.value == VpnStatus.DISCONNECTED) {
            val subServers = repository.getServersForSubscription(autoConnectSub.id)
            if (subServers.isNotEmpty()) {
                val currentSelected = repository.getSelectedServer()
                val target = subServers.firstOrNull { it.id == currentSelected?.id } ?: subServers.first()
                repository.selectServer(target.id)
                _pendingAutoConnectServerId.value = target.id
            }
        }
    }

    fun consumeAutoConnect() {
        _pendingAutoConnectServerId.value = null
    }

    private val repoFlow = combine(
        repository.observeSubscriptions(),
        repository.observeServers(),
        repository.selectedServerId,
        combine(repository.totalTrafficBytes, repository.usageAnalytics, repository.speedTestHistory) { t, a, h ->
            Triple(t, a, h)
        },
        repository.settings
    ) { subs, servers, selectedId, statsTriple, settings ->
        RepoSnapshot(subs, servers, selectedId, statsTriple.first, statsTriple.second, statsTriple.third, settings)
    }

    private val statusFlow = combine(
        VpnStateHolder.status,
        VpnStateHolder.trafficStats,
        VpnStateHolder.lastError,
        VpnStateHolder.activeServer
    ) { status, stats, error, server ->
        VpnSnapshot(status, stats, error, server)
    }

    private val metaFlow = combine(
        isRefreshing,
        refreshingSubscriptionIds,
        pingingSubscriptionIds,
        pingingServerIds,
        combine(transientBanner, xrayVersion, installedApps, speedTestState) { b, v, apps, st ->
            MetaTail(b, v, apps, st)
        }
    ) { refreshing, refreshingSubs, pingingSubs, pingingIds, meta ->
        LoadingSnapshot(refreshing, refreshingSubs, pingingSubs, pingingIds, meta.banner, meta.xrayVersion, meta.installedApps, meta.speedTestState)
    }

    val uiState: StateFlow<MainUiState> = combine(
        repoFlow,
        statusFlow,
        metaFlow,
        combine(externalIp, availableUpdate, tunnelPing, origin) { ip, update, ping, source ->
            IpSnapshot(ip, update, ping, source)
        }
    ) { repo, vpn, loading, ipAndUpd ->
        val (ip, upd, latency, source) = ipAndUpd
        val (status, stats, vpnError, activeServer) = vpn
        val selected = repo.servers.firstOrNull { it.id == repo.selectedId } ?: repo.servers.firstOrNull()
        val mergedStats = if (status == VpnStatus.DISCONNECTED) {
            stats.copy(
                totalDownloadBytes = repo.totals.first,
                totalUploadBytes = repo.totals.second
            )
        } else {
            stats
        }
        val activeBanner = loading.banner ?: vpnError?.takeIf { it.isNotBlank() }?.let {
            ExpressiveBanner(id = -1L, kind = BannerKind.ERROR, text = it)
        }
        MainUiState(
            vpnStatus = status,
            trafficStats = mergedStats,
            usageAnalytics = repo.analytics,
            subscriptions = repo.subscriptions,
            servers = repo.servers,
            selectedServer = selected,
            activeServer = activeServer.takeIf { status == VpnStatus.CONNECTED },
            settings = repo.settings,
            xrayVersion = loading.xrayVersion,
            installedApps = loading.installedApps,
            isRefreshing = loading.isRefreshing,
            refreshingSubscriptionIds = loading.refreshingSubscriptionIds,
            pingingSubscriptionIds = loading.pingingSubscriptionIds,
            pingingServerIds = loading.pingingServerIds,
            speedTestState = loading.speedTestState,
            speedTestHistory = repo.speedTestHistory,
            externalIp = ip,
            originCity = source?.city,
            originLongitude = source?.lon,
            originLatitude = source?.lat,
            tunnelPingMs = latency,
            availableUpdate = upd,
            banner = activeBanner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    fun loadInstalledAppsIfNeeded() {
        if (installedApps.value.isNotEmpty()) return
        viewModelScope.launch {
            val pm = getApplication<Application>().packageManager
            val selfPkg = getApplication<Application>().packageName
            val list = withContext(Dispatchers.IO) {
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .asSequence()
                    .filter { it.packageName != selfPkg }
                    // Hide system apps and headless Google Play system modules (SafetyCore, Key Verifier, etc.)
                    .filter { appInfo ->
                        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                        val hasLauncher = pm.getLaunchIntentForPackage(appInfo.packageName) != null
                        !isSystem && hasLauncher
                    }
                    .mapNotNull { appInfo ->
                        val label = pm.getApplicationLabel(appInfo).toString().trim()
                        if (label.startsWith("Android System ", ignoreCase = true)) {
                            return@mapNotNull null
                        }
                        val iconBitmap = runCatching {
                            val drawable = pm.getApplicationIcon(appInfo)
                            val sizePx = 96
                            val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                                Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
                            } else {
                                Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also { target ->
                                    val canvas = Canvas(target)
                                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                                    drawable.draw(canvas)
                                }
                            }
                            bmp.asImageBitmap()
                        }.getOrNull()

                        InstalledAppInfo(
                            packageName = appInfo.packageName,
                            label = label,
                            isSystem = false,
                            icon = iconBitmap
                        )
                    }
                    .sortedBy { it.label.lowercase() }
                    .toList()
            }
            installedApps.value = list
        }
    }

    suspend fun getXrayJsonForServer(server: ServerConfig): String {
        return repository.buildDisplayXrayJson(server)
    }

    fun selectServer(serverId: String) {
        viewModelScope.launch {
            val prevId = repository.selectedServerId.first()
            repository.selectServer(serverId)
            if (prevId != serverId && VpnStateHolder.status.value != VpnStatus.DISCONNECTED) {
                val app = getApplication<Application>()
                val settings = repository.getSettings()
                val needsVpnPrepare = settings.tunEnabled && VpnService.prepare(app) != null
                if (!needsVpnPrepare) {
                    VeyroVpnService.startVpn(app, serverId)
                }
            }
        }
    }

    private suspend fun emitBanner(kind: BannerKind, text: String) {
        transientBanner.value = ExpressiveBanner(id = nextBannerId++, kind = kind, text = text)
    }

    fun addSubscription(name: String, url: String) {
        viewModelScope.launch {
            isRefreshing.value = true
            val result = repository.addSubscription(name, url)
            isRefreshing.value = false
            val strings = stringsFor(repository.getSettings().language)
            result.fold(
                onSuccess = { count -> emitBanner(BannerKind.ADDED, strings.formatAddedServers(count)) },
                onFailure = { err -> emitBanner(BannerKind.ERROR, err.message ?: "Error") }
            )
        }
    }

    fun refreshSubscription(subscriptionId: String) {
        viewModelScope.launch {
            refreshingSubscriptionIds.update { it + subscriptionId }
            val result = repository.refreshSubscription(subscriptionId)
            refreshingSubscriptionIds.update { it - subscriptionId }
            val strings = stringsFor(repository.getSettings().language)
            result.fold(
                onSuccess = { emitBanner(BannerKind.UPDATED, strings.updatedStatusTitle) },
                onFailure = { err -> emitBanner(BannerKind.ERROR, err.message ?: "Error") }
            )
        }
    }

    fun importFromClipboard(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch {
                emitBanner(BannerKind.ERROR, "Clipboard is empty")
            }
            return
        }
        if (trimmed.startsWith("veyro://", ignoreCase = true)) {
            handleDeepLink(trimmed)
            return
        }
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val singleUrl = lines.singleOrNull()?.takeIf {
            it.startsWith("https://", ignoreCase = true) ||
                it.startsWith("http://", ignoreCase = true)
        }
        if (singleUrl != null) {
            addSubscription("", singleUrl)
        } else {
            viewModelScope.launch {
                val result = repository.importFromText(trimmed)
                val strings = stringsFor(repository.getSettings().language)
                result.fold(
                    onSuccess = { count -> emitBanner(BannerKind.ADDED, strings.formatAddedServers(count)) },
                    onFailure = { err -> emitBanner(BannerKind.ERROR, err.message ?: "Error") }
                )
            }
        }
    }

    fun handleDeepLink(rawUri: String) {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return

        val nameHint = extractDeepLinkName(trimmed).orEmpty()
        val unwrappedUrl = extractSubscriptionUrlFromDeepLink(trimmed)
        if (unwrappedUrl != null) {
            addSubscription(nameHint, unwrappedUrl)
            return
        }

        val unwrappedConfig = extractRawPayloadFromVeyroLink(trimmed)
        if (!unwrappedConfig.isNullOrBlank()) {
            if (unwrappedConfig.startsWith("http://", ignoreCase = true) ||
                unwrappedConfig.startsWith("https://", ignoreCase = true)
            ) {
                addSubscription(nameHint, unwrappedConfig)
            } else {
                viewModelScope.launch {
                    val result = repository.importFromText(unwrappedConfig)
                    val strings = stringsFor(repository.getSettings().language)
                    result.fold(
                        onSuccess = { count -> emitBanner(BannerKind.ADDED, strings.formatAddedServers(count)) },
                        onFailure = { err -> emitBanner(BannerKind.ERROR, err.message ?: "Error") }
                    )
                }
            }
            return
        }

        viewModelScope.launch {
            emitBanner(BannerKind.ERROR, "Некорректная ссылка veyro://")
        }
    }

    fun importFromQr(payload: String) {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) return

        if (trimmed.startsWith("veyro://", ignoreCase = true)) {
            handleDeepLink(trimmed)
            return
        }

        // Unwrap common deep-link subscription wrappers (e.g. happ://add/https://..., v2raytun://import/https://..., ?url=...)
        val unwrappedUrl = extractSubscriptionUrlFromDeepLink(trimmed)
        if (unwrappedUrl != null) {
            addSubscription(extractDeepLinkName(trimmed).orEmpty(), unwrappedUrl)
        } else {
            importFromClipboard(trimmed)
        }
    }

    private fun extractDeepLinkName(raw: String): String? {
        val parsed = runCatching { android.net.Uri.parse(raw) }.getOrNull() ?: return null
        val qName = parsed.getQueryParameter("name")?.trim()?.takeIf { it.isNotEmpty() }
        if (qName != null) return qName
        return parsed.getQueryParameter("title")?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun extractRawPayloadFromVeyroLink(raw: String): String? {
        if (!raw.startsWith("veyro://", ignoreCase = true)) return null
        var body = raw.substring("veyro://".length).trim()
        for (prefix in listOf("import/", "add/", "sub/", "config/", "import?", "add?", "sub?")) {
            if (body.startsWith(prefix, ignoreCase = true)) {
                body = body.substring(prefix.length).trim()
                break
            }
        }
        val decoded = runCatching { java.net.URLDecoder.decode(body, "UTF-8") }.getOrDefault(body).trim()
        for (candidate in listOf(body, decoded)) {
            if (candidate.startsWith("vless://", ignoreCase = true) ||
                candidate.startsWith("hysteria2://", ignoreCase = true) ||
                candidate.startsWith("hy2://", ignoreCase = true) ||
                candidate.startsWith("{") ||
                candidate.startsWith("[") ||
                candidate.startsWith("http://", ignoreCase = true) ||
                candidate.startsWith("https://", ignoreCase = true)
            ) {
                return candidate
            }
            val b64Bytes = runCatching {
                android.util.Base64.decode(
                    candidate,
                    android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP
                )
            }.getOrNull() ?: runCatching {
                android.util.Base64.decode(candidate, android.util.Base64.DEFAULT)
            }.getOrNull()
            if (b64Bytes != null && b64Bytes.isNotEmpty()) {
                val str = b64Bytes.toString(Charsets.UTF_8).trim()
                if (str.startsWith("http://", true) ||
                    str.startsWith("https://", true) ||
                    str.startsWith("vless://", true) ||
                    str.startsWith("hysteria2://", true) ||
                    str.startsWith("hy2://", true) ||
                    str.startsWith("{")
                ) {
                    return str
                }
            }
        }
        return null
    }

    private fun extractSubscriptionUrlFromDeepLink(raw: String): String? {
        val trimmed = raw.trim()
        // Never treat share configs or JSON payloads as subscription deep-link wrappers
        if (trimmed.startsWith("vless://", ignoreCase = true) ||
            trimmed.startsWith("hysteria2://", ignoreCase = true) ||
            trimmed.startsWith("hy2://", ignoreCase = true) ||
            trimmed.startsWith("{") ||
            trimmed.startsWith("[")
        ) {
            return null
        }
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed.lines().firstOrNull()?.trim()?.split(Regex("\\s+"))?.firstOrNull()
        }
        val queryIdx = trimmed.indexOf("url=", ignoreCase = true)
            .takeIf { it >= 0 }
            ?: trimmed.indexOf("sub=", ignoreCase = true)
        if (queryIdx >= 0) {
            val encoded = trimmed.substring(queryIdx + 4).substringBefore('&')
            val decoded = runCatching { java.net.URLDecoder.decode(encoded, "UTF-8") }.getOrNull()?.trim()
            if (decoded != null && decoded.startsWith("https://", true)) {
                return decoded.split(Regex("\\s+")).firstOrNull()
            }
        }
        val httpIdx = trimmed.indexOf("https://", ignoreCase = true).takeIf { it >= 0 }
        if (httpIdx != null) {
            return trimmed.substring(httpIdx).trim().lines().firstOrNull()?.split(Regex("\\s+"))?.firstOrNull()
        }
        return null
    }

    fun toggleSubscriptionPinned(subscriptionId: String) {
        viewModelScope.launch { repository.toggleSubscriptionPinned(subscriptionId) }
    }

    fun updateSubscriptionSettings(
        subscriptionId: String,
        backgroundUpdateEnabled: Boolean,
        autoUpdateOnOpen: Boolean,
        pingOnOpen: Boolean,
        connectOnOpen: Boolean,
        timeoutSec: Int
    ) {
        viewModelScope.launch {
            repository.updateSubscriptionSettings(
                subscriptionId = subscriptionId,
                backgroundUpdateEnabled = backgroundUpdateEnabled,
                autoUpdateOnOpen = autoUpdateOnOpen,
                pingOnOpen = pingOnOpen,
                connectOnOpen = connectOnOpen,
                timeoutSec = timeoutSec
            )
        }
    }

    fun deleteSubscription(subscriptionId: String) {
        viewModelScope.launch { repository.deleteSubscription(subscriptionId) }
    }

    fun pingServer(server: ServerConfig) {
        viewModelScope.launch {
            pingingServerIds.update { it + server.id }
            repository.pingServer(server)
            pingingServerIds.update { it - server.id }
        }
    }

    fun pingSubscription(subscriptionId: String) {
        viewModelScope.launch {
            pingingSubscriptionIds.update { it + subscriptionId }
            repository.pingSubscription(subscriptionId)
            pingingSubscriptionIds.update { it - subscriptionId }
        }
    }

    fun resetTotalTraffic() {
        viewModelScope.launch {
            repository.resetTotalTraffic()
            VpnStateHolder.syncTotals(0L, 0L)
        }
    }

    fun setPingMethod(method: PingMethod) {
        viewModelScope.launch { repository.setPingMethod(method) }
    }

    fun setHttpPingMode(mode: HttpPingMode) {
        viewModelScope.launch { repository.setHttpPingMode(mode) }
    }

    fun setPingTimeoutMs(timeoutMs: Int) {
        viewModelScope.launch { repository.setPingTimeoutMs(timeoutMs) }
    }

    fun setPingTestUrl(url: String) {
        viewModelScope.launch { repository.setPingTestUrl(url) }
    }

    fun setTunEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setTunEnabled(enabled) }
    }

    fun setDnsProvider(provider: com.veyro.vpn.domain.model.DnsProvider) {
        viewModelScope.launch {
            repository.setDnsProvider(provider)
            restartTunnelIfConnected()
        }
    }

    fun setCustomDns(dns: String) {
        viewModelScope.launch {
            repository.setCustomDns(dns)
            restartTunnelIfConnected()
        }
    }

    fun togglePinnedServer(serverId: String) {
        viewModelScope.launch {
            repository.togglePinnedServer(serverId)
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            repository.deleteServer(serverId)
        }
    }

    fun setSpooferMode(mode: com.veyro.vpn.domain.model.SpooferMode) {
        viewModelScope.launch {
            repository.setSpooferMode(mode)
        }
    }

    fun setSendHwid(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSendHwid(enabled)
        }
    }

    fun updateSpoofField(field: String, value: String) {
        viewModelScope.launch {
            repository.updateSpoofField(field, value)
        }
    }

    fun regenerateSpoofIdentity() {
        viewModelScope.launch {
            repository.regenerateSpoofIdentity()
        }
    }

    fun setBypassRuTraffic(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBypassRuTraffic(enabled)
            restartTunnelIfConnected()
        }
    }

    fun setBlockAds(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBlockAds(enabled)
            restartTunnelIfConnected()
        }
    }

    fun setAutoConnectOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoConnectOnBoot(enabled)
        }
    }

    fun setBypassCnTraffic(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBypassCnTraffic(enabled)
            restartTunnelIfConnected()
        }
    }

    private fun restartTunnelIfConnected() {
        val status = uiState.value.vpnStatus
        if (status == VpnStatus.CONNECTED || status == VpnStatus.CONNECTING) {
            VeyroVpnService.startVpn(getApplication(), uiState.value.selectedServer?.id)
        }
    }

    fun setPerAppMode(mode: PerAppMode) {
        viewModelScope.launch { repository.setPerAppMode(mode) }
    }

    fun toggleAppPackage(packageName: String) {
        viewModelScope.launch {
            val current = uiState.value.settings.selectedAppPackages.toMutableSet()
            if (!current.add(packageName)) {
                current.remove(packageName)
            }
            repository.setSelectedAppPackages(current)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setAccentColor(accent: AppAccentColor) {
        viewModelScope.launch { repository.setAccentColor(accent) }
    }

    fun setFontStyle(font: AppFontStyle) {
        viewModelScope.launch { repository.setFontStyle(font) }
    }

    fun setBlurMode(blur: AppBlurMode) {
        viewModelScope.launch { repository.setBlurMode(blur) }
    }

    fun setBlurPercent(percent: Int) {
        viewModelScope.launch { repository.setBlurPercent(percent.coerceIn(0, 100)) }
    }

    fun setUserAgent(userAgent: String) {
        viewModelScope.launch { repository.setUserAgent(userAgent) }
    }

    fun clearMessage() {
        transientBanner.value = null
        VpnStateHolder.clearError()
    }

    fun refreshSpeedTestProvider() {
        viewModelScope.launch {
            val resolved = SpeedTestEngine.resolveProvider(getApplication())
            if (resolved != null) {
                speedTestState.update { it.copy(provider = resolved) }
            }
        }
    }

    fun startSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            var savedThisRun = false
            SpeedTestEngine.runSpeedTest(getApplication()) { updated ->
                speedTestState.value = updated
                if (updated.phase == SpeedTestPhase.COMPLETED && !savedThisRun) {
                    savedThisRun = true
                    val entry = SpeedTestHistoryEntry(
                        id = java.util.UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        downloadMbps = updated.downloadMbps ?: 0.0,
                        uploadMbps = updated.uploadMbps ?: 0.0,
                        pingMs = updated.pingMs,
                        jitterMs = updated.jitterMs,
                        ratingScore = updated.ratingScore ?: 0.0,
                        providerName = updated.provider?.name.orEmpty(),
                        isMobile = updated.provider?.isMobile == true,
                        serverName = updated.server?.name.orEmpty(),
                        serverCountry = updated.server?.country.orEmpty(),
                        serverSponsor = updated.server?.sponsor.orEmpty(),
                        viaVpn = updated.viaVpn,
                        dataUsedBytes = updated.dataUsedBytes
                    )
                    viewModelScope.launch {
                        repository.saveSpeedTestHistory(entry)
                    }
                }
            }
        }
    }

    fun clearSpeedTestHistory() {
        viewModelScope.launch { repository.clearSpeedTestHistory() }
    }

    fun stopSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        speedTestState.update { current ->
            if (current.isRunning) {
                current.copy(phase = SpeedTestPhase.IDLE, progress = 0f, liveSpeedMbps = 0.0)
            } else {
                current
            }
        }
    }

    fun exportBackupJson(): String {
        val json = kotlinx.serialization.json.Json { prettyPrint = true; ignoreUnknownKeys = true }
        val serializer = kotlinx.serialization.builtins.ListSerializer(ServerConfig.serializer())
        return json.encodeToString(serializer, uiState.value.servers)
    }

    fun importBackupJson(raw: String, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val serializer = kotlinx.serialization.builtins.ListSerializer(ServerConfig.serializer())
            val imported = runCatching { json.decodeFromString(serializer, raw) }.getOrNull().orEmpty()
            val existingIds = uiState.value.servers.map { it.id }.toSet()
            val newServers = imported.filter { it.id !in existingIds }
            val added = repository.importBackupServers(newServers)
            onDone(added)
        }
    }

    private data class RepoSnapshot(
        val subscriptions: List<Subscription>,
        val servers: List<ServerConfig>,
        val selectedId: String?,
        val totals: Pair<Long, Long>,
        val analytics: UsageAnalytics,
        val speedTestHistory: List<SpeedTestHistoryEntry>,
        val settings: AppSettings
    )

    private data class MetaTail(
        val banner: ExpressiveBanner?,
        val xrayVersion: String,
        val installedApps: List<InstalledAppInfo>,
        val speedTestState: SpeedTestState
    )

    private data class LoadingSnapshot(
        val isRefreshing: Boolean,
        val refreshingSubscriptionIds: Set<String>,
        val pingingSubscriptionIds: Set<String>,
        val pingingServerIds: Set<String>,
        val banner: ExpressiveBanner?,
        val xrayVersion: String,
        val installedApps: List<InstalledAppInfo>,
        val speedTestState: SpeedTestState
    )
}
