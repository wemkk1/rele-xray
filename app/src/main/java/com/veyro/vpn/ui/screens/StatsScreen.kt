package com.veyro.vpn.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veyro.vpn.domain.model.DailyUsageStat
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.ui.MainUiState
import com.veyro.vpn.ui.components.ScallopedCookieShape
import com.veyro.vpn.ui.components.TwemojiText
import com.veyro.vpn.ui.i18n.LocalStrings
import com.veyro.vpn.util.TrafficFormatter
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private enum class ChartMetric {
    TRAFFIC,
    TIME,
    TOGGLES
}

private data class DayChartSlot(
    val dateKey: String,
    val shortWeekday: String,
    val displayDate: String,
    val totalBytes: Long,
    val activeSeconds: Long,
    val connectCount: Int
)

@Composable
fun StatsScreen(
    uiState: MainUiState,
    onResetTraffic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var confirmReset by remember { mutableStateOf(false) }
    var selectedMetric by remember { mutableStateOf(ChartMetric.TRAFFIC) }
    var selectedBarIndex by remember { mutableIntStateOf(6) }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(uiState.vpnStatus, uiState.trafficStats.connectedSinceMs) {
        while (uiState.vpnStatus == VpnStatus.CONNECTED && uiState.trafficStats.connectedSinceMs > 0L) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val rx = uiState.trafficStats.totalDownloadBytes.coerceAtLeast(0L)
    val tx = uiState.trafficStats.totalUploadBytes.coerceAtLeast(0L)
    val total = (rx + tx).coerceAtLeast(1L)
    val rxFraction by animateFloatAsState(
        targetValue = if (rx + tx == 0L) 0.5f else (rx.toFloat() / total.toFloat()).coerceIn(0.05f, 0.95f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "statsRxFraction"
    )

    val analytics = uiState.usageAnalytics
    val chartDays = remember(analytics.dailyHistory, strings.weekdayShortNames) {
        buildLast7DaySlots(analytics.dailyHistory, strings.weekdayShortNames)
    }
    val weekdayTotals = remember(analytics.dailyHistory) {
        computeWeekdayScores(analytics.dailyHistory)
    }
    val peakWeekdayIndex = remember(weekdayTotals) {
        val maxScore = weekdayTotals.maxOrNull() ?: 0L
        if (maxScore > 0L) weekdayTotals.indexOf(maxScore) else -1
    }

    val sessionIconDepth by animateFloatAsState(
        targetValue = if (uiState.vpnStatus == VpnStatus.CONNECTED) 0.055f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "statsSessionBadge"
    )
    val sessionBadgeShape = remember(sessionIconDepth) {
        if (sessionIconDepth > 0.002f) ScallopedCookieShape(9, sessionIconDepth) else CircleShape
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = strings.trafficTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
        )

        // 1. Live Session Hero Card
        Surface(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(sessionBadgeShape)
                                .background(
                                    if (uiState.vpnStatus == VpnStatus.CONNECTED) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (uiState.vpnStatus == VpnStatus.CONNECTED) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = strings.sessionLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = when (uiState.vpnStatus) {
                                    VpnStatus.CONNECTED -> {
                                        val elapsed = (nowMs - uiState.trafficStats.connectedSinceMs).coerceAtLeast(0L)
                                        TrafficFormatter.formatDuration(elapsed)
                                    }
                                    VpnStatus.CONNECTING -> strings.connecting
                                    VpnStatus.DISCONNECTED -> strings.disconnected
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    uiState.selectedServer?.let { srv ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            TwemojiText(
                                text = srv.name,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.vpnStatus == VpnStatus.CONNECTED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniSpeedBox(
                            icon = Icons.Rounded.ArrowDownward,
                            label = strings.download,
                            value = TrafficFormatter.formatSpeed(uiState.trafficStats.downloadSpeedBytesPerSec),
                            modifier = Modifier.weight(1f)
                        )
                        MiniSpeedBox(
                            icon = Icons.Rounded.ArrowUpward,
                            label = strings.upload,
                            value = TrafficFormatter.formatSpeed(uiState.trafficStats.uploadSpeedBytesPerSec),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Connect / Disconnect / Total Time Counter Row
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CounterStatTile(
                    icon = Icons.Rounded.PowerSettingsNew,
                    label = strings.connectsCountLabel,
                    value = analytics.totalConnectCount.toString(),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                CounterStatTile(
                    icon = Icons.Rounded.PowerOff,
                    label = strings.disconnectsCountLabel,
                    value = analytics.totalDisconnectCount.toString(),
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                CounterStatTile(
                    icon = Icons.Rounded.Timer,
                    label = strings.totalTimeLabel,
                    value = formatCompactDuration(analytics.totalActiveSeconds),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. 7-Day Usage Bar Chart Card
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.usageChartTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val activeSlot = chartDays.getOrNull(selectedBarIndex.coerceIn(0, chartDays.lastIndex))
                    if (activeSlot != null) {
                        val valueLabel = when (selectedMetric) {
                            ChartMetric.TRAFFIC -> TrafficFormatter.formatBytes(activeSlot.totalBytes)
                            ChartMetric.TIME -> formatCompactDuration(activeSlot.activeSeconds)
                            ChartMetric.TOGGLES -> "${activeSlot.connectCount}"
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${activeSlot.displayDate} · $valueLabel",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Metric Selector Pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val metrics = listOf(
                        ChartMetric.TRAFFIC to strings.trafficMetricTab,
                        ChartMetric.TIME to strings.timeMetricTab,
                        ChartMetric.TOGGLES to strings.togglesMetricTab
                    )
                    metrics.forEach { (metric, label) ->
                        val selected = selectedMetric == metric
                        Surface(
                            onClick = { selectedMetric = metric },
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                val values = chartDays.map { slot ->
                    when (selectedMetric) {
                        ChartMetric.TRAFFIC -> slot.totalBytes.toFloat()
                        ChartMetric.TIME -> slot.activeSeconds.toFloat()
                        ChartMetric.TOGGLES -> slot.connectCount.toFloat()
                    }
                }
                val maxVal = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
                val peakChartIdx = values.indices.maxByOrNull { values[it] } ?: -1

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    chartDays.forEachIndexed { idx, slot ->
                        val rawVal = values[idx]
                        val targetFraction = if (rawVal <= 0f) 0.08f else (rawVal / maxVal).coerceIn(0.14f, 1f)
                        val animatedFraction by animateFloatAsState(
                            targetValue = targetFraction,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                            label = "chartBar_$idx"
                        )
                        val isSelected = idx == selectedBarIndex
                        val isPeak = rawVal > 0f && idx == peakChartIdx
                        val barColor by animateColorAsState(
                            targetValue = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isPeak -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                rawVal > 0f -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            animationSpec = tween(220),
                            label = "barColor_$idx"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedBarIndex = idx },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .weight(1f)
                                    .width(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(animatedFraction)
                                        .clip(CircleShape)
                                        .background(barColor)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = slot.shortWeekday,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected || isPeak) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 4. Most Active Days of Week Card
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.mostActiveDaysTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (peakWeekdayIndex >= 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = if (peakWeekdayIndex >= 0) {
                                "${strings.peakDayLabel}: ${strings.weekdayShortNames.getOrElse(peakWeekdayIndex) { "" }}"
                            } else {
                                strings.noActivityYet
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (peakWeekdayIndex >= 0) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                val maxWeekday = (weekdayTotals.maxOrNull() ?: 0L).coerceAtLeast(1L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    strings.weekdayShortNames.forEachIndexed { dayIdx, label ->
                        val score = weekdayTotals.getOrElse(dayIdx) { 0L }
                        val ratio = if (score <= 0L) 0f else (score.toFloat() / maxWeekday.toFloat()).coerceIn(0.22f, 1f)
                        val isPeak = dayIdx == peakWeekdayIndex
                        val pillShape = remember(isPeak) {
                            if (isPeak) ScallopedCookieShape(9, 0.055f) else CircleShape
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(pillShape)
                                    .background(
                                        when {
                                            isPeak -> MaterialTheme.colorScheme.primary
                                            ratio > 0f -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f + 0.55f * ratio)
                                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    )
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isPeak -> MaterialTheme.colorScheme.onPrimary
                                        ratio > 0f -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Totals + Ratio Bar Card
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MiniSpeedBox(
                        icon = Icons.Rounded.ArrowDownward,
                        label = strings.downloaded,
                        value = TrafficFormatter.formatBytes(rx),
                        modifier = Modifier.weight(1f)
                    )
                    MiniSpeedBox(
                        icon = Icons.Rounded.ArrowUpward,
                        label = strings.uploaded,
                        value = TrafficFormatter.formatBytes(tx),
                        modifier = Modifier.weight(1f)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(rxFraction)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(1f)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.total,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = TrafficFormatter.formatBytes(uiState.trafficStats.totalTrafficBytes),
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        com.veyro.vpn.ui.components.SessionHistoryCard()
        Spacer(Modifier.height(12.dp))

        // 6. Inline Reset Card
        Surface(
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 26.dp, bottomEnd = 26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                if (!confirmReset) {
                    FilledTonalButton(
                        onClick = { confirmReset = true },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.reset, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { confirmReset = false },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text(strings.cancel)
                        }
                        FilledTonalButton(
                            onClick = {
                                confirmReset = false
                                onResetTraffic()
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text(strings.confirmResetLabel, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CounterStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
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
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniSpeedBox(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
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

private fun formatCompactDuration(totalSeconds: Long): String {
    val sec = totalSeconds.coerceAtLeast(0L)
    val hours = sec / 3600L
    val mins = (sec % 3600L) / 60L
    return when {
        hours > 0 -> "${hours}ч ${mins}м"
        mins > 0 -> "${mins}м"
        else -> "${sec}с"
    }
}

private fun buildLast7DaySlots(
    history: List<DailyUsageStat>,
    weekdayShortNames: List<String>
): List<DayChartSlot> {
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dispFmt = SimpleDateFormat("dd.MM", Locale.getDefault())
    val byDate = history.associateBy { it.dateKey }
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -6)

    val result = ArrayList<DayChartSlot>(7)
    repeat(7) {
        val dateKey = keyFmt.format(cal.time)
        val displayDate = dispFmt.format(cal.time)
        val mon0Idx = mondayBasedWeekdayIndex(cal.get(Calendar.DAY_OF_WEEK))
        val stat = byDate[dateKey]
        result.add(
            DayChartSlot(
                dateKey = dateKey,
                shortWeekday = weekdayShortNames.getOrElse(mon0Idx) { "" },
                displayDate = displayDate,
                totalBytes = stat?.totalBytes ?: 0L,
                activeSeconds = stat?.activeSeconds ?: 0L,
                connectCount = stat?.connectCount ?: 0
            )
        )
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return result
}

private fun computeWeekdayScores(history: List<DailyUsageStat>): List<Long> {
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val totals = LongArray(7)
    val cal = Calendar.getInstance()
    for (entry in history) {
        val parsed = runCatching { keyFmt.parse(entry.dateKey) }.getOrNull() ?: continue
        cal.time = parsed
        val idx = mondayBasedWeekdayIndex(cal.get(Calendar.DAY_OF_WEEK))
        // Score combines time in VPN (seconds), connects, and traffic MB so any activity ranks cleanly
        val mb = entry.totalBytes / (1024L * 1024L)
        totals[idx] += entry.activeSeconds + (entry.connectCount * 60L) + mb
    }
    return totals.toList()
}

private fun mondayBasedWeekdayIndex(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
    Calendar.MONDAY -> 0
    Calendar.TUESDAY -> 1
    Calendar.WEDNESDAY -> 2
    Calendar.THURSDAY -> 3
    Calendar.FRIDAY -> 4
    Calendar.SATURDAY -> 5
    else -> 6
}
