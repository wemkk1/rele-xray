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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            processDeepLinkIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingAutoConnectServerId by viewModel.pendingAutoConnectServerId.collectAsStateWithLifecycle()

            VeyroTheme(
                themeMode = uiState.settings.themeMode,
                accentColor = uiState.settings.accentColor,
                fontStyle = uiState.settings.fontStyle
            ) {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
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
                        runCatching {
                            contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                                reader.readText().take(2 * 1024 * 1024)
                            }
                        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { content ->
                            viewModel.importFromClipboard(content)
                        }
                    }
                }

                val openExternalUrl = { rawUrl: String ->
                    val trimmed = rawUrl.trim()
                    if (trimmed.length <= 2048 && !trimmed.any { it.isISOControl() || it.isWhitespace() }) {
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
                                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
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
                                        onScanQr = launchQrScanner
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
                                        onGetXrayJson = viewModel::getXrayJsonForServer,
                                        onRefreshSubscription = viewModel::refreshSubscription,
                                        onPingSubscription = viewModel::pingSubscription,
                                        onTogglePinSubscription = viewModel::toggleSubscriptionPinned,
                                        onUpdateSubscriptionSettings = viewModel::updateSubscriptionSettings,
                                        onDeleteSubscription = viewModel::deleteSubscription,
                                        onPingServer = viewModel::pingServer
                                    )

                                    2 -> StatsScreen(
                                        uiState = uiState,
                                        onResetTraffic = viewModel::resetTotalTraffic
                                    )

                                    3 -> SettingsScreen(
                                        uiState = uiState,
                                        onSetPingMethod = viewModel::setPingMethod,
                                        onSetHttpPingMode = viewModel::setHttpPingMode,
                                        onSetPingTimeoutMs = viewModel::setPingTimeoutMs,
                                        onSetPingTestUrl = viewModel::setPingTestUrl,
                                        onSetTunEnabled = viewModel::setTunEnabled,
                                        onSetDnsProvider = viewModel::setDnsProvider,
                                        onSetBypassRuTraffic = viewModel::setBypassRuTraffic,
                                        onSetBypassCnTraffic = viewModel::setBypassCnTraffic,
                                        onSetPerAppMode = viewModel::setPerAppMode,
                                        onOpenAppsPicker = viewModel::loadInstalledAppsIfNeeded,
                                        onToggleAppPackage = viewModel::toggleAppPackage,
                                        onSetLanguage = viewModel::setLanguage,
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onSetAccentColor = viewModel::setAccentColor,
                                        onSetFontStyle = viewModel::setFontStyle,
                                        onSetBlurMode = viewModel::setBlurMode,
                                        onSetUserAgent = viewModel::setUserAgent,
                                        onOpenUrl = openExternalUrl,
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
                                    .navigationBarsPadding()
                                    .padding(horizontal = 18.dp, vertical = 14.dp)
                            ) {
                                FloatingPillBottomNav(
                                    selectedTab = selectedTab,
                                    blurMode = uiState.settings.blurMode,
                                    backdropLayer = backdropLayer,
                                    homeLabel = strings.navHome,
                                    serversLabel = strings.navServers,
                                    statsLabel = strings.navStats,
                                    settingsLabel = strings.navSettings,
                                    onSelectTab = { selectedTab = it }
                                )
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
        processDeepLinkIntent(intent)
    }

    private fun processDeepLinkIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme.equals("veyro", ignoreCase = true)) {
            viewModel.handleDeepLink(uri.toString())
            intent.data = null
        }
    }
}

@Composable
private fun FloatingPillBottomNav(
    selectedTab: Int,
    blurMode: AppBlurMode,
    backdropLayer: GraphicsLayer,
    homeLabel: String,
    serversLabel: String,
    statsLabel: String,
    settingsLabel: String,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FrostedPillSurface(
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            blurMode = blurMode,
            backdropLayer = backdropLayer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavPillItem(
                    selected = selectedTab == 0,
                    icon = Icons.Rounded.Home,
                    label = homeLabel,
                    onClick = { onSelectTab(0) }
                )
                NavPillItem(
                    selected = selectedTab == 1,
                    icon = Icons.Rounded.Public,
                    label = serversLabel,
                    onClick = { onSelectTab(1) }
                )
                NavPillItem(
                    selected = selectedTab == 2,
                    icon = Icons.Rounded.BarChart,
                    label = statsLabel,
                    onClick = { onSelectTab(2) }
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        val settingsBg by animateColorAsState(
            targetValue = if (selectedTab == 3) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            animationSpec = tween(220),
            label = "settingsCircleBg"
        )
        val settingsFg by animateColorAsState(
            targetValue = if (selectedTab == 3) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            animationSpec = tween(220),
            label = "settingsCircleFg"
        )
        FrostedPillSurface(
            shape = CircleShape,
            containerColor = settingsBg,
            blurMode = blurMode,
            backdropLayer = backdropLayer,
            onClick = { onSelectTab(3) }
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(58.dp)
            ) {
                if (selectedTab == 3) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(ScallopedCookieShape(9, 0.055f))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = settingsLabel,
                            tint = settingsFg,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = settingsLabel,
                        tint = settingsFg,
                        modifier = Modifier.size(24.dp)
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
    blurMode: AppBlurMode,
    backdropLayer: GraphicsLayer,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val offsetHolder = remember { OffsetHolder() }
    val useBlur = blurMode != AppBlurMode.OFF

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
                    .clip(shape)
                    .blur(blurMode.radiusDp.dp, BlurredEdgeTreatment.Rectangle)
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
                .background(containerColor.copy(alpha = blurMode.surfaceAlpha), shape)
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
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        animationSpec = tween(220),
        label = "navPillBg"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "navPillFg"
    )

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = pillBg,
        modifier = Modifier
            .height(44.dp)
            .clip(CircleShape)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (selected) 14.dp else 13.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(21.dp)
            )
            AnimatedVisibility(visible = selected) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = contentTint,
                        maxLines = 1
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
