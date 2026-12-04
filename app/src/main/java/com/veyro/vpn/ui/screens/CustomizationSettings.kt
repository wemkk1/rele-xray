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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.veyro.vpn.MainActivity
import com.veyro.vpn.R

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
