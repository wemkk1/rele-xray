package com.veyro.vpn.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.veyro.vpn.domain.model.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.hypot

private data class MapCountry(val code: String, val lon: Float, val lat: Float, val polygons: List<List<Offset>>)

private fun flagCountry(name: String): String? {
    val points = name.codePoints().toArray()
    for (i in 0 until points.size - 1) {
        if (points[i] in 0x1F1E6..0x1F1FF && points[i + 1] in 0x1F1E6..0x1F1FF)
            return "${(points[i] - 0x1F1E6 + 65).toChar()}${(points[i + 1] - 0x1F1E6 + 65).toChar()}"
    }
    return null
}

private fun readCountries(raw: String): List<MapCountry> {
    val features = JSONObject(raw).getJSONArray("features")
    return (0 until features.length()).map { index ->
        val feature = features.getJSONObject(index)
        val props = feature.getJSONObject("properties")
        val geometry = feature.getJSONObject("geometry")
        val coords = geometry.getJSONArray("coordinates")
        val rings = mutableListOf<List<Offset>>()
        fun polygon(array: JSONArray) {
            for (r in 0 until array.length()) {
                val ring = array.getJSONArray(r)
                rings += (0 until ring.length()).map { p ->
                    val point = ring.getJSONArray(p)
                    Offset(point.getDouble(0).toFloat(), point.getDouble(1).toFloat())
                }
            }
        }
        if (geometry.getString("type") == "MultiPolygon") {
            for (p in 0 until coords.length()) polygon(coords.getJSONArray(p))
        } else polygon(coords)
        MapCountry(props.optString("ISO_A2_EH"), props.getDouble("LABEL_X").toFloat(),
            props.getDouble("LABEL_Y").toFloat(), rings)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldMapCard(servers: List<ServerConfig>, selectedId: String?, onSelect: (ServerConfig) -> Unit) {
    val context = LocalContext.current
    val countries by produceState<List<MapCountry>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("world.geojson").bufferedReader().use { readCountries(it.readText()) }
        }
    }
    val grouped = remember(servers) { servers.groupBy { flagCountry(it.name) } }
    var selectedCountry by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val highlighted = grouped.keys.filterNotNull().intersect(countries.map { it.code }.toSet())
    val current = servers.firstOrNull { it.id == selectedId }?.let { flagCountry(it.name) }
    val pulse by rememberInfiniteTransition(label = "mapPulse").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "mapSelectedCountry"
    )
    Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Карта серверов", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { selectedCountry = null; open = true }) { Text("Выбрать") }
            }
            Canvas(Modifier.fillMaxWidth().height(145.dp)
                .semantics { contentDescription = "Карта стран серверов. Выбрать сервер можно кнопкой «Выбрать»." }
                .pointerInput(countries, highlighted) {
                    detectTapGestures { tap ->
                        val closest = countries.filter { it.code in highlighted }.minByOrNull {
                            hypot((it.lon + 180) / 360 * size.width - tap.x, (85 - it.lat) / 170 * size.height - tap.y)
                        }
                        if (closest != null) {
                            selectedCountry = closest.code
                            open = true
                        }
                    }
                }) {
                fun project(p: Offset) = Offset((p.x + 180) / 360 * size.width, (85 - p.y) / 170 * size.height)
                countries.filter { it.code != "AQ" }.forEach { country ->
                    val path = Path()
                    country.polygons.forEach { ring ->
                        ring.forEachIndexed { index, point ->
                            val p = project(point)
                            if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                        }
                        path.close()
                    }
                    drawPath(path, if (country.code == current) colors.primary else if (country.code in highlighted)
                        colors.primaryContainer else colors.surfaceContainerHigh)
                    drawPath(path, colors.outlineVariant.copy(alpha = 0.4f), style = Stroke(0.7f))
                    if (country.code in highlighted) {
                        val point = project(Offset(country.lon, country.lat))
                        if (country.code == current) {
                            drawCircle(colors.primary.copy(alpha = 0.3f * (1f - pulse)), (5 + pulse * 10).dp.toPx(), point)
                        }
                        drawCircle(colors.primary.copy(alpha = 0.2f), 8.dp.toPx(), point)
                        drawCircle(colors.primary, 3.dp.toPx(), point)
                    }
                }
            }
            Text("По флагам в названиях · ${highlighted.size} стран", style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant)
        }
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 440.dp).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(selectedCountry?.let { Locale("", it).displayCountry } ?: "Выбери сервер",
                    style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
            }
            val visible = servers.filter { selectedCountry == null || flagCountry(it.name) == selectedCountry }
            if (visible.isEmpty()) item { Text("Добавь подписку во вкладке серверов") }
            items(visible.size, key = { visible[it].id }) { index ->
                val server = visible[index]
                FilledTonalButton(
                    onClick = { onSelect(server); open = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TwemojiText(server.name, modifier = Modifier.weight(1f), maxLines = 1)
                    if (server.id == selectedId) Text("✓")
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
