package com.veyro.vpn.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import com.veyro.vpn.util.readImportText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.scale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BlurLinear
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veyro.vpn.BuildConfig
import com.veyro.vpn.domain.model.AppAccentColor
import com.veyro.vpn.domain.model.AppBlurMode
import com.veyro.vpn.domain.model.AppFontStyle
import com.veyro.vpn.domain.model.AppLanguage
import com.veyro.vpn.domain.model.AppThemeMode
import com.veyro.vpn.data.local.ProtectedServerBackup
import com.veyro.vpn.domain.model.HttpPingMode
import com.veyro.vpn.domain.model.PerAppMode
import com.veyro.vpn.domain.model.PingMethod
import com.veyro.vpn.domain.model.SpeedTestHistoryEntry
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.ui.InstalledAppInfo
import com.veyro.vpn.ui.MainUiState
import com.veyro.vpn.ui.components.ScallopedCookieShape
import com.veyro.vpn.ui.components.TwemojiIcon
import com.veyro.vpn.ui.i18n.LocalStrings
import com.veyro.vpn.util.TrafficFormatter
import com.veyro.vpn.xray.SpeedTestPhase
import com.veyro.vpn.xray.SpeedTestState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class SettingsPage {
    ROOT,
    TRANSFER,
    THEME,
    APP_ICON,
    LANGUAGE,
    STATS,
    PING,
    NETWORK_RESTRICTIONS,
    SPEEDTEST,
    XRAY,
    ABOUT,
    LOGS,
    APPS
}

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onSetPingMethod: (PingMethod) -> Unit,
    onSetHttpPingMode: (HttpPingMode) -> Unit,
    onSetPingTimeoutMs: (Int) -> Unit,
    onSetPingTestUrl: (String) -> Unit,
    onSetTunEnabled: (Boolean) -> Unit,
    onSetDnsProvider: (com.veyro.vpn.domain.model.DnsProvider) -> Unit,
    onSetCustomDns: (String) -> Unit = {},
    onSetSpooferMode: (com.veyro.vpn.domain.model.SpooferMode) -> Unit = {},
    onSetSendHwid: (Boolean) -> Unit = {},
    onUpdateSpoofField: (String, String) -> Unit = { _, _ -> },
    onRegenerateSpoofIdentity: () -> Unit = {},
    onSetBypassRuTraffic: (Boolean) -> Unit,
    onSetBlockAds: (Boolean) -> Unit = {},
    onSetAutoConnectOnBoot: (Boolean) -> Unit = {},
    onExportBackup: () -> String = { "[]" },
    onImportBackup: (String, (Int) -> Unit) -> Unit = { _, cb -> cb(0) },
    onSetBypassCnTraffic: (Boolean) -> Unit,
    onSetPerAppMode: (PerAppMode) -> Unit,
    onOpenAppsPicker: () -> Unit,
    onToggleAppPackage: (String) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetAccentColor: (AppAccentColor) -> Unit,
    onSetFontStyle: (AppFontStyle) -> Unit,
    onSetBlurMode: (AppBlurMode) -> Unit,
    onSetBlurPercent: (Int) -> Unit = {},
    onSetUserAgent: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onCheckUpdates: () -> Unit = {},
    onResetTraffic: () -> Unit,
    onStartSpeedTest: () -> Unit = {},
    onStopSpeedTest: () -> Unit = {},
    onRefreshSpeedTestProvider: () -> Unit = {},
    onClearSpeedTestHistory: () -> Unit = {},
    onFullScreenSubpageChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var currentPage by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }

    LaunchedEffect(currentPage) {
        onFullScreenSubpageChanged(currentPage == SettingsPage.APPS)
    }
    DisposableEffect(Unit) {
        onDispose { onFullScreenSubpageChanged(false) }
    }

    BackHandler(enabled = currentPage != SettingsPage.ROOT) {
        currentPage = if (currentPage == SettingsPage.APPS) SettingsPage.XRAY else SettingsPage.ROOT
    }

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = {
            if (targetState != SettingsPage.ROOT && initialState == SettingsPage.ROOT) {
                (fadeIn(tween(110)) + slideInHorizontally(tween(120)) { it / 5 })
                    .togetherWith(fadeOut(tween(90)) + slideOutHorizontally(tween(100)) { -it / 6 })
            } else {
                (fadeIn(tween(110)) + slideInHorizontally(tween(120)) { -it / 5 })
                    .togetherWith(fadeOut(tween(90)) + slideOutHorizontally(tween(100)) { it / 6 })
            }
        },
        label = "settingsSubpage",
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) { page ->
        when (page) {
            SettingsPage.TRANSFER -> SubpageScaffold("Перенос настроек", { currentPage = SettingsPage.ROOT }) {
                com.veyro.vpn.ui.components.SettingsTransferCard()
            }
            SettingsPage.ROOT -> SettingsRootPage(
                uiState = uiState,
                onNavigate = { currentPage = it }
            )

            SettingsPage.APP_ICON -> {
                val russian = uiState.settings.language == com.veyro.vpn.domain.model.AppLanguage.RU
                SubpageScaffold(
                    if (russian) "Иконка приложения" else "App icon",
                    { currentPage = SettingsPage.ROOT }
                ) { LauncherIconSettings(russian) }
            }

            SettingsPage.THEME -> ThemeSettingsPage(
                themeMode = uiState.settings.themeMode,
                settings = uiState.settings,
                accentColor = uiState.settings.accentColor,
                fontStyle = uiState.settings.fontStyle,
                blurMode = uiState.settings.blurMode,
                blurPercent = uiState.settings.blurPercent,
                onSetThemeMode = onSetThemeMode,
                onSetAccentColor = onSetAccentColor,
                onSetFontStyle = onSetFontStyle,
                onSetBlurMode = onSetBlurMode,
                onSetBlurPercent = onSetBlurPercent,
                onBack = { currentPage = SettingsPage.ROOT }
            )

            SettingsPage.LANGUAGE -> LanguageSettingsPage(
                selectedLanguage = uiState.settings.language,
                onSetLanguage = onSetLanguage,
                onBack = { currentPage = SettingsPage.ROOT }
            )

            SettingsPage.STATS -> StatsSettingsPage(
                uiState = uiState,
                onResetTraffic = onResetTraffic,
                onBack = { currentPage = SettingsPage.ROOT }
            )

            SettingsPage.PING -> PingSettingsPage(
                uiState = uiState,
                onSetPingMethod = onSetPingMethod,
                onSetHttpPingMode = onSetHttpPingMode,
                onSetPingTimeoutMs = onSetPingTimeoutMs,
                onSetPingTestUrl = onSetPingTestUrl,
                onBack = { currentPage = SettingsPage.ROOT }
            )

            SettingsPage.NETWORK_RESTRICTIONS -> SubpageScaffold(
                title = if (uiState.settings.language == AppLanguage.RU) "Проверка белых списков" else "Allowlist check",
                onBack = { currentPage = SettingsPage.ROOT }
            ) {
                NetworkRestrictionsContent(uiState.settings.language == AppLanguage.RU)
            }

            SettingsPage.SPEEDTEST -> SpeedTestPage(
                uiState = uiState,
                onStart = onStartSpeedTest,
                onStop = onStopSpeedTest,
                onRefreshProvider = onRefreshSpeedTestProvider,
                onClearHistory = onClearSpeedTestHistory,
                onBack = { currentPage = SettingsPage.ROOT }
            )

            SettingsPage.XRAY -> XraySettingsPage(
                uiState = uiState,
                onSetTunEnabled = onSetTunEnabled,
                onSetDnsProvider = onSetDnsProvider,
                onSetCustomDns = onSetCustomDns,
                onSetSpooferMode = onSetSpooferMode,
                onSetSendHwid = onSetSendHwid,
                onUpdateSpoofField = onUpdateSpoofField,
                onRegenerateSpoofIdentity = onRegenerateSpoofIdentity,
                onSetBypassRuTraffic = onSetBypassRuTraffic,
                onSetBlockAds = onSetBlockAds,
                onSetAutoConnectOnBoot = onSetAutoConnectOnBoot,
                onSetBypassCnTraffic = onSetBypassCnTraffic,
                onSetPerAppMode = onSetPerAppMode,
                onOpenAppsPage = {
                    onOpenAppsPicker()
                    currentPage = SettingsPage.APPS
                },
                onSetUserAgent = onSetUserAgent,
                onOpenLogs = { currentPage = SettingsPage.LOGS },
                onBack = { currentPage = SettingsPage.ROOT }
            )

            SettingsPage.ABOUT -> AboutSettingsPage(
                uiState = uiState,
                onOpenUrl = onOpenUrl,
                onCheckUpdates = onCheckUpdates,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onBack = { currentPage = SettingsPage.ROOT }
            )

            SettingsPage.LOGS -> LogsSettingsPage(
                onBack = { currentPage = SettingsPage.XRAY }
            )

            SettingsPage.APPS -> PerAppProxyPage(
                apps = uiState.installedApps,
                perAppMode = uiState.settings.perAppMode,
                selectedPackages = uiState.settings.selectedAppPackages,
                onSetPerAppMode = onSetPerAppMode,
                onTogglePackage = onToggleAppPackage,
                onBack = { currentPage = SettingsPage.XRAY }
            )
        }
    }
}

