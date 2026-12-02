package com.veyro.vpn.ui.screens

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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalView
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.ui.MainUiState
import com.veyro.vpn.ui.components.ScallopedCookieShape
import com.veyro.vpn.ui.components.TwemojiIcon
import com.veyro.vpn.ui.components.TwemojiText
import com.veyro.vpn.ui.components.extractLeadingTwemoji
import com.veyro.vpn.ui.i18n.LocalStrings
import com.veyro.vpn.util.TrafficFormatter
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    uiState: MainUiState,
    onToggleVpn: () -> Unit,
    onNavigateToServers: () -> Unit,
    onScanQr: () -> Unit,
    updateProgress: Int? = null,
    onPingTunnel: () -> Unit = {},
    onAddLink: () -> Unit = {},
    onSelectMapServer: (ServerConfig) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val hasServer = uiState.selectedServer != null || uiState.vpnStatus != VpnStatus.DISCONNECTED

    val russian = uiState.settings.language == com.veyro.vpn.domain.model.AppLanguage.RU
    val view = LocalView.current
    var previousStatus by remember { mutableStateOf(uiState.vpnStatus) }
    var retry by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.vpnStatus) {
        val status = uiState.vpnStatus
        if (previousStatus == VpnStatus.CONNECTING && status == VpnStatus.CONNECTED) {
            view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        }
        retry = previousStatus == VpnStatus.CONNECTING && status == VpnStatus.DISCONNECTED
        previousStatus = status
    }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(uiState.vpnStatus, uiState.trafficStats.connectedSinceMs) {
        while (uiState.vpnStatus == VpnStatus.CONNECTED && uiState.trafficStats.connectedSinceMs > 0L) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // Distinct Veyro Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Veyro",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when (uiState.vpnStatus) {
                                    VpnStatus.CONNECTED -> Color(0xFF4ADE80)
                                    VpnStatus.CONNECTING -> Color(0xFFFBBF24)
                                    VpnStatus.DISCONNECTED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                }
                            )
                    )
                    Text(
                        text = "Xray-core",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxHeight >= 260.dp) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    com.veyro.vpn.ui.components.WorldMapCard(
                        uiState.servers, uiState.selectedServer?.id, uiState.activeServer,
                        uiState.originCity, uiState.originLongitude, uiState.originLatitude, onSelectMapServer
                    )
                }
            } else {
                var showMap by remember { mutableStateOf(false) }
                TextButton(onClick = { showMap = true }, modifier = Modifier.align(Alignment.Center)) {
                    Icon(Icons.Rounded.Public, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Карта серверов")
                }
                if (showMap) androidx.compose.ui.window.Dialog(onDismissRequest = { showMap = false }) {
                    com.veyro.vpn.ui.components.WorldMapCard(uiState.servers, uiState.selectedServer?.id, uiState.activeServer,
                        uiState.originCity, uiState.originLongitude, uiState.originLatitude) {
                        onSelectMapServer(it)
                        showMap = false
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        // Distinct Hero Status Card
        VeyroHeroStatusCard(
            status = uiState.vpnStatus,
            hasServer = hasServer,
            connectedSinceMs = uiState.trafficStats.connectedSinceMs,
            nowMs = nowMs,
            downloadSpeedBps = uiState.trafficStats.downloadSpeedBytesPerSec,
            uploadSpeedBps = uiState.trafficStats.uploadSpeedBytesPerSec,
            selectedServer = uiState.selectedServer,
            externalIp = uiState.externalIp,
            tunnelPingMs = uiState.tunnelPingMs,
            onPingTunnel = onPingTunnel,
            availableUpdate = uiState.availableUpdate,
            onOpenUrl = onOpenUrl,
            updateProgress = updateProgress,
            russian = russian,
            onToggleVpn = onToggleVpn
        )

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedVisibility(
            visible = uiState.subscriptions.isEmpty() && uiState.selectedServer == null,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onAddLink,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (uiState.settings.language == com.veyro.vpn.domain.model.AppLanguage.RU) {
                            "Добавить ссылку / vless://"
                        } else {
                            "Add link / vless://"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                FilledTonalButton(
                    onClick = onScanQr,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = strings.scanQrSubscription,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AnimatedContent(
                targetState = uiState.selectedServer,
                contentKey = { it?.id },
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
                label = "selectedServer"
            ) { server ->
                SelectedServerCard(
                    server = server,
                    subscriptionName = uiState.subscriptions.firstOrNull { it.id == server?.subscriptionId }?.name,
                    isTunnelActive = uiState.vpnStatus != VpnStatus.DISCONNECTED,
                    onClick = onNavigateToServers
                )
            }

            BottomConnectPill(
                status = uiState.vpnStatus,
                enabled = hasServer,
                retryLabel = if (retry) (if (russian) "Повторить" else "Retry") else null,
                onClick = onToggleVpn
            )
        }

        Spacer(modifier = Modifier.height(104.dp))
    }
}

@Composable
private fun VeyroHeroStatusCard(
    status: VpnStatus,
    hasServer: Boolean,
    connectedSinceMs: Long,
    nowMs: Long,
    downloadSpeedBps: Long,
    uploadSpeedBps: Long,
    selectedServer: ServerConfig?,
    externalIp: String?,
    tunnelPingMs: Long?,
    onPingTunnel: () -> Unit,
    availableUpdate: com.veyro.vpn.ui.AppUpdateInfo?,
    updateProgress: Int?,
    russian: Boolean,
    onOpenUrl: (String) -> Unit,
    onToggleVpn: () -> Unit
) {
    val strings = LocalStrings.current

    val cardBg by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.CONNECTED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
            VpnStatus.CONNECTING -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
            VpnStatus.DISCONNECTED -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(200),
        label = "heroBg"
    )

    val titleText = when (status) {
        VpnStatus.CONNECTED -> strings.connected
        VpnStatus.CONNECTING -> strings.connecting
        VpnStatus.DISCONNECTED -> if (hasServer) strings.disconnected else strings.addServerFirst
    }

    val statusShapeDepth by animateFloatAsState(
        targetValue = if (status != VpnStatus.DISCONNECTED) 0.06f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "heroBadgeDepth"
    )
    val statusBadgeShape = remember(statusShapeDepth) {
        if (statusShapeDepth > 0.002f) ScallopedCookieShape(9, statusShapeDepth) else CircleShape
    }
    val spinAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(status) {
        spinAnim.snapTo(0f)
        if (status == VpnStatus.CONNECTED) {
            spinAnim.animateTo(360f, tween(420))
        }
    }
    val spinAngle = spinAnim.value

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = cardBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    when (status) {
                        VpnStatus.CONNECTED -> Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4ADE80))
                        )
                        VpnStatus.CONNECTING -> Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFBBF24))
                        )
                        VpnStatus.DISCONNECTED -> Box(
                            modifier = Modifier
                                .size(11.dp)
                                .border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    AnimatedContent(
                        targetState = titleText,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                        label = "heroTitle"
                    ) { txt ->
                        Text(
                            text = txt,
                            fontSize = 27.sp,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (status == VpnStatus.CONNECTED) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable(enabled = hasServer, onClick = onToggleVpn)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = spinAngle }
                            .clip(statusBadgeShape)
                            .background(
                                if (status == VpnStatus.CONNECTED) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            )
                    )
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        tint = if (status == VpnStatus.CONNECTED) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.height(36.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(status == VpnStatus.CONNECTED && connectedSinceMs > 0L,
                    enter = fadeIn(), exit = fadeOut()) {
                    val elapsed = (nowMs - connectedSinceMs).coerceAtLeast(0L)
                    MetaBadge(text = TrafficFormatter.formatDuration(elapsed))
                }
                AnimatedVisibility(
                    !externalIp.isNullOrBlank(),
                    modifier = Modifier.weight(1f, fill = false),
                    enter = fadeIn(), exit = fadeOut()
                ) {
                    MetaBadge(text = externalIp.orEmpty())
                }
                if (status == VpnStatus.CONNECTED) {
                    val pingText = when {
                        tunnelPingMs == null -> "GET"
                        tunnelPingMs == 0L -> "GET …"
                        tunnelPingMs < 0L -> "GET —"
                        russian -> "GET $tunnelPingMs мс"
                        else -> "GET $tunnelPingMs ms"
                    }
                    MetaBadge(text = pingText, onClick = onPingTunnel)
                }
            }
            if (availableUpdate != null || updateProgress != null) {
                val progress = updateProgress
                TextButton(
                    onClick = { availableUpdate?.let { onOpenUrl(it.releaseUrl) } },
                    enabled = progress == null || progress == 100
                ) {
                    Text(when {
                        progress == 100 -> if (russian) "Готово к установке" else "Ready to install"
                        progress != null -> if (russian) "Загрузка $progress%" else "Downloading $progress%"
                        else -> if (russian) "Обновить" else "Update"
                    })
                }
                if (progress != null && progress < 100) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun MetaBadge(text: String, onClick: (() -> Unit)? = null) {
    Surface(
        modifier = if (onClick == null) Modifier else Modifier.clip(CircleShape).clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SelectedServerCard(
    server: ServerConfig?,
    subscriptionName: String?,
    isTunnelActive: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalStrings.current
    val (flagCode, cleanName) = remember(server?.name) {
        server?.let { extractLeadingTwemoji(it.name) } ?: (null to strings.noServerSelected)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconShape = remember(server != null) {
                if (server != null) ScallopedCookieShape(9, 0.055f) else CircleShape
            }
            val selectedBadgeSpin = if (server != null && isTunnelActive) {
                rememberInfiniteTransition(label = "homeServerBadgeSpin").animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 24000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "homeServerBadgeAngle"
                ).value
            } else 0f
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(46.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = selectedBadgeSpin }
                        .clip(iconShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                TwemojiIcon(
                    code = flagCode,
                    size = 24.dp,
                    fallback = {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                val topLabel = when {
                    server == null -> "Xray-core"
                    !subscriptionName.isNullOrBlank() -> subscriptionName
                    else -> server.displayDescription
                }
                TwemojiText(
                    text = topLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                TwemojiText(
                    text = cleanName,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun BottomConnectPill(
    status: VpnStatus,
    enabled: Boolean,
    retryLabel: String?,
    onClick: () -> Unit
) {
    val strings = LocalStrings.current

    val buttonColor by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.DISCONNECTED -> MaterialTheme.colorScheme.primaryContainer
            VpnStatus.CONNECTING -> MaterialTheme.colorScheme.tertiaryContainer
            VpnStatus.CONNECTED -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(200),
        label = "connectPillBg"
    )

    val contentColor by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.DISCONNECTED -> MaterialTheme.colorScheme.onPrimaryContainer
            VpnStatus.CONNECTING -> MaterialTheme.colorScheme.onTertiaryContainer
            VpnStatus.CONNECTED -> MaterialTheme.colorScheme.onPrimary
        },
        animationSpec = tween(200),
        label = "connectPillFg"
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed || status == VpnStatus.CONNECTING) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "connectPillScale"
    )
    val topCorner = 8.dp

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(topStart = topCorner, topEnd = topCorner, bottomStart = 28.dp, bottomEnd = 28.dp),
        color = buttonColor,
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .scale(scale)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                if (status == VpnStatus.CONNECTING) {
                    CircularProgressIndicator(Modifier.fillMaxSize(), color = contentColor, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.PowerSettingsNew, null, tint = contentColor)
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            AnimatedContent(
                targetState = status,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                label = "connectPillText"
            ) { st ->
                Text(
                    text = when (st) {
                        VpnStatus.DISCONNECTED -> retryLabel ?: strings.connect
                        VpnStatus.CONNECTING -> strings.connecting
                        VpnStatus.CONNECTED -> strings.disconnectAction
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
            }
        }
    }
}
