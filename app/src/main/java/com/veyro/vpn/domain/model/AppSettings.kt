package com.veyro.vpn.domain.model

import com.veyro.vpn.BuildConfig

enum class PingMethod {
    TCP,
    ICMP,
    GET,
    HEAD
}

enum class HttpPingMode {
    DEFAULT,
    DOUBLE,
    KEEPALIVE
}

enum class PerAppMode {
    BYPASS_SELECTED,
    PROXY_SELECTED
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    TERMINAL;

    companion object {
        fun fromStored(value: String?): AppThemeMode = when (value) {
            "AMOLED" -> DARK
            "TERMINAL_OLED" -> TERMINAL
            else -> entries.firstOrNull { it.name == value } ?: SYSTEM
        }
    }
}

enum class AppAccentColor(val swatchHex: Long) {
    ESPRESSO(0xFF8C5349),
    CORAL(0xFFD96459),
    AMBER(0xFFDDA152),
    OLIVE(0xFFD7CA5A),
    EMERALD(0xFF56D887),
    OCEAN(0xFF66ACEF),
    DYNAMIC(0xFF9095A0)
}

enum class AppFontStyle {
    GOOGLE,
    SAN_FRANCISCO,
    SYSTEM
}

enum class AppBlurMode(val radiusDp: Int, val surfaceAlpha: Float) {
    OFF(0, 1.0f),
    SUBTLE(10, 0.86f),
    GLASS(18, 0.72f),
    STRONG(28, 0.58f)
}

enum class BalancerStrategy(val xrayType: String) {
    LEAST_PING("leastPing"),
    LEAST_LOAD("leastLoad"),
    ROUND_ROBIN("roundRobin"),
    RANDOM("random");

    companion object {
        fun fromXray(value: String?): BalancerStrategy =
            entries.firstOrNull { it.xrayType.equals(value, ignoreCase = true) } ?: LEAST_PING
    }
}

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val isRtl: Boolean
) {
    EN("en", "English", false),
    RU("ru", "Русский", false),
    ZH("zh", "中文", false),
    FA("fa", "فارسی", true),
    AR("ar", "العربية", true);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: RU
    }
}

fun defaultAppAccentColor(): AppAccentColor =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        AppAccentColor.DYNAMIC
    } else {
        AppAccentColor.OCEAN
    }

enum class DnsProvider(
    val displayName: String,
    val primaryIp: String,
    val secondaryIp: String,
    val xrayDns: String
) {
    CLOUDFLARE("Cloudflare", "1.1.1.1", "1.0.0.1", "1.1.1.1:53"),
    GOOGLE("Google", "8.8.8.8", "8.8.4.4", "8.8.8.8:53"),
    YANDEX("Yandex DNS", "77.88.8.8", "77.88.8.1", "77.88.8.8:53")
}

enum class SpooferMode(val displayName: String) {
    HAPP("Happ"),
    INCY("INCY"),
    DISABLED("Отключено")
}

data class AppSettings(
    val pingMethod: PingMethod = PingMethod.GET,
    val httpPingMode: HttpPingMode = HttpPingMode.DEFAULT,
    val pingTimeoutMs: Int = 3000,
    val pingTestUrl: String = "https://www.gstatic.com/generate_204",
    val tunEnabled: Boolean = true,
    val dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
    val customDns: String = "",
    val bypassRuTraffic: Boolean = false,
    val bypassCnTraffic: Boolean = false,
    val blockAds: Boolean = false,
    val autoConnectOnBoot: Boolean = false,
    val perAppMode: PerAppMode = PerAppMode.BYPASS_SELECTED,
    val selectedAppPackages: Set<String> = emptySet(),
    val pinnedServerIds: Set<String> = emptySet(),
    val language: AppLanguage = AppLanguage.RU,
    val darkOled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val homeShowIp: Boolean = true,
    val homeShowTime: Boolean = true,
    val homeShowPing: Boolean = true,
    val showServerAddresses: Boolean = true,
    val accentColor: AppAccentColor = defaultAppAccentColor(),
    val fontStyle: AppFontStyle = AppFontStyle.SAN_FRANCISCO,
    val blurMode: AppBlurMode = AppBlurMode.GLASS,
    val classicNavigationBar: Boolean = false,
    val blurPercent: Int = 60,
    val userAgent: String = "Happ/4.13.0/Android",
    val spooferMode: SpooferMode = SpooferMode.HAPP,
    val sendHwid: Boolean = false,
    val spoofAppVersion: String = "4.13.0",
    val spoofLang: String = "ru",
    val spoofOs: String = "Android",
    val spoofOsVersion: String = "17",
    val spoofDeviceModel: String = "Pixel 7 Pro",
    val spoofUserId: String = "53523244837024551184",
    val hwid: String = ""
)
