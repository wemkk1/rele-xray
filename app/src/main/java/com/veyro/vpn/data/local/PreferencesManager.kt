package com.veyro.vpn.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.veyro.vpn.BuildConfig
import com.veyro.vpn.domain.model.AppAccentColor
import com.veyro.vpn.domain.model.AppBlurMode
import com.veyro.vpn.domain.model.AppFontStyle
import com.veyro.vpn.domain.model.AppLanguage
import com.veyro.vpn.domain.model.AppSettings
import com.veyro.vpn.domain.model.AppThemeMode
import com.veyro.vpn.domain.model.DailyUsageStat
import com.veyro.vpn.domain.model.HttpPingMode
import com.veyro.vpn.domain.model.PerAppMode
import com.veyro.vpn.domain.model.PingMethod
import com.veyro.vpn.domain.model.SpeedTestHistoryEntry
import com.veyro.vpn.domain.model.UsageAnalytics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "veyro_prefs")

class PreferencesManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val SELECTED_SERVER_ID = stringPreferencesKey("selected_server_id")
        val TOTAL_DOWNLOAD_BYTES = longPreferencesKey("total_download_bytes")
        val TOTAL_UPLOAD_BYTES = longPreferencesKey("total_upload_bytes")
        val TOTAL_CONNECT_COUNT = intPreferencesKey("total_connect_count")
        val TOTAL_DISCONNECT_COUNT = intPreferencesKey("total_disconnect_count")
        val TOTAL_ACTIVE_SECONDS = longPreferencesKey("total_active_seconds")
        val DAILY_USAGE_JSON = stringPreferencesKey("daily_usage_json")
        val SPEEDTEST_HISTORY_JSON = stringPreferencesKey("speedtest_history_json")

        val PING_METHOD = stringPreferencesKey("ping_method")
        val HTTP_PING_MODE = stringPreferencesKey("http_ping_mode")
        val PING_TIMEOUT_MS = intPreferencesKey("ping_timeout_ms")
        val PING_TEST_URL = stringPreferencesKey("ping_test_url")
        val TUN_ENABLED = booleanPreferencesKey("tun_enabled")
        val BYPASS_RU_TRAFFIC = booleanPreferencesKey("bypass_ru_traffic")
        val BLOCK_ADS = booleanPreferencesKey("block_ads")
        val AUTO_CONNECT_ON_BOOT = booleanPreferencesKey("auto_connect_on_boot")
        val DNS_PROVIDER = stringPreferencesKey("dns_provider")
        val BYPASS_CN_TRAFFIC = booleanPreferencesKey("bypass_cn_traffic")
        val PER_APP_MODE = stringPreferencesKey("per_app_mode")
        val SELECTED_APP_PACKAGES = stringSetPreferencesKey("selected_app_packages")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val BLUR_MODE = stringPreferencesKey("blur_mode")
        val BLUR_PERCENT = intPreferencesKey("blur_percent")

        val USER_AGENT = stringPreferencesKey("user_agent")
        val HWID = stringPreferencesKey("hwid")
    }

    val selectedServerId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.SELECTED_SERVER_ID]
    }

    val totalTrafficBytes: Flow<Pair<Long, Long>> = context.dataStore.data.map { prefs ->
        val rx = prefs[Keys.TOTAL_DOWNLOAD_BYTES] ?: 0L
        val tx = prefs[Keys.TOTAL_UPLOAD_BYTES] ?: 0L
        rx to tx
    }

    val usageAnalytics: Flow<UsageAnalytics> = context.dataStore.data.map { prefs ->
        val history = decodeDailyHistory(prefs[Keys.DAILY_USAGE_JSON])
        UsageAnalytics(
            totalConnectCount = (prefs[Keys.TOTAL_CONNECT_COUNT] ?: 0).coerceAtLeast(0),
            totalDisconnectCount = (prefs[Keys.TOTAL_DISCONNECT_COUNT] ?: 0).coerceAtLeast(0),
            totalActiveSeconds = (prefs[Keys.TOTAL_ACTIVE_SECONDS] ?: 0L).coerceAtLeast(0L),
            dailyHistory = history
        )
    }

    val speedTestHistory: Flow<List<SpeedTestHistoryEntry>> = context.dataStore.data.map { prefs ->
        decodeSpeedTestHistory(prefs[Keys.SPEEDTEST_HISTORY_JSON])
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val pingMethod = runCatching {
            PingMethod.valueOf(prefs[Keys.PING_METHOD] ?: PingMethod.GET.name)
        }.getOrDefault(PingMethod.GET)

        val httpPingMode = runCatching {
            HttpPingMode.valueOf(prefs[Keys.HTTP_PING_MODE] ?: HttpPingMode.DEFAULT.name)
        }.getOrDefault(HttpPingMode.DEFAULT)

        val perAppMode = runCatching {
            PerAppMode.valueOf(prefs[Keys.PER_APP_MODE] ?: PerAppMode.BYPASS_SELECTED.name)
        }.getOrDefault(PerAppMode.BYPASS_SELECTED)

        val savedHwid = prefs[Keys.HWID]?.takeIf { it.length == HWID_HEX_LEN } ?: ""

        val themeMode = runCatching {
            AppThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name)
        }.getOrDefault(AppThemeMode.SYSTEM)

        val defaultAccent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            AppAccentColor.DYNAMIC
        } else {
            AppAccentColor.OCEAN
        }
        val parsedAccent = runCatching {
            AppAccentColor.valueOf(prefs[Keys.ACCENT_COLOR] ?: defaultAccent.name)
        }.getOrDefault(defaultAccent)
        val accentColor = if (
            parsedAccent == AppAccentColor.DYNAMIC &&
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S
        ) {
            AppAccentColor.OCEAN
        } else {
            parsedAccent
        }

        val fontStyle = runCatching {
            AppFontStyle.valueOf(prefs[Keys.FONT_STYLE] ?: AppFontStyle.GOOGLE.name)
        }.getOrDefault(AppFontStyle.GOOGLE)

        val blurMode = runCatching {
            AppBlurMode.valueOf(prefs[Keys.BLUR_MODE] ?: AppBlurMode.GLASS.name)
        }.getOrDefault(AppBlurMode.GLASS)

        AppSettings(
            pingMethod = pingMethod,
            httpPingMode = httpPingMode,
            pingTimeoutMs = (prefs[Keys.PING_TIMEOUT_MS] ?: 3000).coerceIn(500, 15000),
            pingTestUrl = prefs[Keys.PING_TEST_URL]?.ifBlank { null }
                ?: "https://www.gstatic.com/generate_204",
            tunEnabled = prefs[Keys.TUN_ENABLED] ?: true,
            bypassRuTraffic = prefs[Keys.BYPASS_RU_TRAFFIC] ?: false,
            blockAds = prefs[Keys.BLOCK_ADS] ?: false,
            autoConnectOnBoot = prefs[Keys.AUTO_CONNECT_ON_BOOT] ?: false,
            dnsProvider = runCatching {
                com.veyro.vpn.domain.model.DnsProvider.valueOf(
                    prefs[Keys.DNS_PROVIDER] ?: com.veyro.vpn.domain.model.DnsProvider.CLOUDFLARE.name
                )
            }.getOrDefault(com.veyro.vpn.domain.model.DnsProvider.CLOUDFLARE),
            bypassCnTraffic = prefs[Keys.BYPASS_CN_TRAFFIC] ?: false,
            perAppMode = perAppMode,
            selectedAppPackages = prefs[Keys.SELECTED_APP_PACKAGES] ?: emptySet(),
            language = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE]),
            themeMode = themeMode,
            accentColor = accentColor,
            fontStyle = fontStyle,
            blurMode = blurMode,
            blurPercent = (prefs[Keys.BLUR_PERCENT] ?: when (blurMode) {
                AppBlurMode.OFF -> 0
                AppBlurMode.SUBTLE -> 35
                AppBlurMode.GLASS -> 60
                AppBlurMode.STRONG -> 100
            }).coerceIn(0, 100),
            userAgent = prefs[Keys.USER_AGENT]?.ifBlank { null }
                ?: "happ/4.12.0/android",
            hwid = savedHwid
        )
    }

    suspend fun ensureHwidGenerated(): String {
        val current = context.dataStore.data.first()[Keys.HWID]
        if (!current.isNullOrBlank() && current.length == HWID_HEX_LEN) return current
        val generated = generateRandomHex(HWID_BYTES_LEN)
        context.dataStore.edit { it[Keys.HWID] = generated }
        return generated
    }

    suspend fun setUserAgent(userAgent: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_AGENT] = userAgent.trim().ifEmpty {
                "happ/4.12.0/android"
            }
        }
    }

    suspend fun setSelectedServerId(serverId: String?) {
        context.dataStore.edit { prefs ->
            if (serverId == null) {
                prefs.remove(Keys.SELECTED_SERVER_ID)
            } else {
                prefs[Keys.SELECTED_SERVER_ID] = serverId
            }
        }
    }

    suspend fun addTrafficBytes(
        downloadDelta: Long,
        uploadDelta: Long,
        activeSecondsDelta: Long = 0L
    ) {
        val rxAdd = downloadDelta.coerceAtLeast(0L)
        val txAdd = uploadDelta.coerceAtLeast(0L)
        val secAdd = activeSecondsDelta.coerceAtLeast(0L)
        if (rxAdd == 0L && txAdd == 0L && secAdd == 0L) return

        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_DOWNLOAD_BYTES] = (prefs[Keys.TOTAL_DOWNLOAD_BYTES] ?: 0L) + rxAdd
            prefs[Keys.TOTAL_UPLOAD_BYTES] = (prefs[Keys.TOTAL_UPLOAD_BYTES] ?: 0L) + txAdd
            if (secAdd > 0L) {
                prefs[Keys.TOTAL_ACTIVE_SECONDS] = (prefs[Keys.TOTAL_ACTIVE_SECONDS] ?: 0L) + secAdd
            }
            val updated = updateTodayStat(
                existing = decodeDailyHistory(prefs[Keys.DAILY_USAGE_JSON]),
                rxAdd = rxAdd,
                txAdd = txAdd,
                secAdd = secAdd,
                connectAdd = 0
            )
            prefs[Keys.DAILY_USAGE_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun recordVpnConnect() {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_CONNECT_COUNT] = (prefs[Keys.TOTAL_CONNECT_COUNT] ?: 0) + 1
            val updated = updateTodayStat(
                existing = decodeDailyHistory(prefs[Keys.DAILY_USAGE_JSON]),
                rxAdd = 0L,
                txAdd = 0L,
                secAdd = 0L,
                connectAdd = 1
            )
            prefs[Keys.DAILY_USAGE_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun recordVpnDisconnect() {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_DISCONNECT_COUNT] = (prefs[Keys.TOTAL_DISCONNECT_COUNT] ?: 0) + 1
        }
    }

    suspend fun resetTotalTraffic() {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_DOWNLOAD_BYTES] = 0L
            prefs[Keys.TOTAL_UPLOAD_BYTES] = 0L
            prefs[Keys.TOTAL_CONNECT_COUNT] = 0
            prefs[Keys.TOTAL_DISCONNECT_COUNT] = 0
            prefs[Keys.TOTAL_ACTIVE_SECONDS] = 0L
            prefs.remove(Keys.DAILY_USAGE_JSON)
        }
    }

    private fun decodeDailyHistory(raw: String?): List<DailyUsageStat> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<DailyUsageStat>>(raw) }
            .getOrDefault(emptyList())
    }

    suspend fun addSpeedTestHistory(entry: SpeedTestHistoryEntry) {
        context.dataStore.edit { prefs ->
            val current = decodeSpeedTestHistory(prefs[Keys.SPEEDTEST_HISTORY_JSON])
            val updated = (listOf(entry) + current).take(MAX_SPEEDTEST_HISTORY)
            prefs[Keys.SPEEDTEST_HISTORY_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun clearSpeedTestHistory() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SPEEDTEST_HISTORY_JSON)
        }
    }

    private fun decodeSpeedTestHistory(raw: String?): List<SpeedTestHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<SpeedTestHistoryEntry>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun updateTodayStat(
        existing: List<DailyUsageStat>,
        rxAdd: Long,
        txAdd: Long,
        secAdd: Long,
        connectAdd: Int
    ): List<DailyUsageStat> {
        val today = todayDateKey()
        val byDate = existing.associateBy { it.dateKey }.toMutableMap()
        val prev = byDate[today] ?: DailyUsageStat(dateKey = today)
        byDate[today] = prev.copy(
            downloadBytes = prev.downloadBytes + rxAdd,
            uploadBytes = prev.uploadBytes + txAdd,
            activeSeconds = prev.activeSeconds + secAdd,
            connectCount = prev.connectCount + connectAdd
        )
        return byDate.values
            .sortedBy { it.dateKey }
            .takeLast(MAX_DAILY_HISTORY_DAYS)
    }

    private fun todayDateKey(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date())
    }

    suspend fun setPingMethod(method: PingMethod) {
        context.dataStore.edit { it[Keys.PING_METHOD] = method.name }
    }

    suspend fun setHttpPingMode(mode: HttpPingMode) {
        context.dataStore.edit { it[Keys.HTTP_PING_MODE] = mode.name }
    }

    suspend fun setPingTimeoutMs(timeoutMs: Int) {
        context.dataStore.edit { it[Keys.PING_TIMEOUT_MS] = timeoutMs.coerceIn(500, 15000) }
    }

    suspend fun setPingTestUrl(url: String) {
        context.dataStore.edit { it[Keys.PING_TEST_URL] = url.trim() }
    }

    suspend fun setTunEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TUN_ENABLED] = enabled }
    }

    suspend fun setBypassRuTraffic(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BYPASS_RU_TRAFFIC] = enabled }
    }

    suspend fun setBlockAds(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLOCK_ADS] = enabled }
    }

    suspend fun setAutoConnectOnBoot(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CONNECT_ON_BOOT] = enabled }
    }

    suspend fun setDnsProvider(provider: com.veyro.vpn.domain.model.DnsProvider) {
        context.dataStore.edit { it[Keys.DNS_PROVIDER] = provider.name }
    }

    suspend fun setBypassCnTraffic(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BYPASS_CN_TRAFFIC] = enabled }
    }

    suspend fun setPerAppMode(mode: PerAppMode) {
        context.dataStore.edit { it[Keys.PER_APP_MODE] = mode.name }
    }

    suspend fun setSelectedAppPackages(packages: Set<String>) {
        context.dataStore.edit { it[Keys.SELECTED_APP_PACKAGES] = packages }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentColor(accent: AppAccentColor) {
        context.dataStore.edit { it[Keys.ACCENT_COLOR] = accent.name }
    }

    suspend fun setFontStyle(font: AppFontStyle) {
        context.dataStore.edit { it[Keys.FONT_STYLE] = font.name }
    }

    suspend fun setBlurMode(blur: AppBlurMode) {
        context.dataStore.edit { it[Keys.BLUR_MODE] = blur.name }
    }

    suspend fun setBlurPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        context.dataStore.edit {
            it[Keys.BLUR_PERCENT] = clamped
            it[Keys.BLUR_MODE] = when {
                clamped == 0 -> AppBlurMode.OFF.name
                clamped < 45 -> AppBlurMode.SUBTLE.name
                clamped < 80 -> AppBlurMode.GLASS.name
                else -> AppBlurMode.STRONG.name
            }
        }
    }

    companion object {
        private const val HWID_BYTES_LEN = 12
        private const val HWID_HEX_LEN = HWID_BYTES_LEN * 2
        private const val MAX_DAILY_HISTORY_DAYS = 30
        private const val MAX_SPEEDTEST_HISTORY = 30
        private val random = SecureRandom()

        fun generateRandomHex(byteLength: Int): String {
            val bytes = ByteArray(byteLength)
            random.nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
