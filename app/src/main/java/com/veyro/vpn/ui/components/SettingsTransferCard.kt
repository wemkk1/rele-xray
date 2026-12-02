package com.veyro.vpn.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.data.local.SettingsTransfer
import com.veyro.vpn.util.readImportText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsTransferCard() {
    val context = LocalContext.current
    val prefs = (context.applicationContext as VeyroApplication).preferencesManager
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            message = try {
                withContext(Dispatchers.IO) {
                    val raw = prefs.exportSettings()
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(raw.toByteArray(Charsets.UTF_8)) }
                }
                "Настройки сохранены. Передай файл на другое устройство и выбери «Принять»."
            } catch (_: Exception) { "Не удалось сохранить файл" }
            busy = false
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                pending = withContext(Dispatchers.IO) {
                    val raw = checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readImportText(32768) }
                    SettingsTransfer.validate(raw)
                    raw
                }
            } catch (_: Exception) { message = "Файл настроек повреждён или имеет неподдерживаемый формат" }
            busy = false
        }
    }
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Перенос настроек", style = MaterialTheme.typography.titleMedium)
            Text("1. Сохрани файл на этом устройстве.\n2. Передай его на другой телефон.\n3. Открой здесь и подтверди импорт.",
                style = MaterialTheme.typography.bodyMedium)
            Text("Оформление, язык, DNS, режим VPN, пинг и маршрутизация.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(enabled = !busy, onClick = { export.launch("veyro-settings.json") }) { Text("Сохранить") }
                FilledTonalButton(enabled = !busy, onClick = { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Принять") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    pending?.let { raw ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Применить настройки?") },
            text = { Text("Будут заменены настройки из файла (${SettingsTransfer.validate(raw).size}). Изменения подключения вступят в силу при следующем подключении.") },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        busy = true
                        message = try {
                            prefs.importSettings(raw)
                            "Настройки применены"
                        } catch (_: Exception) { "Не удалось применить настройки" }
                        busy = false
                    }
                }) { Text("Применить") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Отмена") } }
        )
    }
}
