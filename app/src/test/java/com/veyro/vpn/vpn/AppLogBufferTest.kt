package com.veyro.vpn.vpn

import org.junit.Assert.*
import org.junit.Test

class AppLogBufferTest {
    @Test fun hidesCredentialsAndSubscriptionLinks() {
        val result = AppLogBuffer.redact("vless://secret@host:443 https://host/sub/secret uuid=12345678-1234-1234-1234-123456789abc \"privateKey\":\"secret-key\" password=secret-pass")
        listOf("secret", "12345678", "secret-key", "secret-pass", "host").forEach { assertFalse(result.contains(it)) }
    }

    @Test fun rejectsLogInjectionAndBoundsMessages() {
        assertEquals("firstsecond", AppLogBuffer.redact("first\r\nsecond"))
        assertTrue(AppLogBuffer.redact("x".repeat(20000)).length <= 2048)
    }

    @Test fun removesCompleteAuthorizationValueAndWireGuardUri() {
        assertFalse(AppLogBuffer.redact("Authorization: Bearer sample-token").contains("sample-token"))
        assertFalse(AppLogBuffer.redact("wireguard://private-material@example.org").contains("private-material"))
    }
}