@Composable
private fun SettingsRootPage(
    uiState: MainUiState,
    onNavigate: (SettingsPage) -> Unit
) {
    val strings = LocalStrings.current
    val settings = uiState.settings

    val themeLabel = when (settings.themeMode) {
        AppThemeMode.SYSTEM -> strings.themeSystem
        AppThemeMode.LIGHT -> strings.themeLight
        AppThemeMode.DARK -> strings.themeDark
        AppThemeMode.AMOLED -> strings.themeAmoled
        AppThemeMode.TERMINAL, AppThemeMode.TERMINAL_OLED -> strings.themeTerminal
    }

    val fontLabel = when (settings.fontStyle) {
        AppFontStyle.GOOGLE -> strings.fontGoogle
        AppFontStyle.SAN_FRANCISCO -> strings.fontSf
        AppFontStyle.SYSTEM -> strings.fontSystem
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = strings.settingsTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
        )

        SettingsMenuRow(
            icon = Icons.Rounded.Palette,
            title = strings.themeSectionTitle,
            subtitle = "$themeLabel · $fontLabel",
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
            onClick = { onNavigate(SettingsPage.THEME) }
        )

        val russian = settings.language == com.veyro.vpn.domain.model.AppLanguage.RU


        SettingsMenuRow(
            icon = Icons.Rounded.Language,
            title = strings.languageSectionTitle,
            subtitle = settings.language.nativeLabel,
            shape = RoundedCornerShape(6.dp),
            onClick = { onNavigate(SettingsPage.LANGUAGE) }
        )


        val pingSubSummary = if (settings.pingMethod == PingMethod.GET || settings.pingMethod == PingMethod.HEAD) {
            val modeTxt = when (settings.httpPingMode) {
                HttpPingMode.DEFAULT -> strings.httpPingDefault
                HttpPingMode.DOUBLE -> strings.httpPingDouble
                HttpPingMode.KEEPALIVE -> strings.httpPingKeepAlive
            }
            "${settings.pingMethod.name} ($modeTxt) · ${settings.pingTimeoutMs} ${strings.msUnit}"
        } else {
            "${settings.pingMethod.name} · ${settings.pingTimeoutMs} ${strings.msUnit}"
        }

        SettingsMenuRow(
            icon = Icons.Rounded.Speed,
            title = strings.pingSectionTitle,
            subtitle = pingSubSummary,
            shape = RoundedCornerShape(6.dp),
            onClick = { onNavigate(SettingsPage.PING) }
        )

        SettingsMenuRow(
            icon = Icons.Rounded.Wifi,
            title = if (russian) "Проверка белых списков" else "Allowlist check",
            subtitle = if (russian) "Доступность доменов по TCP и ICMP" else "Domain reachability over TCP and ICMP",
            shape = RoundedCornerShape(6.dp),
            onClick = { onNavigate(SettingsPage.NETWORK_RESTRICTIONS) }
        )

        val stState = uiState.speedTestState
        val speedTestSub = if (stState.downloadMbps != null && stState.uploadMbps != null) {
            String.format(
                Locale.getDefault(),
                "↓ %.1f · ↑ %.1f %s",
                stState.downloadMbps,
                stState.uploadMbps,
                strings.speedTestMbpsUnit
            )
        } else {
            strings.speedTestSubtitle
        }
        SettingsMenuRow(
            icon = Icons.Rounded.NetworkCheck,
            title = strings.speedTestTitle,
            subtitle = speedTestSub,
            shape = RoundedCornerShape(6.dp),
            onClick = { onNavigate(SettingsPage.SPEEDTEST) }
        )

        SettingsMenuRow(
            icon = Icons.Rounded.Tune,
            title = strings.routingSectionTitle,
            subtitle = strings.routingSectionSubtitle,
            shape = RoundedCornerShape(6.dp),
            onClick = { onNavigate(SettingsPage.XRAY) }
        )

        SettingsMenuRow(
            icon = Icons.Rounded.Info,
            title = strings.aboutSectionTitle,
            subtitle = "${BuildConfig.VERSION_NAME} · ${uiState.xrayVersion}",
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 26.dp, bottomEnd = 26.dp),
            onClick = { onNavigate(SettingsPage.ABOUT) }
        )
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    shape: RoundedCornerShape,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SubpageScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 108.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
        content()
    }
}

@Composable
private fun ThemeSettingsPage(
    settings: com.veyro.vpn.domain.model.AppSettings,
    themeMode: AppThemeMode,
    accentColor: AppAccentColor,
    fontStyle: AppFontStyle,
    blurMode: AppBlurMode,
    blurPercent: Int = 60,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetAccentColor: (AppAccentColor) -> Unit,
    onSetFontStyle: (AppFontStyle) -> Unit,
    onSetBlurMode: (AppBlurMode) -> Unit,
    onSetBlurPercent: (Int) -> Unit = {},
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val modeTiles = listOf(
        Triple(AppThemeMode.SYSTEM, strings.themeSystem, Icons.Rounded.AutoAwesome),
        Triple(AppThemeMode.LIGHT, strings.themeLight, Icons.Rounded.WbSunny),
        Triple(AppThemeMode.DARK, strings.themeDark, Icons.Rounded.DarkMode),
        Triple(AppThemeMode.AMOLED, strings.themeAmoled, Icons.Rounded.Contrast),
        Triple(AppThemeMode.TERMINAL, strings.themeTerminal, Icons.Rounded.Terminal)
    )
    val blurTiles = listOf(
        Triple(AppBlurMode.OFF, strings.blurOff, Icons.Rounded.BlurOff),
        Triple(AppBlurMode.SUBTLE, strings.blurSubtle, Icons.Rounded.BlurLinear),
        Triple(AppBlurMode.GLASS, strings.blurGlass, Icons.Rounded.BlurOn),
        Triple(AppBlurMode.STRONG, strings.blurStrong, Icons.Rounded.AutoAwesome)
    )
    val fontLabel = when (fontStyle) {
        AppFontStyle.GOOGLE -> strings.fontGoogle
        AppFontStyle.SAN_FRANCISCO -> strings.fontSf
        AppFontStyle.SYSTEM -> strings.fontSystem
    }

    SubpageScaffold(title = strings.themeSectionTitle, onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // Theme Mode Card with Expressive Rounded-Square / Scalloped Tiles
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text(
                                text = strings.themeSectionTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (themeMode.isTerminal) strings.themeTerminal
                                else modeTiles.firstOrNull { it.first == themeMode }?.second.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            modeTiles.forEach { (mode, _, icon) ->
                                val selected = themeMode == mode || (mode == AppThemeMode.TERMINAL && themeMode.isTerminal)
                                val shape = remember(selected, mode) {
                                    when {
                                        selected && mode == AppThemeMode.SYSTEM -> ScallopedCookieShape(9, 0.055f)
                                        selected -> CircleShape
                                        else -> RoundedCornerShape(14.dp)
                                    }
                                }
                                Surface(
                                    onClick = { onSetThemeMode(mode) },
                                    shape = shape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }


            // Accent Color Swatches Row
            Surface(
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = strings.accentPaletteLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val supportsDynamic = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                        val visiblePresets = if (supportsDynamic) {
                            listOf(AppAccentColor.DYNAMIC) +
                                AppAccentColor.entries.filter { it != AppAccentColor.DYNAMIC }
                        } else {
                            listOf(AppAccentColor.OCEAN) +
                                AppAccentColor.entries.filter { it != AppAccentColor.DYNAMIC && it != AppAccentColor.OCEAN }
                        }
                        visiblePresets.forEach { preset ->
                            val selected = accentColor == preset
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(if (selected) 40.dp else 36.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                2.5.dp,
                                                MaterialTheme.colorScheme.primary,
                                                CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.swatchHex))
                                    .clickable { onSetAccentColor(preset) }
                            ) {
                                if (preset == AppAccentColor.DYNAMIC) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))


            if (themeMode.isTerminal) {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("OLED", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Switch(checked = themeMode == AppThemeMode.TERMINAL_OLED,
                            onCheckedChange = { onSetThemeMode(if (it) AppThemeMode.TERMINAL_OLED else AppThemeMode.TERMINAL) })
                    }
                }
            }
            // Font Picker Card (Google Sans / San Francisco / System)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.fontsLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = fontLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AppFontStyle.GOOGLE to "Aa",
                            AppFontStyle.SAN_FRANCISCO to "SF",
                            AppFontStyle.SYSTEM to "Sys"
                        ).forEach { (styleOpt, badge) ->
                            val selected = fontStyle == styleOpt
                            Surface(
                                onClick = { onSetFontStyle(styleOpt) },
                                shape = if (selected) CircleShape else RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = badge,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Blur Mode Card (Выбор блюра)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.blurLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strings.blurSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "$blurPercent%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        androidx.compose.material3.Slider(
                            value = blurPercent.toFloat(),
                            onValueChange = { onSetBlurPercent(it.toInt()) },
                            valueRange = 0f..100f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(12.dp)) {
                    Text(if (settings.language == AppLanguage.RU) "Иконка приложения" else "App icon",
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(4.dp))
                    LauncherIconSettings(settings.language == AppLanguage.RU)
                }
            }
            Spacer(Modifier.height(10.dp))
            HomeVisibilitySettings(settings)
        }
    }
}

