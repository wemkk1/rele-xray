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
    onAddLink: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val hasServer = uiState.selectedServer != null || uiState.vpnStatus != VpnStatus.DISCONNECTED
    val activeSub = uiState.subscriptions.firstOrNull { it.id == uiState.selectedServer?.subscriptionId }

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

        Spacer(modifier = Modifier.weight(1f))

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
            availableUpdate = uiState.availableUpdate,
            onOpenUrl = onOpenUrl,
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
            SelectedServerCard(
                server = uiState.selectedServer,
                subscriptionName = activeSub?.name,
                isTunnelActive = uiState.vpnStatus != VpnStatus.DISCONNECTED,
                onClick = onNavigateToServers
            )

            BottomConnectPill(
                status = uiState.vpnStatus,
                enabled = hasServer,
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
    availableUpdate: com.veyro.vpn.ui.AppUpdateInfo?,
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
        animationSpec = tween(300),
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
        if (status != VpnStatus.DISCONNECTED) {
            // Gentle initial turn on connect, then slow steady rotation
            spinAnim.animateTo(
                targetValue = spinAnim.value + 120f,
                animationSpec = tween(
                    durationMillis = 900,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            )
            while (true) {
                spinAnim.animateTo(
                    targetValue = spinAnim.value + 360f,
                    animationSpec = tween(durationMillis = 24000, easing = LinearEasing)
                )
            }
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (status == VpnStatus.CONNECTED && connectedSinceMs > 0L) {
                    val elapsed = (nowMs - connectedSinceMs).coerceAtLeast(0L)
                    MetaBadge(text = TrafficFormatter.formatDuration(elapsed))
                }
                if (!externalIp.isNullOrBlank()) {
                    MetaBadge(text = externalIp)
                }
                if (availableUpdate != null) {
                    Surface(
                        onClick = { onOpenUrl(availableUpdate.releaseUrl) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Обновить",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaBadge(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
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
    onClick: () -> Unit
) {
    val strings = LocalStrings.current

    val buttonColor by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.DISCONNECTED -> MaterialTheme.colorScheme.primaryContainer
            VpnStatus.CONNECTING -> MaterialTheme.colorScheme.tertiaryContainer
            VpnStatus.CONNECTED -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(300),
        label = "connectPillBg"
    )

    val contentColor by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.DISCONNECTED -> MaterialTheme.colorScheme.onPrimaryContainer
            VpnStatus.CONNECTING -> MaterialTheme.colorScheme.onTertiaryContainer
            VpnStatus.CONNECTED -> MaterialTheme.colorScheme.onPrimary
        },
        animationSpec = tween(300),
        label = "connectPillFg"
    )

    val scale by animateFloatAsState(
        targetValue = if (status == VpnStatus.CONNECTING) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "connectPillScale"
    )
    val topCorner by animateDpAsState(
        targetValue = if (status == VpnStatus.CONNECTED) 32.dp else 8.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "connectPillTopCorner"
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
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
            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            AnimatedContent(
                targetState = status,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                label = "connectPillText"
            ) { st ->
                Text(
                    text = when (st) {
                        VpnStatus.DISCONNECTED -> strings.connect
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
