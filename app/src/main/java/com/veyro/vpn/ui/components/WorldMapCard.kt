package com.veyro.vpn.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.veyro.vpn.domain.model.ServerConfig
import com.veyro.vpn.ui.screens.ExpressiveServerItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private data class MapCountry(val code: String, val lon: Float, val lat: Float, val polygons: List<List<Offset>>)

internal data class MapViewport(val center: Offset = Offset(.5f, .5f), val scale: Float = 1f) {
    fun project(point: Offset, viewport: Offset): Offset = Offset(
        (.5f + (point.x - center.x) * scale) * viewport.x,
        (.5f + (point.y - center.y) * scale) * viewport.y
    )

    fun bounded(): MapViewport {
        val inset = .5f / scale
        return copy(center = Offset(center.x.coerceIn(inset, 1f - inset), center.y.coerceIn(inset, 1f - inset)))
    }

    fun transform(anchor: Offset, pan: Offset, zoom: Float): MapViewport {
        val nextScale = (scale * zoom).coerceIn(1f, 8f)
        return MapViewport(center + anchor / scale - (anchor + pan) / nextScale, nextScale).bounded()
    }
}

private fun mapPoint(lon: Float, lat: Float) = Offset((lon + 180f) / 360f, (85f - lat) / 170f)

private fun flagCountry(name: String): String? {
    val points = name.codePoints().toArray()
    for (i in 0 until points.size - 1) {
        if (points[i] in 0x1F1E6..0x1F1FF && points[i + 1] in 0x1F1E6..0x1F1FF)
            return "${(points[i] - 0x1F1E6 + 65).toChar()}${(points[i + 1] - 0x1F1E6 + 65).toChar()}"
    }
    return null
}

private data class RouteCity(val name: String, val lon: Float, val lat: Float)

