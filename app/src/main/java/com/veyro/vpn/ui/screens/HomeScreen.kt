package com.veyro.vpn.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.key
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
    val layout = rememberHomeLayout()
    val connected = uiState.vpnStatus == VpnStatus.CONNECTED
    val connectButton: @Composable () -> Unit = {
        BottomConnectPill(
            status = uiState.vpnStatus,
            enabled = hasServer,
            retryLabel = if (retry) (if (russian) "Повторить" else "Retry") else null,
            size = layout.buttonSize,
            onClick = onToggleVpn
        )
    }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(uiState.vpnStatus, uiState.trafficStats.connectedSinceMs, layout[HomeOption.TIME]) {
        while (connected && layout[HomeOption.TIME] && uiState.trafficStats.connectedSinceMs > 0L) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val serverCard: @Composable () -> Unit = {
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
                text = "Rele",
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

        Spacer(Modifier.height(12.dp))
        if (layout[HomeOption.BUTTON_TOP]) connectButton()

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (block in layout.order) {
                key(block) {
                    when (block) {
                        HomeBlock.STATUS -> if (layout[HomeOption.STATUS]) {
                            VeyroHeroStatusCard(
                                status = uiState.vpnStatus,
                                hasServer = hasServer,
                                onToggleVpn = onToggleVpn,
                                buttonSize = layout.buttonSize
                            )
                        }
                        HomeBlock.SERVER -> if (layout[HomeOption.SERVER]) serverCard()
                        HomeBlock.IP -> if (layout[HomeOption.IP]) {
                            HomeMetric(block.label(russian), uiState.externalIp.orEmpty().ifBlank { "—" })
                        }
                        HomeBlock.TIME -> if (layout[HomeOption.TIME]) {
                            val since = uiState.trafficStats.connectedSinceMs
                            val duration = if (connected && since > 0) {
                                TrafficFormatter.formatDuration((nowMs - since).coerceAtLeast(0L))
                            } else "—"
                            HomeMetric(block.label(russian), duration)
                        }
                        HomeBlock.PING -> if (layout[HomeOption.PING]) {
                            val ping = uiState.tunnelPingMs
                            val value = when {
                                ping == null || ping < 0 || !connected -> if (russian) "нет пинга" else "no ping"
                                ping == 0L -> "…"
                                russian -> "$ping мс"
                                else -> "$ping ms"
                            }
                            HomeMetric(block.label(russian), value, onPingTunnel.takeIf { connected })
                        }
                        HomeBlock.TRAFFIC -> if (layout[HomeOption.TRAFFIC]) {
                            val download = TrafficFormatter.formatSpeed(uiState.trafficStats.downloadSpeedBytesPerSec)
                            val upload = TrafficFormatter.formatSpeed(uiState.trafficStats.uploadSpeedBytesPerSec)
                            HomeMetric(block.label(russian), "↓ $download  ↑ $upload")
                        }
                    }
                }
            }

            HomeUpdate(uiState.availableUpdate, updateProgress, russian, onOpenUrl)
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
        }

        if (!layout[HomeOption.BUTTON_TOP]) connectButton()
        Spacer(modifier = Modifier.height(104.dp))
    }
}

@Composable
private fun VeyroHeroStatusCard(
    status: VpnStatus,
    hasServer: Boolean,
    buttonSize: HomeButtonSize,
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
        VpnStatus.DISCONNECTED -> strings.disconnected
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
    val idleRotation = if (status == VpnStatus.DISCONNECTED && hasServer) {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "idlePower")
            .animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    tween(12000, easing = androidx.compose.animation.core.LinearEasing)
                ),
                label = "idlePowerRotation"
            )
    } else null

    Surface(
        shape = RoundedCornerShape(22.dp),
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
                        .size((buttonSize.height - 14).coerceAtLeast(48).dp)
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
                        modifier = Modifier.size(21.dp).graphicsLayer {
                            rotationZ = idleRotation?.value ?: 0f
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeMetric(label: String, value: String, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(16.dp)
    val modifier = Modifier.fillMaxWidth().clip(shape)
    Surface(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, Modifier.weight(1f).padding(end = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun HomeUpdate(
    availableUpdate: com.veyro.vpn.ui.AppUpdateInfo?,
    updateProgress: Int?,
    russian: Boolean,
    onOpenUrl: (String) -> Unit
) {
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
    size: HomeButtonSize,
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
            .height(size.height.dp)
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
