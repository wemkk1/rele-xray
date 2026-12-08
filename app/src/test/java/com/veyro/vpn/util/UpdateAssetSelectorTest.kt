package com.veyro.vpn.util

import org.junit.Assert.*
import org.junit.Test

class UpdateAssetSelectorTest {
    private val publishedNames = listOf(
        "Rele-1.2.3-arm64-v8a-debug.apk", "Rele-1.2.3-arm64-v8a-release.apk",
        "Rele-1.2.3-armeabi-v7a-debug.apk", "Rele-1.2.3-armeabi-v7a-release.apk",
        "Rele-1.2.3-universal-debug.apk", "Rele-1.2.3-universal-release.apk"
    )

    @Test fun selectsPublishedUniversalReleaseWithoutTakingDebugOrAbiSplit() {
        assertEquals("Rele-1.2.3-universal-release.apk", UpdateAssetSelector.select(publishedNames, "v1.2.3", false))
    }

    @Test fun selectsPublishedDebugForDebugInstallation() {
        assertEquals("Rele-1.2.3-universal-debug.apk", UpdateAssetSelector.select(publishedNames, "v1.2.3", true))
    }

    @Test fun stillAcceptsLegacyReleaseNames() {
        val legacy = listOf("rele-v1.2.3-universal.apk", "rele-v1.2.3-universal-debug.apk")
        assertEquals(legacy[0], UpdateAssetSelector.select(legacy, "v1.2.3", false))
        assertEquals(legacy[1], UpdateAssetSelector.select(legacy, "v1.2.3", true))
    }

    @Test fun rejectsOtherVersionsAndWrongBuildType() {
        assertThrows(IllegalArgumentException::class.java) {
            UpdateAssetSelector.select(listOf("Rele-1.2.2-universal-release.apk", "Rele-1.2.3-universal-debug.apk"), "v1.2.3", false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UpdateAssetSelector.select(publishedNames, "v1.2.3/../other", false)
        }
    }
}
