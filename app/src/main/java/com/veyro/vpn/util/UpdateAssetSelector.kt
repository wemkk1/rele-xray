package com.veyro.vpn.util

internal object UpdateAssetSelector {
    fun select(names: List<String>, tag: String, debug: Boolean): String {
        require(Regex("v[0-9]+(?:[.][0-9]+){2,3}").matches(tag)) { "Invalid release tag" }
        val version = tag.removePrefix("v")
        val candidates = listOf(
            "Rele-$version-universal-${if (debug) "debug" else "release"}.apk",
            "rele-$tag-universal${if (debug) "-debug" else ""}.apk"
        )
        return candidates.firstOrNull { candidate -> names.count { it == candidate } == 1 }
            ?: throw IllegalArgumentException("Compatible update APK not found")
    }
}
