package com.veyro.vpn

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.veyro.vpn.domain.model.AppLanguage
import com.veyro.vpn.domain.model.AppSettings
import com.veyro.vpn.domain.model.DnsProvider
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.ui.AppUpdateInfo
import com.veyro.vpn.ui.MainUiState
import com.veyro.vpn.ui.i18n.LocalStrings
import com.veyro.vpn.ui.i18n.stringsFor
import com.veyro.vpn.ui.screens.HomeScreen
import com.veyro.vpn.ui.screens.SettingsScreen
import com.veyro.vpn.ui.theme.VeyroTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VeyroUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeScreen_showsExternalIpAndUpdatePill_whenUpdateAvailable() {
        var openedUrl: String? = null
        val state = MainUiState(
            vpnStatus = VpnStatus.CONNECTED,
            selectedServer = ServerConfig(
                id = "1",
                name = "Germany",
                address = "198.51.100.1",
                port = 443,
                uuid = "11111111-1111-1111-1111-111111111111"
            ),
            externalIp = "203.0.113.42",
            availableUpdate = AppUpdateInfo(
                version = "0.11.4",
                releaseUrl = "https://github.com/wemkk1/rele-xray/releases/tag/v0.11.4"
            ),
            settings = AppSettings(language = AppLanguage.RU)
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            VeyroTheme {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.RU)) {
                    HomeScreen(
                        uiState = state,
                        onToggleVpn = {},
                        onNavigateToServers = {},
                        onScanQr = {},
                        onOpenUrl = { openedUrl = it }
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(100)

        composeRule.onNodeWithText("Rele").assertIsDisplayed()
        composeRule.onNodeWithText("203.0.113.42").assertIsDisplayed()
        composeRule.onNodeWithText("Обновить").assertIsDisplayed().performClick()
        assertEquals("https://github.com/wemkk1/rele-xray/releases/tag/v0.11.4", openedUrl)
    }

    @Test
    fun homeScreen_connectionButtonCanBeReachedInShortWindow() {
        var connectionRequested = false
        val state = MainUiState(
            selectedServer = ServerConfig(
                id = "test",
                name = "Test server",
                address = "198.51.100.1",
                port = 443,
                uuid = "11111111-1111-1111-1111-111111111111"
            )
        )
        composeRule.setContent {
            VeyroTheme {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.EN)) {
                    Box(Modifier.height(220.dp)) {
                        HomeScreen(state, { connectionRequested = true }, {}, {})
                    }
                }
            }
        }

        composeRule.onNodeWithContentDescription("Connect").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue(connectionRequested) }
    }

    @Test
    fun settingsScreen_dnsSelector_works() {
        var selectedDns: DnsProvider? = null
        val state = MainUiState(settings = AppSettings(language = AppLanguage.RU))

        composeRule.setContent {
            VeyroTheme {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.RU)) {
                    SettingsScreen(
                        uiState = state,
                        onSetPingMethod = {},
                        onSetHttpPingMode = {},
                        onSetPingTimeoutMs = {},
                        onSetPingTestUrl = {},
                        onSetTunEnabled = {},
                        onSetDnsProvider = { selectedDns = it },
                        onSetBypassRuTraffic = {},
                        onSetBypassCnTraffic = {},
                        onSetBlockAds = {},
                        onSetPerAppMode = {},
                        onOpenAppsPicker = {},
                        onToggleAppPackage = {},
                        onSetLanguage = {},
                        onSetThemeMode = {},
                        onSetAccentColor = {},
                        onSetFontStyle = {},
                        onSetBlurMode = {},
                        onSetUserAgent = {},
                        onOpenUrl = {},
                        onCheckUpdates = {},
                        onResetTraffic = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("Подключение и роутинг").performClick()
        composeRule.onNodeWithText("Yandex DNS").performScrollTo().performClick()
        assertEquals(DnsProvider.YANDEX, selectedDns)
    }

    @Test
    fun settingsScreen_aboutUpdateCheck_works() {
        var checkUpdatesCalled = false
        val state = MainUiState(settings = AppSettings(language = AppLanguage.RU))

        composeRule.setContent {
            VeyroTheme {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.RU)) {
                    SettingsScreen(
                        uiState = state,
                        onSetPingMethod = {},
                        onSetHttpPingMode = {},
                        onSetPingTimeoutMs = {},
                        onSetPingTestUrl = {},
                        onSetTunEnabled = {},
                        onSetDnsProvider = {},
                        onSetBypassRuTraffic = {},
                        onSetBypassCnTraffic = {},
                        onSetBlockAds = {},
                        onSetPerAppMode = {},
                        onOpenAppsPicker = {},
                        onToggleAppPackage = {},
                        onSetLanguage = {},
                        onSetThemeMode = {},
                        onSetAccentColor = {},
                        onSetFontStyle = {},
                        onSetBlurMode = {},
                        onSetUserAgent = {},
                        onOpenUrl = {},
                        onCheckUpdates = { checkUpdatesCalled = true },
                        onResetTraffic = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("О приложении").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("GitHub").assertIsDisplayed()
        composeRule.onNodeWithText("GitHub Releases", substring = true)
            .performScrollTo()
            .assertHasClickAction()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(checkUpdatesCalled)
    }
}
