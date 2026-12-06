package com.veyro.vpn.ui.screens

import android.Manifest
import android.net.ConnectivityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.util.DomainGroup
import com.veyro.vpn.util.DomainProbe
import com.veyro.vpn.util.RestrictionVerdict
import com.veyro.vpn.util.RestrictionLocation
import com.veyro.vpn.util.activeDataCarrier
import com.veyro.vpn.util.hasPreciseLocation
import com.veyro.vpn.util.lookupRestrictionLocation
import com.veyro.vpn.util.isDirectMobile
import com.veyro.vpn.util.restrictionVerdict
import com.veyro.vpn.util.runRestrictionProbes
import com.veyro.vpn.vpn.VpnStateHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

@Composable
internal fun NetworkRestrictionsContent(russian: Boolean) {
    val context = LocalContext.current
    val connectivity = remember(context) {
        requireNotNull(context.getSystemService(ConnectivityManager::class.java))
    }
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var reports by remember { mutableStateOf<Map<String, DomainProbe>>(emptyMap()) }
    var verdict by remember { mutableStateOf<RestrictionVerdict?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    fun localized(ru: String, en: String) = if (russian) ru else en
    var carrier by remember { mutableStateOf<String?>(null) }
    var location by remember { mutableStateOf<RestrictionLocation?>(null) }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    val ru = DomainGroup.RU.defaults
    val foreign = DomainGroup.FOREIGN.defaults

    fun startCheck() {
        message = null
        verdict = null
        reports = emptyMap()
        carrier = null
        location = null
        val network = connectivity.activeNetwork
        if (network == null || !connectivity.isDirectMobile(network) ||
            VpnStateHolder.status.value != VpnStatus.DISCONNECTED) {
            message = localized("Выключите Wi‑Fi и VPN и включите мобильные данные.",
                "Turn off Wi-Fi and VPN and enable mobile data.")
            return
        }
        running = true
        carrier = activeDataCarrier(context)
        scope.launch {
            val locationRequest = async { lookupRestrictionLocation(context) }
            try {
                val result = runRestrictionProbes(connectivity, network, ru + foreign)
                if (connectivity.isDirectMobile(network) && VpnStateHolder.status.value == VpnStatus.DISCONNECTED) {
                    reports = result
                    verdict = restrictionVerdict(ru.map(result::getValue), foreign.map(result::getValue))
                    location = locationRequest.await()
                } else {
                    message = localized("Сеть изменилась. Повторите проверку.", "The network changed. Run the check again.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = localized("Не удалось выполнить проверку.", "The check could not run.")
            } finally {
                locationRequest.cancel()
                running = false
            }
        }
    }

    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        startCheck()
    }

    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Surface(color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val summary = when {
                    running && verdict == null -> localized("Идёт проверка…", "Checking…")
                    message != null -> message.orEmpty()
                    else -> when (verdict) {
                        RestrictionVerdict.POSSIBLE_ALLOWLIST -> localized("Вероятно, действуют белые списки", "An allowlist may be active")
                        RestrictionVerdict.NO_REACHABILITY -> localized("Возможно, нет интернета", "Internet may be unavailable")
                        RestrictionVerdict.FOREIGN_REACHABLE -> localized("Зарубежные домены доступны", "Foreign domains are reachable")
                        RestrictionVerdict.INCONCLUSIVE -> localized("Недостаточно данных", "Inconclusive")
                        null -> localized("Проверка ещё не запускалась", "Check has not run yet")
                    }
                }
                val resultIcon = when {
                    message != null -> Icons.Rounded.Warning
                    verdict == RestrictionVerdict.FOREIGN_REACHABLE -> Icons.Rounded.Check
                    verdict == RestrictionVerdict.NO_REACHABILITY -> Icons.Rounded.Close
                    verdict == RestrictionVerdict.POSSIBLE_ALLOWLIST -> Icons.Rounded.Warning
                    else -> Icons.Rounded.Info
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(colors.secondaryContainer).padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(resultIcon, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.onSecondaryContainer)
                    Column {
                        Text(summary, style = MaterialTheme.typography.titleSmall, color = colors.onSecondaryContainer)
                        if (verdict != null) {
                            val ruCount = ru.count { reports[it]?.reachable == true }
                            val foreignCount = foreign.count { reports[it]?.reachable == true }
                            Text(
                                localized("Россия $ruCount/${ru.size} · Зарубежные $foreignCount/${foreign.size}",
                                    "Russia $ruCount/${ru.size} · Foreign $foreignCount/${foreign.size}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSecondaryContainer
                            )
                            val unknown = localized("не определён", "unknown")
                            Text(
                                "SIM · ${carrier ?: unknown}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSecondaryContainer
                            )
                            Text(
                                if (location == null && running) localized("Определяем регион по GPS…", "Looking up GPS region…")
                                else localized(
                                    "Регион · ${location?.region ?: unknown}  •  Округ · ${location?.district ?: unknown}",
                                    "Region · ${location?.region ?: unknown}  •  District · ${location?.district ?: unknown}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSecondaryContainer
                            )
                            location?.coordinates?.let { coordinates ->
                                Text("GPS · $coordinates", style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSecondaryContainer)
                            }
                            location?.nearestTown?.let { town ->
                                val distance = location?.distanceKm ?: 0
                                Text(
                                    localized("Рядом · $town ($distance км)", "Nearby · $town ($distance km)"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
                if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        localized("Мобильная сеть без VPN. Регион по GPS офлайн.",
                            "Mobile data without VPN. Offline region lookup from GPS."),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    Button(
                        enabled = !running,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        onClick = {
                            val network = connectivity.activeNetwork
                            if (!permissionRequested && network != null && connectivity.isDirectMobile(network) &&
                                VpnStateHolder.status.value == VpnStatus.DISCONNECTED && !hasPreciseLocation(context)) {
                                permissionRequested = true
                                requestLocation.launch(arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                ))
                            } else {
                                startCheck()
                            }
                        }
                    ) { Text(localized("Проверить", "Check")) }
                }
            }
        }
        DomainGroup.entries.forEach { group ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (group == DomainGroup.RU) localized("Российские домены", "Russian domains")
                            else localized("Зарубежные домены", "Foreign domains"),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    group.defaults.forEach { host ->
                        val report = reports[host]
                        Surface(shape = RoundedCornerShape(6.dp), color = colors.surfaceContainerLow) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(36.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Language, null, Modifier.size(19.dp), tint = colors.primary)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(host, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (report != null) {
                                        if (report.dnsFailed) {
                                            Text(localized("Ошибка DNS", "DNS failed"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                        } else {
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                ProbeIndicator("TCP", report.tcp, russian)
                                                ProbeIndicator("ICMP", report.icmp, russian)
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
private fun ProbeIndicator(protocol: String, latency: Long?, russian: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tint = if (latency != null) colors.primary else colors.onSurfaceVariant
    val reading = if (latency == null) {
        if (russian) "нет пинга" else "no ping"
    } else {
        "$latency ${if (russian) "мс" else "ms"}"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(if (latency != null) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(12.dp), tint = tint)
        Text("$protocol $reading", style = MaterialTheme.typography.bodySmall, color = tint)
    }
}
