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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.veyro.vpn.ui.components.ServerEmojiBadge
import com.veyro.vpn.ui.components.decorateServerName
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
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(uiState.vpnStatus, uiState.trafficStats.connectedSinceMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(if (uiState.vpnStatus == VpnStatus.CONNECTED) 1000L else 30_000L)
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

        Spacer(Modifier.weight(1f))
        Spacer(modifier = Modifier.height(12.dp))

        Text("Rele", style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 6.dp),
            color = MaterialTheme.colorScheme.primary)
        val hour = java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).hour
        val greeting = when (hour) {
            in 5..10 -> strings.greetingMorning
            in 11..16 -> strings.greetingDay
            in 17..22 -> strings.greetingEvening
            else -> strings.greetingNight
        }
        Text(greeting, style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        HomeConnectionDetails(
            status = uiState.vpnStatus,
            settings = uiState.settings,
            connectedSinceMs = uiState.trafficStats.connectedSinceMs,
            nowMs = nowMs,
            externalIp = uiState.externalIp,
            tunnelPingMs = uiState.tunnelPingMs,
            onPingTunnel = onPingTunnel,
            availableUpdate = uiState.availableUpdate,
            onOpenUrl = onOpenUrl,
            updateProgress = updateProgress,
            russian = russian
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
            serverCard()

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeConnectionDetails(
    settings: com.veyro.vpn.domain.model.AppSettings,
    status: VpnStatus,
    connectedSinceMs: Long,
    nowMs: Long,
    externalIp: String?,
    tunnelPingMs: Long?,
    onPingTunnel: () -> Unit,
    availableUpdate: com.veyro.vpn.ui.AppUpdateInfo?,
    updateProgress: Int?,
    russian: Boolean,
    onOpenUrl: (String) -> Unit
) {
    val connected = status == VpnStatus.CONNECTED
    val showTime = settings.homeShowTime && connected && connectedSinceMs > 0L
    val showIp = settings.homeShowIp && !externalIp.isNullOrBlank()
    val showPing = settings.homeShowPing && connected
    Column {
        if (connected || showIp) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (connected) MetaBadge(text = LocalStrings.current.connected, connected = true)
                AnimatedVisibility(showTime,
                    enter = fadeIn(), exit = fadeOut()) {
                    val elapsed = (nowMs - connectedSinceMs).coerceAtLeast(0L)
                    MetaBadge(text = TrafficFormatter.formatDuration(elapsed))
                }
                AnimatedVisibility(
                    showIp,
                    enter = fadeIn(), exit = fadeOut()
                ) {
                    MetaBadge(text = externalIp.orEmpty())
                }
                if (showPing) {
                    val pingText = when {
                        tunnelPingMs == null -> if (russian) "Пинг" else "Ping"
                        tunnelPingMs == 0L -> "…"
                        tunnelPingMs < 0L -> if (russian) "нет пинга" else "no ping"
                        russian -> "$tunnelPingMs мс"
                        else -> "$tunnelPingMs ms"
                    }
                    MetaBadge(text = pingText, onClick = onPingTunnel)
                }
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

@Composable
private fun MetaBadge(text: String, onClick: (() -> Unit)? = null, connected: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = if (onClick == null) Modifier else Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (connected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (connected) colors.onPrimaryContainer else colors.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (connected) Box(Modifier.size(6.dp).background(colors.onPrimaryContainer, CircleShape))
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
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
    val decoration = remember(server?.name) { server?.let { decorateServerName(it.name) } }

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
                    code = decoration?.flag,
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
                decoration?.badge?.let { ServerEmojiBadge(it, Modifier.align(Alignment.TopEnd)) }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                val topLabel = when {
                    server == null -> ""
                    !subscriptionName.isNullOrBlank() -> subscriptionName
                    else -> server.displayDescription
                }
                if (topLabel.isNotBlank()) {
                    TwemojiText(
                        text = topLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                TwemojiText(
                    text = decoration?.name ?: strings.noServerSelected,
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
            VpnStatus.CONNECTING -> MaterialTheme.colorScheme.primaryContainer
            VpnStatus.CONNECTED -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(200),
        label = "connectPillBg"
    )

    val contentColor by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.DISCONNECTED -> MaterialTheme.colorScheme.onPrimaryContainer
            VpnStatus.CONNECTING -> MaterialTheme.colorScheme.onPrimaryContainer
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
