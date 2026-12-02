package com.veyro.vpn.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.scale
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.domain.model.Subscription
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.ui.MainUiState
import com.veyro.vpn.ui.components.ScallopedCookieShape
import com.veyro.vpn.ui.components.TwemojiIcon
import com.veyro.vpn.ui.components.TwemojiText
import com.veyro.vpn.ui.components.extractLeadingTwemoji
import com.veyro.vpn.ui.i18n.LocalStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ServerSortMode {
    CONFIG,
    PING,
    NAME
}

@Composable
fun ServersScreen(
    uiState: MainUiState,
    onSelectServer: (String) -> Unit,
    onImportFromClipboard: (String) -> Unit,
    onImportFromFile: () -> Unit,
    onScanQr: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onGetXrayJson: suspend (ServerConfig) -> String,
    onRefreshSubscription: (String) -> Unit,
    onPingSubscription: (String) -> Unit,
    onTogglePinSubscription: (String) -> Unit,
    onUpdateSubscriptionSettings: (
        subscriptionId: String,
        backgroundUpdateEnabled: Boolean,
        autoUpdateOnOpen: Boolean,
        pingOnOpen: Boolean,
        connectOnOpen: Boolean,
        timeoutSec: Int
    ) -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onPingServer: (ServerConfig) -> Unit,
    onTogglePinServer: (String) -> Unit = {},
    onDeleteServer: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val clipboardManager = LocalClipboardManager.current

    var subsSectionExpanded by rememberSaveable { mutableStateOf(true) }
    var showAddControls by rememberSaveable { mutableStateOf(false) }
    var showAnnounce by rememberSaveable { mutableStateOf(false) }
    var showXrayJson by rememberSaveable { mutableStateOf(false) }
    var xrayJsonPreview by remember { mutableStateOf<String?>(null) }
    var jsonCopied by remember { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf(ServerSortMode.CONFIG) }
    var activeSubId by rememberSaveable { mutableStateOf<String?>(null) }
    var linkDraft by remember { mutableStateOf("") }
    val subSettingsOpenMap = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(uiState.subscriptions, uiState.selectedServer?.subscriptionId) {
        val ids = uiState.subscriptions.map { it.id }
        if (activeSubId == null || activeSubId !in ids) {
            activeSubId = uiState.selectedServer?.subscriptionId?.takeIf { it in ids }
                ?: ids.firstOrNull()
        }
    }

    val activeSub = uiState.subscriptions.firstOrNull { it.id == activeSubId }
        ?: uiState.subscriptions.firstOrNull()

    val displayedServers = remember(uiState.servers, activeSub?.id, sortMode, uiState.settings.pinnedServerIds) {
        val raw = if (activeSub == null) emptyList() else uiState.servers.filter { it.subscriptionId == activeSub.id }
        val pinned = uiState.settings.pinnedServerIds
        val sorted = when (sortMode) {
            ServerSortMode.CONFIG -> raw.sortedBy { it.sortOrder }
            ServerSortMode.PING -> raw.sortedWith(
                compareBy<ServerConfig> {
                    val p = it.pingMs
                    when {
                        p == -2L -> 0L
                        p != null && p >= 0L -> p
                        else -> Long.MAX_VALUE
                    }
                }.thenBy { it.sortOrder }
            )
            ServerSortMode.NAME -> raw.sortedBy { extractLeadingTwemoji(it.name).second.lowercase() }
        }
        sorted.sortedByDescending { it.id in pinned }
    }

    val previewServer = remember(uiState.selectedServer, displayedServers) {
        val sel = uiState.selectedServer
        if (sel != null && displayedServers.any { it.id == sel.id }) sel else displayedServers.firstOrNull()
    }

    LaunchedEffect(showXrayJson, previewServer?.id, previewServer?.rawUri) {
        if (showXrayJson && previewServer != null) {
            jsonCopied = false
            xrayJsonPreview = onGetXrayJson(previewServer)
        } else {
            xrayJsonPreview = null
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (subsSectionExpanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "subsSectionChevron"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Animated Material 3 Expressive Wavy Progress bar at top while updating or pinging
            val isWorking = uiState.isRefreshing ||
                uiState.refreshingSubscriptionIds.isNotEmpty() ||
                uiState.pingingSubscriptionIds.isNotEmpty()
            item(key = "wavy_progress") {
                AnimatedVisibility(
                    visible = isWorking,
                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(180))
                ) {
                    ExpressiveWavyProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    )
                }
            }

            // Top Header: Ваши подписки (grouped M3E style matching photos 4 & 5)
            item(key = "subs_header") {
                val activeRefreshing = activeSub != null && activeSub.id in uiState.refreshingSubscriptionIds
                val headerShape = if (subsSectionExpanded) {
                    RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                } else {
                    RoundedCornerShape(22.dp)
                }
                Surface(
                    onClick = { subsSectionExpanded = !subsSectionExpanded },
                    shape = headerShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Icon(
                                    imageVector = if (!subsSectionExpanded && activeSub != null) Icons.Rounded.Storage else Icons.Rounded.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (!subsSectionExpanded && activeSub != null) activeSub.name else strings.yourSubscriptionsTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!subsSectionExpanded && activeSub != null) {
                                        val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                                        Text(
                                            text = String.format(
                                                Locale.getDefault(),
                                                strings.updatedAtFmt,
                                                timeFmt.format(Date(activeSub.lastUpdated))
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (!subsSectionExpanded && activeSub != null) {
                                    val count = uiState.servers.count { it.subscriptionId == activeSub.id }
                                    val summary = if (activeSub.usedTrafficBytes != null || activeSub.totalTrafficBytes != null) {
                                        val used = formatTrafficPrecise(activeSub.usedTrafficBytes ?: 0L)
                                        val tot = activeSub.totalTrafficBytes?.takeIf { it > 0L }?.let { formatTrafficPrecise(it) }
                                            ?: strings.unlimitedLabel
                                        "$used / $tot"
                                    } else {
                                        "$count ${strings.serversCountShort}"
                                    }
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (subsSectionExpanded) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .rotate(chevronRotation)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = !subsSectionExpanded && activeSub != null && !activeSub.isLocal,
                            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(120)),
                            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(100))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeSub != null) {
                                    AnimatedRefreshIconButton(
                                        isRefreshing = activeRefreshing,
                                        onClick = { onRefreshSubscription(activeSub.id) },
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .rotate(chevronRotation)
                                )
                            }
                        }
                    }
                }
            }

            // Animated Expand/Collapse of Subscriptions + Add Button / Inline File+QR Controls
            item(key = "subs_body") {
                AnimatedVisibility(
                    visible = subsSectionExpanded,
                    enter = expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn(tween(120)),
                    exit = shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeOut(tween(100))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        uiState.subscriptions.forEach { sub ->
                            val count = uiState.servers.count { it.subscriptionId == sub.id }
                            SubscriptionStackCard(
                                subscription = sub,
                                shape = RoundedCornerShape(6.dp),
                                serverCount = count,
                                isActive = sub.id == activeSub?.id,
                                isTunnelActive = uiState.vpnStatus != VpnStatus.DISCONNECTED,
                                isRefreshing = sub.id in uiState.refreshingSubscriptionIds,
                                isSettingsOpen = subSettingsOpenMap.getOrDefault(sub.id, false),
                                onSelect = { activeSubId = sub.id },
                                onRefresh = { onRefreshSubscription(sub.id) },
                                onTogglePin = { onTogglePinSubscription(sub.id) },
                                onToggleSettings = {
                                    val prev = subSettingsOpenMap.getOrDefault(sub.id, false)
                                    subSettingsOpenMap[sub.id] = !prev
                                },
                                onCopyUrl = {
                                    if (sub.url.isNotBlank()) {
                                        clipboardManager.setText(AnnotatedString(sub.url))
                                    }
                                },
                                onSaveSettings = { bg, openUpd, openPing, openConn, timeout ->
                                    subSettingsOpenMap[sub.id] = false
                                    onUpdateSubscriptionSettings(sub.id, bg, openUpd, openPing, openConn, timeout)
                                },
                                onDelete = { onDeleteSubscription(sub.id) }
                            )
                        }

                        // Single "Добавить подписку или конфиг" button -> smoothly animates into URL + File + QR
                        AnimatedContent(
                            targetState = showAddControls,
                            transitionSpec = {
                                (expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(120)))
                                    .togetherWith(
                                        shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(100))
                                    )
                            },
                            label = "addControlsAnim"
                        ) { expanded ->
                            if (!expanded) {
                                Surface(
                                    onClick = { showAddControls = true },
                                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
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
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Text(
                                            text = strings.addSubOrConfigBtn,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Normal,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            } else {
                                Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                                    // Row 1: Добавить по ссылке + Paste + Confirm / Close
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (linkDraft.isEmpty()) {
                                                    Text(
                                                        text = strings.addByLinkHint,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                BasicTextField(
                                                    value = linkDraft,
                                                    onValueChange = { linkDraft = it },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    ),
                                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }

                                            Spacer(Modifier.width(8.dp))

                                            Surface(
                                                onClick = {
                                                    val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                                                    if (clip.isNotEmpty()) {
                                                        linkDraft = ""
                                                        showAddControls = false
                                                        onImportFromClipboard(clip)
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ContentPaste,
                                                        contentDescription = strings.fromClipboardBtn,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }

                                            Spacer(Modifier.width(6.dp))

                                            if (linkDraft.isNotBlank()) {
                                                Surface(
                                                    onClick = {
                                                        val submitted = linkDraft.trim()
                                                        linkDraft = ""
                                                        showAddControls = false
                                                        onImportFromClipboard(submitted)
                                                    },
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = strings.addAction,
                                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.size(19.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(6.dp))
                                            }

                                            Surface(
                                                onClick = {
                                                    linkDraft = ""
                                                    showAddControls = false
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = strings.cancel,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Row 2: Импортировать конфиг + File + QR immediately visible
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 6.dp,
                                            topEnd = 6.dp,
                                            bottomStart = 22.dp,
                                            bottomEnd = 22.dp
                                        ),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = strings.importConfigLabel,
                                                style = MaterialTheme.typography.bodyLarge,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                onClick = {
                                                    showAddControls = false
                                                    onImportFromFile()
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.UploadFile,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                onClick = {
                                                    showAddControls = false
                                                    onScanQr()
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.QrCodeScanner,
                                                        contentDescription = strings.scanQrSubscription,
                                                        modifier = Modifier.size(20.dp)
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

            // Middle Centered Action Pill Bar: 🌐 (profile-web-page-url), 👤 (support-url), ⓘ (info), </> (Xray JSON), 🌐 Серверов: N + Sort pill
            if (activeSub != null) {
                item(key = "middle_pills") {
                    val isPingingSub = activeSub.id in uiState.pingingSubscriptionIds
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val webUrl = activeSub.profileWebPageUrl
                            Surface(
                                onClick = { webUrl?.let { onOpenUrl(it) } },
                                enabled = !webUrl.isNullOrBlank(),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.size(width = 44.dp, height = 38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = null,
                                        tint = if (!webUrl.isNullOrBlank()) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            val supportUrl = activeSub.supportUrl
                            Surface(
                                onClick = { supportUrl?.let { onOpenUrl(it) } },
                                enabled = !supportUrl.isNullOrBlank(),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.size(width = 44.dp, height = 38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonOutline,
                                        contentDescription = null,
                                        tint = if (!supportUrl.isNullOrBlank()) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            val hasAnnounce = !activeSub.description.isNullOrBlank()
                            Surface(
                                onClick = { if (hasAnnounce) showAnnounce = !showAnnounce },
                                enabled = hasAnnounce,
                                shape = CircleShape,
                                color = if (showAnnounce && hasAnnounce) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier.size(width = 44.dp, height = 38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = if (hasAnnounce) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            Surface(
                                onClick = { if (previewServer != null) showXrayJson = !showXrayJson },
                                enabled = previewServer != null,
                                shape = CircleShape,
                                color = if (showXrayJson && previewServer != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier.size(width = 44.dp, height = 38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Code,
                                        contentDescription = strings.xrayJsonBtn,
                                        tint = if (previewServer != null) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            // "Серверов: N" pill -> pings servers of active subscription
                            Surface(
                                onClick = { if (!isPingingSub && displayedServers.isNotEmpty()) onPingSubscription(activeSub.id) },
                                enabled = !isPingingSub && displayedServers.isNotEmpty(),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.height(38.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    if (isPingingSub) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Public,
                                            contentDescription = strings.pingSubBtn,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Text(
                                        text = String.format(
                                            Locale.getDefault(),
                                            strings.serversCountFmt,
                                            displayedServers.size
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Sort Pill ("по Конфигу" / "по Пингу" / "по Названию")
                        val sortLabel = when (sortMode) {
                            ServerSortMode.CONFIG -> strings.sortByConfig
                            ServerSortMode.PING -> strings.sortByPing
                            ServerSortMode.NAME -> strings.sortByName
                        }
                        Surface(
                            onClick = {
                                sortMode = when (sortMode) {
                                    ServerSortMode.CONFIG -> ServerSortMode.PING
                                    ServerSortMode.PING -> ServerSortMode.NAME
                                    ServerSortMode.NAME -> ServerSortMode.CONFIG
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = sortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        AnimatedVisibility(visible = showAnnounce && !activeSub.description.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TwemojiText(
                                    text = activeSub.description.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showXrayJson && !xrayJsonPreview.isNullOrBlank()) {
                            val jsonText = xrayJsonPreview.orEmpty()
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TwemojiText(
                                            text = previewServer?.name.orEmpty(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            onClick = {
                                                clipboardManager.setText(AnnotatedString(jsonText))
                                                jsonCopied = true
                                            },
                                            shape = CircleShape,
                                            color = if (jsonCopied) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (jsonCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                if (jsonCopied) {
                                                    Text(
                                                        text = strings.copiedLabel,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(210.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .verticalScroll(rememberScrollState())
                                            .horizontalScroll(rememberScrollState())
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = jsonText,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.subscriptions.isEmpty()) {
                item(key = "empty_hint") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.emptyServersHint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                displayedServers.forEachIndexed { index, server ->
                    val shape = when {
                        displayedServers.size == 1 -> RoundedCornerShape(22.dp)
                        index == 0 -> RoundedCornerShape(
                            topStart = 22.dp,
                            topEnd = 22.dp,
                            bottomStart = 6.dp,
                            bottomEnd = 6.dp
                        )
                        index == displayedServers.lastIndex -> RoundedCornerShape(
                            topStart = 6.dp,
                            topEnd = 6.dp,
                            bottomStart = 22.dp,
                            bottomEnd = 22.dp
                        )
                        else -> RoundedCornerShape(6.dp)
                    }
                    item(key = server.id) {
                        ExpressiveServerItem(
                            server = server,
                            shape = shape,
                            isSelected = server.id == uiState.selectedServer?.id,
                            isPinned = server.id in uiState.settings.pinnedServerIds,
                            isPinging = server.id in uiState.pingingServerIds,
                            isTunnelActive = uiState.vpnStatus != VpnStatus.DISCONNECTED,
                            onSelect = {
                                onSelectServer(server.id)
                                onPingServer(server)
                            },
                            onPing = { onPingServer(server) },
                            onTogglePin = { onTogglePinServer(server.id) },
                            onDelete = { onDeleteServer(server.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscriptionStackCard(
    subscription: Subscription,
    shape: RoundedCornerShape = RoundedCornerShape(6.dp),
    serverCount: Int,
    isActive: Boolean,
    isTunnelActive: Boolean,
    isRefreshing: Boolean,
    isSettingsOpen: Boolean,
    onSelect: () -> Unit,
    onRefresh: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleSettings: () -> Unit,
    onCopyUrl: () -> Unit = {},
    onSaveSettings: (
        backgroundUpdateEnabled: Boolean,
        autoUpdateOnOpen: Boolean,
        pingOnOpen: Boolean,
        connectOnOpen: Boolean,
        timeoutSec: Int
    ) -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var menuExpanded by remember { mutableStateOf(false) }

    val cardBg = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val titleColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val subColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val trafficLabel = remember(subscription.usedTrafficBytes, subscription.totalTrafficBytes, serverCount, strings) {
        if (subscription.usedTrafficBytes != null || subscription.totalTrafficBytes != null) {
            val used = formatTrafficPrecise(subscription.usedTrafficBytes ?: 0L)
            val total = subscription.totalTrafficBytes?.takeIf { it > 0L }?.let { formatTrafficPrecise(it) }
                ?: strings.unlimitedLabel
            "$used / $total"
        } else {
            "$serverCount ${strings.serversCountShort}"
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()) }
    val expireLabel = remember(subscription.expireTimestamp, strings) {
        val ts = subscription.expireTimestamp
        when {
            ts == null || ts <= 0L -> strings.lifetimeLabel
            else -> {
                val ms = if (ts < 10_000_000_000L) ts * 1000L else ts
                dateFormat.format(Date(ms))
            }
        }
    }

    val trafficFraction = remember(subscription.usedTrafficBytes, subscription.totalTrafficBytes) {
        val used = subscription.usedTrafficBytes ?: 0L
        val total = subscription.totalTrafficBytes ?: 0L
        if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 1f
    }

    val iconDepth by animateFloatAsState(
        targetValue = if (isActive) 0.055f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "subBadgeDepth"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (isActive) 20f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "subBadgeRotation"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isActive) 1.0f else 0.94f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "subBadgeScale"
    )
    val iconContinuousSpin = if (isActive && isTunnelActive) {
        rememberInfiniteTransition(label = "subSpin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 24000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "subSpinAngle"
        ).value
    } else 0f
    val iconShape = remember(iconDepth) {
        if (iconDepth > 0.002f) ScallopedCookieShape(9, iconDepth) else CircleShape
    }

    Surface(
        shape = shape,
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onSelect,
                onLongClick = { menuExpanded = true }
            )
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        )
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = if (isActive) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (subscription.isPinned) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    tint = titleColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            TwemojiText(
                                text = subscription.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = String.format(
                                Locale.getDefault(),
                                strings.updatedAtFmt,
                                timeFormat.format(Date(subscription.lastUpdated))
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = subColor,
                            maxLines = 1
                        )
                    }
                    val hasFiniteTraffic = (subscription.totalTrafficBytes ?: 0L) > 0L
                    if (isActive && !subscription.isLocal && hasFiniteTraffic) {
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(titleColor.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(trafficFraction)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(titleColor.copy(alpha = 0.85f))
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    } else {
                        Spacer(Modifier.height(2.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = trafficLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!subscription.isLocal) {
                            Text(
                                text = expireLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = subColor,
                                maxLines = 1
                            )
                        }
                    }
                }

                ExpressiveActionsMenu(menuExpanded, { menuExpanded = false }) {
                    if (!subscription.isLocal) {
                        ExpressiveMenuAction(strings.refreshBtn, Icons.Rounded.Refresh) {
                            menuExpanded = false
                            onRefresh()
                        }
                    }
                    ExpressiveMenuAction(if (subscription.isPinned) strings.unpinAction else strings.pinAction, Icons.Rounded.PushPin) {
                        menuExpanded = false
                        onTogglePin()
                    }
                    ExpressiveMenuAction(strings.subSettingsAction, Icons.Rounded.Tune) {
                        menuExpanded = false
                        onToggleSettings()
                    }
                    if (subscription.url.isNotBlank()) {
                        ExpressiveMenuAction(if (uiStateLanguageRu(strings)) "Скопировать URL" else "Copy URL", Icons.Rounded.ContentCopy) {
                            menuExpanded = false
                            onCopyUrl()
                        }
                    }
                    ExpressiveMenuAction(strings.deleteAction, Icons.Rounded.DeleteOutline, destructive = true) {
                        menuExpanded = false
                        onDelete()
                    }
                }
            }

            AnimatedVisibility(visible = isSettingsOpen) {
                InlineSubscriptionSettingsPanel(
                    subscription = subscription,
                    onSave = onSaveSettings
                )
            }
        }
    }
}

@Composable
private fun InlineSubscriptionSettingsPanel(
    subscription: Subscription,
    onSave: (
        backgroundUpdateEnabled: Boolean,
        autoUpdateOnOpen: Boolean,
        pingOnOpen: Boolean,
        connectOnOpen: Boolean,
        timeoutSec: Int
    ) -> Unit
) {
    val strings = LocalStrings.current
    var bgUpdate by remember(subscription.id) { mutableStateOf(subscription.backgroundUpdateEnabled) }
    var updateOnOpen by remember(subscription.id) { mutableStateOf(subscription.autoUpdateOnOpen) }
    var pingOnOpen by remember(subscription.id) { mutableStateOf(subscription.pingOnOpen) }
    var connectOnOpen by remember(subscription.id) { mutableStateOf(subscription.connectOnOpen) }
    var timeoutSec by remember(subscription.id) {
        mutableIntStateOf(subscription.timeoutSec.coerceIn(5, 20))
    }

    val intervalLabel = remember(subscription.updateIntervalHours, strings) {
        val hours = subscription.updateIntervalHours
        if (hours != null) {
            String.format(Locale.getDefault(), strings.subIntervalFromLinkFmt, hours)
        } else {
            String.format(Locale.getDefault(), strings.subIntervalDefaultFmt, 6)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalDivider()

        if (!subscription.isLocal) {
            SubSettingSwitchRow(
                title = strings.backgroundAutoUpdate,
                subtitle = intervalLabel,
                checked = bgUpdate,
                onCheckedChange = { bgUpdate = it }
            )
            SubSettingSwitchRow(
                title = strings.updateOnOpenLabel,
                subtitle = null,
                checked = updateOnOpen,
                onCheckedChange = { updateOnOpen = it }
            )
        }
        SubSettingSwitchRow(
            title = strings.pingOnOpenLabel,
            subtitle = null,
            checked = pingOnOpen,
            onCheckedChange = { pingOnOpen = it }
        )
        SubSettingSwitchRow(
            title = strings.connectOnOpenLabel,
            subtitle = null,
            checked = connectOnOpen,
            onCheckedChange = { connectOnOpen = it }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.subTimeoutLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "$timeoutSec ${strings.secUnit}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = timeoutSec.toFloat(),
            onValueChange = { timeoutSec = it.roundToInt().coerceIn(5, 20) },
            valueRange = 5f..20f,
            steps = 14
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "5 ${strings.secUnit}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "20 ${strings.secUnit}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        FilledTonalButton(
            onClick = { onSave(bgUpdate, updateOnOpen, pingOnOpen, connectOnOpen, timeoutSec) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(strings.done, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SubSettingSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExpressiveServerItem(
    server: ServerConfig,
    shape: RoundedCornerShape,
    isSelected: Boolean,
    isPinned: Boolean = false,
    isPinging: Boolean,
    isTunnelActive: Boolean,
    onSelect: () -> Unit,
    onPing: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDelete: () -> Unit = {},
    modifier: Modifier = Modifier,
    showActions: Boolean = true
) {
    val strings = LocalStrings.current
    var serverMenuExpanded by remember { mutableStateOf(false) }
    val (flagCode, cleanName) = remember(server.name) { extractLeadingTwemoji(server.name) }

    val cardColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(220),
        label = "serverCardBg"
    )

    val badgeDepth by animateFloatAsState(
        targetValue = if (isSelected) 0.055f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "serverBadgeDepth"
    )
    val badgeRotation by animateFloatAsState(
        targetValue = if (isSelected) 20f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "serverBadgeRotation"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (isSelected) 1.0f else 0.94f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "serverBadgeScale"
    )
    val badgeBorderWidth by animateDpAsState(
        targetValue = if (isSelected) 1.8.dp else 0.dp,
        animationSpec = tween(200),
        label = "serverBadgeBorder"
    )
    val badgeContinuousSpin = if (isSelected && isTunnelActive) {
        rememberInfiniteTransition(label = "serverSpin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 24000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "serverSpinAngle"
        ).value
    } else 0f
    val badgeShape = remember(badgeDepth) {
        if (badgeDepth > 0.002f) ScallopedCookieShape(9, badgeDepth) else CircleShape
    }
    val badgeBg = MaterialTheme.colorScheme.surfaceContainerHigh

    val pingTextColor = if (server.pingMs != null && server.pingMs >= 0L) {
        if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
    } else {
        if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = shape,
            color = cardColor,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(
                    onClick = onSelect,
                    onLongClick = if (showActions) ({ serverMenuExpanded = true }) else null
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(badgeScale)
                            .graphicsLayer { rotationZ = badgeRotation + badgeContinuousSpin }
                            .clip(badgeShape)
                            .background(badgeBg)
                    )
                    TwemojiIcon(
                        code = flagCode,
                        size = 24.dp,
                        fallback = {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    )
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        TwemojiText(
                            text = cleanName,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 16.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onPing)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            val noPingLabel = if (uiStateLanguageRu(strings)) "нет пинга" else "no ping"
                            if (isPinging) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp
                                )
                            } else if (server.pingMs != null && server.pingMs >= 0L) {
                                Text(
                                    text = "· ${server.pingMs} ${strings.pingMsSuffix}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = pingTextColor
                                )
                            } else {
                                Text(
                                    text = "· $noPingLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = pingTextColor
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    Text(
                        text = if (server.isBalancer) {
                            server.displayDescription
                        } else {
                            "${server.protocol.lowercase()} • ${server.address}:${server.port}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        ExpressiveActionsMenu(serverMenuExpanded, { serverMenuExpanded = false }) {
            ExpressiveMenuAction(strings.pingLabel, Icons.Rounded.NetworkCheck) {
                serverMenuExpanded = false
                onPing()
            }
            ExpressiveMenuAction(if (isPinned) strings.unpinAction else strings.pinAction, Icons.Rounded.PushPin) {
                serverMenuExpanded = false
                onTogglePin()
            }
            ExpressiveMenuAction(strings.deleteAction, Icons.Rounded.DeleteOutline, destructive = true) {
                serverMenuExpanded = false
                onDelete()
            }
        }
    }
}

@Composable
private fun ExpressiveActionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.widthIn(min = 200.dp, max = 280.dp).padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

@Composable
private fun ExpressiveMenuAction(
    label: String,
    icon: ImageVector,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "menuActionScale"
    )
    Surface(
        modifier = Modifier.fillMaxWidth().scale(scale),
        onClick = onClick,
        interactionSource = interaction,
        shape = CircleShape,
        color = if (destructive) colors.errorContainer else colors.surfaceContainerHighest,
        contentColor = if (destructive) colors.onErrorContainer else colors.onSurface
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (destructive) colors.error else colors.secondaryContainer,
                contentColor = if (destructive) colors.onError else colors.onSecondaryContainer
            ) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
        }
    }
}

private fun uiStateLanguageRu(strings: com.veyro.vpn.ui.i18n.VeyroStrings): Boolean =
    strings.pingLabel.equals("Пинг", ignoreCase = true) || strings.navHome == "Главная"

private fun formatTrafficPrecise(bytes: Long): String {
    val gib = bytes / (1024.0 * 1024.0 * 1024.0)
    val mib = bytes / (1024.0 * 1024.0)
    return when {
        gib >= 100.0 -> String.format(Locale.getDefault(), "%.1f GiB", gib)
        gib >= 1.0 -> String.format(Locale.getDefault(), "%.1f GiB", gib)
        else -> String.format(Locale.getDefault(), "%.0f MiB", mib.coerceAtLeast(0.0))
    }
}

@Composable
private fun AnimatedRefreshIconButton(
    isRefreshing: Boolean,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    size: androidx.compose.ui.unit.Dp = 38.dp
) {
    val rotation = if (isRefreshing) {
        val infiniteTransition = rememberInfiniteTransition(label = "refreshSpin")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "refreshAngle"
        ).value
    } else {
        0f
    }

    Surface(
        onClick = onClick,
        enabled = !isRefreshing,
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(size * 0.52f)
                    .rotate(rotation)
            )
        }
    }
}

@Composable
private fun ExpressiveWavyProgressIndicator(
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wavyProgress")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val waveColor = MaterialTheme.colorScheme.primary

    Canvas(
        modifier = modifier
            .height(18.dp)
            .padding(horizontal = 4.dp)
    ) {
        val midY = size.height / 2f
        val strokePx = 3.5.dp.toPx()

        // Full-width subtle background track
        drawLine(
            color = trackColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )

        // Smooth full-width traveling wave
        val path = Path()
        val amplitude = 3.5.dp.toPx()
        val wavelength = 32.dp.toPx()
        val steps = 120
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = size.width * t
            val envelope = kotlin.math.sin(t * PI).toFloat()
            val y = midY + amplitude * envelope * sin((x / wavelength) * (2.0 * PI).toFloat() - phase)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = waveColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}
