package com.veyro.vpn.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.*

internal data class OfflinePlace(val region: String, val nearestTown: String?, val distanceKm: Int?)

internal class OfflineRussiaLookup(input: InputStream) {
    private val regions = GZIPInputStream(input).bufferedReader(Charsets.UTF_8).use {
        Json.parseToJsonElement(it.readText()).jsonArray
    }

    fun find(latitude: Double, longitude: Double): OfflinePlace? {
        for (entry in regions) {
            val region = entry.jsonArray
            if (!contains(region[2].jsonArray, latitude, longitude)) continue
            val towns = region[3].jsonArray
            var nearest: String? = null
            var best = Double.POSITIVE_INFINITY
            for (example in towns) {
                val town = example.jsonArray
                val km = distanceKm(latitude, longitude, town[1].jsonPrimitive.double, town[2].jsonPrimitive.double)
                if (km < best) {
                    nearest = town[0].jsonPrimitive.content
                    best = km
                }
            }
            return OfflinePlace(region[1].jsonPrimitive.content, nearest?.takeIf { best <= 25 }, best.takeIf { it <= 25 }?.roundToInt())
        }
        return null
    }

    private fun contains(polygons: JsonArray, latitude: Double, longitude: Double): Boolean {
        for (part in polygons) {
            val polygon = part.jsonArray
            if (!insideRing(polygon[0].jsonArray, latitude, longitude)) continue
            val inHole = (1 until polygon.size).any { insideRing(polygon[it].jsonArray, latitude, longitude) }
            if (!inHole) return true
        }
        return false
    }

    private fun insideRing(ring: JsonArray, latitude: Double, longitude: Double): Boolean {
        var inside = false
        var previous = ring.last().jsonArray
        var previousY = previous[1].jsonPrimitive.double
        for (vertex in ring) {
            val point = vertex.jsonArray
            val y2 = point[1].jsonPrimitive.double
            if ((previousY > latitude) != (y2 > latitude)) {
                val x1 = previous[0].jsonPrimitive.double
                val x2 = point[0].jsonPrimitive.double
                val crossing = x1 + (x2 - x1) * (latitude - previousY) / (y2 - previousY)
                if (longitude < crossing) inside = !inside
            }
            previous = point
            previousY = y2
        }
        return inside
    }

    private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 12_742 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
