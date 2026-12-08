package com.veyro.vpn.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.os.CancellationSignal
import android.os.Build
import androidx.core.location.LocationManagerCompat
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

internal data class RestrictionLocation(
    val region: String? = null,
    val district: String? = null,
    val coordinates: String? = null,
    val nearestTown: String? = null,
    val distanceKm: Int? = null
)

internal fun activeDataCarrier(context: Context): String? = runCatching {
    val manager = context.getSystemService(TelephonyManager::class.java) ?: return null
    val id = if (Build.VERSION.SDK_INT >= 30) SubscriptionManager.getActiveDataSubscriptionId()
        else SubscriptionManager.getDefaultDataSubscriptionId()
    if (id < 0) return null
    val sim = manager.createForSubscriptionId(id)
    sim.simOperatorName.takeIf { it.isNotBlank() } ?: sim.networkOperatorName.takeIf { it.isNotBlank() }
}.getOrNull()

internal fun hasPreciseLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

internal suspend fun lookupRestrictionLocation(context: Context): RestrictionLocation {
    val unavailable = RestrictionLocation()
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
        PackageManager.PERMISSION_GRANTED) return unavailable
    val manager = context.getSystemService(LocationManager::class.java) ?: return unavailable
    val fix = try {
        withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine<Location?> { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                LocationManagerCompat.getCurrentLocation(manager, LocationManager.GPS_PROVIDER, signal, ContextCompat.getMainExecutor(context)) {
                    if (continuation.isActive) continuation.resume(it)
                }
            }
        }
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } ?: return unavailable

    val coordinates = String.format(Locale.ROOT, "%.3f, %.3f", fix.latitude, fix.longitude)
    val place = try {
        withContext(Dispatchers.IO) {
            context.assets.open("offline_ru_geo.json.gz").use { asset ->
                OfflineRussiaLookup(asset).find(fix.latitude, fix.longitude)
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
    return RestrictionLocation(
        region = place?.region,
        district = place?.region?.let(::federalDistrict),
        coordinates = coordinates,
        nearestTown = place?.nearestTown,
        distanceKm = place?.distanceKm
    )
}

private val districtRegions = mapOf(
    "ЦФО" to "москва московск белгород брянск владимир воронеж иванов калуж костром курск липец орлов рязан смолен тамбов твер туль ярослав",
    "СЗФО" to "петербург ленинград карел коми архангел вологод калининград мурман новгород псков ненец",
    "ЮФО" to "адыге калмык астрахан волгоград краснодар ростов",
    "СКФО" to "дагестан ингуш кабардин карача северная-осетия осетия чечен ставропол алания",
    "ПФО" to "башкорт марий мордов татарстан удмурт чуваш перм киров нижегород оренбург пензен самар саратов ульянов",
    "УФО" to "курган свердлов тюмен челябин ханты ямало югра",
    "СФО" to "алтай тыва тува хакас краснояр иркут кемеров кузбасс новосибир омск томск",
    "ДФО" to "бурят саха якут забайкал камчат примор хабаров амур магадан сахалин еврейск чукот"
).mapValues { (_, regions) -> regions.split(' ') }

internal fun federalDistrict(region: String): String? {
    val normalized = region.lowercase(Locale.ROOT).replace('ё', 'е')
    if ("ямало" in normalized) return "УФО"
    if ("moscow" in normalized) return "ЦФО"
    if ("tatarstan" in normalized || "нижний новгород" in normalized) return "ПФО"
    return districtRegions.entries.firstOrNull { (_, stems) -> stems.any { it in normalized } }?.key
}