@Composable
private fun LanguageSettingsPage(
    selectedLanguage: AppLanguage,
    onSetLanguage: (AppLanguage) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val flagMap = remember {
        mapOf(
            AppLanguage.EN to "1f1ec-1f1e7",
            AppLanguage.RU to "1f1f7-1f1fa",
            AppLanguage.ZH to "1f1e8-1f1f3",
            AppLanguage.FA to "1f1ee-1f1f7",
            AppLanguage.AR to "1f1f8-1f1e6"
        )
    }

    SubpageScaffold(title = strings.languageSectionTitle, onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val entries = AppLanguage.entries
            entries.forEachIndexed { idx, lang ->
                val selected = selectedLanguage == lang
                val shape = when {
                    entries.size == 1 -> RoundedCornerShape(22.dp)
                    idx == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                    idx == entries.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                    else -> RoundedCornerShape(6.dp)
                }
                Surface(
                    onClick = { onSetLanguage(lang) },
                    shape = shape,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(if (selected) CircleShape else RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            TwemojiIcon(code = flagMap[lang], size = 22.dp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = lang.nativeLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        RadioButton(
                            selected = selected,
                            onClick = { onSetLanguage(lang) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsSettingsPage(
    uiState: MainUiState,
    onResetTraffic: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    var showResetDialog by remember { mutableStateOf(false) }

    SubpageScaffold(title = strings.trafficTitle, onBack = onBack) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatBox(
                        icon = Icons.Rounded.ArrowDownward,
                        label = strings.downloaded,
                        value = TrafficFormatter.formatBytes(uiState.trafficStats.totalDownloadBytes),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        icon = Icons.Rounded.ArrowUpward,
                        label = strings.uploaded,
                        value = TrafficFormatter.formatBytes(uiState.trafficStats.totalUploadBytes),
                        modifier = Modifier.weight(1f)
                    )
                }

                val todayKey = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) }
                val monthKey = todayKey.take(7)
                val yearKey = todayKey.take(4)
                val history = uiState.usageAnalytics.dailyHistory
                val dayBytes = history.filter { it.dateKey == todayKey }.sumOf { it.downloadBytes + it.uploadBytes }
                val monthBytes = history.filter { it.dateKey.startsWith(monthKey) }.sumOf { it.downloadBytes + it.uploadBytes }
                val yearBytes = history.filter { it.dateKey.startsWith(yearKey) }.sumOf { it.downloadBytes + it.uploadBytes }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatBox(
                        icon = Icons.Rounded.Today,
                        label = if (uiState.settings.language == AppLanguage.RU) "Сегодня" else "Today",
                        value = TrafficFormatter.formatBytes(dayBytes),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        icon = Icons.Rounded.DateRange,
                        label = if (uiState.settings.language == AppLanguage.RU) "Месяц" else "Month",
                        value = TrafficFormatter.formatBytes(monthBytes),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        icon = Icons.Rounded.CalendarMonth,
                        label = if (uiState.settings.language == AppLanguage.RU) "Год" else "Year",
                        value = TrafficFormatter.formatBytes(yearBytes),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatBox(
                        icon = Icons.Rounded.AutoAwesome,
                        label = strings.connectsCountLabel,
                        value = uiState.usageAnalytics.totalConnectCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        icon = Icons.Rounded.Close,
                        label = strings.disconnectsCountLabel,
                        value = uiState.usageAnalytics.totalDisconnectCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.total,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = TrafficFormatter.formatBytes(uiState.trafficStats.totalTrafficBytes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                FilledTonalButton(
                    onClick = { showResetDialog = true },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.reset)
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(strings.resetStatsTitle) },
            text = { Text(strings.resetStatsBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetTraffic()
                    }
                ) {
                    Text(strings.reset)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PingSettingsPage(
    uiState: MainUiState,
    onSetPingMethod: (PingMethod) -> Unit,
    onSetHttpPingMode: (HttpPingMode) -> Unit,
    onSetPingTimeoutMs: (Int) -> Unit,
    onSetPingTestUrl: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val settings = uiState.settings
    var testUrlDraft by remember(settings.pingTestUrl) { mutableStateOf(settings.pingTestUrl) }
    var urlFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    SubpageScaffold(title = strings.pingSectionTitle, onBack = onBack) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = strings.pingMethodLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                val infiniteTransition = rememberInfiniteTransition(label = "pingM3ESpin")
                val activeSpin by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 12000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "pingBadgeSpin"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PingMethod.entries.forEach { method ->
                        val selected = settings.pingMethod == method
                        val cardBg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            animationSpec = tween(220),
                            label = "pingCardBg"
                        )
                        val iconBg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            animationSpec = tween(220),
                            label = "pingIconBg"
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(220),
                            label = "pingIconTint"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (selected) 1.03f else 1f,
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                            label = "pingCardScale"
                        )
                        val corner by animateDpAsState(
                            targetValue = if (selected) 26.dp else 18.dp,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                            label = "pingCardCorner"
                        )
                        val badgeDepth by animateFloatAsState(
                            targetValue = if (selected) 0.06f else 0f,
                            animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
                            label = "pingBadgeDepth"
                        )
                        val badgeShape = remember(badgeDepth) {
                            if (badgeDepth > 0.002f) ScallopedCookieShape(9, badgeDepth) else CircleShape
                        }
                        val icon = when (method) {
                            PingMethod.GET -> Icons.Rounded.Public
                            PingMethod.HEAD -> Icons.Rounded.SwapHoriz
                            PingMethod.TCP -> Icons.Rounded.Speed
                            PingMethod.ICMP -> Icons.Rounded.NetworkCheck
                        }
                        Surface(
                            onClick = { onSetPingMethod(method) },
                            shape = RoundedCornerShape(corner),
                            color = cardBg,
                            modifier = Modifier
                                .weight(1f)
                                .scale(scale)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { rotationZ = if (selected) activeSpin else 0f }
                                            .clip(badgeShape)
                                            .background(iconBg)
                                    )
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = method.name,
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = method.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.pingTimeoutLabel, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${settings.pingTimeoutMs} ${strings.msUnit}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.pingTimeoutMs.toFloat(),
                    onValueChange = { raw ->
                        val stepped = ((raw / 500f).roundToInt() * 500).coerceIn(500, 10000)
                        onSetPingTimeoutMs(stepped)
                    },
                    valueRange = 500f..10000f,
                    steps = 18
                )

                AnimatedVisibility(
                    visible = settings.pingMethod == PingMethod.GET || settings.pingMethod == PingMethod.HEAD
                ) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = strings.httpPingModeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                HttpPingMode.DEFAULT to strings.httpPingDefault,
                                HttpPingMode.DOUBLE to strings.httpPingDouble,
                                HttpPingMode.KEEPALIVE to strings.httpPingKeepAlive
                            ).forEach { (mode, label) ->
                                val selected = settings.httpPingMode == mode
                                val modeBg by animateColorAsState(
                                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    animationSpec = tween(200),
                                    label = "httpModeBg"
                                )
                                val dotScale by animateFloatAsState(
                                    targetValue = if (selected) 1f else 0f,
                                    animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
                                    label = "httpDotScale"
                                )
                                Surface(
                                    onClick = { onSetHttpPingMode(mode) },
                                    shape = CircleShape,
                                    color = modeBg
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    ) {
                                        if (dotScale > 0.05f) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .scale(dotScale)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.onPrimary)
                                            )
                                            Spacer(Modifier.width(7.dp))
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        TextField(
                            value = testUrlDraft,
                            onValueChange = { testUrlDraft = it.take(2048) },
                            label = { Text(strings.pingTestUrlLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            modifier = Modifier.fillMaxWidth().onFocusChanged {
                                if (urlFocused && !it.isFocused && testUrlDraft != settings.pingTestUrl) {
                                    onSetPingTestUrl(testUrlDraft)
                                }
                                urlFocused = it.isFocused
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun XraySettingsPage(
    uiState: MainUiState,
    onSetTunEnabled: (Boolean) -> Unit,
    onSetDnsProvider: (com.veyro.vpn.domain.model.DnsProvider) -> Unit,
    onSetCustomDns: (String) -> Unit = {},
    onSetSpooferMode: (com.veyro.vpn.domain.model.SpooferMode) -> Unit = {},
    onSetSendHwid: (Boolean) -> Unit = {},
    onUpdateSpoofField: (String, String) -> Unit = { _, _ -> },
    onRegenerateSpoofIdentity: () -> Unit = {},
    onSetBypassRuTraffic: (Boolean) -> Unit,
    onSetBlockAds: (Boolean) -> Unit = {},
    onSetAutoConnectOnBoot: (Boolean) -> Unit = {},
    onExportBackup: () -> String = { "[]" },
    onImportBackup: (String, (Int) -> Unit) -> Unit = { _, cb -> cb(0) },
    onSetBypassCnTraffic: (Boolean) -> Unit,
    onSetPerAppMode: (PerAppMode) -> Unit,
    onOpenAppsPage: () -> Unit,
    onSetUserAgent: (String) -> Unit,
    onOpenLogs: () -> Unit = {},
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val settings = uiState.settings

    SubpageScaffold(title = strings.routingSectionTitle, onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.tunModeTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (settings.tunEnabled) strings.tunModeDescOn else strings.tunModeDescOff,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.tunEnabled,
                            onCheckedChange = onSetTunEnabled
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Text(
                        text = strings.perAppProxyTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = strings.perAppProxySummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetPerAppMode(PerAppMode.BYPASS_SELECTED) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.perAppMode == PerAppMode.BYPASS_SELECTED,
                            onClick = { onSetPerAppMode(PerAppMode.BYPASS_SELECTED) }
                        )
                        Text(strings.perAppBypassMode, style = MaterialTheme.typography.bodyMedium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetPerAppMode(PerAppMode.PROXY_SELECTED) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.perAppMode == PerAppMode.PROXY_SELECTED,
                            onClick = { onSetPerAppMode(PerAppMode.PROXY_SELECTED) }
                        )
                        Text(strings.perAppOnlyMode, style = MaterialTheme.typography.bodyMedium)
                    }

                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = onOpenAppsPage,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${strings.selectAppsBtn} (${settings.selectedAppPackages.size})")
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // DNS Provider Selection (Material 3 Expressive)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "DNS",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (settings.customDns.isNotBlank()) {
                            if (settings.language == AppLanguage.RU) "Свой DNS: ${settings.customDns}" else "Custom DNS: ${settings.customDns}"
                        } else {
                            "${settings.dnsProvider.displayName} • ${settings.dnsProvider.primaryIp}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.customDns.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    val dnsSpin by rememberInfiniteTransition(label = "dnsM3ESpin").animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 12000, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "dnsBadgeSpin"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.veyro.vpn.domain.model.DnsProvider.entries.forEach { provider ->
                            val selected = settings.dnsProvider == provider
                            val cardBg by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                animationSpec = tween(220),
                                label = "dnsCardBg"
                            )
                            val iconBg by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                animationSpec = tween(220),
                                label = "dnsIconBg"
                            )
                            val iconTint by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                animationSpec = tween(220),
                                label = "dnsIconTint"
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (selected) 1.03f else 1f,
                                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                                label = "dnsCardScale"
                            )
                            val corner by animateDpAsState(
                                targetValue = if (selected) 24.dp else 16.dp,
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                                label = "dnsCardCorner"
                            )
                            val badgeDepth by animateFloatAsState(
                                targetValue = if (selected) 0.06f else 0f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
                                label = "dnsBadgeDepth"
                            )
                            val badgeShape = remember(badgeDepth) {
                                if (badgeDepth > 0.002f) ScallopedCookieShape(9, badgeDepth) else CircleShape
                            }
                            Surface(
                                onClick = { onSetDnsProvider(provider) },
                                shape = RoundedCornerShape(corner),
                                color = cardBg,
                                modifier = Modifier
                                    .weight(1f)
                                    .scale(scale)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer { rotationZ = if (selected) dnsSpin else 0f }
                                                .clip(badgeShape)
                                                .background(iconBg)
                                        )
                                        when (provider) {
                                            com.veyro.vpn.domain.model.DnsProvider.CLOUDFLARE -> CloudflareLogo(
                                                tint = iconTint,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            com.veyro.vpn.domain.model.DnsProvider.GOOGLE -> GoogleGLogo(
                                                tint = iconTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            com.veyro.vpn.domain.model.DnsProvider.YANDEX -> YandexLogo(
                                                tint = iconTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = provider.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = provider.primaryIp,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    var customDnsDraft by remember(settings.customDns) { mutableStateOf(settings.customDns) }
                    val isDnsDraftValid = remember(customDnsDraft) {
                        val t = customDnsDraft.trim()
                        t.isEmpty() || (
                            t.length <= 256 &&
                                !t.any { it.isISOControl() || it.isWhitespace() } &&
                                (t.startsWith("https://", ignoreCase = true) ||
                                    t.startsWith("tls://", ignoreCase = true) ||
                                    t.contains('.'))
                            )
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = if (isDnsDraftValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (customDnsDraft.isEmpty()) {
                                    Text(
                                        text = if (settings.language == AppLanguage.RU) {
                                            "Свой DNS (domain, https://... DoH, tls://... DoT)"
                                        } else {
                                            "Custom DNS (domain, https://... DoH, tls://... DoT)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = customDnsDraft,
                                    onValueChange = { customDnsDraft = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (customDnsDraft.isNotBlank() && customDnsDraft.trim() != settings.customDns) {
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    onClick = {
                                        if (isDnsDraftValid) onSetCustomDns(customDnsDraft.trim())
                                    },
                                    enabled = isDnsDraftValid,
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isDnsDraftValid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = if (isDnsDraftValid) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (settings.customDns.isNotBlank() || customDnsDraft.isNotBlank()) {
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    onClick = {
                                        customDnsDraft = ""
                                        onSetCustomDns("")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Direct Bypass Routing (RU .ru/.su/.рф + China .cn)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.bypassRuTrafficTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.bypassRuTrafficSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.bypassRuTraffic,
                            onCheckedChange = onSetBypassRuTraffic
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.bypassCnTrafficTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.bypassCnTrafficSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.bypassCnTraffic,
                            onCheckedChange = onSetBypassCnTraffic
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Блокировка рекламы (AdBlock)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Резать рекламу и трекеры на уровне Xray",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.blockAds,
                            onCheckedChange = onSetBlockAds
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.language == AppLanguage.RU) "Автоподключение при загрузке" else "Auto-connect on boot",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (settings.language == AppLanguage.RU) "Подключать VPN после перезапуска телефона" else "Connect VPN after device reboot",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.autoConnectOnBoot,
                            onCheckedChange = onSetAutoConnectOnBoot
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    val vpnCtx = LocalContext.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    vpnCtx.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_VPN_SETTINGS).apply {
                                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Always-On VPN",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (settings.language == AppLanguage.RU) "Открыть системные настройки VPN Android" else "Open Android system VPN settings",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenLogs() }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.language == AppLanguage.RU) "Логи Xray / VPN" else "Xray / VPN Logs",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (settings.language == AppLanguage.RU) "Просмотр журнала подключений" else "View connection log",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    var diagRunning by remember { mutableStateOf(false) }
                    var diagResult by remember { mutableStateOf<String?>(null) }
                    val diagScope = rememberCoroutineScope()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!diagRunning) {
                                    diagRunning = true
                                    diagResult = null
                                    diagScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        val res = runCatching {
                                            val t0 = System.currentTimeMillis()
                                            val conn = (java.net.URL("https://ipinfo.io/json").openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                                                connectTimeout = 5000
                                                readTimeout = 5000
                                                setRequestProperty("Accept", "application/json")
                                            }
                                            val body = conn.inputStream.use { stream ->
                                                val buf = ByteArray(8192)
                                                val n = stream.read(buf)
                                                if (n > 0) String(buf, 0, n, Charsets.UTF_8) else "{}"
                                            }
                                            val rtt = System.currentTimeMillis() - t0
                                            val json = org.json.JSONObject(body)
                                            val ip = json.optString("ip", "—")
                                            val country = json.optString("country", "—")
                                            val org = json.optString("org", "—")
                                            "IP: $ip ($country)\nISP: $org\nDNS: ${settings.dnsProvider.name}\nRTT: ${rtt} ms"
                                        }.getOrElse { err ->
                                            "Ошибка проверки: ${err.message ?: "нет сети"}"
                                        }
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            diagResult = res
                                            diagRunning = false
                                        }
                                    }
                                }
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (settings.language == AppLanguage.RU) "Диагностика соединения" else "Connection Diagnostics",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (diagRunning) "Проверка IP и DNS..." else "Проверить внешний IP, страну, DNS и RTT",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (diagRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (!diagResult.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = diagResult!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Спуффер / Маскировка (M3E style matching photos 6 & 7)
            var spoofExpanded by rememberSaveable { mutableStateOf(false) }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.language == AppLanguage.RU) "Спуффер" else "Spoofer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = when (settings.spooferMode) {
                                    com.veyro.vpn.domain.model.SpooferMode.HAPP -> if (settings.language == AppLanguage.RU) "Маскировка под Happ" else "Spoofing as Happ"
                                    com.veyro.vpn.domain.model.SpooferMode.INCY -> if (settings.language == AppLanguage.RU) "Маскировка под INCY" else "Spoofing as INCY"
                                    com.veyro.vpn.domain.model.SpooferMode.DISABLED -> if (settings.language == AppLanguage.RU) "Отключено" else "Disabled"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            com.veyro.vpn.domain.model.SpooferMode.entries.forEach { mode ->
                                val selected = settings.spooferMode == mode
                                Surface(
                                    onClick = { onSetSpooferMode(mode) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when (mode) {
                                            com.veyro.vpn.domain.model.SpooferMode.HAPP -> Text(
                                                text = "H",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Black,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            com.veyro.vpn.domain.model.SpooferMode.INCY -> Text(
                                                text = "INCY",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            com.veyro.vpn.domain.model.SpooferMode.DISABLED -> Icon(
                                                imageVector = Icons.Rounded.Block,
                                                contentDescription = null,
                                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    onClick = { spoofExpanded = !spoofExpanded },
                    shape = if (spoofExpanded) {
                        RoundedCornerShape(6.dp)
                    } else {
                        RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                    },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (settings.language == AppLanguage.RU) "Изменить данные маскировки" else "Edit spoofing data",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (spoofExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = spoofExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Surface(
                            onClick = { onSetSendHwid(!settings.sendHwid) },
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (settings.language == AppLanguage.RU) "Отправлять HWID" else "Send HWID",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = if (settings.language == AppLanguage.RU) {
                                            "Передавать идентификатор устройства при подмене клиента"
                                        } else {
                                            "Send device identifier when spoofing client"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (settings.sendHwid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Smartphone,
                                            contentDescription = null,
                                            tint = if (settings.sendHwid) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = onRegenerateSpoofIdentity,
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (settings.language == AppLanguage.RU) "Пересоздать личность" else "Regenerate identity",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val spoofFields = listOf(
                            Triple("appVersion", if (settings.language == AppLanguage.RU) "Версия приложения" else "App version", settings.spoofAppVersion),
                            Triple("lang", if (settings.language == AppLanguage.RU) "Язык" else "Language", settings.spoofLang),
                            Triple("os", if (settings.language == AppLanguage.RU) "ОС" else "OS", settings.spoofOs),
                            Triple("osVersion", if (settings.language == AppLanguage.RU) "Версия ОС" else "OS version", settings.spoofOsVersion),
                            Triple("deviceModel", if (settings.language == AppLanguage.RU) "Модель устройства" else "Device model", settings.spoofDeviceModel),
                            Triple("userId", if (settings.language == AppLanguage.RU) "ID пользователя" else "User ID", settings.spoofUserId),
                            Triple("hwid", "HWID", settings.hwid.ifBlank { "auto" })
                        )
                        spoofFields.forEachIndexed { idx, (key, label, value) ->
                            val rowShape = if (idx == spoofFields.lastIndex) {
                                RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                            } else {
                                RoundedCornerShape(6.dp)
                            }
                            var fieldDraft by remember(key, value) { mutableStateOf(value) }
                            val focusRequester = remember(key) { androidx.compose.ui.focus.FocusRequester() }
                            Surface(
                                onClick = { focusRequester.requestFocus() },
                                shape = rowShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 13.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        BasicTextField(
                                            value = fieldDraft,
                                            onValueChange = { next ->
                                                val sanitized = next.filter { !it.isISOControl() }.take(64)
                                                fieldDraft = sanitized
                                                if (sanitized.isNotBlank()) {
                                                    onUpdateSpoofField(key, sanitized)
                                                }
                                            },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(focusRequester)
                                        )
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Surface(
                                        onClick = { focusRequester.requestFocus() },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.size(width = 36.dp, height = 42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutSettingsPage(
    uiState: MainUiState,
    onOpenUrl: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onExportBackup: () -> String = { "[]" },
    onImportBackup: (String, (Int) -> Unit) -> Unit = { _, cb -> cb(0) },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val importScope = rememberCoroutineScope()
    val russian = uiState.settings.language == AppLanguage.RU
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
    var pendingBackup by remember { mutableStateOf<String?>(null) }
    var requestExportPassword by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }
    fun backupMessage(ru: String, en: String) {
        android.widget.Toast.makeText(context, if (russian) ru else en, android.widget.Toast.LENGTH_SHORT).show()
    }
    fun importServers(raw: String) {
        onImportBackup(raw) { count ->
            backupMessage("Импортировано серверов: $count", "Servers imported: $count")
        }
    }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = pendingPassword
        pendingPassword = null
        if (password != null) {
            if (uri == null) password.fill('\u0000')
            else importScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val file = ProtectedServerBackup.encrypt(onExportBackup(), password)
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { out ->
                            out.write(file.toByteArray(Charsets.UTF_8))
                        }
                    }
                    backupMessage("Зашифрованная копия сохранена", "Encrypted backup saved")
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    backupMessage("Не удалось сохранить копию", "Could not save backup")
                } finally {
                    password.fill('\u0000')
                }
            }
        }
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importScope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readImportText(ProtectedServerBackup.MAX_BYTES) }
                    }.getOrNull()
                }
                if (raw == null) {
                    android.widget.Toast.makeText(context, "Ошибка импорта: файл повреждён или слишком большой", android.widget.Toast.LENGTH_SHORT).show()
                } else if (raw.startsWith(ProtectedServerBackup.PREFIX)) {
                    pendingBackup = raw
                } else importServers(raw)
            }
        }
    }
    if (requestExportPassword || pendingBackup != null) {
        val close = {
            backupPassword = ""
            requestExportPassword = false
            pendingBackup = null
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = close,
            title = { Text(if (russian) "Пароль резервной копии" else "Backup password") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it.take(ProtectedServerBackup.MAX_PASSWORD) },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    label = { Text(if (russian) "Не менее 12 символов" else "At least 12 characters") }
                )
            },
            confirmButton = {
                TextButton(enabled = backupPassword.length >= ProtectedServerBackup.MIN_PASSWORD, onClick = {
                    val password = backupPassword.toCharArray()
                    val encrypted = pendingBackup
                    close()
                    if (encrypted == null) {
                        pendingPassword = password
                        exportLauncher.launch("rele-backup.relebackup")
                    } else importScope.launch {
                        try {
                            val plaintext = withContext(Dispatchers.IO) { ProtectedServerBackup.decrypt(encrypted, password) }
                            importServers(plaintext)
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            backupMessage("Неверный пароль или файл повреждён", "Incorrect password or damaged backup")
                        } finally {
                            password.fill('\u0000')
                        }
                    }
                }) { Text(if (russian) "Продолжить" else "Continue") }
            },
            dismissButton = { TextButton(onClick = close) { Text(if (russian) "Отмена" else "Cancel") } }
        )
    }
    val strings = LocalStrings.current
    val coreStatusText = when (uiState.vpnStatus) {
        VpnStatus.CONNECTED -> strings.connected.lowercase()
        VpnStatus.CONNECTING -> strings.connecting.lowercase()
        VpnStatus.DISCONNECTED -> strings.coreStoppedLabel
    }

    SubpageScaffold(title = strings.aboutSectionTitle, onBack = onBack) {
        com.veyro.vpn.ui.components.SettingsTransferCard()
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AboutGroupedCard(
                title = strings.appVersionLabel,
                subtitle = BuildConfig.VERSION_NAME,
                badgeText = null,
                badgeBg = Color.Transparent,
                badgeFg = Color.Unspecified,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
            )
            AboutGroupedCard(
                title = strings.coreVersionLabel,
                subtitle = uiState.xrayVersion,
                badgeText = coreStatusText,
                badgeBg = if (uiState.vpnStatus == VpnStatus.CONNECTED) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                badgeFg = if (uiState.vpnStatus == VpnStatus.CONNECTED) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                shape = RoundedCornerShape(6.dp)
            )
            AboutGroupedCard(
                title = strings.buildDateLabel,
                subtitle = BuildConfig.BUILD_TIME,
                badgeText = null,
                badgeBg = Color.Transparent,
                badgeFg = Color.Unspecified,
                shape = RoundedCornerShape(6.dp)
            )
            Surface(
                onClick = { onOpenUrl("https://t.me/veyrowe") },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.telegramChannelLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "t.me/veyrowe",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(38.dp)
                        ) {
                            TelegramLogo(
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
            Surface(
                onClick = {
                    val upd = uiState.availableUpdate
                    if (upd != null) onOpenUrl(upd.releaseUrl) else onCheckUpdates()
                },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Проверить обновления",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = uiState.availableUpdate?.let { "Доступно: v${it.version}" }
                                ?: "GitHub Releases • v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.availableUpdate != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (uiState.availableUpdate != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Проверить обновления",
                                tint = if (uiState.availableUpdate != null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Surface(
                onClick = { onOpenUrl("https://github.com/wemkk1/rele-xray") },
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GitHub",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "github.com/wemkk1/rele-xray",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(38.dp)
                        ) {
                            GitHubLogo(
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { requestExportPassword = true },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.settings.language == AppLanguage.RU) "Экспорт" else "Export",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Surface(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.settings.language == AppLanguage.RU) "Импорт" else "Import",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudflareLogo(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0.24f * w, 0.72f * h)
            lineTo(0.78f * w, 0.72f * h)
            cubicTo(0.89f * w, 0.72f * h, 0.96f * w, 0.64f * h, 0.96f * w, 0.54f * h)
            cubicTo(0.96f * w, 0.45f * h, 0.89f * w, 0.38f * h, 0.80f * w, 0.37f * h)
            cubicTo(0.78f * w, 0.23f * h, 0.66f * w, 0.14f * h, 0.52f * w, 0.14f * h)
            cubicTo(0.39f * w, 0.14f * h, 0.28f * w, 0.22f * h, 0.24f * w, 0.34f * h)
            cubicTo(0.13f * w, 0.35f * h, 0.05f * w, 0.44f * h, 0.05f * w, 0.54f * h)
            cubicTo(0.05f * w, 0.64f * h, 0.13f * w, 0.72f * h, 0.24f * w, 0.72f * h)
            close()
        }
        drawPath(path = path, color = tint)
    }
}

@Composable
private fun GoogleGLogo(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.19f
        val inset = stroke * 0.6f
        drawArc(
            color = tint,
            startAngle = 36f,
            sweepAngle = 282f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(w - inset * 2f, h - inset * 2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.52f, h * 0.50f),
            end = androidx.compose.ui.geometry.Offset(w * 0.90f, h * 0.50f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
private fun YandexLogo(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.15f
        // Right vertical stem of Я
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.70f, h * 0.14f),
            end = androidx.compose.ui.geometry.Offset(w * 0.70f, h * 0.86f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        // Top-left loop of Я
        drawArc(
            color = tint,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.24f, h * 0.14f),
            size = androidx.compose.ui.geometry.Size(w * 0.46f, h * 0.42f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.47f, h * 0.14f),
            end = androidx.compose.ui.geometry.Offset(w * 0.70f, h * 0.14f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.47f, h * 0.56f),
            end = androidx.compose.ui.geometry.Offset(w * 0.70f, h * 0.56f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        // Bottom-left leg of Я
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.46f, h * 0.56f),
            end = androidx.compose.ui.geometry.Offset(w * 0.24f, h * 0.86f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
private fun TelegramLogo(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0.10f * w, 0.44f * h)
            lineTo(0.87f * w, 0.14f * h)
            quadraticTo(0.96f * w, 0.10f * h, 0.94f * w, 0.20f * h)
            lineTo(0.81f * w, 0.84f * h)
            quadraticTo(0.79f * w, 0.93f * h, 0.71f * w, 0.87f * h)
            lineTo(0.50f * w, 0.71f * h)
            lineTo(0.39f * w, 0.81f * h)
            lineTo(0.40f * w, 0.61f * h)
            lineTo(0.77f * w, 0.29f * h)
            lineTo(0.32f * w, 0.55f * h)
            lineTo(0.10f * w, 0.49f * h)
            quadraticTo(0.04f * w, 0.47f * h, 0.10f * w, 0.44f * h)
            close()
        }
        drawPath(path = path, color = tint)
    }
}

@Composable
private fun GitHubLogo(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            // Classic Octocat silhouette
            moveTo(0.50f * w, 0.08f * h)
            cubicTo(0.26f * w, 0.08f * h, 0.08f * w, 0.27f * h, 0.08f * w, 0.51f * h)
            cubicTo(0.08f * w, 0.70f * h, 0.20f * w, 0.86f * h, 0.37f * w, 0.91f * h)
            cubicTo(0.39f * w, 0.92f * h, 0.40f * w, 0.90f * h, 0.40f * w, 0.89f * h)
            lineTo(0.40f * w, 0.81f * h)
            cubicTo(0.28f * w, 0.83f * h, 0.26f * w, 0.75f * h, 0.26f * w, 0.75f * h)
            cubicTo(0.24f * w, 0.70f * h, 0.21f * w, 0.69f * h, 0.21f * w, 0.69f * h)
            cubicTo(0.17f * w, 0.66f * h, 0.22f * w, 0.66f * h, 0.22f * w, 0.66f * h)
            cubicTo(0.26f * w, 0.67f * h, 0.28f * w, 0.71f * h, 0.28f * w, 0.71f * h)
            cubicTo(0.32f * w, 0.77f * h, 0.38f * w, 0.75f * h, 0.40f * w, 0.74f * h)
            cubicTo(0.41f * w, 0.71f * h, 0.42f * w, 0.69f * h, 0.43f * w, 0.68f * h)
            cubicTo(0.34f * w, 0.67f * h, 0.24f * w, 0.63f * h, 0.24f * w, 0.47f * h)
            cubicTo(0.24f * w, 0.42f * h, 0.26f * w, 0.38f * h, 0.28f * w, 0.35f * h)
            cubicTo(0.28f * w, 0.34f * h, 0.26f * w, 0.30f * h, 0.29f * w, 0.24f * h)
            cubicTo(0.29f * w, 0.24f * h, 0.33f * w, 0.23f * h, 0.40f * w, 0.28f * h)
            cubicTo(0.43f * w, 0.27f * h, 0.47f * w, 0.27f * h, 0.50f * w, 0.27f * h)
            cubicTo(0.53f * w, 0.27f * h, 0.57f * w, 0.27f * h, 0.60f * w, 0.28f * h)
            cubicTo(0.67f * w, 0.23f * h, 0.71f * w, 0.24f * h, 0.71f * w, 0.24f * h)
            cubicTo(0.74f * w, 0.30f * h, 0.72f * w, 0.34f * h, 0.72f * w, 0.35f * h)
            cubicTo(0.74f * w, 0.38f * h, 0.76f * w, 0.42f * h, 0.76f * w, 0.47f * h)
            cubicTo(0.76f * w, 0.63f * h, 0.66f * w, 0.67f * h, 0.57f * w, 0.68f * h)
            cubicTo(0.58f * w, 0.69f * h, 0.60f * w, 0.72f * h, 0.60f * w, 0.76f * h)
            lineTo(0.60f * w, 0.89f * h)
            cubicTo(0.60f * w, 0.90f * h, 0.61f * w, 0.92f * h, 0.63f * w, 0.91f * h)
            cubicTo(0.80f * w, 0.86f * h, 0.92f * w, 0.70f * h, 0.92f * w, 0.51f * h)
            cubicTo(0.92f * w, 0.27f * h, 0.74f * w, 0.08f * h, 0.50f * w, 0.08f * h)
            close()
        }
        drawPath(path = path, color = tint)
    }
}

@Composable
private fun AboutGroupedCard(
    title: String,
    subtitle: String,
    badgeText: String?,
    badgeBg: Color,
    badgeFg: Color,
    shape: RoundedCornerShape
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = badgeBg
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun LogsSettingsPage(onBack: () -> Unit) {
    val logs by com.veyro.vpn.vpn.AppLogBuffer.logs.collectAsState()
    val context = LocalContext.current
    SubpageScaffold(title = "Логи Xray / VPN", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Veyro Logs", logs.joinToString("\n")))
                        android.widget.Toast.makeText(context, "Логи скопированы", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("Копировать", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Surface(
                    onClick = { com.veyro.vpn.vpn.AppLogBuffer.clear() },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("Очистить", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (logs.isEmpty()) "Журнал пуст. Подключитесь к VPN, чтобы увидеть события." else logs.joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun PerAppProxyPage(
    apps: List<InstalledAppInfo>,
    perAppMode: PerAppMode,
    selectedPackages: Set<String>,
    onSetPerAppMode: (PerAppMode) -> Unit,
    onTogglePackage: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    var query by rememberSaveable { mutableStateOf("") }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    val isBypass = perAppMode == PerAppMode.BYPASS_SELECTED

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "header_mode") {
                Surface(
                    onClick = {
                        onSetPerAppMode(
                            if (isBypass) PerAppMode.PROXY_SELECTED else PerAppMode.BYPASS_SELECTED
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(
                                imageVector = if (isBypass) Icons.Rounded.Block else Icons.Rounded.VpnLock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.perAppProxyTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (isBypass) strings.perAppBypassMode else strings.perAppOnlyMode,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            item(key = "search_bar") {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = strings.searchAppsHint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (query.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { query = "" }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            itemsIndexed(filtered, key = { _, item -> item.packageName }) { index, app ->
                val checked = app.packageName in selectedPackages
                val itemShape = when {
                    filtered.size == 1 -> RoundedCornerShape(22.dp)
                    index == 0 -> RoundedCornerShape(
                        topStart = 22.dp,
                        topEnd = 22.dp,
                        bottomStart = 6.dp,
                        bottomEnd = 6.dp
                    )
                    index == filtered.lastIndex -> RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 6.dp,
                        bottomStart = 22.dp,
                        bottomEnd = 22.dp
                    )
                    else -> RoundedCornerShape(6.dp)
                }

                Surface(
                    onClick = { onTogglePackage(app.packageName) },
                    shape = itemShape,
                    color = if (checked) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Apps,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontSize = 15.sp,
                                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (checked) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                color = if (checked) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (checked) {
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom floating pill bar (Back + Title pill), styled like Material 3 Expressive reference
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
                modifier = Modifier.height(50.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = if (selectedPackages.isNotEmpty()) {
                            "${strings.perAppProxyTitle} (${selectedPackages.size})"
                        } else {
                            strings.perAppProxyTitle
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedTestPage(
    uiState: MainUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRefreshProvider: () -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val st = uiState.speedTestState
    val isVpnActive = uiState.vpnStatus == VpnStatus.CONNECTED

    LaunchedEffect(uiState.vpnStatus) {
        if (!st.isRunning) {
            onRefreshProvider()
        }
    }

    val phaseText = when (st.phase) {
        SpeedTestPhase.IDLE -> "Speedtest.net"
        SpeedTestPhase.FINDING_SERVER -> strings.speedTestFindingServer
        SpeedTestPhase.PING -> strings.pingLabel
        SpeedTestPhase.DOWNLOAD -> strings.download
        SpeedTestPhase.UPLOAD -> strings.upload
        SpeedTestPhase.COMPLETED -> strings.done
        SpeedTestPhase.FAILED -> st.errorMessage ?: "Error"
    }

    val buttonCorner by animateDpAsState(
        targetValue = if (st.isRunning) 18.dp else 32.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "speedTestBtnCorner"
    )
    val buttonBg by animateColorAsState(
        targetValue = if (st.isRunning) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(220),
        label = "speedTestBtnBg"
    )
    val buttonFg by animateColorAsState(
        targetValue = if (st.isRunning) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onPrimary
        },
        animationSpec = tween(220),
        label = "speedTestBtnFg"
    )

    SubpageScaffold(title = strings.speedTestTitle, onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // 1. Hero Expressive Wavy Gauge Card
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = phaseText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (st.phase == SpeedTestPhase.FAILED) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (isVpnActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = if (isVpnActive) strings.speedTestViaVpn else strings.speedTestDirect,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isVpnActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    SpeedTestExpressiveGauge(
                        speedMbps = st.liveSpeedMbps,
                        isRunning = st.isRunning,
                        unitLabel = strings.speedTestMbpsUnit,
                        modifier = Modifier.size(230.dp)
                    )

                    Spacer(Modifier.height(10.dp))

                    // Material 3 Expressive Wavy Indicator (matches the reference photo)
                    SpeedTestWavyProgressLine(
                        progress = st.progress,
                        isRunning = st.isRunning,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 2. Metrics Row: Ping, Download, Upload
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpeedMetricCard(
                        icon = Icons.Rounded.Speed,
                        label = strings.pingLabel,
                        value = st.pingMs?.let { "$it ${strings.pingMsSuffix}" } ?: "—",
                        sub = st.jitterMs?.let { String.format(Locale.getDefault(), strings.speedTestJitterFmt, it) },
                        modifier = Modifier.weight(1f)
                    )
                    SpeedMetricCard(
                        icon = Icons.Rounded.ArrowDownward,
                        label = strings.download,
                        value = st.downloadMbps?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—",
                        sub = if (st.downloadMbps != null) strings.speedTestMbpsUnit else null,
                        modifier = Modifier.weight(1f)
                    )
                    SpeedMetricCard(
                        icon = Icons.Rounded.ArrowUpward,
                        label = strings.upload,
                        value = st.uploadMbps?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—",
                        sub = if (st.uploadMbps != null) strings.speedTestMbpsUnit else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Provider (SIM card / ISP) + Speedtest.net Server Card (like Speedtest app)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Provider row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val prov = st.provider
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Icon(
                                imageVector = if (prov?.isMobile == true) Icons.Rounded.SimCard else Icons.Rounded.Wifi,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prov?.name ?: strings.speedTestProviderTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(
                                        if (prov?.isMobile == true) strings.speedTestMobileSim
                                        else strings.speedTestWifiIsp
                                    )
                                    prov?.ip?.let { ip ->
                                        append(" · ")
                                        append(ip)
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = if (prov?.isMobile == true) "SIM" else "ISP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)

                    // Server row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(ScallopedCookieShape(9, 0.055f))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = st.server?.sponsor?.ifBlank { "Speedtest.net" } ?: "Speedtest.net",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = st.server?.let { srv ->
                                    listOf(srv.name, srv.country).filter { it.isNotBlank() }.joinToString(", ")
                                } ?: strings.speedTestSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 4. 0..10 Internet Rating Card on completion
            val rating = st.ratingScore
            AnimatedVisibility(visible = st.phase == SpeedTestPhase.COMPLETED && rating != null) {
                if (rating != null) {
                    val (scoreBg, scoreFg, verdictText) = when {
                        rating >= 7.5 -> Triple(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.onPrimary,
                            strings.speedTestRateExcellent
                        )
                        rating >= 5.0 -> Triple(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer,
                            strings.speedTestRateGood
                        )
                        rating >= 3.0 -> Triple(
                            Color(0xFFF59E0B),
                            Color(0xFF1F1600),
                            strings.speedTestRateFair
                        )
                        else -> Triple(
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                            strings.speedTestRatePoor
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(ScallopedCookieShape(9, 0.06f))
                                    .background(scoreBg)
                            ) {
                                Text(
                                    text = String.format(Locale.getDefault(), "%.1f", rating),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = scoreFg
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.speedTestRatingTitle} · ${String.format(Locale.getDefault(), "%.1f", rating)} / 10",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = verdictText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                                if (st.dataUsedBytes > 0L) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = String.format(
                                            Locale.getDefault(),
                                            strings.speedTestDataUsedFmt,
                                            TrafficFormatter.formatBytes(st.dataUsedBytes)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Morphing Expressive Action Button
            Surface(
                onClick = { if (st.isRunning) onStop() else onStart() },
                shape = RoundedCornerShape(
                    topStart = 8.dp,
                    topEnd = 8.dp,
                    bottomStart = buttonCorner,
                    bottomEnd = buttonCorner
                ),
                color = buttonBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (st.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = buttonFg,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            st.isRunning -> strings.speedTestStop
                            st.phase == SpeedTestPhase.COMPLETED -> strings.speedTestRetry
                            else -> strings.speedTestStart
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = buttonFg
                    )
                }
            }

            // 6. Test History + Summary Stats (Average Speeds & Total MB/GB Spent)
            val history = uiState.speedTestHistory
            if (history.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                val totalSpentBytes = remember(history) { history.sumOf { it.dataUsedBytes.coerceAtLeast(0L) } }
                val avgDl = remember(history) { history.map { it.downloadMbps }.average() }
                val avgUl = remember(history) { history.map { it.uploadMbps }.average() }
                val dateTimeFmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.speedTestHistoryTitle} (${history.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                onClick = onClearHistory,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.reset,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpeedMetricCard(
                                icon = Icons.Rounded.ArrowDownward,
                                label = strings.download,
                                value = String.format(Locale.getDefault(), "%.1f", avgDl),
                                sub = "avg ${strings.speedTestMbpsUnit}",
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMetricCard(
                                icon = Icons.Rounded.ArrowUpward,
                                label = strings.upload,
                                value = String.format(Locale.getDefault(), "%.1f", avgUl),
                                sub = "avg ${strings.speedTestMbpsUnit}",
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMetricCard(
                                icon = Icons.Rounded.BarChart,
                                label = strings.speedTestTotalSpentLabel,
                                value = TrafficFormatter.formatBytes(totalSpentBytes),
                                sub = strings.speedTestTotalSpentLabel,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                history.forEachIndexed { idx, item ->
                    val entryShape = if (idx == history.lastIndex) {
                        RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                    } else {
                        RoundedCornerShape(6.dp)
                    }
                    SpeedTestHistoryRow(
                        entry = item,
                        formattedTime = dateTimeFmt.format(Date(item.timestampMs)),
                        shape = entryShape
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedTestHistoryRow(
    entry: SpeedTestHistoryEntry,
    formattedTime: String,
    shape: RoundedCornerShape
) {
    val strings = LocalStrings.current
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(ScallopedCookieShape(9, 0.055f))
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Text(
                    text = String.format(Locale.getDefault(), "%.1f", entry.ratingScore),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append(entry.providerName.ifBlank { "Speedtest.net" })
                            if (entry.serverName.isNotBlank()) {
                                append(" → ")
                                append(entry.serverName)
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(
                            Locale.getDefault(),
                            "↓ %.1f · ↑ %.1f %s%s",
                            entry.downloadMbps,
                            entry.uploadMbps,
                            strings.speedTestMbpsUnit,
                            entry.pingMs?.let { " · $it ${strings.pingMsSuffix}" }.orEmpty()
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (entry.dataUsedBytes > 0L) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = TrafficFormatter.formatBytes(entry.dataUsedBytes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedTestExpressiveGauge(
    speedMbps: Double,
    isRunning: Boolean,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    // Non-linear scale (0 -> 10 -> 50 -> 150 -> 500 Mbps) matching Ookla feel
    val targetNorm = remember(speedMbps) {
        val v = speedMbps.coerceAtLeast(0.0)
        when {
            v <= 10.0 -> (v / 10.0) * 0.25
            v <= 50.0 -> 0.25 + ((v - 10.0) / 40.0) * 0.25
            v <= 150.0 -> 0.50 + ((v - 50.0) / 100.0) * 0.25
            v <= 500.0 -> 0.75 + ((v - 150.0) / 350.0) * 0.25
            else -> 1.0
        }.toFloat().coerceIn(0f, 1f)
    }

    val animatedNorm by animateFloatAsState(
        targetValue = targetNorm,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "gaugeNeedle"
    )

    val phase = if (isRunning) {
        rememberInfiniteTransition(label = "gaugeWavePhase").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gaugeWaveAngle"
        ).value
    } else 0f

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val primaryColor = MaterialTheme.colorScheme.primary
    val hubBg = MaterialTheme.colorScheme.primaryContainer
    val formattedSpeed = remember(speedMbps) {
        String.format(Locale.getDefault(), if (speedMbps >= 100.0) "%.0f" else "%.1f", speedMbps)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeTrackPx = 10.dp.toPx()
            val strokeWavePx = 5.dp.toPx()
            val radius = (size.minDimension / 2f) - 18.dp.toPx()
            val cx = size.width / 2f
            val cy = size.height / 2f
            val startDeg = 145f
            val sweepTotalDeg = 250f

            // Background rounded track
            drawArc(
                color = trackColor,
                startAngle = startDeg,
                sweepAngle = sweepTotalDeg,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokeTrackPx, cap = StrokeCap.Round)
            )

            // Active Material 3 Expressive Wavy Arc
            val activeFraction = animatedNorm.coerceAtLeast(if (isRunning) 0.03f else 0f)
            if (activeFraction > 0.005f) {
                val activeSweep = sweepTotalDeg * activeFraction
                val wavePath = Path()
                val steps = 110
                val waveAmp = 3.8.dp.toPx()
                val waveFreq = 18f
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val deg = startDeg + activeSweep * t
                    val rad = Math.toRadians(deg.toDouble())
                    val ripple = waveAmp * sin((t * activeFraction * waveFreq * 2.0 * PI).toFloat() - phase)
                    val r = radius + ripple
                    val x = cx + r * cos(rad).toFloat()
                    val y = cy + r * sin(rad).toFloat()
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    color = primaryColor,
                    style = Stroke(width = strokeWavePx, cap = StrokeCap.Round)
                )
            }

            // Expressive Speedometer Needle (стрелка) with wavy wave tail / tip
            val needleDeg = startDeg + sweepTotalDeg * animatedNorm
            val needleRad = Math.toRadians(needleDeg.toDouble())
            val innerStart = 20.dp.toPx()
            val needleLen = radius - 14.dp.toPx()
            val startPt = Offset(
                cx + innerStart * cos(needleRad).toFloat(),
                cy + innerStart * sin(needleRad).toFloat()
            )
            val tipPt = Offset(
                cx + needleLen * cos(needleRad).toFloat(),
                cy + needleLen * sin(needleRad).toFloat()
            )
            drawLine(
                color = primaryColor,
                start = startPt,
                end = tipPt,
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = primaryColor,
                radius = 5.dp.toPx(),
                center = tipPt
            )
        }

        // Scalloped Center Hub + Live Speed Readout below hub
        Box(
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer { rotationZ = if (isRunning) (phase * 57.3f) else 0f }
                .clip(ScallopedCookieShape(9, 0.07f))
                .background(hubBg)
                .border(2.dp, primaryColor, ScallopedCookieShape(9, 0.07f))
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            Text(
                text = formattedSpeed,
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SpeedTestWavyProgressLine(
    progress: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(180),
        label = "speedWavyProgress"
    )
    val phase = if (isRunning) {
        rememberInfiniteTransition(label = "speedWavyLine").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "speedWavyLinePhase"
        ).value
    } else 0f

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val waveColor = MaterialTheme.colorScheme.primary

    Canvas(
        modifier = modifier
            .height(20.dp)
            .padding(horizontal = 4.dp)
    ) {
        val midY = size.height / 2f
        val strokePx = 4.dp.toPx()
        val gapPx = 8.dp.toPx()

        if (!isRunning && animatedProgress <= 0.01f) {
            drawLine(
                color = trackColor,
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            return@Canvas
        }

        val waveStart = if (isRunning && animatedProgress <= 0.12f) size.width * 0.30f else 0f
        val waveEnd = if (isRunning && animatedProgress <= 0.12f) {
            size.width
        } else {
            (size.width * animatedProgress).coerceIn(12.dp.toPx(), size.width)
        }

        if (waveStart > gapPx) {
            drawLine(
                color = trackColor,
                start = Offset(0f, midY),
                end = Offset(waveStart - gapPx, midY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        if (waveEnd + gapPx < size.width) {
            drawLine(
                color = trackColor,
                start = Offset(waveEnd + gapPx, midY),
                end = Offset(size.width, midY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        val path = Path()
        val amplitude = 4.6.dp.toPx()
        val wavelength = 30.dp.toPx()
        val steps = 96
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = waveStart + (waveEnd - waveStart) * t
            val y = midY + amplitude * sin(((x - waveStart) / wavelength) * (2.0 * PI).toFloat() - phase)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = waveColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun SpeedMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = sub ?: label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
