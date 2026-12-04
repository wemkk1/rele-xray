package com.veyro.vpn.util

import java.io.ByteArrayInputStream
import org.junit.Assert.*
import org.junit.Test

class BoundedTextImportTest {
    @Test fun acceptsExactLimitAndRejectsOversizeStream() {
        assertEquals("abcd", ByteArrayInputStream("abcd".toByteArray()).readImportText(4))
        assertThrows(IllegalArgumentException::class.java) {
            ByteArrayInputStream("abcde".toByteArray()).readImportText(4)
        }
    }
}
