package com.veyro.vpn

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.veyro.vpn.ui.screens.SpeedTestPage
import com.veyro.vpn.ui.screens.AllowlistPage
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.veyro.vpn.util.readImportText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.veyro.vpn.domain.model.AppBlurMode
import com.veyro.vpn.domain.model.BannerKind
import com.veyro.vpn.domain.model.ExpressiveBanner
import com.veyro.vpn.domain.model.VpnStatus
import kotlinx.coroutines.delay
import com.veyro.vpn.ui.MainViewModel
import com.veyro.vpn.ui.QrCaptureActivity
import com.veyro.vpn.ui.components.ScallopedCookieShape
import com.veyro.vpn.ui.i18n.LocalStrings
import com.veyro.vpn.ui.i18n.stringsFor
import com.veyro.vpn.ui.screens.HomeScreen
import com.veyro.vpn.ui.screens.ServersScreen
import com.veyro.vpn.ui.screens.SettingsScreen
import com.veyro.vpn.ui.screens.StatsScreen
import com.veyro.vpn.ui.theme.VeyroTheme
import com.veyro.vpn.vpn.VeyroVpnService

class MainActivity : ComponentActivity() {
    private var updateDownloading = false
    private val updateProgress = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
    private var pendingUpdate: java.io.File? = null

    private fun downloadUpdate() {
        if (updateDownloading) return
        if (pendingUpdate != null) {
            installUpdate()
            return
        }
        updateDownloading = true
        updateProgress.value = 0
        lifecycleScope.launch {
            try {
                pendingUpdate = withContext(Dispatchers.IO) {
                    com.veyro.vpn.util.AppUpdater.download(this@MainActivity) { updateProgress.value = it }
                }
                updateProgress.value = 100
                installUpdate()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                updateProgress.value = null
                android.widget.Toast.makeText(this@MainActivity, "Не удалось обновить приложение", android.widget.Toast.LENGTH_LONG).show()
            } finally { updateDownloading = false }
        }
    }

