package com.veyro.vpn.util

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.veyro.vpn.native.VeyroCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException
import java.net.InetSocketAddress

internal enum class DomainGroup(val defaults: List<String>) {
    RU(listOf("ya.ru", "vk.ru", "gosuslugi.ru", "pochta.ru", "mts.ru", "t2.ru", "beeline.ru",
        "megafon.ru", "yota.ru", "wb.ru", "ozon.ru", "max.ru", "avito.ru")),
    FOREIGN(listOf("google.com", "tiktok.com", "cloudflare.com", "microsoft.com", "pinterest.com",
        "reddit.com", "github.com", "wikipedia.org", "store.steampowered.com"))
}

internal data class DomainProbe(val tcp: Long? = null, val icmp: Long? = null, val dnsFailed: Boolean = false) {
    val reachable get() = tcp != null || icmp != null
}

internal enum class RestrictionVerdict { POSSIBLE_ALLOWLIST, NO_REACHABILITY, FOREIGN_REACHABLE, INCONCLUSIVE }

internal fun restrictionVerdict(ru: List<DomainProbe>, foreign: List<DomainProbe>): RestrictionVerdict {
    val ruReachable = ru.count { it.reachable }
    val foreignReachable = foreign.any { it.reachable }
    return when {
        foreignReachable -> RestrictionVerdict.FOREIGN_REACHABLE
        ruReachable == 0 -> RestrictionVerdict.NO_REACHABILITY
        ruReachable >= 2 -> RestrictionVerdict.POSSIBLE_ALLOWLIST
        else -> RestrictionVerdict.INCONCLUSIVE
    }
}

private val probeDispatcher = Dispatchers.IO.limitedParallelism(8)

internal fun ConnectivityManager.isDirectMobile(network: Network): Boolean {
    val caps = getNetworkCapabilities(network) ?: return false
    return activeNetwork == network && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
        !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
}

internal suspend fun runRestrictionProbes(
    connectivity: ConnectivityManager,
    network: Network,
    domains: List<String>
): Map<String, DomainProbe> = coroutineScope {
    domains.distinct().map { host ->
        async(probeDispatcher) {
            host to if (connectivity.isDirectMobile(network)) probeDomain(network, host) else DomainProbe()
        }
    }.awaitAll().toMap()
}

private fun probeDomain(network: Network, domain: String): DomainProbe {
    val addresses = try {
        network.getAllByName(domain).distinctBy { it.javaClass }.take(2)
    } catch (_: IOException) {
        return DomainProbe(dnsFailed = true)
    }
    val tcp = addresses.firstNotNullOfOrNull { address ->
        try {
            network.socketFactory.createSocket().use { socket ->
                val start = SystemClock.elapsedRealtime()
                socket.connect(InetSocketAddress(address, 443), 1300)
                (SystemClock.elapsedRealtime() - start).coerceAtLeast(1)
            }
        } catch (_: IOException) {
            null
        }
    }
    val icmp = addresses.firstNotNullOfOrNull { address ->
        address.hostAddress?.let { VeyroCore.measurePingSocket(it, 443, "ICMP", 1000).takeIf { ms -> ms > 0 } }
    }
    return DomainProbe(tcp, icmp)
}
