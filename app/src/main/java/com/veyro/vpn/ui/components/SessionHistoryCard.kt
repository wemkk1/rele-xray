package com.veyro.vpn.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.domain.model.VpnSession
import com.veyro.vpn.util.TrafficFormatter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SessionHistoryCard() {
    val context = LocalContext.current
    val prefs = (context.applicationContext as VeyroApplication).preferencesManager
    val sessions by prefs.sessions.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("История сессий", style = MaterialTheme.typography.titleMedium)
                if (sessions.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text("Очистить") }
            }
            if (sessions.isEmpty()) Text("Здесь появятся новые подключения. История хранится только на этом устройстве.",
                style = MaterialTheme.typography.bodyMedium)
            sessions.take(if (expanded) 100 else 5).forEach { session ->
                SessionRow(session)
            }
            if (sessions.size > 5) TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Свернуть" else "Все сессии · ${sessions.size}")
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Очистить историю?") },
        text = { Text("Записи сессий будут удалены с этого устройства.") },
        confirmButton = { TextButton(onClick = { confirm = false; scope.launch { prefs.clearSessions() } }) { Text("Очистить") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } }
    )
}

@Composable
private fun SessionRow(session: VpnSession) {
    val date = remember(session.startedAtMs) {
        SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(session.startedAtMs))
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TwemojiText(text = session.serverName, style = MaterialTheme.typography.titleSmall)
        Text("$date · ${TrafficFormatter.formatDuration(session.durationSeconds * 1000)}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(if (session.tunEnabled) "↓ ${TrafficFormatter.formatBytes(session.downloadBytes)}   ↑ ${TrafficFormatter.formatBytes(session.uploadBytes)}"
            else "Локальный прокси",
            style = MaterialTheme.typography.bodySmall)
        if (!session.finished) Text("Последнее сохранённое состояние", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary)
        HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}