    private fun installUpdate() {
        val file = pendingUpdate ?: return
        if (!packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")))
            return
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.updates", file)
        startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        pendingUpdate = null
        updateProgress.value = null
    }

    override fun onResume() {
        super.onResume()
        if (pendingUpdate != null && packageManager.canRequestPackageInstalls()) {
            runCatching { installUpdate() }
        }
    }

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        var canDraw = false
        val launchView = window.decorView
        launchView.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!canDraw) return false
                launchView.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        setContent {
            val ready by produceState<Boolean?>(null) {
                value = (application as VeyroApplication).protectedStorageReady.await()
            }
            if (ready == null) {
                SideEffect { canDraw = true }
                VeyroTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Rele", style = MaterialTheme.typography.headlineMedium)
                    }
                }
                return@setContent
            }
            if (ready == false) {
                SideEffect { canDraw = true }
                val russian = java.util.Locale.getDefault().language == "ru"
                VeyroTheme {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (russian) "Не удалось открыть защищённое хранилище. Данные не сброшены."
                            else "Secure storage could not be opened. No data was reset."
                        )
                    }
                }
                return@setContent
            }
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            if (!uiState.profilesLoaded) return@setContent
            SideEffect { canDraw = true }
            LaunchedEffect(Unit) { processDeepLinkIntent(intent) }
            val downloadProgress by updateProgress.collectAsStateWithLifecycle()
            val pendingAutoConnectServerId by viewModel.pendingAutoConnectServerId.collectAsStateWithLifecycle()

            VeyroTheme(
                themeMode = uiState.settings.themeMode,
                darkOled = uiState.settings.darkOled,
                accentColor = uiState.settings.accentColor,
                fontStyle = uiState.settings.fontStyle
            ) {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                androidx.activity.compose.BackHandler(enabled = selectedTab == 4 || selectedTab == 5) {
                    selectedTab = 0
                }
                var hideBottomNav by remember { mutableStateOf(false) }
                LaunchedEffect(selectedTab) {
                    if (selectedTab != 3) hideBottomNav = false
                }

                val strings = remember(uiState.settings.language) {
                    stringsFor(uiState.settings.language)
                }
                val layoutDirection = if (uiState.settings.language.isRtl) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { /* Optional notification permission */ }

                val vpnPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        VeyroVpnService.startVpn(this, uiState.selectedServer?.id)
                    }
                }

                val qrLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        val contents = result.data
                            ?.getStringExtra(QrCaptureActivity.EXTRA_QR_RESULT)
                            ?.trim()
                        if (!contents.isNullOrEmpty()) {
                            viewModel.importFromQr(contents)
                        }
                    }
                }

                val startQrCapture = {
                    val intent = Intent(this@MainActivity, QrCaptureActivity::class.java).apply {
                        putExtra(QrCaptureActivity.EXTRA_PROMPT, strings.scanQrPrompt)
                    }
                    qrLauncher.launch(intent)
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        startQrCapture()
                    }
                }

                val launchQrScanner = {
                    val hasCamera = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasCamera) {
                        startQrCapture()
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                val filePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        lifecycleScope.launch {
                            val content = withContext(Dispatchers.IO) {
                                runCatching {
                                    contentResolver.openInputStream(uri)?.use { it.readImportText(2 * 1024 * 1024) }
                                }.getOrNull()
                            }
                            if (content.isNullOrBlank()) {
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    "Не удалось прочитать файл импорта",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                viewModel.importFromClipboard(content)
                            }
                        }
                    }
                }

                val openExternalUrl = { rawUrl: String ->
                    val trimmed = rawUrl.trim()
                    if (trimmed.startsWith("https://github.com/wemkk1/rele-xray/releases/")) {
                        downloadUpdate()
                    } else if (trimmed.length <= 2048 && !trimmed.any { it.isISOControl() || it.isWhitespace() }) {
                        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
                        val scheme = parsed?.scheme?.lowercase()
                        val host = parsed?.host?.trim()
                        if (parsed != null && !host.isNullOrBlank() && parsed.userInfo.isNullOrEmpty() && (scheme == "https" || scheme == "tg")) {
                            runCatching {
                                startActivity(
                                    Intent(Intent.ACTION_VIEW, parsed).apply {
                                        addCategory(Intent.CATEGORY_BROWSABLE)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                LaunchedEffect(pendingAutoConnectServerId) {
                    val targetServerId = pendingAutoConnectServerId ?: return@LaunchedEffect
                    viewModel.consumeAutoConnect()
                    if (uiState.vpnStatus == VpnStatus.DISCONNECTED) {
                        if (uiState.settings.tunEnabled) {
                            val prepareIntent = VpnService.prepare(this@MainActivity)
                            if (prepareIntent != null) {
                                vpnPermissionLauncher.launch(prepareIntent)
                            } else {
                                VeyroVpnService.startVpn(this@MainActivity, targetServerId)
                            }
                        } else {
                            VeyroVpnService.startVpn(this@MainActivity, targetServerId)
                        }
                    }
                }

                LaunchedEffect(uiState.banner?.id) {
                    if (uiState.banner != null) {
                        delay(2600L)
                        viewModel.clearMessage()
                    }
                }

                val toggleVpn = {
                    if (uiState.vpnStatus == VpnStatus.DISCONNECTED) {
                        if (uiState.settings.tunEnabled) {
                            val prepareIntent = VpnService.prepare(this@MainActivity)
                            if (prepareIntent != null) {
                                vpnPermissionLauncher.launch(prepareIntent)
                            } else {
                                VeyroVpnService.startVpn(this@MainActivity, uiState.selectedServer?.id)
                            }
                        } else {
                            VeyroVpnService.startVpn(this@MainActivity, uiState.selectedServer?.id)
                        }
                    } else {
                        VeyroVpnService.stopVpn(this@MainActivity)
                    }
                }

                CompositionLocalProvider(
                    LocalStrings provides strings,
                    LocalLayoutDirection provides layoutDirection
                ) {
                    val backdropLayer = rememberGraphicsLayer()

                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val forward = targetState > initialState
                                    val isRtl = layoutDirection == LayoutDirection.Rtl
                                    val direction = if (forward != isRtl) 1 else -1
                                    val enter = fadeIn(tween(155)) +
                                        slideInHorizontally(tween(210, easing = FastOutSlowInEasing)) {
                                            direction * (it / 20)
                                        }
                                    val exit = fadeOut(tween(115)) +
                                        slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) {
                                            -direction * (it / 24)
                                        }
                                    enter togetherWith exit
                                },
                                label = "tabTransition",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        backdropLayer.record {
                                            this@drawWithContent.drawContent()
                                        }
                                        drawLayer(backdropLayer)
                                    }
                            ) { tab ->
                                when (tab) {
                                    0 -> HomeScreen(
                                        uiState = uiState,
                                        onToggleVpn = toggleVpn,
                                        onNavigateToServers = { selectedTab = 1 },
                                        updateProgress = downloadProgress,
                                        onPingTunnel = viewModel::checkTunnelPing,
                                        onScanQr = launchQrScanner,
                                        onAddLink = { selectedTab = 1 },
                                        onOpenUrl = openExternalUrl
                                    )

                                    1 -> ServersScreen(
                                        uiState = uiState,
                                        onSelectServer = viewModel::selectServer,
                                        onImportFromClipboard = viewModel::importFromClipboard,
                                        onImportFromFile = {
                                            filePickerLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
                                        },
                                        onScanQr = launchQrScanner,
                                        onOpenUrl = openExternalUrl,
                                        onRefreshSubscription = viewModel::refreshSubscription,
                                        onPingSubscription = viewModel::pingSubscription,
                                        onTogglePinSubscription = viewModel::toggleSubscriptionPinned,
                                        onUpdateSubscriptionSettings = viewModel::updateSubscriptionSettings,
                                        onDeleteSubscription = viewModel::deleteSubscription,
                                        onPingServer = viewModel::pingServer,
                                        onTogglePinServer = viewModel::togglePinnedServer,
                                        onDeleteServer = viewModel::deleteServer
                                    )

                                    2 -> StatsScreen(
                                        uiState = uiState,
                                        onResetTraffic = viewModel::resetTotalTraffic
                                    )

                                    4 -> Box(Modifier.fillMaxSize().statusBarsPadding()) {
                                        SpeedTestPage(
                                            uiState = uiState,
                                            onStart = viewModel::startSpeedTest,
                                            onStop = viewModel::stopSpeedTest,
                                            onRefreshProvider = viewModel::refreshSpeedTestProvider,
                                            onClearHistory = viewModel::clearSpeedTestHistory,
                                            onBack = { selectedTab = 0 }
                                        )
                                    }
                                    5 -> Box(Modifier.fillMaxSize().statusBarsPadding()) {
                                        AllowlistPage(
                                            russian = uiState.settings.language == com.veyro.vpn.domain.model.AppLanguage.RU,
                                            onBack = { selectedTab = 0 }
                                        )
                                    }

                                    3 -> SettingsScreen(
                                        uiState = uiState,
                                        onSetPingMethod = viewModel::setPingMethod,
                                        onSetHttpPingMode = viewModel::setHttpPingMode,
                                        onSetPingTimeoutMs = viewModel::setPingTimeoutMs,
                                        onSetPingTestUrl = viewModel::setPingTestUrl,
                                        onSetTunEnabled = viewModel::setTunEnabled,
                                        onSetDnsProvider = viewModel::setDnsProvider,
                                        onSetCustomDns = viewModel::setCustomDns,
                                        onSetSpooferMode = viewModel::setSpooferMode,
                                        onSetSendHwid = viewModel::setSendHwid,
                                        onUpdateSpoofField = viewModel::updateSpoofField,
                                        onRegenerateSpoofIdentity = viewModel::regenerateSpoofIdentity,
                                        onSetBypassRuTraffic = viewModel::setBypassRuTraffic,
                                        onSetBlockAds = viewModel::setBlockAds,
                                        onSetAutoConnectOnBoot = viewModel::setAutoConnectOnBoot,
                                        onExportBackup = viewModel::exportBackupJson,
                                        onImportBackup = viewModel::importBackupJson,
                                        onSetBypassCnTraffic = viewModel::setBypassCnTraffic,
                                        onSetPerAppMode = viewModel::setPerAppMode,
                                        onOpenAppsPicker = viewModel::loadInstalledAppsIfNeeded,
                                        onToggleAppPackage = viewModel::toggleAppPackage,
                                        onSetLanguage = viewModel::setLanguage,
                                        onSetDarkOled = viewModel::setDarkOled,
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onSetAccentColor = viewModel::setAccentColor,
                                        onSetFontStyle = viewModel::setFontStyle,
                                        onSetBlurMode = viewModel::setBlurMode,
                                        onSetClassicNavigationBar = viewModel::setClassicNavigationBar,
                                        onSetBlurPercent = viewModel::setBlurPercent,
                                        onSetUserAgent = viewModel::setUserAgent,
                                        onOpenUrl = openExternalUrl,
                                        onCheckUpdates = viewModel::checkForUpdatesManual,
                                        onResetTraffic = viewModel::resetTotalTraffic,
                                        onStartSpeedTest = viewModel::startSpeedTest,
                                        onStopSpeedTest = viewModel::stopSpeedTest,
                                        onRefreshSpeedTestProvider = viewModel::refreshSpeedTestProvider,
                                        onClearSpeedTestHistory = viewModel::clearSpeedTestHistory,
                                        onFullScreenSubpageChanged = { hideBottomNav = it }
                                    )
                                }
                            }

                            ExpressiveTopToastOverlay(
                                banner = uiState.banner,
                                onDismiss = viewModel::clearMessage,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            )

                            AnimatedVisibility(
                                visible = !hideBottomNav,
                                enter = fadeIn(tween(180)),
                                exit = fadeOut(tween(140)),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                            ) {
                                AnimatedContent(
                                    targetState = uiState.settings.classicNavigationBar,
                                    contentAlignment = Alignment.BottomCenter,
                                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
                                    label = "navigationStyle"
                                ) { classic ->
                                    if (classic) {
                                        ClassicBottomNav(
                                            selectedTab = selectedTab,
                                            labels = listOf(
                                                strings.navHome, strings.navServers, strings.navStats,
                                                strings.navSettings, "SpeedTest",
                                                if (uiState.settings.language == com.veyro.vpn.domain.model.AppLanguage.RU)
                                                    "Белые списки" else "Allowlist"
                                            ),
                                            onSelectTab = { selectedTab = it }
                                        )
                                    } else {
                                        Box(Modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
                                            FloatingPillBottomNav(
                                                selectedTab = selectedTab,
                                                blurPercent = uiState.settings.blurPercent,
                                                backdropLayer = backdropLayer,
                                                homeLabel = strings.navHome,
                                                serversLabel = strings.navServers,
                                                statsLabel = strings.navStats,
                                                settingsLabel = strings.navSettings,
                                                allowlistLabel = if (uiState.settings.language == com.veyro.vpn.domain.model.AppLanguage.RU) "Белые списки" else "Allowlist",
                                                onSelectTab = { selectedTab = it }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val storage = (application as VeyroApplication).protectedStorageReady
        lifecycleScope.launch {
            if (storage.await() && this@MainActivity.intent === intent) processDeepLinkIntent(intent)
        }
    }

    private fun processDeepLinkIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (uri.scheme.equals("veyro", ignoreCase = true)) {
            intent.data = null
            val link = uri.toString()
            if (link.length > 64 * 1024) return
            android.app.AlertDialog.Builder(this)
                .setTitle(R.string.confirm_external_import_title)
                .setMessage(R.string.confirm_external_import_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.confirm_external_import_action) { _, _ ->
                    viewModel.handleDeepLink(link)
                }
                .show()
        }
    }
}

@Composable
private fun ClassicBottomNav(selectedTab: Int, labels: List<String>, onSelectTab: (Int) -> Unit) {
    NavigationBar(windowInsets = WindowInsets.navigationBars) {
        for (tab in listOf(0, 1, 2, 4, 5, 3)) {
            val icon = when (tab) {
                0 -> if (selectedTab == tab) R.drawable.ic_chumpy_home_fill else R.drawable.ic_chumpy_home
                1 -> R.drawable.ic_chumpy_language
                2 -> R.drawable.ic_chumpy_stats
                3 -> R.drawable.ic_chumpy_settings
                4 -> R.drawable.ic_nav_speedtest
                else -> R.drawable.ic_nav_allowlist
            }
            NavigationBarItem(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                icon = { Icon(painterResource(icon), contentDescription = labels[tab]) }
            )
        }
    }
}

@Composable
private fun FloatingPillBottomNav(
    selectedTab: Int,
    blurPercent: Int,
    backdropLayer: GraphicsLayer,
    homeLabel: String,
    serversLabel: String,
    statsLabel: String,
    settingsLabel: String,
    allowlistLabel: String,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val barShape = CircleShape
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 480
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FrostedPillSurface(
            shape = barShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            blurPercent = blurPercent,
            backdropLayer = backdropLayer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavPillItem(
                    showLabel = !compact,
                    selected = selectedTab == 0,
                    icon = if (selectedTab == 0) R.drawable.ic_chumpy_home_fill else R.drawable.ic_chumpy_home,
                    label = homeLabel,
                    onClick = { onSelectTab(0) }
                )
                NavPillItem(
                    showLabel = !compact,
                    selected = selectedTab == 1,
                    icon = R.drawable.ic_chumpy_language,
                    label = serversLabel,
                    onClick = { onSelectTab(1) }
                )
                NavPillItem(
                    showLabel = !compact,
                    selected = selectedTab == 2,
                    icon = R.drawable.ic_chumpy_stats,
                    label = statsLabel,
                    onClick = { onSelectTab(2) }
                )
                NavPillItem(
                    showLabel = !compact,
                    selected = selectedTab == 4,
                    icon = R.drawable.ic_nav_speedtest,
                    label = "SpeedTest",
                    onClick = { onSelectTab(4) }
                )
                NavPillItem(
                    showLabel = !compact,
                    selected = selectedTab == 5,
                    icon = R.drawable.ic_nav_allowlist,
                    label = allowlistLabel,
                    onClick = { onSelectTab(5) }
                )
                if (compact) {
                    NavPillItem(
                        selected = selectedTab == 3,
                        icon = R.drawable.ic_chumpy_settings,
                        label = settingsLabel,
                        showLabel = false,
                        onClick = { onSelectTab(3) }
                    )
                }
            }
        }

        if (!compact) {
            Spacer(modifier = Modifier.width(10.dp))

            FrostedPillSurface(
                shape = barShape,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                blurPercent = blurPercent,
                backdropLayer = backdropLayer
            ) {
                Box(modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp)) {
                    NavPillItem(
                        showLabel = !compact,
                        selected = selectedTab == 3,
                        icon = R.drawable.ic_chumpy_settings,
                        label = settingsLabel,
                        onClick = { onSelectTab(3) }
                    )
                }
            }
        }
    }
}

private class OffsetHolder(var value: Offset = Offset.Zero)

@Composable
private fun FrostedPillSurface(
    shape: Shape,
    containerColor: Color,
    blurPercent: Int,
    backdropLayer: GraphicsLayer,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val offsetHolder = remember { OffsetHolder() }
    val clampedBlur = blurPercent.coerceIn(0, 100)
    val useBlur = Build.VERSION.SDK_INT >= 31 && clampedBlur > 0
    val radiusDp = clampedBlur * 0.28f
    val surfaceAlpha = 1f - (clampedBlur / 100f) * 0.38f

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                offsetHolder.value = coords.positionInRoot()
            }
            .shadow(elevation = if (useBlur) 10.dp else 6.dp, shape = shape, clip = true)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        if (useBlur) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .blur(radiusDp.dp, BlurredEdgeTreatment(shape))
                    .clip(shape)
            ) {
                clipRect {
                    val pos = offsetHolder.value
                    withTransform({
                        translate(left = -pos.x, top = -pos.y)
                    }) {
                        drawLayer(backdropLayer)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .background(containerColor.copy(alpha = surfaceAlpha), shape)
                .then(
                    if (useBlur) {
                        Modifier.border(
                            width = 0.8.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.04f)
                                )
                            ),
                            shape = shape
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            content()
        }
    }
}

@Composable
private fun NavPillItem(
    selected: Boolean,
    icon: Int,
    label: String,
    onClick: () -> Unit,
    showLabel: Boolean = true
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        animationSpec = tween(110),
        label = "navPillBg"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(110),
        label = "navPillFg"
    )
    val iconScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "navIconScale"
    )
    val itemShape = CircleShape

    Surface(
        shape = itemShape,
        color = pillBg,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(itemShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label }
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (selected) 14.dp else 13.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(21.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale }
            )
            AnimatedVisibility(
                visible = selected && showLabel,
                enter = expandHorizontally(tween(160), expandFrom = Alignment.Start) + fadeIn(tween(140)),
                exit = shrinkHorizontally(tween(150), shrinkTowards = Alignment.Start) + fadeOut(tween(100))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = contentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 92.dp).clearAndSetSemantics { }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressiveTopToastOverlay(
    banner: ExpressiveBanner?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
            initialOffsetY = { -it * 2 }
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            animationSpec = tween(180),
            targetOffsetY = { -it * 2 }
        ) + fadeOut(tween(140)),
        modifier = modifier
    ) {
        banner?.let { active ->
            val isError = active.kind == BannerKind.ERROR
            val pillBg = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val textColor = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            val badgeBg = if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            }
            val badgeFg = if (isError) {
                MaterialTheme.colorScheme.onError
            } else {
                MaterialTheme.colorScheme.onPrimary
            }
            val borderColor = if (isError) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            }

            Surface(
                onClick = onDismiss,
                shape = CircleShape,
                color = pillBg,
                shadowElevation = 10.dp,
                modifier = Modifier.border(1.dp, borderColor, CircleShape)
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ScallopedCookieShape(9, 0.06f))
                            .background(badgeBg)
                    ) {
                        Icon(
                            imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.Check,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = active.text,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
