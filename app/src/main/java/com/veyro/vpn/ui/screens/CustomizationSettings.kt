package com.veyro.vpn.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.veyro.vpn.MainActivity
import com.veyro.vpn.R

private enum class LauncherIcon(val alias: String, val background: Int, val ru: String, val en: String) {
    DEFAULT("Default", R.color.ic_launcher_default_preview, "Фиолетовая R", "Purple R"),
    BLACK("Black", R.color.ic_launcher_black_bg, "Белая R на чёрном", "White R on black"),
    MONO("Mono", R.color.ic_launcher_mono_bg, "Чёрная R на белом", "Black R on white"),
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
internal fun LauncherIconSettings(russian: Boolean) {
    val context = LocalContext.current
    var selected by remember(context) {
        mutableStateOf(LauncherIcon.entries.firstOrNull {
            context.packageManager.getComponentEnabledSetting(it.component(context)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: LauncherIcon.DEFAULT)
    }
    var iconError by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(8.dp)) {
          items(LauncherIcon.entries.toList(), key = { it.alias }) { icon ->
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                .scale(if (icon == selected) 1f else 0.85f)
                .semantics { contentDescription = if (russian) icon.ru else icon.en; this.selected = icon == selected }
                .clickable {
                if (icon != selected) {
                    iconError = runCatching { selectIcon(context, icon) }.isFailure
                    if (!iconError) selected = icon
                }
            }, contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_launcher_rele_r), contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(colorResource(icon.background)),
                    tint = if (icon == LauncherIcon.MONO) Color.Black else Color.Unspecified
                )
            }
          }
        }
        if (iconError) Text(
            if (russian) "Не удалось сменить иконку" else "Could not change the app icon",
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
internal fun HomeVisibilitySettings(settings: com.veyro.vpn.domain.model.AppSettings) {
    val context = LocalContext.current
    val prefs = remember(context) { (context.applicationContext as com.veyro.vpn.VeyroApplication).preferencesManager }
    val scope = rememberCoroutineScope()
    val russian = settings.language == com.veyro.vpn.domain.model.AppLanguage.RU
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = if (russian) "Главная" else "Home",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
        )
        val options = listOf(
            Triple("ip", if (russian) "Показывать IP" else "Show IP", settings.homeShowIp),
            Triple("time", if (russian) "Время подключения" else "Connection time", settings.homeShowTime),
            Triple("ping", if (russian) "Пинг" else "Ping", settings.homeShowPing)
        )
        options.forEachIndexed { index, (key, label, checked) ->
            val shape = when (index) {
                0 -> RoundedCornerShape(22.dp, 22.dp, 8.dp, 8.dp)
                options.lastIndex -> RoundedCornerShape(8.dp, 8.dp, 22.dp, 22.dp)
                else -> RoundedCornerShape(8.dp)
            }
            Row(
                modifier = Modifier.fillMaxWidth().clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .toggleable(value = checked, role = Role.Switch,
                        onValueChange = { value -> scope.launch { prefs.setHomeVisibility(key, value) } })
                    .padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = checked, onCheckedChange = null)
            }
        }

        Text(
            text = if (russian) "Серверы" else "Servers",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .toggleable(
                    value = settings.showServerAddresses,
                    role = Role.Switch,
                    onValueChange = { value -> scope.launch { prefs.setShowServerAddresses(value) } }
                )
                .padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (russian) "Показывать IP и домены" else "Show IP addresses and domains",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge
            )
            Switch(checked = settings.showServerAddresses, onCheckedChange = null)
        }
    }
}
