package com.veyro.vpn.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.veyro.vpn.MainActivity
import com.veyro.vpn.R

internal enum class HomeOption(val ru: String, val en: String, val default: Boolean = true) {
    STATUS("Карточка статуса VPN", "VPN status card"),
    SERVER("Карточка сервера", "Server card"),
    IP("Внешний IP", "External IP"),
    PING("Пинг соединения", "Connection ping"),
    TIME("Время подключения", "Connection duration"),
    TRAFFIC("Скорость загрузки и отдачи", "Download and upload speeds"),
    BUTTON_TOP("Кнопка подключения сверху", "Connect button at top", false)
}

internal enum class HomeBlock(val ru: String, val en: String) {
    STATUS("Статус VPN", "VPN status"),
    IP("Внешний IP", "External IP"),
    TIME("Время подключения", "Connection duration"),
    PING("Пинг", "Ping"),
    TRAFFIC("Скорость", "Speed"),
    SERVER("Сервер", "Server");

    fun label(russian: Boolean) = if (russian) ru else en
}

internal enum class HomeButtonSize(val height: Int, val ru: String, val en: String) {
    SMALL(48, "Малая", "Small"),
    MEDIUM(62, "Средняя", "Medium"),
    LARGE(80, "Большая", "Large")
}

internal data class HomeLayout(
    val options: Map<HomeOption, Boolean>,
    val order: List<HomeBlock>,
    val buttonSize: HomeButtonSize
) {
    operator fun get(option: HomeOption) = options.getValue(option)
}

private const val BLOCK_ORDER = "block_order"
private const val BUTTON_SIZE = "button_size"
private const val LEGACY_SERVER_FIRST = "SERVER_FIRST"

@Composable
internal fun rememberHomeLayout(): HomeLayout {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    fun snapshot(): HomeLayout {
        val savedOrder = prefs.getString(BLOCK_ORDER, null)
        val defaultOrder = if (prefs.getBoolean(LEGACY_SERVER_FIRST, false)) {
            listOf(HomeBlock.SERVER) + HomeBlock.entries.filter { it != HomeBlock.SERVER }
        } else {
            HomeBlock.entries
        }
        val order = savedOrder?.split(',')?.mapNotNull { name ->
            HomeBlock.entries.firstOrNull { it.name == name }
        } ?: defaultOrder
        return HomeLayout(
            options = HomeOption.entries.associateWith { prefs.getBoolean(it.name, it.default) },
            order = (order + HomeBlock.entries).distinct(),
            buttonSize = HomeButtonSize.entries.firstOrNull {
                it.name == prefs.getString(BUTTON_SIZE, null)
            } ?: HomeButtonSize.MEDIUM
        )
    }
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

private enum class LauncherIcon(val alias: String, val background: Int, val ru: String, val en: String) {
    DEFAULT("Default", R.color.ic_launcher_default_preview, "Фиолетовая R", "Purple R"),
    BLACK("Black", R.color.ic_launcher_black_bg, "Графитовая R", "Graphite R"),
    MONO("Mono", R.color.ic_launcher_mono_bg, "Чёрная R", "Black R"),
    MINT("Mint", R.color.ic_launcher_mint_bg, "Изумрудная R", "Emerald R"),
    EMBER("Ember", R.color.ic_launcher_ember_bg, "Медная R", "Copper R"),
    OCEAN("Ocean", R.color.ic_launcher_ocean_bg, "Синяя R", "Blue R"),
    SKY("Sky", R.color.ic_launcher_sky_bg, "Голубая R", "Sky blue R"),
    ROSE("Rose", R.color.ic_launcher_rose_bg, "Розовая R", "Rose R"),
    CHERRY("Cherry", R.color.ic_launcher_cherry_bg, "Вишнёвая R", "Cherry R"),
    OLIVE("Olive", R.color.ic_launcher_olive_bg, "Оливковая R", "Olive R"),
    AMBER("Amber", R.color.ic_launcher_amber_bg, "Янтарная R", "Amber R");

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
    val layout = rememberHomeLayout()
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
            CustomizationRow(true, {
                prefs.edit().putBoolean(option.name, !layout[option]).apply()
            }) {
                Text(if (russian) option.ru else option.en, Modifier.weight(1f))
                Switch(checked = layout[option], onCheckedChange = null)
            }
        }
        Text(if (russian) "Размер кнопки подключения" else "Connect button size")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HomeButtonSize.entries.forEach { size ->
                FilterChip(
                    selected = layout.buttonSize == size,
                    onClick = { prefs.edit().putString(BUTTON_SIZE, size.name).apply() },
                    label = { Text(if (russian) size.ru else size.en) }
                )
            }
        }
        Text(if (russian) "Порядок блоков" else "Block order")
        layout.order.forEachIndexed { index, block ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val label = block.label(russian)
                    Text(label, Modifier.weight(1f))
                    fun move(to: Int) {
                        val order = layout.order.toMutableList()
                        order.add(to, order.removeAt(index))
                        prefs.edit().putString(BLOCK_ORDER, order.joinToString(",") { it.name }).apply()
                    }
                    IconButton(enabled = index > 0, onClick = { move(index - 1) }) {
                        Icon(Icons.Rounded.ArrowUpward, if (russian) "Выше: $label" else "Move up: $label")
                    }
                    IconButton(enabled = index < layout.order.lastIndex, onClick = { move(index + 1) }) {
                        Icon(Icons.Rounded.ArrowDownward, if (russian) "Ниже: $label" else "Move down: $label")
                    }
                }
            }
        }
        TextButton(onClick = {
            prefs.edit().apply {
                HomeOption.entries.forEach { remove(it.name) }
                remove(BLOCK_ORDER)
                remove(BUTTON_SIZE)
                remove(LEGACY_SERVER_FIRST)
            }.apply()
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
                    painterResource(R.drawable.ic_launcher_rele_r), contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(colorResource(icon.background)),
                    tint = Color.Unspecified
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