/** Logical route shown by the client; it is not a traceroute claim. */
private fun logicalRoute(server: ServerConfig?, destinationPoint: Offset?, originCity: String?, originLon: Float?, originLat: Float?): List<RouteCity> {
    val destination = server?.let { flagCountry(it.name) } ?: return emptyList()
    val end = destinationPoint?.let { RouteCity(Locale("", destination).displayCountry, it.x, it.y) } ?: return emptyList()
    val origin = if (!originCity.isNullOrBlank() && originLon != null && originLat != null)
        RouteCity(originCity, originLon, originLat) else return emptyList()
    val viaMoscow = Regex("(?i)(?:via|через)\\s*(?:MSK|Москва)").containsMatchIn(server.name)
    return listOfNotNull(origin, RouteCity("Москва", 37.62f, 55.75f).takeIf { viaMoscow }, end).distinctBy { it.name }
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
fun WorldMapCard(servers: List<ServerConfig>, selectedId: String?, activeServer: ServerConfig?,
                 originCity: String?, originLon: Float?, originLat: Float?, onSelect: (ServerConfig) -> Unit) {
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
    val activeCode = activeServer?.takeUnless { it.isBalancer }?.let { flagCountry(it.name) }
    val activeCountry = countries.firstOrNull { it.code == activeCode }
    val route = logicalRoute(activeServer, activeCountry?.let { Offset(it.lon, it.lat) }, originCity, originLon, originLat)
    var camera by remember { mutableStateOf(MapViewport()) }
    var movingByHand by remember { mutableStateOf(false) }
    LaunchedEffect(activeCountry?.code) {
        movingByHand = false
        val target = activeCountry?.let { MapViewport(mapPoint(it.lon, it.lat), 4f).bounded() } ?: MapViewport()
        val start = camera
        if (start != target) {
            animate(0f, 1f, animationSpec = tween(650, easing = FastOutSlowInEasing)) { progress, _ ->
                if (!movingByHand) {
                    camera = MapViewport(
                        start.center + (target.center - start.center) * progress,
                        start.scale + (target.scale - start.scale) * progress
                    ).bounded()
                }
            }
        }
    }
    Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Карта серверов", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).align(androidx.compose.ui.Alignment.CenterVertically))
                TextButton(onClick = { movingByHand = true; camera = MapViewport() }) { Text("Мир") }
                TextButton(onClick = { selectedCountry = null; open = true }) { Text("Выбрать") }
            }
            Canvas(Modifier.fillMaxWidth().height(145.dp).clip(RoundedCornerShape(16.dp))
                .semantics { contentDescription = "Карта стран серверов. Выбрать сервер можно кнопкой «Выбрать»." }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        movingByHand = true
                        val point = Offset(centroid.x / size.width - .5f, centroid.y / size.height - .5f)
                        val delta = Offset(pan.x / size.width, pan.y / size.height)
                        camera = camera.transform(point, delta, zoom)
                    }
                }
                .pointerInput(countries, highlighted, activeCode) {
                    detectTapGestures { tap ->
                        val viewport = Offset(size.width.toFloat(), size.height.toFloat())
                        val closest = countries.asSequence().filter { it.code in highlighted || it.code == activeCode }.map {
                            it to (camera.project(mapPoint(it.lon, it.lat), viewport) - tap).getDistance()
                        }.minByOrNull { it.second }
                        if (closest != null && closest.second <= 28.dp.toPx()) {
                            selectedCountry = closest.first.code
                            open = true
                        }
                    }
                }) {
                val viewport = Offset(size.width, size.height)
                fun project(p: Offset) = camera.project(mapPoint(p.x, p.y), viewport)
                countries.filter { it.code != "AQ" }.forEach { country ->
                    val path = Path()
                    country.polygons.forEach { ring ->
                        ring.forEachIndexed { index, point ->
                            val p = project(point)
                            if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                        }
                        path.close()
                    }
                    drawPath(path, if (country.code == activeCode) androidx.compose.ui.graphics.Color(0xFF218754) else if (country.code in highlighted)
                        colors.primaryContainer else colors.surfaceContainerHigh)
                    drawPath(path, colors.outlineVariant.copy(alpha = 0.4f), style = Stroke(0.7f))
                    if (country.code in highlighted || country.code == activeCode) {
                        val point = project(Offset(country.lon, country.lat))
                        val marker = if (country.code == activeCode) androidx.compose.ui.graphics.Color(0xFF63EBA1) else colors.primary
                        drawCircle(marker.copy(alpha = 0.2f), 8.dp.toPx(), point)
                        drawCircle(marker, 3.dp.toPx(), point)
                    }
                }
                if (route.size > 1) {
                    route.zipWithNext().forEach { (from, to) ->
                        drawLine(Color(0xFF63EBA1).copy(alpha = .8f), project(Offset(from.lon, from.lat)), project(Offset(to.lon, to.lat)), 3.dp.toPx())
                    }
                    route.forEach { city ->
                        val point = project(Offset(city.lon, city.lat))
                        drawCircle(Color(0xFF63EBA1).copy(alpha = .22f), 11.dp.toPx(), point)
                        drawCircle(Color(0xFF63EBA1), 5.dp.toPx(), point)
                    }
                }
            }
            Text(if (route.size > 1) "Логический маршрут: ${route.joinToString(" → ") { it.name }}" else "По флагам в названиях · ${highlighted.size} стран",
                style = MaterialTheme.typography.labelSmall,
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
                ExpressiveServerItem(
                    server = server,
                    shape = RoundedCornerShape(
                        topStart = if (index == 0) 24.dp else 6.dp,
                        topEnd = if (index == 0) 24.dp else 6.dp,
                        bottomStart = if (index == visible.lastIndex) 24.dp else 6.dp,
                        bottomEnd = if (index == visible.lastIndex) 24.dp else 6.dp
                    ),
                    isSelected = server.id == selectedId,
                    isPinging = false,
                    isTunnelActive = server.id == activeServer?.id,
                    onSelect = { onSelect(server); open = false },
                    onPing = {},
                    showActions = false
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
