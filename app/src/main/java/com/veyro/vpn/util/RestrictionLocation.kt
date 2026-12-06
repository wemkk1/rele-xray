package com.veyro.vpn.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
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
import kotlin.math.round

internal data class RestrictionLocation(
    val region: String? = null,
    val district: String? = null,
    val coordinates: String? = null
)

internal fun activeDataCarrier(context: Context): String? = runCatching {
    val manager = context.getSystemService(TelephonyManager::class.java) ?: return null
    val id = SubscriptionManager.getActiveDataSubscriptionId()
    if (!SubscriptionManager.isValidSubscriptionId(id)) return null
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
                manager.getCurrentLocation(LocationManager.GPS_PROVIDER, signal, context.mainExecutor) {
                    if (continuation.isActive) continuation.resume(it)
                }
            }
        }
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } ?: return unavailable

    // Send only rounded coordinates to the system provider. Street-level detail is unnecessary.
    val latitude = round(fix.latitude * 1000) / 1000
    val longitude = round(fix.longitude * 1000) / 1000
    val coordinates = String.format(Locale.ROOT, "%.3f, %.3f", latitude, longitude)
    if (!Geocoder.isPresent()) return RestrictionLocation(coordinates = coordinates)
    val coder = Geocoder(context, Locale.forLanguageTag("ru-RU"))
    val address = try {
        withTimeoutOrNull(5_000) {
            if (Build.VERSION.SDK_INT >= 33) {
                suspendCancellableCoroutine<Address?> { continuation ->
                    coder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                        }
                        override fun onError(errorMessage: String?) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    })
                }
            } else {
                @Suppress("DEPRECATION")
                withContext(Dispatchers.IO) { coder.getFromLocation(latitude, longitude, 1)?.firstOrNull() }
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } ?: return RestrictionLocation(coordinates = coordinates)
    val region = address.adminArea?.takeIf { it.isNotBlank() }
    return RestrictionLocation(
        region = region,
        district = if (address.countryCode.equals("RU", true)) region?.let(::federalDistrict) else null,
        coordinates = coordinates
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
