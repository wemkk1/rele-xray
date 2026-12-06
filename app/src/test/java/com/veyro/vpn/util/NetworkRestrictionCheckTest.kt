package com.veyro.vpn.util

import org.junit.Assert.*
import org.junit.Test

class NetworkRestrictionCheckTest {
    @Test fun distinguishesAllowlistPatternFromNoReachability() {
        val tcpOnly = DomainProbe(tcp = 25)
        val icmpOnly = DomainProbe(icmp = 30)
        val unavailable = DomainProbe(dnsFailed = true)
        assertEquals(RestrictionVerdict.POSSIBLE_ALLOWLIST,
            restrictionVerdict(listOf(tcpOnly, icmpOnly), listOf(unavailable)))
        assertEquals(RestrictionVerdict.NO_REACHABILITY,
            restrictionVerdict(listOf(unavailable), listOf(unavailable)))
        assertEquals(RestrictionVerdict.FOREIGN_REACHABLE,
            restrictionVerdict(listOf(tcpOnly), listOf(icmpOnly)))
        assertEquals(RestrictionVerdict.INCONCLUSIVE,
            restrictionVerdict(listOf(tcpOnly), listOf(unavailable)))
    }

    @Test fun resolvesDistrictFromRegion() {
        assertEquals("ПФО", federalDistrict("Республика Татарстан"))
        assertEquals("ЦФО", federalDistrict("Москва"))
        assertEquals("ЦФО", federalDistrict("Московская область"))
        assertEquals("УФО", federalDistrict("Ямало-Ненецкий автономный округ"))
        assertEquals("СЗФО", federalDistrict("Ненецкий автономный округ"))
        assertNull(federalDistrict("Неизвестный регион"))
    }
}
