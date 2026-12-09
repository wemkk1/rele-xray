package com.veyro.vpn.data.local

import androidx.datastore.preferences.core.*
import com.veyro.vpn.domain.model.*
import kotlinx.serialization.json.*

/** Only portable preferences. Device identity, subscriptions and traffic never enter this format. */
object SettingsTransfer {
    private val enums = mapOf(
        "ping_method" to PingMethod.entries.map { it.name },
        "http_ping_mode" to HttpPingMode.entries.map { it.name },
        "dns_provider" to DnsProvider.entries.map { it.name },
        "per_app_mode" to PerAppMode.entries.map { it.name },
        "theme_mode" to AppThemeMode.entries.map { it.name },
        "accent_color" to AppAccentColor.entries.map { it.name },
        "font_style" to AppFontStyle.entries.map { it.name },
        "blur_mode" to AppBlurMode.entries.map { it.name },
        "app_language" to AppLanguage.entries.map { it.code }
    )
    private val booleans = setOf("tun_enabled", "bypass_ru_traffic", "bypass_cn_traffic", "block_ads", "home_show_ip", "home_show_time", "home_show_ping", "show_server_addresses", "classic_navigation_bar", "dark_oled")
    private val numbers = mapOf("ping_timeout_ms" to 500..15000, "blur_percent" to 0..100)

    fun export(prefs: Preferences): String {
        val values = mutableMapOf<String, JsonElement>(
            "ping_method" to JsonPrimitive("GET"),
            "http_ping_mode" to JsonPrimitive("DEFAULT"),
            "dns_provider" to JsonPrimitive("CLOUDFLARE"),
            "per_app_mode" to JsonPrimitive("BYPASS_SELECTED"),
            "theme_mode" to JsonPrimitive("SYSTEM"),
            "accent_color" to JsonPrimitive("DYNAMIC"),
            "font_style" to JsonPrimitive("SAN_FRANCISCO"),
            "blur_mode" to JsonPrimitive("GLASS"),
            "app_language" to JsonPrimitive("ru"),
            "tun_enabled" to JsonPrimitive(true),
            "home_show_ip" to JsonPrimitive(true),
            "home_show_time" to JsonPrimitive(true),
            "home_show_ping" to JsonPrimitive(true),
            "show_server_addresses" to JsonPrimitive(true),
            "classic_navigation_bar" to JsonPrimitive(false),
            "dark_oled" to JsonPrimitive(false),
            "bypass_ru_traffic" to JsonPrimitive(false),
            "bypass_cn_traffic" to JsonPrimitive(false),
            "block_ads" to JsonPrimitive(false),
            "ping_timeout_ms" to JsonPrimitive(3000),
            "blur_percent" to JsonPrimitive(60)
        )
        prefs.asMap().forEach { (key, value) ->
            if (key.name in enums || key.name in booleans || key.name in numbers) {
                values[key.name] = when (value) {
                    is Boolean -> JsonPrimitive(value)
                    is Int -> JsonPrimitive(value)
                    else -> JsonPrimitive(value.toString())
                }
            }
        }
        return buildJsonObject {
            put("format", "veyro-settings")
            put("version", 1)
            put("settings", normalizeThemes(JsonObject(values), preserveExplicitOled = prefs.asMap().keys.any { it.name == "dark_oled" }))
        }.toString()
    }

    fun validate(raw: String): JsonObject {
        require(raw.toByteArray(Charsets.UTF_8).size <= 32768) { "Файл больше 32 КиБ" }
        val root = Json.parseToJsonElement(raw).jsonObject
        require(root["format"]?.jsonPrimitive?.content == "veyro-settings" && root["version"]?.jsonPrimitive?.intOrNull == 1) {
            "Неподдерживаемый файл настроек"
        }
        val values = normalizeThemes(root.getValue("settings").jsonObject)
        require(values.size in 1..24) { "Файл настроек пуст или повреждён" }
        values.forEach { (key, element) ->
            val value = element as? JsonPrimitive ?: error("Неверное значение настройки")
            require(when {
                key == "visual_style" -> value.isString && value.content in setOf("MATERIAL_EXPRESSIVE", "LIQUID_GLASS")
                key in enums -> value.isString && value.content in enums.getValue(key)
                key in booleans -> !value.isString && value.booleanOrNull != null
                key in numbers -> !value.isString && value.intOrNull?.let { it in numbers.getValue(key) } == true
                else -> false
            }) { "Недопустимая настройка: ${key.take(40)}" }
        }
        return values
    }

    private fun normalizeThemes(values: JsonObject, preserveExplicitOled: Boolean = "dark_oled" in values): JsonObject {
        val theme = values["theme_mode"] as? JsonPrimitive ?: return values
        if (!theme.isString) return values
        return when (theme.content) {
            "AMOLED" -> JsonObject(values.toMutableMap().apply {
                put("theme_mode", JsonPrimitive(AppThemeMode.DARK.name))
                if (!preserveExplicitOled) put("dark_oled", JsonPrimitive(true))
            })
            "TERMINAL_OLED" -> JsonObject(values + ("theme_mode" to JsonPrimitive(AppThemeMode.TERMINAL.name)))
            else -> values
        }
    }

    fun apply(target: MutablePreferences, values: JsonObject) {
        values.forEach { (key, element) ->
            val value = element.jsonPrimitive
            when {
                key in enums -> target[stringPreferencesKey(key)] = value.content
                key in booleans -> target[booleanPreferencesKey(key)] = value.boolean
                key in numbers -> target[intPreferencesKey(key)] = value.int
            }
        }
    }
}
