package com.veyro.vpn.util

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class OfflineRussiaLookupTest {
    @Test fun resolvesRealCoordinatesFromBundledAsset() {
        val lookup = File("src/main/assets/offline_ru_geo.json.gz").inputStream().use(::OfflineRussiaLookup)
        val kazan = checkNotNull(lookup.find(55.7887, 49.1221))
        assertEquals("Татарстан", kazan.region)
        assertEquals("ПФО", federalDistrict(kazan.region))
        assertEquals("Казань", kazan.nearestTown)
        assertEquals("Москва", lookup.find(55.7558, 37.6173)?.region)
        assertEquals("Московская область", lookup.find(55.0933, 38.7689)?.region)
        assertNull(lookup.find(51.5073, -0.1277))
    }
}
