package com.veyro.vpn.widget

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.veyro.vpn.MainActivity
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.domain.model.VpnStatus
import com.veyro.vpn.ui.i18n.VeyroStrings
import com.veyro.vpn.ui.i18n.stringsFor
import com.veyro.vpn.util.TrafficFormatter
import com.veyro.vpn.vpn.VeyroVpnService
import com.veyro.vpn.vpn.VpnStateHolder
import kotlinx.coroutines.flow.first

class VeyroWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VeyroWidget()
}

class VeyroWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT_SIZE = DpSize(120.dp, 56.dp)
        private val EXPANDED_SIZE = DpSize(180.dp, 120.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, EXPANDED_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as VeyroApplication
        val status = VpnStateHolder.status.value
        val activeServer = VpnStateHolder.activeServer.value ?: app.repository.getSelectedServer()
        val settings = app.repository.getSettings()
        val strings = stringsFor(settings.language)
        val (rx, tx) = app.repository.totalTrafficBytes.first()
        val totalTraffic = TrafficFormatter.formatBytes(rx + tx)

        provideContent {
            GlanceTheme {
                WidgetContent(
                    status = status,
                    serverName = activeServer?.name ?: strings.noServerSelected,
                    totalTraffic = totalTraffic,
                    strings = strings
                )
            }
        }
    }

    @Composable
    private fun WidgetContent(
        status: VpnStatus,
        serverName: String,
        totalTraffic: String,
        strings: VeyroStrings
    ) {
        val size = LocalSize.current
        val isExpanded = size.height >= 100.dp
        val isConnected = status == VpnStatus.CONNECTED
        val isConnecting = status == VpnStatus.CONNECTING

        val statusLabel = when (status) {
            VpnStatus.CONNECTED -> strings.connected
            VpnStatus.CONNECTING -> strings.connecting
            VpnStatus.DISCONNECTED -> strings.connect
        }

        val buttonBg = if (isConnected || isConnecting) {
            GlanceTheme.colors.primary
        } else {
            GlanceTheme.colors.secondaryContainer
        }
        val buttonFg = if (isConnected || isConnecting) {
            GlanceTheme.colors.onPrimary
        } else {
            GlanceTheme.colors.onSecondaryContainer
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(20.dp)
                .padding(14.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            if (!isExpanded) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = statusLabel,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = serverName,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 11.sp
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Box(
                        modifier = GlanceModifier
                            .background(buttonBg)
                            .cornerRadius(14.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .clickable(actionRunCallback<ToggleVpnAction>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isConnected || isConnecting) "OFF" else "ON",
                            style = TextStyle(
                                color = buttonFg,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            } else {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Text(
                        text = "Veyro",
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        ),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Text(
                        text = totalTraffic,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    )
                }

                Spacer(GlanceModifier.height(6.dp))

                Text(
                    text = statusLabel,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    maxLines = 1
                )

                Text(
                    text = serverName,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp
                    ),
                    maxLines = 1
                )

                Spacer(GlanceModifier.height(10.dp))

                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(buttonBg)
                        .cornerRadius(14.dp)
                        .padding(vertical = 8.dp)
                        .clickable(actionRunCallback<ToggleVpnAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isConnected || isConnecting) strings.disconnectAction else strings.connect,
                        style = TextStyle(
                            color = buttonFg,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    )
                }
            }
        }
    }
}

class ToggleVpnAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val currentStatus = VpnStateHolder.status.value
        if (currentStatus == VpnStatus.DISCONNECTED) {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                val activityIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(activityIntent)
            } else {
                VeyroVpnService.startVpn(context)
            }
        } else {
            VeyroVpnService.stopVpn(context)
        }
        VeyroWidget().update(context, glanceId)
    }
}
