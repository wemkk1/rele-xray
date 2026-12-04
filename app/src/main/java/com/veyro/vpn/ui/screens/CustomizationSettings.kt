package com.veyro.vpn.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.veyro.vpn.MainActivity
import com.veyro.vpn.R

internal enum class HomeOption(val ru: String, val en: String, val default: Boolean = true) {
    SERVER("Карточка сервера", "Server card"),
    SERVER_FIRST("Сервер над статусом", "Server above connection status", false),
    IP("Внешний IP", "External IP"),
    PING("Пинг соединения", "Connection ping"),
    TIME("Время подключения", "Connection duration")
}

@Composable
internal fun rememberHomeOptions(): Map<HomeOption, Boolean> {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    fun snapshot() = HomeOption.entries.associateWith { prefs.getBoolean(it.name, it.default) }
    var options by remember(prefs) { mutableStateOf(snapshot()) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            options = snapshot()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        options = snapshot()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return options
}

private enum class LauncherIcon(val alias: String, val icon: Int, val background: Long, val ru: String, val en: String) {
    DEFAULT("Default", R.drawable.ic_launcher_foreground, 0xFF3B2885, "Фиолетовая Rele", "Purple Rele"),
    BLACK("Black", R.drawable.ic_launcher_foreground, 0xFF0A0A0A, "Rele на чёрном", "Rele on black"),
    MONO("Mono", R.drawable.ic_launcher_rele_r, 0xFF0A0A0A, "R на чёрном", "R on black"),
    MINT("Mint", R.drawable.ic_launcher_rele_r, 0xFF126758, "Изумрудная R", "Emerald R"),
    EMBER("Ember", R.drawable.ic_launcher_foreground, 0xFF913411, "Медная Rele", "Copper Rele");

    fun component(context: Context) =
        ComponentName(context, MainActivity::class.java.packageName + ".launcher." + alias)
}

private fun selectIcon(context: Context, selected: LauncherIcon) {
    val manager = context.packageManager
    val changes = (listOf(selected) + LauncherIcon.entries.filter { it != selected }).map {
        it.component(context) to if (it == selected) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }
    val flags = PackageManager.DONT_KILL_APP
    if (Build.VERSION.SDK_INT >= 33) {
        manager.setComponentEnabledSettings(changes.map { (component, state) ->
            PackageManager.ComponentEnabledSetting(component, state, flags)
        })
    } else {
        changes.forEach { (component, state) -> manager.setComponentEnabledSetting(component, state, flags) }
    }
}

@Composable
internal fun CustomizationSettings(russian: Boolean) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    val options = rememberHomeOptions()
    var selected by remember(context) {
        mutableStateOf(LauncherIcon.entries.firstOrNull {
            context.packageManager.getComponentEnabledSetting(it.component(context)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: LauncherIcon.DEFAULT)
    }
    var iconError by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(if (russian) "Главная" else "Home", style = MaterialTheme.typography.titleLarge)
        HomeOption.entries.forEach { option ->
            val enabled = option != HomeOption.SERVER_FIRST || options.getValue(HomeOption.SERVER)
            CustomizationRow(enabled, {
                prefs.edit().putBoolean(option.name, !options.getValue(option)).apply()
            }) {
                Text(if (russian) option.ru else option.en, Modifier.weight(1f))
                Switch(checked = options.getValue(option), onCheckedChange = null, enabled = enabled)
            }
        }
        TextButton(onClick = {
            prefs.edit().apply { HomeOption.entries.forEach { remove(it.name) } }.apply()
        }) {
            Text(if (russian) "Сбросить главную" else "Reset home")
        }
        Text(if (russian) "Иконка приложения" else "App icon", style = MaterialTheme.typography.titleLarge)
        LauncherIcon.entries.forEach { icon ->
            CustomizationRow(true, {
                if (icon != selected) {
                    iconError = runCatching { selectIcon(context, icon) }.isFailure
                    if (!iconError) selected = icon
                }
            }) {
                Icon(
                    painterResource(icon.icon), contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(icon.background)),
                    tint = androidx.compose.ui.graphics.Color.Unspecified
                )
                Text(if (russian) icon.ru else icon.en, Modifier.weight(1f))
                RadioButton(selected = icon == selected, onClick = null)
            }
        }
        if (iconError) Text(
            if (russian) "Не удалось сменить иконку" else "Could not change the app icon",
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun CustomizationRow(
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(enabled = enabled, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp).heightIn(min = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
