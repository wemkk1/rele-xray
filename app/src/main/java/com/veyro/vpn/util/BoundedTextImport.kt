package com.veyro.vpn.util

import java.io.InputStream

internal fun InputStream.readImportText(maxBytes: Int): String {
    val buffer = ByteArray(maxBytes + 1)
    var total = 0
    while (total < buffer.size) {
        val count = read(buffer, total, buffer.size - total)
        if (count < 0) break
        if (count == 0) throw java.io.IOException("Import stream made no progress")
        total += count
    }
    require(total <= maxBytes) { "Import file too large" }
    return String(buffer, 0, total, Charsets.UTF_8)
}
