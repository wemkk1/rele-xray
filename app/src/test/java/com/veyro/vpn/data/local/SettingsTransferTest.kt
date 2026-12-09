package com.veyro.vpn.data.local

import androidx.datastore.preferences.core.*
import org.junit.Assert.*
import org.junit.Test

class SettingsTransferTest {
    @Test fun homeVisibilitySurvivesTransfer() {
        val source = mutablePreferencesOf(
            booleanPreferencesKey("home_show_ip") to false,
            booleanPreferencesKey("home_show_time") to true,
            booleanPreferencesKey("home_show_ping") to false
        )
        val target = mutablePreferencesOf()
        SettingsTransfer.apply(target, SettingsTransfer.validate(SettingsTransfer.export(source)))
        assertEquals(false, target[booleanPreferencesKey("home_show_ip")])
        assertEquals(true, target[booleanPreferencesKey("home_show_time")])
        assertEquals(false, target[booleanPreferencesKey("home_show_ping")])
    }

    @Test fun defaultSettingsCanBeTransferredOnFreshInstall() {
        val target = mutablePreferencesOf()
        SettingsTransfer.apply(target, SettingsTransfer.validate(SettingsTransfer.export(emptyPreferences())))
        assertEquals(3000, target[intPreferencesKey("ping_timeout_ms")])
        assertEquals(true, target[booleanPreferencesKey("tun_enabled")])
    }

    @Test fun navigationStyleTransfersInBothDirections() {
        val key = booleanPreferencesKey("classic_navigation_bar")
        val target = mutablePreferencesOf()
        val classic = mutablePreferencesOf(key to true)
        SettingsTransfer.apply(target, SettingsTransfer.validate(SettingsTransfer.export(classic)))
        assertEquals(true, target[key])

        SettingsTransfer.apply(target, SettingsTransfer.validate(SettingsTransfer.export(emptyPreferences())))
        assertEquals(false, target[key])
    }

    @Test fun importsLegacyThemesIntoCurrentAppearanceSettings() {
        val target = mutablePreferencesOf()
        val mode = stringPreferencesKey("theme_mode")
        val oled = booleanPreferencesKey("dark_oled")
        SettingsTransfer.apply(target, SettingsTransfer.validate(
            """{"format":"veyro-settings","version":1,"settings":{"theme_mode":"AMOLED"}}"""
        ))
        assertEquals("DARK", target[mode])
        assertEquals(true, target[oled])

        val terminal = SettingsTransfer.validate(
            """{"format":"veyro-settings","version":1,"settings":{"theme_mode":"TERMINAL_OLED"}}"""
        )
        SettingsTransfer.apply(target, terminal)
        assertEquals("TERMINAL", target[mode])
        assertEquals(true, target[oled])
    }

    @Test fun exportOmitsDeviceIdentityAndSubscriptionData() {
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("hwid") to "secret",
            stringPreferencesKey("selected_server_id") to "private",
            stringPreferencesKey("ping_method") to "GET",
            booleanPreferencesKey("tun_enabled") to true
        )
        val raw = SettingsTransfer.export(prefs)
        assertFalse(raw.contains("secret"))
        assertFalse(raw.contains("private"))
        val target = mutablePreferencesOf(stringPreferencesKey("hwid") to "keep-device")
        SettingsTransfer.apply(target, SettingsTransfer.validate(raw))
        assertEquals("GET", target[stringPreferencesKey("ping_method")])
        assertEquals(true, target[booleanPreferencesKey("tun_enabled")])
        assertEquals("keep-device", target[stringPreferencesKey("hwid")])
    }

    @Test fun rejectsUnsafeUnknownAndMistypedSettings() {
        listOf(
            """"hwid":"stolen"""",
            """"ping_method":"SHELL"""",
            """"ping_timeout_ms":0""",
            """"ping_timeout_ms":600000""",
            """"tun_enabled":"false"""",
            """"blur_percent":5.5"""
        ).forEach { value ->
            assertThrows(IllegalArgumentException::class.java) {
                SettingsTransfer.validate("""{"format":"veyro-settings","version":1,"settings":{$value}}""")
            }
        }
        assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(" ".repeat(32769)) }
    }
}
